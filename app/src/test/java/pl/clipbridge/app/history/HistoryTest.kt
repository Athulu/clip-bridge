package pl.clipbridge.app.history

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.shortLink

class HistoryTest {
    private fun entry(status: DownloadStatus, platform: Platform = Platform.OTHER, id: String = status.name) =
        Download(id, "https://example.com", platform, createdAt = 1, status = status)

    @Test
    fun splitsEntriesIntoSectionsAndHidesCancelled() {
        val history = History.of(DownloadStatus.entries.map { entry(it) })
        assertEquals(listOf("QUEUED", "DOWNLOADING", "PROCESSING", "SAVING", "FAILED"), history.current.map { it.id })
        assertEquals(listOf("COMPLETED"), history.finished.map { it.id })
    }

    @Test
    fun filterOffersOnlyPlatformsFromFinishedDownloads() {
        val history = History.of(
            listOf(
                entry(DownloadStatus.COMPLETED, Platform.TIKTOK, "1"),
                entry(DownloadStatus.COMPLETED, Platform.X_TWITTER, "2"),
                entry(DownloadStatus.COMPLETED, Platform.TIKTOK, "3"),
                entry(DownloadStatus.FAILED, Platform.FACEBOOK, "4"),
            ),
        )
        assertEquals(listOf(Platform.X_TWITTER, Platform.TIKTOK), history.platforms)
    }

    @Test
    fun shortensLinks() {
        assertEquals("tiktok.com/@a/video/7", shortLink("https://www.tiktok.com/@a/video/7?_r=1&x=https://b"))
        assertEquals("youtu.be/abc", shortLink("HTTPS://youtu.be/abc/"))
        assertEquals("x.com", shortLink("http://x.com#top"))
    }

    @Test
    fun thumbnailIsReducedButStillFillsCard() {
        assertEquals(2, sampleSize(720, 1280, 216, 288))
        assertEquals(1, sampleSize(216, 288, 216, 288))
        assertEquals("Mały obraz zostaje bez zmian", 1, sampleSize(100, 100, 216, 288))
        assertEquals("Uszkodzony plik nie zapętla", 1, sampleSize(-1, -1, 216, 288))
        assertEquals("Decyduje mniejszy zapas", 1, sampleSize(4000, 300, 216, 288))
    }
}
