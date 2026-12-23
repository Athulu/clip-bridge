package pl.clipbridge.app.background

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.clipbridge.app.downloads.Platform
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Album ClipBridge w galerii telefonu. */
class Gallery(private val resolver: ContentResolver, private val now: () -> Long = System::currentTimeMillis) {
    /** Tworzy pusty wpis, którego galeria i inne aplikacje nie widzą aż do końca [write]. */
    suspend fun create(id: String, platform: Platform): Uri = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName(id, platform))
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("MediaStore nie utworzył pliku")
    }

    /** Kopiuje film i dopiero wtedy pokazuje go w galerii, jako najnowszy. */
    suspend fun write(target: Uri, video: File) = withContext(Dispatchers.IO) {
        if (!setMp4Date(video, now())) Log.w(TAG, "Film nie ma daty utworzenia")
        val output = resolver.openOutputStream(target, "w") ?: throw IOException("Nie można otworzyć pliku w galerii")
        output.use { out -> video.inputStream().use { it.copyTo(out) } }
        val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        if (resolver.update(target, published, null, null) == 0) throw IOException("Plik zniknął z galerii")
    }

    /** Usuwa własny plik aplikacji. Brak pliku nie jest błędem. */
    suspend fun delete(target: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(target, null, null) > 0
        } catch (e: SecurityException) {
            Log.w(TAG, "Plik należy do innej aplikacji", e)
            false
        }
    }

    /**
     * Fragment identyfikatora jest konieczny: MediaStore nie rozróżnia dwóch powstających naraz plików
     * o tej samej nazwie i przy publikacji jeden zastępuje drugi.
     */
    private fun fileName(id: String, platform: Platform): String {
        val time = NAME_TIME.format(Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()))
        return "ClipBridge_${platform.name.lowercase()}_${time}_${id.take(8)}.mp4"
    }

    companion object {
        const val FOLDER = "Movies/ClipBridge/"
        private val NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
