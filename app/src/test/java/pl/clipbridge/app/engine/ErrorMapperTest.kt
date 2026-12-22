package pl.clipbridge.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ErrorMapperTest {
    // Komunikaty z kodu yt-dlp 2026.12.12.
    private val messages = listOf(
        "[generic] Unsupported URL: https://example.com/" to ErrorCode.UNSUPPORTED_URL,
        "[twitter] 1: NSFW tweet requires authentication. Use --cookies" to ErrorCode.LOGIN_REQUIRED,
        "[twitter] 1: You are not authorized to view this protected tweet. Use --cookies" to ErrorCode.LOGIN_REQUIRED,
        "[twitter] 1: No video could be found in this tweet" to ErrorCode.NO_VIDEO,
        "[twitter] 1: Twitter API says: This Post is from a suspended account" to ErrorCode.UNAVAILABLE,
        "[twitter] 1: Requested tweet is unavailable" to ErrorCode.UNAVAILABLE,
        "[Instagram] a: There is no video in this post" to ErrorCode.NO_VIDEO,
        "[Instagram] a: This content is only available for registered users who follow this account. Use --cookies" to
            ErrorCode.LOGIN_REQUIRED,
        "[Instagram] a: The webpage request was redirected to the login page. You have exceeded the rate-limit" to
            ErrorCode.LOGIN_REQUIRED,
        "[TikTok] 1: TikTok is requiring login for access to this content" to ErrorCode.LOGIN_REQUIRED,
        "[TikTok] 1: Video not available, status code 0" to ErrorCode.UNAVAILABLE,
        "[TikTok] 1: Your IP address is blocked from accessing this post" to ErrorCode.GEO_BLOCKED,
        "[TikTok] 1: Unable to extract universal data for rehydration; please report this issue on GitHub" to
            ErrorCode.SERVICE_CHANGED,
        "[facebook] 1: This video is only available for registered users. Use --cookies" to ErrorCode.LOGIN_REQUIRED,
        "[youtube] a: Private video. Sign in if you've been granted access to this video" to ErrorCode.LOGIN_REQUIRED,
        "[youtube] a: Sign in to confirm your age" to ErrorCode.LOGIN_REQUIRED,
        "[youtube] a: Sign in to confirm you’re not a bot. Use --cookies" to ErrorCode.RATE_LIMITED,
        "[youtube] a: Video unavailable. This video has been removed by the uploader" to ErrorCode.UNAVAILABLE,
        "[youtube] a: Video unavailable. The uploader has not made this video available in your country" to ErrorCode.GEO_BLOCKED,
        "[youtube] a: This live event will begin in 2 hours." to ErrorCode.LIVE_STREAM,
        "[youtube] a: This video is DRM protected" to ErrorCode.DRM_PROTECTED,
        "[youtube] a: Requested format is not available" to ErrorCode.SERVICE_CHANGED,
        "[x] a: Unable to download webpage: HTTP Error 404: Not Found" to ErrorCode.UNAVAILABLE,
        "[x] a: Unable to download webpage: HTTP Error 429: Too Many Requests" to ErrorCode.RATE_LIMITED,
        "[x] a: Unable to download webpage: HTTP Error 503: Service Unavailable" to ErrorCode.NETWORK,
        "[x] a: Unable to download webpage: Failed to resolve 'x.com' ([Errno 7] No address associated with hostname)" to
            ErrorCode.NETWORK,
        "[x] a: Unable to download webpage: The read operation timed out" to ErrorCode.NETWORK,
        "unable to download video data: HTTP Error 403: Forbidden" to ErrorCode.SERVICE_CHANGED,
        "unable to write data: [Errno 28] No space left on device" to ErrorCode.NO_SPACE,
        "coś zupełnie nowego" to ErrorCode.UNKNOWN,
    )

    @Test
    fun mapsKnownMessages() {
        val actual = messages.map { (text, _) -> text to ErrorMapper.map("ERROR: $text").code }
        assertEquals(messages.joinToString("\n"), actual.joinToString("\n"))
    }

    @Test
    fun warningsDoNotDecide() {
        val output = "WARNING: [youtube] Sign in to see more formats\nERROR: [youtube] a: Video unavailable"
        assertEquals(ErrorCode.UNAVAILABLE, ErrorMapper.map(output).code)
    }

    @Test
    fun acceptsOnlyWebLinks() {
        assertEquals("https://x.com/a/status/1?s=20", requireWebUrl(" https://x.com/a/status/1?s=20\n"))
        assertEquals("HTTP://example.com/", requireWebUrl("HTTP://example.com/"))
        listOf("", "--exec=reboot", "file:///data/a", "ftp://example.com/a", "https://", "https:a", "https://a b", "x.com/a").forEach {
            val error = assertThrows(it, DownloadException::class.java) { requireWebUrl(it) }
            assertEquals(it, ErrorCode.INVALID_URL, error.code)
        }
    }
}
