package pl.clipbridge.app.engine

import java.net.URI

/** Przepuszcza tylko pełne adresy http i https. Wynik jest osobnym argumentem yt-dlp. */
internal fun requireWebUrl(text: String): String {
    val url = text.trim()
    val uri = runCatching { URI(url) }.getOrNull()
    val valid = uri != null &&
        (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
        !uri.host.isNullOrEmpty()
    if (!valid) throw DownloadException(ErrorCode.INVALID_URL)
    return url
}
