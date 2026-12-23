package pl.clipbridge.app.engine

import android.content.Context
import android.util.Log
import java.io.File

/** Uruchamia ffmpeg z biblioteki youtubedl-android. */
internal class FfmpegRunner(context: Context, private val libraryDir: File) {
    private val binary = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
    private val cacheDir = context.cacheDir

    /** [onTime] dostaje czas (ms) już przetworzonej części filmu. */
    suspend fun run(arguments: List<String>, onTime: (Long) -> Unit) {
        val packages = File(libraryDir, "packages")
        val builder = ProcessBuilder(listOf(binary.path) + arguments).redirectErrorStream(true)
        builder.environment().apply {
            this["LD_LIBRARY_PATH"] = "$packages/python/usr/lib:$packages/ffmpeg/usr/lib"
            this["TMPDIR"] = cacheDir.path
        }
        val process = builder.start()
        val messages = ArrayDeque<String>()
        val exitCode = killable(kill = process::destroyForcibly) {
            process.inputStream.bufferedReader().forEachLine { line ->
                val time = line.removePrefix(TIME_KEY)
                if (time != line) {
                    time.toLongOrNull()?.let { onTime(it / 1000) }
                } else if (!PROGRESS_LINE.matches(line)) {
                    messages.addLast(line)
                    if (messages.size > MAX_MESSAGES) messages.removeFirst()
                }
            }
            process.waitFor()
        }
        if (exitCode != 0) {
            val text = messages.joinToString("\n")
            Log.w(TAG, "ffmpeg zakończył się kodem $exitCode: $text")
            val code = if (text.contains("No space left")) ErrorCode.NO_SPACE else ErrorCode.CONVERSION_FAILED
            throw DownloadException(code, text.take(400))
        }
    }

    private companion object {
        const val TIME_KEY = "out_time_us="
        const val MAX_MESSAGES = 20
        val PROGRESS_LINE = Regex("[a-z0-9_]+=.*")
    }
}
