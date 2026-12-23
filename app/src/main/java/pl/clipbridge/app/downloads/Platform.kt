package pl.clipbridge.app.downloads

import java.net.URI

/** Serwis, z którego pochodzi film. Trafia do bazy, więc nazw nie wolno zmieniać. */
enum class Platform(private vararg val domains: String) {
    X_TWITTER("x.com", "twitter.com"),
    INSTAGRAM("instagram.com", "instagr.am"),
    TIKTOK("tiktok.com"),

    /** Obejmuje cały YouTube, bo Shorts bywają udostępniane także jako youtu.be i watch. */
    YOUTUBE_SHORTS("youtube.com", "youtu.be"),
    FACEBOOK("facebook.com", "fb.watch", "fb.com"),
    OTHER,
    ;

    companion object {
        fun of(url: String): Platform {
            val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return OTHER
            // Subdomeny, takie jak vm.tiktok.com, należą do serwisu, a notx.com już nie.
            return entries.firstOrNull { platform -> platform.domains.any { host == it || host.endsWith(".$it") } } ?: OTHER
        }
    }
}
