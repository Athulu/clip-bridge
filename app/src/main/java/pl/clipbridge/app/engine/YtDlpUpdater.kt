package pl.clipbridge.app.engine

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** Pobiera adres do pliku. Osobno, żeby testy nie potrzebowały sieci. */
internal fun interface Fetcher {
    suspend fun fetch(url: String, target: File)
}

/**
 * Podmienia plik yt-dlp na najnowsze stabilne wydanie z GitHuba.
 *
 * Biblioteka ma własną aktualizację, ale nie sprawdza ona sumy kontrolnej, nie ma limitu czasu
 * i po przerwaniu w połowie zostawia uszkodzony plik.
 */
internal class YtDlpUpdater(
    private val binary: File,
    private val stateFile: File,
    private val gate: EngineGate,
    private val fetcher: Fetcher = HttpFetcher,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Sprawdza aktualizację raz na dobę, a po nieudanej próbie najwcześniej po godzinie. */
    suspend fun updateIfStale() {
        val (lastSuccess, lastAttempt) = readState()
        val successAge = now() - lastSuccess
        val attemptAge = now() - lastAttempt
        // Ujemny wiek oznacza cofnięty zegar telefonu.
        if (successAge in 0 until CHECK_INTERVAL_MS || attemptAge in 0 until RETRY_INTERVAL_MS) return
        update()
    }

    fun lastCheck(): Long? = readState().first.takeIf { it > 0 }

    suspend fun update(): UpdateOutcome = withContext(Dispatchers.IO) {
        val download = File(binary.parentFile, "${binary.name}.new")
        val sums = File(binary.parentFile, "${binary.name}.sums")
        val started = now()
        try {
            fetcher.fetch("$RELEASE_URL/$SUMS_NAME", sums)
            val expected = checksum(sums.readText()) ?: throw IOException("Brak sumy kontrolnej yt-dlp")
            val outcome = if (binary.exists() && sha256(binary) == expected) {
                UpdateOutcome.UP_TO_DATE
            } else {
                fetcher.fetch("$RELEASE_URL/$BINARY_NAME", download)
                if (sha256(download) != expected) throw IOException("Zła suma kontrolna yt-dlp")
                gate.replace {
                    if (!download.renameTo(binary)) throw IOException("Nie można podmienić yt-dlp")
                }
                UpdateOutcome.UPDATED
            }
            writeState(success = started, attempt = started)
            outcome
        } catch (e: IOException) {
            Log.w(TAG, "Aktualizacja yt-dlp nie powiodła się", e)
            writeState(success = readState().first, attempt = started)
            UpdateOutcome.FAILED
        } finally {
            download.delete()
            sums.delete()
        }
    }

    /**
     * Wersja zapisana w pliku yt-dlp: to wiersz uruchamiający Pythona, a za nim archiwum zip.
     * Nowy Android odrzuca taki plik w ZipFile, więc czytamy archiwum od jego pierwszego wpisu.
     */
    fun version(): String? = runCatching {
        binary.inputStream().buffered().use { input ->
            input.mark(MAX_SHEBANG)
            if (input.read() == '#'.code) {
                do { val byte = input.read() } while (byte != '\n'.code && byte >= 0)
            } else {
                input.reset()
            }
            val zip = ZipInputStream(input)
            val entries = generateSequence { zip.nextEntry }
            if (entries.none { it.name == "yt_dlp/version.py" }) return null
            val source = zip.readBytes().decodeToString()
            Regex("""__version__\s*=\s*'([^']+)'""").find(source)?.groupValues?.get(1)
        }
    }.getOrNull()

    private fun checksum(sums: String): String? = sums.lineSequence()
        .map { it.trim().split(Regex("\\s+")) }
        .firstOrNull { it.size == 2 && it[1].removePrefix("*") == BINARY_NAME }
        ?.first()?.lowercase()

    private fun readState(): Pair<Long, Long> {
        val lines = runCatching { stateFile.readLines() }.getOrDefault(emptyList())
        return (lines.getOrNull(0)?.toLongOrNull() ?: 0) to (lines.getOrNull(1)?.toLongOrNull() ?: 0)
    }

    private fun writeState(success: Long, attempt: Long) {
        try {
            stateFile.writeText("$success\n$attempt\n")
        } catch (e: IOException) {
            // Najwyżej sprawdzimy aktualizację częściej.
            Log.w(TAG, "Nie zapisano daty aktualizacji", e)
        }
    }

    companion object {
        private const val MAX_SHEBANG = 16
        const val RELEASE_URL = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"
        const val BINARY_NAME = "yt-dlp"
        const val SUMS_NAME = "SHA2-256SUMS"
        val CHECK_INTERVAL_MS = TimeUnit.HOURS.toMillis(24)
        val RETRY_INTERVAL_MS = TimeUnit.HOURS.toMillis(1)
    }
}

internal fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal object HttpFetcher : Fetcher {
    override suspend fun fetch(url: String, target: File) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        killable(kill = connection::disconnect) {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input -> target.outputStream().use(input::copyTo) }
        }
        connection.disconnect()
    }
}
