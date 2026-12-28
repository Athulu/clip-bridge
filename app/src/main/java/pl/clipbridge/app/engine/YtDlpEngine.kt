package pl.clipbridge.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

internal const val TAG = "ClipBridge"

/** Silnik na bibliotece youtubedl-android: yt-dlp, Python, QuickJS i ffmpeg działają w telefonie. */
class YtDlpEngine internal constructor(
    context: Context,
    private val automaticUpdates: Boolean,
    private val maxFileBytes: Long,
    private val inspect: suspend (File) -> MediaInspection? = MediaFiles::inspect,
) : DownloadEngine {
    constructor(context: Context) : this(context, automaticUpdates = true, maxFileBytes = FormatSelector.MAX_FILE_BYTES)

    private val app = context.applicationContext
    private val libraryDir = File(app.noBackupFilesDir, YoutubeDL.baseName)
    private val workRoot = File(app.noBackupFilesDir, "work")
    private val cacheDir = File(app.cacheDir, "yt-dlp")
    private val gate = EngineGate()
    private val updater = YtDlpUpdater(
        binary = File(libraryDir, "${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}"),
        stateFile = File(app.noBackupFilesDir, "yt-dlp-update"),
        gate = gate,
    )
    private val ffmpeg = FfmpegRunner(app, libraryDir)
    private val startMutex = Mutex()
    private var started = false

    override suspend fun download(url: String, onProgress: (EngineProgress) -> Unit): DownloadResult {
        val link = requireWebUrl(url)
        onProgress(EngineProgress.Downloading(null))
        start()
        if (automaticUpdates) updater.updateIfStale()
        return try {
            attempt(link, onProgress)
        } catch (e: DownloadException) {
            if (!automaticUpdates || !e.code.mayNeedUpdate) throw e
            Log.i(TAG, "Ponawiam po ${e.code}, aktualizacja: ${updater.update()}")
            attempt(link, onProgress)
        }
    }

    override suspend fun update(): UpdateOutcome {
        start()
        return updater.update()
    }

    override suspend fun version(): String? {
        start()
        return withContext(Dispatchers.IO) { updater.version() }
    }

    override suspend fun lastCheck(): Long? = withContext(Dispatchers.IO) { updater.lastCheck() }

    /** Pierwsze uruchomienie rozpakowuje Pythona i ffmpeg, co trwa kilka sekund. */
    private suspend fun start() = startMutex.withLock {
        if (started) return@withLock
        withContext(Dispatchers.IO + NonCancellable) {
            try {
                YoutubeDL.init(app)
                FFmpeg.init(app)
            } catch (e: YoutubeDLException) {
                val code = if (freeBytes() < MIN_FREE_BYTES) ErrorCode.NO_SPACE else ErrorCode.UNKNOWN
                throw DownloadException(code, "Start silnika: ${e.message}", e)
            }
            // Resztki po pracy przerwanej zamknięciem aplikacji.
            workRoot.deleteRecursively()
        }
        started = true
    }

    private suspend fun attempt(url: String, onProgress: (EngineProgress) -> Unit): DownloadResult {
        val directory = File(workRoot, UUID.randomUUID().toString())
        var finished = false
        try {
            withContext(Dispatchers.IO) {
                if (!directory.mkdirs()) throw DownloadException(ErrorCode.NO_SPACE, "Nie można utworzyć folderu")
            }
            val result = gate.use {
                val info = readInfo(url)
                val source = fetch(info, directory, onProgress)
                finish(source, directory, onProgress)
            }
            finished = true
            return result
        } catch (e: IOException) {
            val code = if (freeBytes() < MIN_FREE_BYTES) ErrorCode.NO_SPACE else ErrorCode.UNKNOWN
            throw DownloadException(code, e.message, e)
        } finally {
            if (!finished) withContext(Dispatchers.IO + NonCancellable) { directory.deleteRecursively() }
        }
    }

    private suspend fun readInfo(url: String): MediaInfo {
        // Nazwy --dump-json i --ignore-errors są istotne: biblioteka zwraca wtedy wynik także z posta,
        // w którym część pozycji to zdjęcia.
        val request = YoutubeDLRequest(url)
            .addOption("--dump-json")
            .addOption("--ignore-errors")
            .addOption("--no-playlist")
            .addOption("--playlist-items", "1:$MAX_POST_ITEMS")
            .withCommonOptions()
            .addCommands(listOf("--"))
        val candidates = MediaInfo.parse(run(request).out)
        val info = candidates.firstOrNull { media -> media.formats.any { it.hasVideo } }
            ?: throw DownloadException(ErrorCode.NO_VIDEO)
        if (info.isLive) throw DownloadException(ErrorCode.LIVE_STREAM)
        if (info.formats.filter { it.hasVideo }.all { it.drm }) throw DownloadException(ErrorCode.DRM_PROTECTED)
        return info
    }

    /** Pobiera najlepszy plan. Gdy plik przekroczył limit, próbuje niższej rozdzielczości. */
    private suspend fun fetch(info: MediaInfo, directory: File, onProgress: (EngineProgress) -> Unit): Source {
        val plans = FormatSelector.plans(info.formats, info.durationSec, maxFileBytes).take(MAX_PLANS)
        info.formats.forEach { Log.d(TAG, "Format: ${it.summary}") }
        for ((position, plan) in plans.withIndex()) {
            Log.i(TAG, "Wybór: ${plan.video.summary}; dźwięk: ${plan.audio?.summary}; konwersja: ${plan.convert}")
            if (freeBytes() < MIN_FREE_BYTES + 2 * (plan.estimatedBytes ?: 0)) {
                throw DownloadException(ErrorCode.NO_SPACE)
            }
            val file = fetch(info, plan, directory, onProgress)
            if (file.length() <= maxFileBytes || position == plans.lastIndex) return Source(file, plan)
            file.delete()
        }
        throw DownloadException(ErrorCode.NO_VIDEO)
    }

    private suspend fun fetch(
        info: MediaInfo,
        plan: DownloadPlan,
        directory: File,
        onProgress: (EngineProgress) -> Unit,
    ): File {
        val infoFile = File(directory, "info.json")
        withContext(Dispatchers.IO) { infoFile.writeText(info.narrowedTo(plan.video, plan.audio)) }
        val format = if (plan.audio == null) MediaInfo.VIDEO_ID else "${MediaInfo.VIDEO_ID}+${MediaInfo.AUDIO_ID}"
        // Kodeki spoza MP4 i tak czeka konwersja, a mkv przyjmie je wszystkie.
        val container = if (plan.convert) "mkv" else "mp4"
        val request = YoutubeDLRequest(emptyList())
            .addOption("--load-info-json", infoFile.path)
            .addOption("--format", format)
            .addOption("--merge-output-format", container)
            .addOption("--output", File(directory, "$SOURCE_NAME.%(ext)s").path)
            .addOption("--max-filesize", FormatSelector.MAX_SOURCE_BYTES)
            .addOption("--no-mtime")
            .addOption("--newline")
            .addOption("--progress-delta", "0.25")
            .addOption("--progress-template", ProgressTracker.TEMPLATE)
            .withCommonOptions()
        val tracker = ProgressTracker(plan, info.durationSec, onProgress)
        val response = run(request) { _, _, line -> tracker.onLine(line) }
        infoFile.delete()
        val file = directory.listFiles()?.firstOrNull { it.nameWithoutExtension == SOURCE_NAME }
        if (file == null) {
            val tooLarge = response.out.contains("larger than max-filesize")
            throw DownloadException(if (tooLarge) ErrorCode.TOO_LARGE else ErrorCode.UNKNOWN, "Brak pliku po pobraniu")
        }
        return file
    }

    private suspend fun finish(source: Source, directory: File, onProgress: (EngineProgress) -> Unit): DownloadResult {
        val original = inspect(source.file)
        val (file, media) = if (original != null) source.file to original else repair(source.file, directory, onProgress)
        val target = File(directory, "clip.mp4")
        val arguments = Conversion.arguments(file, target, media, file.length(), maxFileBytes)
        if (arguments == null) {
            if (!file.renameTo(target)) throw IOException("Nie można zmienić nazwy pliku")
        } else {
            onProgress(EngineProgress.Processing(null))
            ffmpeg.run(arguments) { doneMs ->
                val total = media.durationMs
                if (total != null && total > 0) {
                    onProgress(EngineProgress.Processing((doneMs.toFloat() / total).coerceIn(0f, 1f)))
                }
            }
            file.delete()
        }

        val result = if (arguments == null) media else inspect(target)
        if (result == null || !result.isMp4 || !result.videoReady || !result.audioReady) {
            throw DownloadException(ErrorCode.CONVERSION_FAILED, "Wynik: $result")
        }
        if (target.length() > maxFileBytes) throw DownloadException(ErrorCode.TOO_LARGE)
        return DownloadResult(
            file = target,
            thumbnail = MediaFiles.thumbnail(target, File(directory, "thumbnail.jpg")),
            mediaType = if (source.plan.video.isGif) MediaType.GIF else MediaType.VIDEO_MP4,
            sizeBytes = target.length(),
            durationSec = result.durationMs?.let { ((it + 500) / 1000).toInt() },
            width = result.width,
            height = result.height,
            hasAudio = result.audioMime != null,
            converted = arguments != null || original == null,
        )
    }

    /** Przerabia plik, w którym Android nie widzi wideo. Bez tego nie pokazałaby go też galeria. */
    private suspend fun repair(
        source: File,
        directory: File,
        onProgress: (EngineProgress) -> Unit,
    ): Pair<File, MediaInspection> {
        onProgress(EngineProgress.Processing(null))
        val target = File(directory, "repaired.mp4")
        for ((attempt, arguments) in Conversion.repairs(source, target).withIndex()) {
            try {
                ffmpeg.run(arguments) {}
            } catch (e: DownloadException) {
                if (e.code != ErrorCode.CONVERSION_FAILED) throw e
                continue
            }
            val media = inspect(target)
            Log.i(TAG, "Android nie widzi wideo w pliku, naprawa ${attempt + 1}: $media")
            if (media != null) {
                source.delete()
                return target to media
            }
        }
        throw DownloadException(ErrorCode.NO_VIDEO, "W pliku nie ma wideo")
    }

    // Celowo ostrożnie: nie liczymy na to, że system zwolni pamięć podręczną innych aplikacji.
    @SuppressLint("UsableSpace")
    private fun freeBytes(): Long = app.noBackupFilesDir.usableSpace

    private fun YoutubeDLRequest.withCommonOptions() = this
        .addOption("--ignore-config")
        .addOption("--cache-dir", cacheDir.path)
        .addOption("--socket-timeout", 20)
        .addOption("--color", "never")

    /** Anulowanie przerywa wątek, a biblioteka zamyka wtedy proces yt-dlp. */
    private suspend fun run(request: YoutubeDLRequest, onLine: ((Float, Long, String) -> Unit)? = null) = try {
        runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, onLine) }
    } catch (e: YoutubeDLException) {
        throw ErrorMapper.map(e.message.orEmpty())
    } catch (e: YoutubeDL.CanceledException) {
        throw CancellationException("Przerwano yt-dlp", e)
    }

    private class Source(val file: File, val plan: DownloadPlan)

    private companion object {
        const val SOURCE_NAME = "source"
        const val MAX_POST_ITEMS = 10
        const val MAX_PLANS = 3
        const val MIN_FREE_BYTES = 50_000_000L
    }
}
