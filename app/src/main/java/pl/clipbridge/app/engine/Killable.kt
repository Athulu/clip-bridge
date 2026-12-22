package pl.clipbridge.app.engine

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Uruchamia blokujący [block] w wątku I/O. Odczyt z procesu lub sieci nie reaguje na przerwanie wątku,
 * więc przy anulowaniu [kill] musi go odblokować, na przykład zamykając proces.
 */
internal suspend fun <T> killable(kill: () -> Unit, block: () -> T): T = coroutineScope {
    val killer = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            kill()
        }
    }
    try {
        withContext(Dispatchers.IO) { block() }
    } finally {
        killer.cancel()
    }
}
