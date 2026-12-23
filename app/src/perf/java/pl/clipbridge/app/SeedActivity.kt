package pl.clipbridge.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.launch
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.MediaType
import java.io.File

/** Wypełnia Historię 500 wpisami z miniaturami 720x1280. */
class SeedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ClipBridgeApp
        app.scope.launch {
            app.database.clearAllTables()
            val folder = File(app.filesDir, "thumbnails").apply { mkdirs() }
            repeat(ENTRIES) { app.database.downloads().insert(entry(it, thumbnail(it, folder))) }
            Log.i("ClipBridge", "Gotowe wpisy: $ENTRIES")
        }
        finish()
    }

    private fun entry(number: Int, thumbnail: File): Download {
        val platform = Platform.entries[number % Platform.entries.size]
        val time = System.currentTimeMillis() - number * 3_600_000L
        return Download(
            id = "perf-$number",
            sourceUrl = "https://www.example.com/video/$number",
            platform = platform,
            createdAt = time,
            status = DownloadStatus.COMPLETED,
            mediaType = if (number % 7 == 0) MediaType.GIF else MediaType.VIDEO_MP4,
            localPath = "content://media/external_primary/video/media/0",
            thumbnailPath = thumbnail.path,
            fileSizeBytes = 100_000L * (number + 1),
            durationSec = number % 90,
            completedAt = time,
        )
    }

    private fun thumbnail(number: Int, folder: File): File {
        val bitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val colors = intArrayOf(number * 47, number * 47 + 120).map { Color.HSVToColor(floatArrayOf(it % 360f, 0.7f, 0.9f)) }
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, 720f, 1280f, colors[0], colors[1], Shader.TileMode.CLAMP) }
        Canvas(bitmap).drawPaint(paint)
        return File(folder, "perf-$number.jpg").also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
        }
    }

    private companion object {
        const val ENTRIES = 500
    }
}
