package pl.clipbridge.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
    @Test
    fun findsLinkInSharedText() {
        val texts = mapOf(
            "https://x.com/a/status/1?s=20" to "https://x.com/a/status/1?s=20",
            "  https://youtube.com/shorts/a-b_c?si=1&t=2\n" to "https://youtube.com/shorts/a-b_c?si=1&t=2",
            "Zobacz film! https://vm.tiktok.com/ZM1/ #fyp" to "https://vm.tiktok.com/ZM1/",
            "Tytuł\nhttps://www.instagram.com/reel/abc/?igsh=MQ==" to "https://www.instagram.com/reel/abc/?igsh=MQ==",
            "Patrz (https://fb.watch/abc/)." to "https://fb.watch/abc/",
            "https://example.com/film_(1)" to "https://example.com/film_(1)",
            "\"https://x.com/a/status/1\"" to "https://x.com/a/status/1",
            "https://vm.tiktok.com/ZM1/😂😂" to "https://vm.tiktok.com/ZM1/",
            "Super: https://x.com/a/status/1!!!" to "https://x.com/a/status/1",
            "HTTPS://X.com/a" to "HTTPS://X.com/a",
        )
        texts.forEach { (text, link) -> assertEquals(text, link, findLink(text)) }
    }

    @Test
    fun prefersKnownService() {
        assertEquals("https://x.com/a/status/1", findLink("https://t.co/abc https://x.com/a/status/1 https://youtu.be/b"))
        assertEquals("https://example.com/1", findLink("https://example.com/1 https://example.com/2"))
    }

    @Test
    fun returnsNullWithoutLink() {
        listOf("", "sam tekst", "x.com/a/status/1", "ftp://example.com/a", "file:///data/a", "https://", "https://...").forEach {
            assertNull(it, findLink(it))
        }
    }

    @Test
    fun typedLinkNeedsNoProtocol() {
        assertEquals("https://x.com/a/status/1", findTypedLink(" x.com/a/status/1\n"))
        assertEquals("https://youtu.be/b", findTypedLink("Zobacz https://youtu.be/b"))
        listOf("", "film", "x.com", "nie ma/linku", "to jest x.com/a").forEach { assertNull(it, findTypedLink(it)) }
    }
}
