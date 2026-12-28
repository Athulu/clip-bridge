package pl.clipbridge.app.preview

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.MediaType

class LoopingTest {
    private fun loops(type: MediaType, durationSec: Int?) =
        Download("1", "https://x.com/a", Platform.X_TWITTER, createdAt = 1, mediaType = type, durationSec = durationSec).loops

    @Test
    fun gifsAndClipsUpToMinuteLoop() {
        assertEquals(true, loops(MediaType.VIDEO_MP4, 3))
        assertEquals(true, loops(MediaType.VIDEO_MP4, 60))
        assertEquals(false, loops(MediaType.VIDEO_MP4, 61))
        assertEquals("Bez znanej długości film gra raz", false, loops(MediaType.VIDEO_MP4, null))
        assertEquals(true, loops(MediaType.GIF, 61))
        assertEquals(true, loops(MediaType.GIF, null))
    }
}
