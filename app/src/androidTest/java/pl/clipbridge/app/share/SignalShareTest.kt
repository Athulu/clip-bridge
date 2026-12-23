package pl.clipbridge.app.share

import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.background.Gallery
import pl.clipbridge.app.downloads.Platform
import java.io.File

@RunWith(AndroidJUnit4::class)
class SignalShareTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val video = "content://media/external_primary/video/media/7".toUri()

    private fun assertCarriesVideo(send: Intent) {
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("video/mp4", send.type)
        assertEquals(video, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, android.net.Uri::class.java))
        assertEquals("Bez tego odbiorca nie odczyta pliku", video, send.clipData?.getItemAt(0)?.uri)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun goesStraightToSignal() {
        val intent = SignalShare.intent(video, signalInstalled = true)
        assertEquals("org.thoughtcrime.securesms", intent.`package`)
        assertCarriesVideo(intent)
    }

    @Test
    fun withoutSignalOpensSystemMenu() {
        val chooser = SignalShare.intent(video, signalInstalled = false)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertNull(send.`package`)
        assertCarriesVideo(send)
    }

    @Test
    fun buttonWithoutSignalOpensMenuOnlyForExistingFile() = runBlocking {
        assertFalse("Emulator nie ma Signala", SignalShare.isInstalled(context))
        // Zatrzymuje menu systemowe, żeby nie zasłoniło następnych testów.
        val monitor = Instrumentation.ActivityMonitor(
            IntentFilter(Intent.ACTION_CHOOSER),
            Instrumentation.ActivityResult(0, null),
            true,
        )
        instrumentation.addMonitor(monitor)
        val clip = File(context.cacheDir, "wysylka.mp4")
        val gallery = Gallery(context.contentResolver)
        val saved = gallery.create("wysylka", Platform.X_TWITTER)
        try {
            instrumentation.context.assets.open("clip.mp4").use { input -> clip.outputStream().use(input::copyTo) }
            gallery.write(saved, clip)
            context.startActivity(SignalShare.sendActivity(context, saved))
            instrumentation.waitForIdleSync()
            repeat(100) { if (monitor.hits == 0) Thread.sleep(100) }
            assertEquals(1, monitor.hits)

            assertTrue(gallery.delete(saved))
            context.startActivity(SignalShare.sendActivity(context, saved))
            Thread.sleep(2_000)
            assertEquals("Skasowanego filmu nie ma czego wysyłać", 1, monitor.hits)
        } finally {
            instrumentation.removeMonitor(monitor)
            gallery.delete(saved)
            clip.delete()
        }
    }

    @Test
    fun appIsListedInShareMenuForLinksOnly() {
        fun targets(type: String) = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_SEND).setType(type).setPackage(context.packageName), 0)
            .map { it.activityInfo.name }
        assertEquals(listOf(ShareActivity::class.java.name), targets("text/plain"))
        assertEquals(emptyList<String>(), targets("video/mp4"))
        assertNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
    }
}
