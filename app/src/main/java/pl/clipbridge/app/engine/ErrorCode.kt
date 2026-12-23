package pl.clipbridge.app.engine

/** Stałe kody błędów. Trafiają do bazy, więc nazw nie wolno zmieniać. */
enum class ErrorCode {
    INVALID_URL,
    UNSUPPORTED_URL,
    LOGIN_REQUIRED,
    GEO_BLOCKED,
    UNAVAILABLE,
    NO_VIDEO,
    LIVE_STREAM,
    DRM_PROTECTED,
    TOO_LARGE,
    RATE_LIMITED,
    NETWORK,
    NO_SPACE,
    SERVICE_CHANGED,
    CONVERSION_FAILED,
    UNKNOWN,
    ;

    /** Czy nowszy yt-dlp może pomóc. Wtedy silnik aktualizuje się i ponawia raz. */
    val mayNeedUpdate: Boolean get() = this == SERVICE_CHANGED || this == UNKNOWN
}

/** [detail] to techniczny opis do logów, nie tekst dla użytkownika. */
class DownloadException(
    val code: ErrorCode,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(if (detail == null) code.name else "${code.name}: $detail", cause)

/** Zamienia komunikaty yt-dlp na [ErrorCode]. */
object ErrorMapper {
    // Kolejność ma znaczenie: wygrywa pierwsza pasująca reguła.
    private val rules: List<Pair<ErrorCode, Regex>> = listOf(
        ErrorCode.NO_SPACE to "no space left|disk quota exceeded",
        ErrorCode.UNSUPPORTED_URL to "unsupported url|is not a valid url",
        ErrorCode.DRM_PROTECTED to "drm protected|drm.protected",
        ErrorCode.RATE_LIMITED to "not a bot|http error 429|too many requests|captcha",
        ErrorCode.GEO_BLOCKED to
            "geo.?restrict|(available|blocked|unavailable)[^.]{0,30} (in|from) your (country|location|region)|ip address is blocked",
        ErrorCode.NO_VIDEO to
            "no video could be found|there is no video in this post|no video formats found|no media found",
        ErrorCode.LIVE_STREAM to "live event will begin|premieres in|is not currently live|live stream recording is not available",
        ErrorCode.LOGIN_REQUIRED to
            "log ?in|logged.in|sign in|private video|video is private|post is private|registered users|requires authentication|" +
            "not authorized|--cookies|members.only|account is private",
        ErrorCode.NETWORK to
            "failed to resolve|unable to resolve|name or service not known|no address associated|getaddrinfo|" +
            "network is unreachable|connection (refused|reset|aborted)|timed out|timeout|remote end closed|http error 5\\d\\d|\\bssl\\b",
        ErrorCode.UNAVAILABLE to
            "video unavailable|(video|post|content|tweet|media|page)[^.]{0,30}(not available|unavailable|removed|deleted|no longer)|" +
            "status code 0|http error 404|http error 410|has been (removed|deleted|terminated)|suspended|tweet is unavailable|" +
            "does not exist|twitter api says",
        ErrorCode.SERVICE_CHANGED to
            "unable to extract|please report this issue|http error 40[03]|requested format is not available|" +
            "failed to parse json|unexpected response|cannot parse data",
    ).map { (code, pattern) -> code to Regex(pattern, RegexOption.IGNORE_CASE) }

    fun map(output: String): DownloadException {
        val errors = output.lineSequence().filter { it.startsWith("ERROR:") }.toList()
        // Ostrzeżenia często mówią o logowaniu lub sieci, choć nie są powodem błędu.
        val text = errors.joinToString("\n").ifEmpty { output }
        val code = rules.firstOrNull { (_, pattern) -> pattern.containsMatchIn(text) }?.first ?: ErrorCode.UNKNOWN
        return DownloadException(code, (errors.firstOrNull() ?: output.trim().lines().last()).take(MAX_DETAIL))
    }

    private const val MAX_DETAIL = 400
}
