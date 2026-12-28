package pl.clipbridge.app.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.clipbridge.app.background.DownloadQueue
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform

/** Zawartość ekranu Historii, w obu sekcjach od najnowszych. */
data class History(
    /** Sekcja Pobieranie: zadania trwające i nieudane. */
    val current: List<Download>,
    /** Sekcja Historia pobranych. */
    val finished: List<Download>,
) {
    /** Serwisy, po których jest co filtrować. */
    val platforms: List<Platform> = Platform.entries.filter { platform -> finished.any { it.platform == platform } }

    companion object {
        fun of(downloads: List<Download>): History {
            // Anulowane zadanie znika z ekranu od razu, a z bazy dopiero po sprzątnięciu plików.
            val (finished, current) = downloads.filter { it.status != DownloadStatus.CANCELLED }
                .partition { it.status == DownloadStatus.COMPLETED }
            return History(current, finished)
        }
    }
}

/** [scope] należy do aplikacji, bo zamknięcie ekranu nie może przerwać na przykład sprzątania po Anuluj. */
class HistoryViewModel(
    repository: DownloadRepository,
    private val queue: DownloadQueue,
    private val scope: CoroutineScope,
) : ViewModel() {
    /** Null, dopóki baza nie odpowie. */
    val history: StateFlow<History?> = repository.observeAll()
        .conflate()
        .map(History::of)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(link: String) {
        scope.launch { queue.add(link) }
    }

    fun cancel(id: String) {
        scope.launch { queue.cancel(id) }
    }

    fun retry(id: String) {
        scope.launch { queue.retry(id) }
    }

    fun removeFailed(id: String) {
        scope.launch { queue.removeFailed(id) }
    }
}
