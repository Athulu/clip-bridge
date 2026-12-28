package pl.clipbridge.app.settings

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.clipbridge.app.background.TAG
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.DownloadException
import pl.clipbridge.app.engine.UpdateOutcome

data class EngineState(
    /** Null, dopóki silnik nie wystartuje. */
    val version: String? = null,
    val lastCheck: Long? = null,
    val updating: Boolean = false,
    /** Wynik przycisku Aktualizuj teraz. */
    val outcome: UpdateOutcome? = null,
)

/** Silnik pobierania na ekranie Ustawień. */
class EngineStatus(private val engine: () -> DownloadEngine) {
    private val mutableState = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = mutableState.asStateFlow()

    /** Po otwarciu ekranu. Wynik poprzedniej aktualizacji już nikogo nie interesuje. */
    suspend fun load() {
        mutableState.update { it.copy(outcome = null) }
        read()
    }

    suspend fun update() {
        if (mutableState.value.updating) return
        mutableState.update { it.copy(updating = true, outcome = null) }
        val outcome = try {
            engine().update()
        } catch (e: DownloadException) {
            Log.w(TAG, "Silnik nie wystartował", e)
            UpdateOutcome.FAILED
        }
        read()
        mutableState.update { it.copy(updating = false, outcome = outcome) }
    }

    private suspend fun read() = try {
        val version = engine().version()
        val lastCheck = engine().lastCheck()
        mutableState.update { it.copy(version = version, lastCheck = lastCheck) }
    } catch (e: DownloadException) {
        Log.w(TAG, "Silnik nie wystartował", e)
    }
}
