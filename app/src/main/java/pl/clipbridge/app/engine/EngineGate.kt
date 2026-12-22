package pl.clipbridge.app.engine

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Pobierania mogą działać razem, ale podmiana pliku yt-dlp czeka, aż żadne go nie używa. */
internal class EngineGate {
    private val permits = Semaphore(MAX_USERS)
    private val exclusive = Mutex()

    suspend fun <T> use(block: suspend () -> T): T = permits.withPermit { block() }

    suspend fun <T> replace(block: suspend () -> T): T = exclusive.withLock {
        var held = 0
        try {
            repeat(MAX_USERS) {
                permits.acquire()
                held++
            }
            block()
        } finally {
            repeat(held) { permits.release() }
        }
    }

    private companion object {
        const val MAX_USERS = 4
    }
}
