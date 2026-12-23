package pl.clipbridge.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatSelectorTest {
    private var nextIndex = 0

    private fun video(
        side: Int?,
        vcodec: String? = "avc1.640028",
        acodec: String? = "none",
        size: Long? = 1_000_000,
        kbps: Double? = null,
        ext: String = "mp4",
        protocol: String = "https",
        watermarked: Boolean = false,
        drm: Boolean = false,
    ) = MediaFormat(
        index = nextIndex++, url = "https://example.com", ext = ext, protocol = protocol, vcodec = vcodec, acodec = acodec,
        width = side, height = side?.let { it * 16 / 9 }, sizeBytes = size, bitrateKbps = kbps, watermarked = watermarked, drm = drm,
    )

    private fun audio(
        codec: String = "mp4a.40.2",
        ext: String = "m4a",
        kbps: Double = 128.0,
        language: Int = -1,
        size: Long? = 100_000,
        drc: Boolean = false,
    ) = MediaFormat(
        index = nextIndex++, url = "https://example.com", ext = ext, vcodec = "none", acodec = codec,
        bitrateKbps = kbps, languagePreference = language, sizeBytes = size, compressedRange = drc,
    )

    private fun best(vararg formats: MediaFormat, duration: Double? = 30.0) =
        FormatSelector.plans(formats.toList(), duration).first()

    @Test
    fun prefersReadyH264OverSharperOtherCodec() {
        val h264 = video(720)
        val plan = best(video(1080, vcodec = "vp9"), h264, video(1080, vcodec = "av01.0.08M.08"), audio())
        assertEquals(h264, plan.video)
        assertFalse(plan.convert)
    }

    @Test
    fun verticalFullHdCountsAs1080p() {
        val fullHd = video(1080)
        assertEquals(1920, fullHd.height)
        assertEquals(fullHd, best(video(720), fullHd, video(1440), audio()).video)
    }

    @Test
    fun picksLowerResolutionWhenBestExceedsLimit() {
        val fits = video(480, size = 60_000_000)
        val plans = FormatSelector.plans(listOf(fits, video(720, size = 99_950_000), video(1080, size = 200_000_000), audio()), 600.0)
        assertEquals("Limit obejmuje także dźwięk", listOf(fits), plans.map { it.video })
    }

    @Test
    fun limitIsInclusive() {
        val exact = video(720, acodec = "mp4a.40.2", size = 100_000_000)
        assertFalse(best(exact).convert)
        assertTrue(best(exact.copy(sizeBytes = 100_000_001)).convert)
    }

    @Test
    fun estimatesSizeFromBitrateAndDuration() {
        val heavy = video(1080, acodec = "mp4a.40.2", size = null, kbps = 5000.0)
        val light = video(720, acodec = "mp4a.40.2", size = null, kbps = 1000.0)
        assertEquals(heavy, best(light, heavy, duration = 60.0).video)
        assertEquals(light, best(light, heavy, duration = 300.0).video)
    }

    @Test
    fun givesFallbackPlansWithFallingResolutionWhenSizeIsUnknown() {
        val plans = FormatSelector.plans(listOf(video(480, size = null), video(1080, size = null), video(720, size = null), audio()), 30.0)
        assertEquals(listOf(1080, 720, 480), plans.map { it.video.shortSide })
    }

    @Test
    fun convertsSmallestH264WhenAllAreTooLarge() {
        val smallest = video(360, size = 150_000_000)
        val plans = FormatSelector.plans(listOf(smallest, video(720, size = 400_000_000)), 3600.0)
        assertEquals(smallest, plans.single().video)
        assertTrue(plans.single().convert)
    }

    @Test
    fun convertsOtherCodecOnlyWhenThereIsNoH264() {
        val vp9 = video(1080, vcodec = "vp9", ext = "webm")
        val plan = best(video(2160, vcodec = "vp9", ext = "webm"), video(720, vcodec = "vp9", ext = "webm"), vp9, audio())
        assertEquals(vp9, plan.video)
        assertTrue(plan.convert)
    }

    @Test
    fun shrinksSourceWhenEverythingIsAbove1080p() {
        val plan = best(video(2160), video(1440), audio())
        assertEquals(1440, plan.video.shortSide)
        assertTrue(plan.convert)
    }

    @Test
    fun avoidsWatermarkEvenAtLowerResolution() {
        val clean = video(540, acodec = "mp4a")
        assertEquals(clean, best(clean, video(720, acodec = "mp4a", watermarked = true)).video)
    }

    @Test
    fun prefersPlainFileOverStreamInPieces() {
        val file = video(720, vcodec = null, acodec = null)
        val plan = best(file, video(720, kbps = 9000.0, protocol = "m3u8_native"), audio())
        assertEquals(file, plan.video)
        assertNull("Plik z dźwiękiem nie potrzebuje drugiej ścieżki", plan.audio)
    }

    @Test
    fun keepsOriginalLanguageAndAac() {
        val original = audio(language = 10, kbps = 96.0)
        val plan = best(
            video(720), audio(language = -1, kbps = 256.0), audio("opus", "webm", language = 10, kbps = 160.0),
            original, audio(language = 10, kbps = 200.0, drc = true),
        )
        assertEquals(original, plan.audio)
    }

    @Test
    fun silentClipHasNoAudioTrack() {
        assertNull(best(video(480)).audio)
    }

    @Test
    fun prefersSoundOverResolutionWhenThereIsNoSeparateTrack() {
        val withSound = video(480, acodec = null)
        assertEquals(listOf(withSound), FormatSelector.plans(listOf(withSound, video(1080)), 30.0).map { it.video })
    }

    @Test
    fun missingDimensionsFallBackToServiceOrder() {
        val hd = video(null, vcodec = null, acodec = null).copy(index = 7)
        assertEquals(hd, best(video(null, vcodec = null, acodec = null).copy(index = 6), hd).video)
    }

    @Test
    fun noVideoGivesNoPlan() {
        val storyboard = MediaFormat(0, "https://example.com", "mhtml", vcodec = "none", acodec = "none")
        assertTrue(FormatSelector.plans(listOf(storyboard, audio(), video(720, drm = true)), 30.0).isEmpty())
    }
}
