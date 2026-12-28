package pl.clipbridge.app.downloads

// Tylko znaki dozwolone w adresie, więc emoji lub cudzysłów tuż po linku go kończą.
private val link = Regex("""https?://[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""", RegexOption.IGNORE_CASE)

private val bareLink = Regex("""[A-Za-z0-9\-]+(\.[A-Za-z0-9\-]+)+/\S+""")

/**
 * Wyłuskuje link z tekstu, który aplikacje dodają przy udostępnianiu.
 * Link do znanego serwisu wygrywa z innymi, a poza tym liczy się pierwszy.
 */
fun findLink(text: String): String? {
    val links = link.findAll(text).map { trimPunctuation(it.value) }.filter { it.substringAfter("://").isNotEmpty() }.toList()
    return links.firstOrNull { Platform.of(it) != Platform.OTHER } ?: links.firstOrNull()
}

/** Link wpisany ręcznie, czyli także bez https na początku. */
fun findTypedLink(text: String): String? =
    findLink(text) ?: text.trim().takeIf(bareLink::matches)?.let { findLink("https://$it") }

/** Odcina znaki końca zdania i nawias, który zaczął się przed linkiem. */
private fun trimPunctuation(url: String): String {
    var end = url.length
    while (end > 0) {
        val last = url[end - 1]
        val unmatched = last == ')' && url.take(end).let { part -> part.count { it == ')' } > part.count { it == '(' } }
        if (last !in ".,;:!?'*]" && !unmatched) break
        end--
    }
    return url.take(end)
}
