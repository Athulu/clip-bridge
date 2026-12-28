package pl.clipbridge.app.background

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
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
     * Usuwa pliki z galerii. Brak pliku to też sukces. Zwraca null albo pliki, których system nie pozwolił usunąć,
     * bo po ponownej instalacji nie należą już do aplikacji.
     */
    suspend fun remove(files: List<Uri>): Refused? = withContext(Dispatchers.IO) {
        var question: IntentSender? = null
        val refused = files.filter { file ->
            try {
                resolver.delete(file, null, null)
                false
            } catch (e: SecurityException) {
                if (e is RecoverableSecurityException) question = e.userAction.actionIntent.intentSender
                // Android 10 tak samo odmawia przy pliku, którego już nie ma.
                val refuses = e is RecoverableSecurityException || belongsToOther(file)
                if (refuses) Log.w(TAG, "Usunięcie pliku wymaga zgody", e)
                refuses
            }
        }
        when {
            refused.isEmpty() -> null
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                Refused(refused.toSet(), MediaStore.createDeleteRequest(resolver, refused).intentSender)
            else -> Refused(refused.toSet(), question)
        }
    }

    /** Pliki, których nie ma już w galerii, także te w koszu. Null, gdy galeria nie odpowiada. */
    suspend fun missing(files: List<Uri>): Set<Uri>? = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext emptySet()
        // Bez dodatkowych uprawnień galeria podaje tylko pliki aplikacji, więc jedno zapytanie wystarcza dla prawie wszystkich.
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val own = resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { cursor ->
            buildSet<Uri> { while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0))) }
        } ?: return@withContext null
        files.filter { it !in own && !belongsToOther(it) }.toSet()
    }

    /** Daje znać na początku i po każdej zmianie wśród filmów w telefonie. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun belongsToOther(file: Uri): Boolean = try {
        resolver.openFileDescriptor(file, "r")?.close()
        false
    } catch (_: SecurityException) {
        true
    } catch (_: IOException) {
        false
    }

    /** [sender] otwiera pytanie systemu. Android 10 nie zawsze pozwala zapytać, wtedy jest null. */
    class Refused(val files: Set<Uri>, val sender: IntentSender?)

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
