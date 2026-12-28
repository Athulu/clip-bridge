package pl.clipbridge.app.background

import android.content.IntentSender
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadRepository
import java.io.File

/** Android usunie pliki wpisów [ids] dopiero po zgodzie użytkownika w oknie z [sender]. Null, gdy nie pozwala nawet zapytać. */
class Consent(val sender: IntentSender?, val ids: List<String>)

/**
 * Usuwa pobrane filmy: plik z galerii, potem wpis i miniaturę. W tej kolejności przerwana praca zostawia
 * najwyżej wpis bez pliku, a nigdy plik bez wpisu. Rusza tylko pliki, których adresy są w bazie.
 */
class Removal(
    private val repository: DownloadRepository,
    private val gallery: Gallery,
    private val thumbnails: File,
    private val notifications: DownloadNotifications,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val working = Mutex()

    /** Wpisy, które czekają na odpowiedź w oknie systemu. Ekran mógł w tym czasie powstać od nowa. */
    @Volatile
    var awaiting: List<String> = emptyList()

    /** Usuwa ukończone wpisy razem z plikami. Gdy system wymaga zgody, wpisy zostają, a zgodę trzeba uzyskać i powtórzyć. */
    suspend fun delete(ids: Collection<String>): Consent? = working.withLock {
        val entries = repository.completed().filter { it.id in ids }
        val refused = gallery.remove(entries.mapNotNull { it.localPath?.toUri() })
        val (left, gone) = entries.partition { entry -> refused != null && entry.localPath?.toUri() in refused.files }
        gone.forEach { forget(it) }
        refused?.let { Consent(it.sender, left.map { entry -> entry.id }) }
    }

    /** Wyczyść wszystko. Trwające zadania zostają. Bez [files] filmy zostają w galerii. */
    suspend fun clear(files: Boolean): Consent? {
        repository.failed().forEach { if (repository.removeFailed(it.id)) notifications.clearResult(it.id) }
        val completed = repository.completed()
        if (files) return delete(completed.map { it.id })
        working.withLock { completed.forEach { forget(it) } }
        return null
    }

    /** Filmy zapisane co najmniej [age] milisekund temu. */
    suspend fun expired(age: Long): List<Download> =
        repository.completed().filter { entry -> entry.completedAt?.let { now() - it >= age } == true }

    /** Automatyczne usuwanie działa bez ekranu, więc pliki wymagające zgody pomija. */
    suspend fun deleteExpired(age: Long) {
        val entries = expired(age)
        if (entries.isEmpty()) return
        val consent = delete(entries.map { it.id })
        Log.i(TAG, "Automatyczne usuwanie: ${entries.size - (consent?.ids?.size ?: 0)} z ${entries.size}")
    }

    /** Pilnuje zgodności z galerią, dopóki ekran jest widoczny. */
    suspend fun followGallery() = gallery.changes().collect {
        refreshMissing()
        // Zapis filmu zmienia galerię wiele razy z rzędu.
        delay(REFRESH_INTERVAL_MS)
    }

    /** Oznacza wpisy, których plik zniknął z galerii, i te, których plik wrócił, na przykład z kosza. */
    suspend fun refreshMissing() = working.withLock {
        val files = repository.completed().mapNotNull { entry -> entry.localPath?.let { entry to it } }
        val missing = gallery.missing(files.map { it.second.toUri() }) ?: return@withLock
        files.forEach { (entry, path) ->
            val gone = path.toUri() in missing
            if (gone != entry.fileMissing) repository.setMissing(entry.id, path, gone)
        }
    }

    /** Usuwa miniatury bez wpisu, pozostałe po przerwanym zapisie. */
    suspend fun sweepThumbnails() = withContext(Dispatchers.IO) {
        val files = thumbnails.listFiles().orEmpty()
        // Wpis powstaje przed miniaturą, więc odczyt bazy po liście plików nie pominie nowego zadania.
        val ids = repository.ids().toSet()
        files.filter { it.nameWithoutExtension !in ids }.forEach { it.delete() }
    }

    private suspend fun forget(entry: Download) {
        // False oznacza, że wpis właśnie wrócił do kolejki. Swoją miniaturę usunął już wtedy.
        if (!repository.removeCompleted(entry.id)) return
        entry.thumbnailPath?.let { withContext(Dispatchers.IO) { File(it).delete() } }
        notifications.clearResult(entry.id)
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 500L
    }
}
