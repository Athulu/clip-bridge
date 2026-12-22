package pl.clipbridge.app.engine

/** Składa postęp pobierania wideo i osobnej ścieżki audio w jeden pasek, który nigdy się nie cofa. */
internal class ProgressTracker(plan: DownloadPlan, durationSec: Double?, private val report: (EngineProgress) -> Unit) {
    private val videoShare: Float = when {
        plan.audio == null -> 1f
        plan.estimatedBytes == null || durationSec == null -> DEFAULT_VIDEO_SHARE
        else -> {
            val audioBytes = plan.audio.sizeBytes ?: ((plan.audio.bitrateKbps ?: 128.0) * 1000 / 8 * durationSec).toLong()
            (1f - audioBytes.toFloat() / plan.estimatedBytes.coerceAtLeast(1)).coerceIn(0.1f, 0.99f)
        }
    }
    private var last = 0f

    fun onLine(line: String) {
        if (line.startsWith("[Merger]") || line.startsWith("[Fixup")) {
            report(EngineProgress.Processing(null))
            return
        }
        if (!line.startsWith(PREFIX)) return
        val fields = line.removePrefix(PREFIX).trim().split('|')
        if (fields.size != FIELD_COUNT) return
        val current = fraction(fields)
        if (current == null) {
            if (last == 0f) report(EngineProgress.Downloading(null))
            return
        }
        val total = if (fields[0] == MediaInfo.AUDIO_ID) videoShare + current * (1 - videoShare) else current * videoShare
        last = maxOf(last, total.coerceIn(0f, 1f))
        report(EngineProgress.Downloading(last))
    }

    private fun fraction(fields: List<String>): Float? {
        val (done, total, estimate) = fields.subList(1, 4).map { it.toDoubleOrNull() }
        val (fragment, fragments) = fields.subList(4, 6).map { it.toDoubleOrNull() }
        // Przy strumieniach w kawałkach szacowany rozmiar skacze, a liczba kawałków jest pewna.
        if (fragment != null && fragments != null && fragments > 0) return (fragment / fragments).toFloat()
        val size = total ?: estimate ?: return null
        return if (done != null && size > 0) (done / size).toFloat() else null
    }

    companion object {
        private const val PREFIX = "CLIPBRIDGE|"
        private const val FIELD_COUNT = 6
        private const val DEFAULT_VIDEO_SHARE = 0.9f

        const val TEMPLATE = "download:$PREFIX%(info.format_id)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|" +
            "%(progress.total_bytes_estimate)s|%(progress.fragment_index)s|%(progress.fragment_count)s"
    }
}
