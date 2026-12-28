package pl.clipbridge.app.updates

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** Wydanie z GitHuba, opisane w pliku `wersja.json`, który tworzy scripts/release-files.py. */
data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Co nowego, zwykły tekst. */
    val notes: String,
) {
    /** Adres z numerem wersji, a nie „latest”: nowsze wydanie w trakcie pobierania niczego nie pomiesza. */
    val apkUrl: String get() = "$RELEASES/download/v$versionName/clip-bridge-$versionName.apk"

    companion object {
        private const val RELEASES = "https://github.com/Athulu/clip-bridge/releases"

        /** Stały adres opisu najnowszego wydania. W odróżnieniu od API GitHuba nie ma limitu zapytań. */
        const val LATEST_URL = "$RELEASES/latest/download/wersja.json"

        fun parse(text: String): AppRelease = try {
            val json = JSONObject(text)
            AppRelease(
                versionCode = json.getInt("versionCode"),
                versionName = json.getString("versionName"),
                sizeBytes = json.getLong("size"),
                sha256 = json.getString("sha256").lowercase(),
                notes = json.getString("notes").trim(),
            ).also {
                if (!Regex("""\d+(\.\d+)+""").matches(it.versionName)) throw IOException("Zła nazwa wersji: ${it.versionName}")
            }
        } catch (e: JSONException) {
            throw IOException("Nieczytelny opis wydania", e)
        }
    }
}
