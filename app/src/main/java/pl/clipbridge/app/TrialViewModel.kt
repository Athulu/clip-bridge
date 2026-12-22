package pl.clipbridge.app

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.DownloadException
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.UpdateOutcome

data class TrialState(
    val progress: EngineProgress? = null,
    val result: DownloadResult? = null,
    val error: ErrorCode? = null,
    val engineVersion: String? = null,
    val updating: Boolean = false,
    val updateOutcome: UpdateOutcome? = null,
) {
    val running: Boolean get() = progress != null
}

/** Obsługuje tymczasowy ekran prób silnika. Zastąpi go ekran Historii. */
class TrialViewModel(private val engine: DownloadEngine) : ViewModel() {
    private val mutableState = MutableStateFlow(TrialState())
    val state: StateFlow<TrialState> = mutableState.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { refreshVersion() }
    }

    fun download(url: String) {
        if (state.value.running) return
        val previous = state.value.result
        mutableState.update { it.copy(progress = EngineProgress.Downloading(null), result = null, error = null) }
        job = viewModelScope.launch {
            try {
                previous?.let { withContext(Dispatchers.IO) { it.directory.deleteRecursively() } }
                val started = System.nanoTime()
                val result = engine.download(url) { progress ->
                    // Spóźniony postęp nie może przywrócić zakończonego zadania.
                    mutableState.update { if (it.running) it.copy(progress = progress) else it }
                }
                val seconds = (System.nanoTime() - started) / 1_000_000_000
                Log.i(TAG, "Gotowe w $seconds s: ${result.summary()}, miniatura=${result.thumbnail != null}")
                mutableState.update { it.copy(progress = null, result = result) }
            } catch (e: DownloadException) {
                Log.i(TAG, "Nie udało się: ${e.message}")
                mutableState.update { it.copy(progress = null, error = e.code) }
            } catch (e: CancellationException) {
                Log.i(TAG, "Anulowano")
                mutableState.update { it.copy(progress = null) }
                throw e
            }
            refreshVersion()
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun updateEngine() {
        if (state.value.updating) return
        mutableState.update { it.copy(updating = true, updateOutcome = null) }
        viewModelScope.launch {
            val outcome = try {
                engine.update()
            } catch (e: DownloadException) {
                Log.w(TAG, "Aktualizacja silnika", e)
                UpdateOutcome.FAILED
            }
            mutableState.update { it.copy(updating = false, updateOutcome = outcome) }
            refreshVersion()
        }
    }

    private suspend fun refreshVersion() {
        val version = try {
            engine.version()
        } catch (e: DownloadException) {
            Log.w(TAG, "Start silnika", e)
            null
        }
        mutableState.update { it.copy(engineVersion = version) }
    }

    private companion object {
        const val TAG = "ClipBridge"
    }
}

fun DownloadResult.summary(): String {
    val audio = if (hasAudio) "z dźwiękiem" else "bez dźwięku"
    val megabytes = "%.1f".format(sizeBytes / 1_000_000.0)
    val conversion = if (converted) ", po konwersji" else ""
    return "$mediaType, ${width}x$height, ${durationSec ?: "?"} s, $megabytes MB, $audio$conversion"
}
