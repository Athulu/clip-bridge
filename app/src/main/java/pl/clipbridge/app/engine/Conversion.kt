package pl.clipbridge.app.engine

import java.io.File

/** Co jest w pobranym pliku. */
data class MediaInspection(
    val videoMime: String,
    val audioMime: String?,
    val width: Int,
    val height: Int,
    val durationMs: Long?,
    val isMp4: Boolean,
) {
    val videoReady: Boolean get() = videoMime == "video/avc" && minOf(width, height) <= FormatSelector.MAX_SHORT_SIDE + 8
    val audioReady: Boolean get() = audioMime == null || audioMime == "audio/mp4a-latm"
}

/** Ustala, czy plik wymaga pracy, i buduje argumenty ffmpeg. */
internal object Conversion {
    private const val AUDIO_KBPS = 128
    private const val SAFETY = 0.93
    private val HEAD = listOf("-hide_banner", "-nostdin", "-loglevel", "error", "-progress", "pipe:1", "-y", "-i")
    private val TRACKS = listOf("-map", "0:v:0", "-map", "0:a:0?", "-sn", "-dn")

    // Najniższa przepływność (kb/s), przy której dany krótszy bok wygląda jeszcze dobrze.
    private val ladder = listOf(1080 to 2500, 720 to 1200, 480 to 500, 360 to 200)

    /**
     * Kolejne sposoby na plik, w którym Android nie widzi wideo: przepakowanie bez utraty jakości, a potem konwersja.
     * Dotyczy GIF-ów z X, bo Samsung nie czyta ich nietypowego MP4, choć obraz w środku jest poprawny.
     */
    fun repairs(input: File, output: File): List<List<String>> = listOf(
        listOf("-c", "copy", "-video_track_timescale", "90000"),
        listOf(
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2,setsar=1",
            "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "${AUDIO_KBPS}k", "-ac", "2",
        ),
    ).map { HEAD + listOf(input.path) + TRACKS + it + listOf("-movflags", "+faststart", output.path) }

    /** Null, gdy plik jest gotowy. */
    fun arguments(input: File, output: File, media: MediaInspection, sizeBytes: Long, maxBytes: Long): List<String>? {
        val tooLarge = sizeBytes > maxBytes
        if (media.isMp4 && media.videoReady && media.audioReady && !tooLarge) return null

        val video = if (media.videoReady && !tooLarge) listOf("-c:v", "copy") else encode(media, maxBytes)
        val audio = when {
            media.audioMime == null -> listOf("-an")
            media.audioReady && !tooLarge -> listOf("-c:a", "copy")
            else -> listOf("-c:a", "aac", "-b:a", "${AUDIO_KBPS}k", "-ac", "2")
        }
        return HEAD + listOf(input.path) + TRACKS + video + audio + listOf("-movflags", "+faststart", output.path)
    }

    private fun encode(media: MediaInspection, maxBytes: Long): List<String> {
        val durationMs = media.durationMs
        val sourceSide = minOf(media.width, media.height)
        val wantedSide = minOf(sourceSide, FormatSelector.MAX_SHORT_SIDE)
        val budgetKbps = durationMs?.takeIf { it > 0 }
            ?.let { (maxBytes * SAFETY * 8 / it).toInt() - AUDIO_KBPS }
            ?: ladder.first().second
        val affordable = ladder.firstOrNull { (_, minimum) -> budgetKbps >= minimum }
            ?: throw DownloadException(ErrorCode.TOO_LARGE, "Budżet $budgetKbps kb/s")
        // Parzyste wymiary, bo tego wymaga H.264.
        val side = minOf(wantedSide, affordable.first) / 2 * 2
        val scale = if (media.width <= media.height) "scale=$side:-2" else "scale=-2:$side"
        val maxRate = minOf(budgetKbps, MAX_KBPS)
        return listOf(
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-maxrate", "${maxRate}k", "-bufsize", "${maxRate}k",
            "-vf", "$scale,setsar=1", "-pix_fmt", "yuv420p",
        )
    }

    private const val MAX_KBPS = 8000
}
