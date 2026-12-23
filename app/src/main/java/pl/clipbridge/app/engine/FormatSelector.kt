package pl.clipbridge.app.engine

/** Co pobrać. [convert] oznacza, że wynik na pewno wymaga konwersji. */
data class DownloadPlan(
    val video: MediaFormat,
    val audio: MediaFormat?,
    val estimatedBytes: Long?,
    val convert: Boolean,
)

/**
 * Wybiera format: gotowy H.264 do 1080p, który mieści się w limicie.
 * Konwersja zostaje na sytuacje, w których serwis takiego nie ma.
 */
object FormatSelector {
    /** Limit załącznika w Signalu. */
    const val MAX_FILE_BYTES = 100_000_000L

    /** Większych plików nie pobieramy nawet po to, żeby je zmniejszyć. */
    const val MAX_SOURCE_BYTES = 500_000_000L

    const val MAX_SHORT_SIDE = 1080

    // Kodeki zaokrąglają wymiary do wielokrotności 16, więc 1088 to nadal 1080p.
    private const val SHORT_SIDE_TOLERANCE = 8

    /**
     * Zwraca plany od najlepszego. Kolejny plan ma niższą rozdzielczość i służy wtedy,
     * gdy pobrany plik okazał się większy od limitu. Pusta lista oznacza brak wideo.
     */
    fun plans(
        formats: List<MediaFormat>,
        durationSec: Double?,
        maxFileBytes: Long = MAX_FILE_BYTES,
    ): List<DownloadPlan> {
        val audio = bestAudio(formats)
        val allVideos = formats.filter { it.hasVideo && !it.drm }
        // Bez osobnej ścieżki dźwięku lepszy jest gorszy obraz z dźwiękiem niż niemy film.
        val withSound = allVideos.filter { it.hasOwnAudio }
        val videos = if (audio == null && withSound.isNotEmpty()) withSound else allVideos

        fun plan(video: MediaFormat, convert: Boolean): DownloadPlan {
            val track = if (video.hasOwnAudio) null else audio
            val videoBytes = bytes(video, durationSec)
            val audioBytes = track?.let { bytes(it, durationSec) } ?: 0
            return DownloadPlan(video, track, videoBytes?.plus(audioBytes), convert)
        }

        val native = videos.filter { it.isH264 && it.fitsShortSide() }.sortedWith(bestFirst).map { plan(it, convert = false) }
        val fitting = native.filter { it.estimatedBytes == null || it.estimatedBytes <= maxFileBytes }
        if (fitting.isNotEmpty()) return fitting.distinctBy { it.video.shortSide }

        // Każdy H.264 jest za duży: najmniejszy z nich da się jeszcze zmniejszyć konwersją.
        native.lastOrNull()?.let { return listOf(it.copy(convert = true)) }

        val (inRange, above) = videos.sortedWith(bestFirst).partition { it.fitsShortSide() }
        val sources = (inRange + above.reversed()).map { plan(it, convert = true) }
        val usable = sources.firstOrNull { it.estimatedBytes == null || it.estimatedBytes <= MAX_SOURCE_BYTES }
            ?: sources.minByOrNull { it.estimatedBytes ?: 0 }
        return listOfNotNull(usable)
    }

    private fun MediaFormat.fitsShortSide() = (shortSide ?: 0) <= MAX_SHORT_SIDE + SHORT_SIDE_TOLERANCE

    // yt-dlp podaje formaty od najgorszego, więc przy remisie wygrywa późniejszy.
    private val bestFirst: Comparator<MediaFormat> = compareBy<MediaFormat> { it.watermarked }
        .thenByDescending { it.shortSide ?: 0 }
        .thenBy { it.isSegmented }
        .thenByDescending { it.bitrateKbps ?: 0.0 }
        .thenByDescending { it.index }

    // Najpierw oryginalny język, bo YouTube dodaje ścieżki z automatycznym dubbingiem.
    private fun bestAudio(formats: List<MediaFormat>): MediaFormat? = formats
        .filter { it.isAudioOnly && !it.drm }
        .minWithOrNull(
            compareByDescending<MediaFormat> { it.languagePreference }
                .thenBy { it.compressedRange }
                .thenByDescending { it.isAac }
                .thenBy { it.isSegmented }
                .thenByDescending { it.bitrateKbps ?: 0.0 }
                .thenByDescending { it.index },
        )

    private fun bytes(format: MediaFormat, durationSec: Double?): Long? = format.sizeBytes
        ?: if (durationSec != null && format.bitrateKbps != null) (format.bitrateKbps * 1000 / 8 * durationSec).toLong() else null
}
