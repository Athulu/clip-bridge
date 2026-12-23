package pl.clipbridge.app.engine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaInfoTest {
    private val line = """{"id":"a","duration":12.5,"is_live":false,"format_id":"hd+x","url":"https://e.com/hd","requested_formats":[{}],
        "formats":[
        {"format_id":"sb","ext":"mhtml","url":"https://e.com/sb","vcodec":"none","acodec":"none"},
        {"format_id":"bez-adresu","ext":"mp4"},
        {"format_id":"x/[a]+b","ext":"mp4","url":"https://e.com/v","protocol":"https","vcodec":"avc1.4d","acodec":"none","width":720,"height":1280,"filesize":null,"filesize_approx":900,"tbr":1000.5},
        {"format_id":"140-drc","ext":"m4a","url":"https://e.com/a","vcodec":"none","acodec":"mp4a.40.2","filesize":50,"language_preference":10}
        ]}""".replace("\n", "")

    @Test
    fun readsFormats() {
        val info = MediaInfo.parse("$line\n").single()
        assertEquals(12.5, info.durationSec!!, 0.0)
        assertFalse(info.isLive)
        assertEquals(listOf(0, 2, 3), info.formats.map { it.index })
        val (storyboard, video, audio) = info.formats
        assertFalse(storyboard.hasVideo || storyboard.isAudioOnly)
        assertEquals(720, video.shortSide)
        assertEquals(900L, video.sizeBytes)
        assertTrue(video.isH264 && !video.hasOwnAudio)
        assertEquals(50L, audio.sizeBytes)
        assertEquals(10, audio.languagePreference)
        assertTrue(audio.isAudioOnly && audio.isAac && audio.compressedRange)
    }

    @Test
    fun narrowingKeepsOnlyChosenFormatsUnderSafeNames() {
        val info = MediaInfo.parse(line).single()
        val json = JSONObject(info.narrowedTo(info.formats[1], info.formats[2]))
        val formats = json.getJSONArray("formats")
        assertEquals(listOf("v0", "a0"), (0 until formats.length()).map { formats.getJSONObject(it).getString("format_id") })
        assertEquals("https://e.com/v", formats.getJSONObject(0).getString("url"))
        assertFalse(json.has("requested_formats") || json.has("format_id") || json.has("url"))
        assertEquals("a", json.getString("id"))
    }

    @Test
    fun readsEveryVideoOfAPostAndIgnoresOtherLines() {
        val infos = MediaInfo.parse("null\n{\"formats\":null}\n$line\n")
        assertEquals(listOf(0, 3), infos.map { it.formats.size })
        assertNull(infos.first().durationSec)
    }

    @Test
    fun recognizesLiveStreams() {
        assertTrue(MediaInfo.parse("""{"is_live":true}""").single().isLive)
        assertTrue(MediaInfo.parse("""{"live_status":"is_upcoming"}""").single().isLive)
        assertFalse(MediaInfo.parse("""{"live_status":"was_live"}""").single().isLive)
    }

    @Test
    fun recognizesGifsFromX() {
        assertTrue(MediaFormat(0, "https://video.twimg.com/tweet_video/F4pXy.mp4", "mp4").isGif)
        assertFalse(MediaFormat(0, "https://video.twimg.com/ext_tw_video/1/pu/vid/720x720/a.mp4", "mp4").isGif)
    }
}
