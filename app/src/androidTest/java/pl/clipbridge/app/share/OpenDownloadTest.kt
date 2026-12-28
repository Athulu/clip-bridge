package pl.clipbridge.app.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.background.Gallery
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import java.io.File

/** Telefon z podanymi aplikacjami. Zapisuje, co zostało otwarte, i niczego nie otwiera naprawdę. */
private class FakePhone(context: Context, private val installed: Set<String>) : ContextWrapper(context) {
    val opened = mutableListOf<Intent>()

    override fun startActivity(intent: Intent) {
        if (intent.`package`.orEmpty() !in installed) throw ActivityNotFoundException()
        opened += intent
    }
}

@RunWith(AndroidJUnit4::class)
class OpenDownloadTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun download(url: String, localPath: String? = null) =
        Download("1", url, Platform.of(url), createdAt = 1, status = DownloadStatus.COMPLETED, localPath = localPath)

    /** Pusta nazwa oznacza domyślną przeglądarkę. */
    private fun openLink(url: String, vararg installed: String): List<Intent> =
        FakePhone(context, installed.toSet()).also { phone -> onMain { OpenDownload.link(phone, download(url)) } }.opened

    // Komunikat na dole ekranu wymaga głównego wątku.
    private fun onMain(block: () -> Unit) {
        check(Looper.myLooper() != Looper.getMainLooper())
        instrumentation.runOnMainSync(block)
    }

    @Test
    fun postOpensInAppOfItsService() {
        val apps = mapOf(
            "https://x.com/a/status/1" to "com.twitter.android",
            "https://www.instagram.com/reel/1" to "com.instagram.android",
            "https://vm.tiktok.com/ZM1" to "com.zhiliaoapp.musically",
            "https://youtube.com/shorts/1" to "com.google.android.youtube",
            "https://www.facebook.com/reel/1" to "com.facebook.katana",
        )
        apps.forEach { (url, app) ->
            val intent = openLink(url, app, "").single()
            assertEquals(app, intent.`package`)
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(url, intent.dataString)
        }
    }

    @Test
    fun withoutAppPostOpensInDefaultBrowser() {
        listOf("https://x.com/a/status/1", "https://vm.tiktok.com/ZM1", "https://example.com/1").forEach { url ->
            val intent = openLink(url, "").single()
            assertEquals(null, intent.`package`)
            assertEquals(url, intent.dataString)
        }
        assertEquals("Bez przeglądarki zostaje komunikat", emptyList<Intent>(), openLink("https://x.com/a"))
    }

    @Test
    fun filmOpensOnlyWhileItIsInGallery() = runBlocking {
        val clip = File(context.cacheDir, "odtwarzanie.mp4")
        val gallery = Gallery(context.contentResolver)
        val saved = gallery.create("odtwarzanie", Platform.X_TWITTER)
        val phone = FakePhone(context, setOf(""))
        val download = download("https://x.com/a", saved.toString())
        try {
            instrumentation.context.assets.open("clip.mp4").use { input -> clip.outputStream().use(input::copyTo) }
            gallery.write(saved, clip)
            onMain { OpenDownload.play(phone, download) }
            val intent = phone.opened.single()
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(saved, intent.data)
            assertEquals("video/mp4", intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

            assertTrue(gallery.delete(saved))
            onMain { OpenDownload.play(phone, download) }
            assertEquals("Skasowanego filmu nie ma czego otwierać", 1, phone.opened.size)
        } finally {
            gallery.delete(saved)
            clip.delete()
        }
    }
}
