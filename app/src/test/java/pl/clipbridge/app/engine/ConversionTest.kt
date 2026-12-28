package pl.clipbridge.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConversionTest {
    private val ready = MediaInspection("video/avc", "audio/mp4a-latm", 1080, 1920, 30_000, isMp4 = true)
    private val limit = 100_000_000L

    private fun arguments(media: MediaInspection, size: Long = 5_000_000) =
        Conversion.arguments(File("in"), File("out.mp4"), media, size, limit)

    private fun List<String>.after(option: String) = this[indexOf(option) + 1]

    @Test
    fun readyFileIsLeftAlone() {
        assertNull(arguments(ready))
        assertNull(arguments(ready.copy(audioMime = null)))
        assertNull(arguments(ready, size = limit))
    }

    @Test
    fun repairFirstCopiesTracksAndThenEncodes() {
        val (repack, encode) = Conversion.repairs(File("in"), File("out.mp4"))
        assertEquals("copy", repack.after("-c"))
        assertEquals("libx264", encode.after("-c:v"))
        listOf(repack, encode).forEach {
            assertEquals("in", it.after("-i"))
            assertEquals("out.mp4", it.last())
        }
    }

    @Test
    fun wrongAudioDoesNotReencodeVideo() {
        val result = arguments(ready.copy(audioMime = "audio/opus"))!!
        assertEquals("copy", result.after("-c:v"))
        assertEquals("aac", result.after("-c:a"))
    }

    @Test
    fun wrongContainerOnlyCopiesTracks() {
        val result = arguments(ready.copy(isMp4 = false))!!
        assertEquals("copy", result.after("-c:v"))
        assertEquals("copy", result.after("-c:a"))
    }

    @Test
    fun otherCodecBecomesH264AndKeepsReadyAudio() {
        val result = arguments(ready.copy(videoMime = "video/hevc"))!!
        assertEquals("libx264", result.after("-c:v"))
        assertEquals("copy", result.after("-c:a"))
        assertTrue(result.after("-vf").startsWith("scale=1080:-2"))
    }

    @Test
    fun horizontalVideoScalesByHeight() {
        val result = arguments(ready.copy(width = 3840, height = 2160))!!
        assertTrue(result.after("-vf").startsWith("scale=-2:1080"))
    }

    @Test
    fun neverEnlargesAndKeepsEvenDimensions() {
        val result = arguments(ready.copy(videoMime = "video/x-vnd.on2.vp9", width = 405, height = 720))!!
        assertTrue(result.after("-vf").startsWith("scale=404:-2"))
    }

    @Test
    fun longVideoGetsLowerResolutionAndBitrateWithinLimit() {
        val duration = 15 * 60_000L
        val result = arguments(ready.copy(durationMs = duration), size = 300_000_000)!!
        assertTrue(result.after("-vf").startsWith("scale=480:-2"))
        val kbps = result.after("-maxrate").removeSuffix("k").toLong() + 128
        assertTrue(kbps * duration / 8 <= limit)
    }

    @Test
    fun tooLongVideoIsRejected() {
        val error = assertThrows(DownloadException::class.java) {
            arguments(ready.copy(durationMs = 3 * 3_600_000L), size = 300_000_000)
        }
        assertEquals(ErrorCode.TOO_LARGE, error.code)
    }

    @Test
    fun silentVideoStaysSilent() {
        assertTrue("-an" in arguments(ready.copy(videoMime = "video/hevc", audioMime = null))!!)
    }
}
