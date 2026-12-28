package pl.clipbridge.app.share

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.Platform
import java.io.IOException

/** Otwieranie oryginalnego posta w innych aplikacjach telefonu. */
object OpenDownload {
    /** Otwiera post w aplikacji serwisu, a bez niej w domyślnej przeglądarce. */
    fun link(context: Context, download: Download) {
        if (linkIntents(download).none { context.tryStart(it) }) {
            Toast.makeText(context.applicationContext, R.string.open_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Kolejne próby. Aplikacja serwisu jest wskazana wprost, bo sam system otwiera ją tylko wtedy,
     * gdy ma ona potwierdzoną domenę. Na końcu zostaje zwykły link.
     */
    internal fun linkIntents(download: Download): List<Intent> {
        val view = Intent(Intent.ACTION_VIEW, download.sourceUrl.toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return download.platform.apps.map { Intent(view).setPackage(it) } + view
    }

    private val Platform.apps: List<String>
        get() = when (this) {
            Platform.X_TWITTER -> listOf("com.twitter.android")
            Platform.INSTAGRAM -> listOf("com.instagram.android")
            // TikTok ma osobne wydanie dla części Azji.
            Platform.TIKTOK -> listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
            Platform.YOUTUBE_SHORTS -> listOf("com.google.android.youtube")
            Platform.FACEBOOK -> listOf("com.facebook.katana")
            Platform.OTHER -> emptyList()
        }

    private fun Context.tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Aplikacja nie pozwala się otworzyć: ${intent.`package`}", e)
        false
    }
}

/** Czy film nadal jest w galerii i aplikacja może go odczytać. */
fun videoExists(resolver: ContentResolver, video: Uri): Boolean = try {
    resolver.openFileDescriptor(video, "r")?.use { true } ?: false
} catch (_: IOException) {
    false
} catch (_: SecurityException) {
    false
}
