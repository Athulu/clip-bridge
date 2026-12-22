package pl.clipbridge.app.engine

import org.json.JSONArray
import org.json.JSONObject

/** Jeden format z odpowiedzi yt-dlp. Null w kodekach oznacza „nie wiadomo”, a "none" „nie ma”. */
data class MediaFormat(
    val index: Int,
    val url: String,
    val ext: String,
    val protocol: String = "https",
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val bitrateKbps: Double? = null,
    val languagePreference: Int = -1,
    val watermarked: Boolean = false,
    val compressedRange: Boolean = false,
    val drm: Boolean = false,
) {
    /** Krótszy bok, bo „1080p” pionowego filmu to 1080x1920. */
    val shortSide: Int? = if (width != null && height != null) minOf(width, height) else height ?: width

    val hasVideo: Boolean = vcodec != "none" && ext !in AUDIO_EXTENSIONS && ext != "mhtml"
    val isAudioOnly: Boolean = !hasVideo && acodec != "none" && ext != "mhtml"
    val hasOwnAudio: Boolean = acodec != "none"

    /** Bez podanego kodeka zakładamy H.264 w MP4. Gotowy plik i tak jest sprawdzany. */
    val isH264: Boolean = vcodec?.let { it.startsWith("avc") || it.startsWith("h264") } ?: (ext == "mp4")
    val isAac: Boolean = acodec?.let { it.startsWith("mp4a") || it.startsWith("aac") } ?: (ext == "m4a" || ext == "mp4")

    /** X zamienia GIF-y w nieme filmy i trzyma je pod osobną ścieżką. */
    val isGif: Boolean get() = url.contains("video.twimg.com/tweet_video/")

    /** Opis do logów, bez adresu, bo adres zdradza, co jest pobierane. */
    val summary: String get() = "#$index $ext $protocol wideo=$vcodec audio=$acodec ${width}x$height $sizeBytes B $bitrateKbps kb/s"

    val isSegmented: Boolean = protocol.contains("m3u8") || protocol.contains("dash")

    private companion object {
        val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "aac", "opus", "ogg", "wav", "flac", "weba")
    }
}

/** Opis filmu z `yt-dlp --dump-json`. */
class MediaInfo private constructor(private val json: JSONObject) {
    val durationSec: Double? = json.optDouble("duration").takeIf { it > 0 }
    val isLive: Boolean = json.optBoolean("is_live") || json.optString("live_status") in setOf("is_live", "is_upcoming")

    val formats: List<MediaFormat> = json.optJSONArray("formats").objects().mapIndexedNotNull { index, format ->
        val url = format.text("url") ?: return@mapIndexedNotNull null
        MediaFormat(
            index = index,
            url = url,
            ext = format.text("ext").orEmpty(),
            protocol = format.text("protocol").orEmpty(),
            vcodec = format.text("vcodec"),
            acodec = format.text("acodec"),
            width = format.optInt("width").takeIf { it > 0 },
            height = format.optInt("height").takeIf { it > 0 },
            sizeBytes = format.size(),
            bitrateKbps = format.optDouble("tbr").takeIf { it > 0 },
            languagePreference = format.optInt("language_preference", -1),
            watermarked = format.optString("format_note").contains("watermark", ignoreCase = true),
            compressedRange = format.optString("format_id").endsWith("-drc"),
            drm = format.optBoolean("has_drm"),
        )
    }

    /**
     * Opis zawężony do wybranych formatów, do użycia z `--load-info-json`.
     * Dostają własne nazwy, bo oryginalne mogą się powtarzać albo mieć znaki wyboru formatu yt-dlp.
     */
    fun narrowedTo(video: MediaFormat, audio: MediaFormat?): String {
        val copy = JSONObject(json.toString())
        val all = copy.getJSONArray("formats")
        val chosen = JSONArray().put(all.getJSONObject(video.index).put("format_id", VIDEO_ID))
        if (audio != null) chosen.put(all.getJSONObject(audio.index).put("format_id", AUDIO_ID))
        copy.put("formats", chosen)
        listOf("requested_formats", "requested_downloads", "url", "format_id", "format").forEach(copy::remove)
        return copy.toString()
    }

    private fun JSONObject.size(): Long? {
        val exact = optLong("filesize")
        return (if (exact > 0) exact else optLong("filesize_approx")).takeIf { it > 0 }
    }

    companion object {
        const val VIDEO_ID = "v0"
        const val AUDIO_ID = "a0"

        /** yt-dlp wypisuje jeden film w wierszu. Post z kilkoma filmami daje kilka wierszy. */
        fun parse(output: String): List<MediaInfo> = output.lineSequence()
            .filter { it.startsWith("{") }
            .map { MediaInfo(JSONObject(it)) }
            .toList()
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map(::getJSONObject)

private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
