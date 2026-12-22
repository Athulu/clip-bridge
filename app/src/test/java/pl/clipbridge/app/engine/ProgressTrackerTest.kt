package pl.clipbridge.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTrackerTest {
    private val video = MediaFormat(0, "u", "mp4", sizeBytes = 800)
    private val audio = MediaFormat(1, "u", "m4a", sizeBytes = 200)
    private val seen = mutableListOf<EngineProgress>()

    private fun tracker(plan: DownloadPlan) = ProgressTracker(plan, 10.0, seen::add)

    @Test
    fun joinsVideoAndAudioIntoOneBar() {
        val tracker = tracker(DownloadPlan(video, audio, 1000, convert = false))
        listOf(
            "[download] Destination: a.mp4",
            "CLIPBRIDGE|v0|400|800|NA|NA|NA",
            "CLIPBRIDGE|v0|800|800|NA|NA|NA",
            "CLIPBRIDGE|a0|100|200|NA|NA|NA",
            "CLIPBRIDGE|a0|200|200|NA|NA|NA",
            "[Merger] Merging formats into \"a.mp4\"",
        ).forEach(tracker::onLine)
        assertEquals(listOf(0.4f, 0.8f, 0.9f, 1f, null), seen.map { it.fraction?.let { value -> Math.round(value * 100) / 100f } })
        assertEquals(EngineProgress.Processing(null), seen.last())
    }

    @Test
    fun neverGoesBack() {
        val tracker = tracker(DownloadPlan(video, null, 800, convert = false))
        listOf("CLIPBRIDGE|v0|500|NA|1000|NA|NA", "CLIPBRIDGE|v0|600|NA|2000|NA|NA").forEach(tracker::onLine)
        assertEquals(listOf(0.5f, 0.5f), seen.map { it.fraction })
    }

    @Test
    fun countsPiecesOfAStream() {
        tracker(DownloadPlan(video, null, null, convert = false)).onLine("CLIPBRIDGE|v0|500|NA|9000.5|3|4")
        assertEquals(EngineProgress.Downloading(0.75f), seen.single())
    }

    @Test
    fun unknownSizeIsIndeterminate() {
        val tracker = tracker(DownloadPlan(video, null, null, convert = false))
        listOf("CLIPBRIDGE|v0|500|NA|NA|NA|NA", "CLIPBRIDGE|v0|zepsute").forEach(tracker::onLine)
        assertEquals(EngineProgress.Downloading(null), seen.single())
    }
}
