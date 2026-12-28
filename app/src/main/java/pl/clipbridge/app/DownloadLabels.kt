package pl.clipbridge.app

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.MediaType

@get:StringRes
val Platform.label: Int
    get() = when (this) {
        Platform.X_TWITTER -> R.string.platform_x
        Platform.INSTAGRAM -> R.string.platform_instagram
        Platform.TIKTOK -> R.string.platform_tiktok
        Platform.YOUTUBE_SHORTS -> R.string.platform_youtube
        Platform.FACEBOOK -> R.string.platform_facebook
        Platform.OTHER -> R.string.platform_other
    }

@get:DrawableRes
val Platform.icon: Int
    get() = when (this) {
        Platform.X_TWITTER -> R.drawable.ic_platform_x
        Platform.INSTAGRAM -> R.drawable.ic_platform_instagram
        Platform.TIKTOK -> R.drawable.ic_platform_tiktok
        Platform.YOUTUBE_SHORTS -> R.drawable.ic_platform_youtube
        Platform.FACEBOOK -> R.drawable.ic_platform_facebook
        Platform.OTHER -> R.drawable.ic_platform_other
    }

@get:StringRes
val MediaType.label: Int
    get() = when (this) {
        MediaType.VIDEO_MP4 -> R.string.media_mp4
        MediaType.GIF -> R.string.media_gif
    }

/** Link bez części, które niczego nie mówią: protokołu, www i parametrów. */
fun shortLink(url: String): String =
    url.substringAfter("://").substringBefore('?').substringBefore('#').removePrefix("www.").trimEnd('/')

/** Postęp w procentach albo null, gdy jest nieokreślony. */
val Download.percent: Int? get() = progress?.let { (it * 100).toInt() }

/** Status trwającego zadania. Zakończone zadania nie mają takiego opisu. */
fun Download.statusText(resources: Resources): String? = when (status) {
    DownloadStatus.QUEUED -> resources.getString(R.string.status_queued)
    DownloadStatus.DOWNLOADING ->
        percent?.let { resources.getString(R.string.status_downloading_percent, it) }
            ?: resources.getString(R.string.status_downloading)
    DownloadStatus.PROCESSING -> resources.getString(R.string.status_processing)
    DownloadStatus.SAVING -> resources.getString(R.string.status_saving)
    DownloadStatus.COMPLETED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> null
}
