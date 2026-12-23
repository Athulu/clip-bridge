package pl.clipbridge.app.background

import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.DownloadException
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal const val TAG = "ClipBridge"

/**
 * Prowadzi zadania od kolejki do galerii. W aplikacji jest jeden egzemplarz.
 *
 * [schedule] zleca systemowi uruchomienie [DownloadWorker], a ten wywołuje [drain].
 */
class DownloadQueue(
    private val repository: DownloadRepository,
    private val engine: () -> DownloadEngine,
    private val gallery: Gallery,
    private val thumbnails: File,
    private val notifications: DownloadNotifications,
    private val schedule: () -> Unit,
) {
    private val draining = Mutex()
    private val running = ConcurrentHashMap<String, Job>()

    /** Dodaje zadanie z udostępnionego tekstu. Zwraca null, gdy nie ma w nim linku. */
    suspend fun add(sharedText: String): Download? = repository.add(sharedText)?.also { schedule() }

    suspend fun retry(id: String) {
        if (repository.retry(id)) schedule()
        notifications.clearResult(id)
    }

    /** Usuwa wpis o nieudanym zadaniu razem z jego powiadomieniem. */
    suspend fun removeFailed(id: String) {
        if (repository.removeFailed(id)) notifications.clearResult(id)
    }

    /** Przerywa zadanie, czeka na usunięcie plików częściowych i usuwa wpis. */
    suspend fun cancel(id: String) {
        val leftover = repository.get(id)?.takeIf { it.status == DownloadStatus.QUEUED }?.localPath
        if (!repository.cancel(id)) return
        running[id]?.cancelAndJoin()
        leftover?.let { gallery.delete(it.toUri()) }
        repository.removeCancelled(id)
    }

    /** Pracuje, dopóki coś czeka w kolejce. Zadania dodane w trakcie też dostają swoją kolej. */
    suspend fun drain() = draining.withLock {
        coroutineScope {
            val wake = Channel<Unit>(Channel.CONFLATED)
            val watcher = launch {
                repository.observeActive()
                    .map { active -> active.filter { it.status == DownloadStatus.QUEUED }.map { it.id } }
                    .distinctUntilChanged()
                    .collect { wake.trySend(Unit) }
            }
            while (true) {
                repository.queued()
                    .filter { !running.containsKey(it.id) }
                    .take((MAX_PARALLEL - running.size).coerceAtLeast(0))
                    .forEach { launchTask(it, wake) }
                if (running.isEmpty()) break
                wake.receive()
            }
            watcher.cancel()
        }
    }

    private fun CoroutineScope.launchTask(task: Download, wake: Channel<Unit>) {
        // Zadanie jest na liście, zanim ruszy, więc Anuluj zawsze je znajdzie.
        val job = launch(start = CoroutineStart.LAZY) { process(task) }
        running[task.id] = job
        job.invokeOnCompletion {
            running.remove(task.id, job)
            wake.trySend(Unit)
        }
        job.start()
    }

    private suspend fun process(task: Download) {
        // Aplikacja zniknęła w trakcie zapisu: niedokończony plik nie może zostać w galerii.
        task.localPath?.let { gallery.delete(it.toUri()) }
        if (!repository.start(task.id)) return
        var directory: File? = null
        try {
            val result = download(task) { directory = it.directory }
            save(task, result)
        } catch (e: CancellationException) {
            // Anulowany silnik przy działającej korutynie to błąd. Powrót do kolejki by go zapętlił.
            if (currentCoroutineContext().isActive) {
                fail(task, ErrorCode.UNKNOWN, e)
            } else {
                // Po Anuluj zadanie ma już inny status i nic się nie zmieni.
                withContext(NonCancellable) { repository.interrupt(task.id) }
                throw e
            }
        } catch (e: DownloadException) {
            fail(task, e.code, e)
        } catch (e: Exception) {
            fail(task, if (e.isNoSpace()) ErrorCode.NO_SPACE else ErrorCode.UNKNOWN, e)
        } finally {
            directory?.let { withContext(NonCancellable + Dispatchers.IO) { it.deleteRecursively() } }
        }
    }

    private suspend fun download(task: Download, onFiles: (DownloadResult) -> Unit): DownloadResult = coroutineScope {
        // Silnik zgłasza postęp szybciej, niż opłaca się zapisywać. Liczy się tylko ostatnia wartość.
        val progress = MutableStateFlow<EngineProgress?>(null)
        val reporter = launch { progress.filterNotNull().collect { repository.reportProgress(task.id, it) } }
        val result = engine().download(task.sourceUrl) { progress.value = it }
        onFiles(result)
        reporter.cancelAndJoin()
        result
    }

    /** Zapis trwa krótko, więc system już go nie przerywa. Inaczej film trzeba by pobierać od nowa. */
    private suspend fun save(task: Download, result: DownloadResult) = withContext(NonCancellable) {
        val target = gallery.create(task.id, task.platform)
        val thumbnail = File(thumbnails, "${task.id}.jpg")
        try {
            // False oznacza, że użytkownik zdążył anulować.
            if (!repository.startSaving(task.id, target.toString())) {
                gallery.delete(target)
                return@withContext
            }
            gallery.write(target, result.file)
            val saved = result.thumbnail?.let { keepThumbnail(it, thumbnail) }
            check(repository.complete(task.id, result, target.toString(), saved?.path)) { "Zadanie zniknęło w trakcie zapisu" }
        } catch (e: Exception) {
            discard(target, thumbnail)
            throw e
        }
        Log.i(TAG, "Zapisano: ${task.platform}, ${result.sizeBytes} B, dźwięk=${result.hasAudio}, konwersja=${result.converted}")
        repository.get(task.id)?.let(notifications::showResult)
    }

    /** Brak miniatury nie przekreśla pobrania. */
    private suspend fun keepThumbnail(source: File, target: File): File? = withContext(Dispatchers.IO) {
        runCatching { source.copyTo(target, overwrite = true) }
            .onFailure { Log.w(TAG, "Nie udało się zapisać miniatury", it) }
            .getOrNull()
    }

    private suspend fun discard(target: Uri, thumbnail: File) = withContext(Dispatchers.IO) {
        gallery.delete(target)
        thumbnail.delete()
    }

    private suspend fun fail(task: Download, code: ErrorCode, cause: Exception) = withContext(NonCancellable) {
        Log.w(TAG, "Nie udało się: ${task.platform}, $code", cause)
        if (repository.fail(task.id, code)) repository.get(task.id)?.let(notifications::showResult)
    }

    private fun Throwable.isNoSpace() =
        generateSequence(this) { it.cause }.take(5).any { it is ErrnoException && it.errno == OsConstants.ENOSPC }

    private companion object {
        const val MAX_PARALLEL = 2
    }
}
