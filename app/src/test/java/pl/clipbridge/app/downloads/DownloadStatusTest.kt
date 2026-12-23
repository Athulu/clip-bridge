package pl.clipbridge.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.clipbridge.app.downloads.DownloadStatus.CANCELLED
import pl.clipbridge.app.downloads.DownloadStatus.COMPLETED
import pl.clipbridge.app.downloads.DownloadStatus.DOWNLOADING
import pl.clipbridge.app.downloads.DownloadStatus.FAILED
import pl.clipbridge.app.downloads.DownloadStatus.PROCESSING
import pl.clipbridge.app.downloads.DownloadStatus.QUEUED
import pl.clipbridge.app.downloads.DownloadStatus.SAVING

class DownloadStatusTest {
    // Przepisane z tabeli statusów w specyfikacji, niezależnie od kodu.
    private val allowed = setOf(
        QUEUED to DOWNLOADING, QUEUED to FAILED, QUEUED to CANCELLED,
        DOWNLOADING to PROCESSING, DOWNLOADING to SAVING, DOWNLOADING to FAILED, DOWNLOADING to CANCELLED,
        PROCESSING to SAVING, PROCESSING to FAILED, PROCESSING to CANCELLED,
        SAVING to COMPLETED, SAVING to FAILED,
        COMPLETED to QUEUED,
        FAILED to QUEUED,
    )

    @Test
    fun everyPairOfStatusesFollowsTheSpecification() {
        for (from in DownloadStatus.entries) {
            for (to in DownloadStatus.entries) {
                assertEquals("$from -> $to", (from to to) in allowed, from.canMoveTo(to))
            }
        }
    }
}
