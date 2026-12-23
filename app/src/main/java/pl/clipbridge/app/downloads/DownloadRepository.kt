package pl.clipbridge.app.downloads

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import java.io.File
import java.util.UUID

/**
 * Jedyne miejsce, które zmienia stan zadań. W aplikacji jest jeden egzemplarz.
 *
 * Metody zwracające Boolean dają false i niczego nie zmieniają, gdy zadania nie ma albo przejście jest
 * niedozwolone. To zwykła sytuacja, na przykład spóźniony postęp po Anuluj.
 */
class DownloadRepository(
    private val database: ClipBridgeDatabase,
    private val errorMessage: (ErrorCode) -> String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.downloads()
    private val recoverMutex = Mutex()
    private var recovered = false

    /** Wszystkie wpisy, od najnowszych. */
    fun observeAll(): Flow<List<Download>> = dao.observeAll()

    /** Zadania czekające na start, od najstarszych. */
    suspend fun queued(): List<Download> {
        recover()
        return dao.withStatus(DownloadStatus.QUEUED)
    }

    /** Dodaje zadanie z udostępnionego tekstu. Zwraca null, gdy nie ma w nim linku. */
    suspend fun add(sharedText: String): Download? {
        val url = findLink(sharedText) ?: return null
        val download = Download(UUID.randomUUID().toString(), url, Platform.of(url), createdAt = now())
        dao.insert(download)
        return download
    }

    suspend fun start(id: String): Boolean = move(id, DownloadStatus.DOWNLOADING) { it.copy(progress = null) }

    suspend fun reportProgress(id: String, progress: EngineProgress): Boolean = change(id) { download ->
        val status = when (progress) {
            is EngineProgress.Downloading -> DownloadStatus.DOWNLOADING
            is EngineProgress.Processing -> DownloadStatus.PROCESSING
        }
        val allowed = download.status == status ||
            (status == DownloadStatus.PROCESSING && download.status.canMoveTo(status))
        // Silnik może po łączeniu pobierać jeszcze raz, w niższej jakości. Status się wtedy nie cofa.
        if (allowed) download.copy(status = status, progress = progress.fraction) else null
    }

    suspend fun startSaving(id: String): Boolean = move(id, DownloadStatus.SAVING) { it.copy(progress = null) }

    suspend fun complete(id: String, result: DownloadResult, localPath: String, thumbnailPath: String?): Boolean =
        move(id, DownloadStatus.COMPLETED) {
            it.copy(
                mediaType = result.mediaType,
                localPath = localPath,
                thumbnailPath = thumbnailPath,
                fileSizeBytes = result.sizeBytes,
                durationSec = result.durationSec,
                completedAt = now(),
            )
        }

    suspend fun fail(id: String, code: ErrorCode): Boolean = move(id, DownloadStatus.FAILED) {
        it.copy(progress = null, errorCode = code, errorMessage = errorMessage(code))
    }

    /** Wpis zostaje do czasu sprzątnięcia plików. Potem usuwa go [removeCancelled]. */
    suspend fun cancel(id: String): Boolean = move(id, DownloadStatus.CANCELLED) { it.copy(progress = null) }

    suspend fun removeCancelled(id: String): Boolean {
        recover()
        return dao.delete(id, DownloadStatus.CANCELLED) > 0
    }

    /**
     * Ponów po błędzie albo Pobierz ponownie, gdy pliku nie ma już w galerii.
     * Dopóki plik istnieje, odmawia, bo zostałby w galerii bez śladu w aplikacji.
     */
    suspend fun retry(id: String): Boolean {
        var oldThumbnail: String? = null
        val changed = move(id, DownloadStatus.QUEUED) {
            if (it.status == DownloadStatus.COMPLETED && !it.fileMissing) return@move null
            oldThumbnail = it.thumbnailPath
            // Zostają tylko link i czas dodania, więc żadne pole nie pochodzi z poprzedniej próby.
            Download(it.id, it.sourceUrl, it.platform, it.createdAt)
        }
        if (changed) oldThumbnail?.let { withContext(Dispatchers.IO) { File(it).delete() } }
        return changed
    }

    /**
     * Porządkuje zadania po zamknięciu aplikacji w trakcie pracy: przerwane wracają do kolejki,
     * a anulowane znikają. Działa raz na uruchomienie i zawsze przed pierwszą zmianą stanu,
     * więc nie cofnie zadania, które właśnie ruszyło.
     */
    suspend fun recover() = recoverMutex.withLock {
        if (recovered) return@withLock
        database.withTransaction {
            dao.withStatus(DownloadStatus.DOWNLOADING, DownloadStatus.PROCESSING, DownloadStatus.SAVING).forEach {
                dao.update(it.copy(status = DownloadStatus.QUEUED, progress = null))
            }
            dao.deleteAll(DownloadStatus.CANCELLED)
        }
        recovered = true
    }

    private suspend fun move(id: String, next: DownloadStatus, edit: (Download) -> Download?): Boolean =
        change(id) { if (it.status.canMoveTo(next)) edit(it)?.copy(status = next) else null }

    /** Odczyt i zapis są jedną transakcją, więc Anuluj i postęp nie nadpiszą się nawzajem. */
    private suspend fun change(id: String, edit: (Download) -> Download?): Boolean {
        recover()
        return database.withTransaction {
            val changed = dao.get(id)?.let(edit)
            if (changed != null) dao.update(changed)
            changed != null
        }
    }
}
