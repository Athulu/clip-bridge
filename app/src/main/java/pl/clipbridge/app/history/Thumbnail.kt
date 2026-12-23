package pl.clipbridge.app.history

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.icon

/** Kadr z filmu, a gdy go nie ma, ikona serwisu. */
@Composable
fun Thumbnail(download: Download, size: DpSize, modifier: Modifier = Modifier) {
    val (width, height) = with(LocalDensity.current) { size.width.roundToPx() to size.height.roundToPx() }
    // Ponowne pobranie zapisuje nową miniaturę pod tą samą ścieżką.
    val key = download.thumbnailPath?.let { "$it ${download.completedAt}" }
    val image by produceState(key?.let(Thumbnails::cached), key) {
        value = key?.let { Thumbnails.load(it, checkNotNull(download.thumbnailPath), width, height) }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        val loaded = image
        if (loaded != null) {
            Image(loaded, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Icon(
                painterResource(download.platform.icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Miniatury zmniejszone do rozmiaru karty. Trzyma w pamięci tylko ostatnio oglądane. */
private object Thumbnails {
    private const val MAX_KB = 24 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_KB) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    // Szybkie przewijanie zleca naraz wiele odczytów.
    private val dispatcher = Dispatchers.IO.limitedParallelism(4)

    fun cached(key: String): ImageBitmap? = cache.get(key)

    suspend fun load(key: String, path: String, width: Int, height: Int): ImageBitmap? = cached(key) ?: withContext(dispatcher) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight, width, height)
        options.inJustDecodeBounds = false
        BitmapFactory.decodeFile(path, options)?.asImageBitmap()?.also {
            it.prepareToDraw()
            cache.put(key, it)
        }
    }
}

/** Największe zmniejszenie, po którym obraz nadal wypełnia kartę bez rozmycia. */
internal fun sampleSize(imageWidth: Int, imageHeight: Int, width: Int, height: Int): Int {
    var sample = 1
    while (imageWidth / (sample * 2) >= width && imageHeight / (sample * 2) >= height) sample *= 2
    return sample
}
