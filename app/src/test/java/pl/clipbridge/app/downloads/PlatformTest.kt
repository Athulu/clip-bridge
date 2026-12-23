package pl.clipbridge.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformTest {
    @Test
    fun recognizesServices() {
        val links = mapOf(
            "https://x.com/a/status/1?s=20" to Platform.X_TWITTER,
            "https://mobile.twitter.com/a/status/1" to Platform.X_TWITTER,
            "https://www.instagram.com/reel/abc/?igsh=x" to Platform.INSTAGRAM,
            "https://instagr.am/p/abc" to Platform.INSTAGRAM,
            "https://www.tiktok.com/@a/video/1" to Platform.TIKTOK,
            "https://vm.tiktok.com/ZM1/" to Platform.TIKTOK,
            "https://youtube.com/shorts/abc?si=x" to Platform.YOUTUBE_SHORTS,
            "https://youtu.be/abc" to Platform.YOUTUBE_SHORTS,
            "https://www.facebook.com/share/r/abc/" to Platform.FACEBOOK,
            "https://m.facebook.com/reel/1" to Platform.FACEBOOK,
            "https://fb.watch/abc/" to Platform.FACEBOOK,
            "HTTPS://X.COM/a/status/1" to Platform.X_TWITTER,
            "https://x.com:443/a" to Platform.X_TWITTER,
        )
        links.forEach { (url, platform) -> assertEquals(url, platform, Platform.of(url)) }
    }

    @Test
    fun doesNotTrustLookalikes() {
        listOf(
            "https://notx.com/a",
            "https://netflix.com/a",
            "https://x.com.example.com/a",
            "https://x.com@example.com/a",
            "https://example.com/?u=https://x.com/a",
            "nie link",
            "",
        ).forEach { assertEquals(it, Platform.OTHER, Platform.of(it)) }
    }
}
