package pl.clipbridge.app.engine

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Sprawdza pliki wideo systemowymi narzędziami Androida, czyli tak, jak zobaczy je galeria. */
internal object MediaFiles {
    private const val THUMBNAIL_SIZE = 512

    /** Null, gdy Android nie widzi w pliku wideo. */
    suspend fun inspect(file: File): MediaInspection? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val tracks = (0 until extractor.trackCount).map(extractor::getTrackFormat)
            val video = tracks.firstOrNull { it.mime.startsWith("video/") } ?: return@withContext null
            val durationUs = if (video.containsKey(DURATION)) video.getLong(DURATION) else 0
            MediaInspection(
                videoMime = video.mime,
                audioMime = tracks.firstOrNull { it.mime.startsWith("audio/") }?.mime,
                width = video.getInteger(android.media.MediaFormat.KEY_WIDTH),
                height = video.getInteger(android.media.MediaFormat.KEY_HEIGHT),
                durationMs = (durationUs / 1000).takeIf { it > 0 },
                isMp4 = isMp4(file),
            )
        } catch (e: IOException) {
            throw DownloadException(ErrorCode.CONVERSION_FAILED, "Nieczytelny plik wideo", e)
        } finally {
            extractor.release()
        }
    }

    /** Kadr z pierwszej sekundy. Brak miniatury nie przekreśla pobrania. */
    suspend fun thumbnail(video: File, target: File): File? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(video.path)
            val frame = retriever.getScaledFrameAtTime(
                1_000_000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                THUMBNAIL_SIZE,
                THUMBNAIL_SIZE,
            ) ?: return@withContext null
            target.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            target
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie udało się zrobić miniatury", e)
            null
        } finally {
            retriever.release()
        }
    }

    private val android.media.MediaFormat.mime: String get() = getString(android.media.MediaFormat.KEY_MIME).orEmpty()

    /** Plik MP4 ma napis „ftyp” od piątego bajtu. */
    private fun isMp4(file: File): Boolean {
        val header = ByteArray(8)
        val count = file.inputStream().use { it.read(header) }
        return count == header.size && String(header, 4, 4, Charsets.US_ASCII) == "ftyp"
    }

    private const val DURATION = android.media.MediaFormat.KEY_DURATION
}
