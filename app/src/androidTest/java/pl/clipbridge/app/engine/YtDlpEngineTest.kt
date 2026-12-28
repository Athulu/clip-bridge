package pl.clipbridge.app.engine

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileNotFoundException
import java.util.Collections
import java.util.concurrent.TimeUnit

/** Prawdziwy silnik (Python, yt-dlp, ffmpeg) na własnych krótkich filmach z lokalnego serwera. */
@RunWith(AndroidJUnit4::class)
class YtDlpEngineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val workRoot = File(context.noBackupFilesDir, "work")
    private val server = TestServer { name ->
        when (name) {
            "strona.html" -> "<html><body>Bez filmu</body></html>".toByteArray()
            else -> try {
                instrumentation.context.assets.open(name).use { it.readBytes() }
            } catch (_: FileNotFoundException) {
                null
            }
        }
    }
    private val progress: MutableList<EngineProgress> = Collections.synchronizedList(mutableListOf())

    private fun engine(maxFileBytes: Long = FormatSelector.MAX_FILE_BYTES) =
        YtDlpEngine(context, automaticUpdates = false, maxFileBytes = maxFileBytes)

    private fun download(url: String, engine: DownloadEngine = engine()) = runBlocking {
        withTimeout(TimeUnit.MINUTES.toMillis(3)) { engine.download(url, progress::add) }
    }

    private fun errorOf(url: String): ErrorCode = try {
        download(url)
        throw AssertionError("Pobranie powinno się nie udać: $url")
    } catch (e: DownloadException) {
        e.code
    }

    private fun assertClip(result: DownloadResult) {
        assertTrue(result.file.length() > 0)
        assertEquals(result.file.length(), result.sizeBytes)
        assertEquals(MediaType.VIDEO_MP4, result.mediaType)
        assertEquals(320 to 568, result.width to result.height)
        assertEquals(3, result.durationSec)
        assertTrue(result.hasAudio)
        assertNotNull(BitmapFactory.decodeFile(checkNotNull(result.thumbnail).path))
        assertEquals("Zostają tylko film i miniatura", 2, result.directory.list()!!.size)
    }

    private fun assertNoLeftovers() = assertEquals(emptyList<String>(), workRoot.list().orEmpty().toList())

    @After
    fun tearDown() {
        server.close()
        workRoot.deleteRecursively()
    }

    @Test
    fun keepsReadyMp4AsIs() {
        val result = download(server.url("clip.mp4"))
        assertClip(result)
        assertFalse(result.converted)
        assertEquals(1f, progress.last().fraction)
    }

    @Test
    fun joinsSeparateVideoAndAudio() {
        val result = download(server.url("split.mpd"))
        assertClip(result)
        assertFalse(result.converted)
        assertTrue(progress.any { it is EngineProgress.Processing })
    }

    @Test
    fun convertsWebmToMp4() {
        val result = download(server.url("clip.webm"))
        assertClip(result)
        assertTrue(result.converted)
        assertTrue(progress.any { it is EngineProgress.Processing && it.fraction != null })
    }

    @Test
    fun shrinksFileAboveLimit() {
        val result = download(server.url("large.mp4"), engine(maxFileBytes = 400_000))
        assertClip(result)
        assertTrue(result.converted)
        assertTrue("${result.sizeBytes}", result.sizeBytes <= 400_000)
    }

    /** Samsung nie widzi wideo w MP4, które X robi z GIF-ów. Emulator widzi, więc odmowę udajemy. */
    @Test
    fun repairsGifThatPhoneCannotRead() {
        for (rejected in 1..2) {
            var inspections = 0
            val engine = YtDlpEngine(context, automaticUpdates = false, maxFileBytes = FormatSelector.MAX_FILE_BYTES) {
                if (++inspections <= rejected) null else MediaFiles.inspect(it)
            }
            val result = download(server.url("video.twimg.com/tweet_video/gif.mp4"), engine)
            assertEquals(MediaType.GIF, result.mediaType)
            assertEquals(400 to 278, result.width to result.height)
            assertEquals(2, result.durationSec)
            assertFalse(result.hasAudio)
            assertTrue(result.converted)
            assertNotNull(BitmapFactory.decodeFile(checkNotNull(result.thumbnail).path))
            assertEquals("Zostają tylko film i miniatura", 2, result.directory.list()!!.size)
        }
    }

    @Test
    fun fileThatStaysUnreadableHasNoVideo() {
        val engine = YtDlpEngine(context, automaticUpdates = false, maxFileBytes = FormatSelector.MAX_FILE_BYTES) { null }
        val error = assertThrows(DownloadException::class.java) { download(server.url("clip.mp4"), engine) }
        assertEquals(ErrorCode.NO_VIDEO, error.code)
        assertNoLeftovers()
    }

    @Test
    fun reportsErrorCodesAndCleansUp() {
        assertEquals(ErrorCode.UNAVAILABLE, errorOf(server.url("brak.mp4")))
        assertEquals(ErrorCode.UNSUPPORTED_URL, errorOf(server.url("strona.html")))
        assertEquals(ErrorCode.INVALID_URL, errorOf("file:///data/clip.mp4"))
        assertEquals(ErrorCode.NETWORK, errorOf("http://127.0.0.1:1/clip.mp4"))
        assertNoLeftovers()
    }

    @Test
    fun cancelStopsDownloadAndRemovesPartialFile() = runBlocking {
        val job = async(Dispatchers.Default, CoroutineStart.DEFAULT) {
            engine().download(server.url("stall/clip.mp4"), progress::add)
        }
        assertTrue("Pobieranie nie ruszyło", server.stalled.await(2, TimeUnit.MINUTES))
        withTimeout(TimeUnit.SECONDS.toMillis(15)) { job.cancelAndJoin() }
        assertNoLeftovers()
    }

    @Test
    fun knowsItsVersion() = runBlocking {
        assertTrue(checkNotNull(engine().version()).matches(Regex("""\d{4}\.\d{2}\.\d{2}.*""")))
    }
}
