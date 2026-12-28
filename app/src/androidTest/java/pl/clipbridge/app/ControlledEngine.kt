package pl.clipbridge.app

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.DownloadException
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.MediaType
import pl.clipbridge.app.engine.UpdateOutcome
import java.io.File
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Zastępczy silnik do testów całej ścieżki. Każdy link czeka, aż test zdecyduje, jak się skończy. */
class ControlledEngine : DownloadEngine {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val root = File(instrumentation.targetContext.cacheDir, "zastepczy-silnik")
    private val gates = ConcurrentHashMap<String, CompletableDeferred<ErrorCode?>>()

    private val listeners = ConcurrentHashMap<String, (EngineProgress) -> Unit>()

    /** Linki, przy których praca trwa. */
    val active: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private fun gate(url: String) = gates.computeIfAbsent(url) { CompletableDeferred() }

    fun finish(url: String) {
        gate(url).complete(null)
    }

    fun fail(url: String, code: ErrorCode) {
        gate(url).complete(code)
    }

    /** Zgłasza postęp trwającego pobierania. */
    fun progress(url: String, progress: EngineProgress) = checkNotNull(listeners[url]) { "Nic nie pobiera $url" }(progress)

    /** Następna próba znowu czeka na decyzję. */
    fun reset(url: String) {
        gates.remove(url)
    }

    val leftovers: List<String> get() = root.list().orEmpty().toList()

    override suspend fun download(url: String, onProgress: (EngineProgress) -> Unit): DownloadResult {
        requests += url
        active += url
        val directory = File(root, UUID.randomUUID().toString()).apply { mkdirs() }
        var finished = false
        try {
            onProgress(EngineProgress.Downloading(0.45f))
            listeners[url] = onProgress
            gate(url).await()?.let { throw DownloadException(it) }
            val file = File(directory, "clip.mp4")
            instrumentation.context.assets.open("clip.mp4").use { input -> file.outputStream().use(input::copyTo) }
            val thumbnail = File(directory, "thumbnail.jpg").apply { writeText("miniatura") }
            finished = true
            return DownloadResult(
                file, thumbnail, MediaType.VIDEO_MP4, file.length(), durationSec = 3,
                width = 320, height = 568, hasAudio = true, converted = false,
            )
        } finally {
            listeners -= url
            active -= url
            if (!finished) directory.deleteRecursively()
        }
    }

    override suspend fun update() = UpdateOutcome.UP_TO_DATE
    override suspend fun version() = "2026.12.12"
    override suspend fun lastCheck(): Long? = null

    fun delete() {
        root.deleteRecursively()
    }
}

/** Czeka na stan, który powstaje w tle. */
suspend fun <T : Any> eventually(what: String, seconds: Int = 30, probe: suspend () -> T?): T {
    var last: T? = null
    try {
        withTimeout(seconds * 1_000L) {
            while (last == null) {
                last = probe()
                if (last == null) delay(50)
            }
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw AssertionError("Nie doczekano się: $what", e)
    }
    return checkNotNull(last)
}
