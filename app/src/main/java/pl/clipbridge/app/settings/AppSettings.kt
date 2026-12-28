package pl.clipbridge.app.settings

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.clipbridge.app.R
import java.util.concurrent.TimeUnit

/** Po jakim czasie od zapisania film znika sam. [ageMs] jest null, gdy nigdy. */
enum class AutoDelete(val ageMs: Long?, @get:StringRes val label: Int) {
    OFF(null, R.string.auto_delete_off),
    DAY(TimeUnit.HOURS.toMillis(24), R.string.auto_delete_day),
    WEEK(TimeUnit.DAYS.toMillis(7), R.string.auto_delete_week),
}

/** Wygląd aplikacji. [night] trafia do konfiguracji ekranu, a zero zostawia motyw telefonu. */
enum class Theme(val night: Int, @get:StringRes val label: Int) {
    LIGHT(Configuration.UI_MODE_NIGHT_NO, R.string.theme_light),
    DARK(Configuration.UI_MODE_NIGHT_YES, R.string.theme_dark),
    SYSTEM(Configuration.UI_MODE_NIGHT_UNDEFINED, R.string.theme_system),
}

data class SettingsState(
    /** Domyślnie angielski, także na telefonie ustawionym na inny język. */
    val language: Language = Language.ENGLISH,
    val theme: Theme = Theme.SYSTEM,
    val autoDelete: AutoDelete = AutoDelete.OFF,
    /** Czy pobierać też przez sieć komórkową. */
    val mobileData: Boolean = true,
    /** Czy ekran pierwszego uruchomienia już był. */
    val welcomed: Boolean = false,
)

/** Wybory użytkownika. W aplikacji jest jeden egzemplarz. */
class AppSettings(context: Context, name: String = "ustawienia") {
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = mutableState.asStateFlow()

    /** Zapisuje wszystkie ustawienia naraz. */
    @Synchronized
    fun change(edit: (SettingsState) -> SettingsState) {
        val changed = edit(state.value)
        preferences.edit {
            putString(LANGUAGE, changed.language.tag)
            putString(THEME, changed.theme.name)
            putString(AUTO_DELETE, changed.autoDelete.name)
            putBoolean(MOBILE_DATA, changed.mobileData)
            putBoolean(WELCOMED, changed.welcomed)
        }
        mutableState.value = changed
    }

    private fun read(): SettingsState {
        val default = SettingsState()
        return SettingsState(
            language = Language.entries.firstOrNull { it.tag == preferences.getString(LANGUAGE, null) } ?: default.language,
            theme = Theme.entries.firstOrNull { it.name == preferences.getString(THEME, null) } ?: default.theme,
            autoDelete = AutoDelete.entries.firstOrNull { it.name == preferences.getString(AUTO_DELETE, null) } ?: default.autoDelete,
            mobileData = preferences.getBoolean(MOBILE_DATA, default.mobileData),
            welcomed = preferences.getBoolean(WELCOMED, default.welcomed),
        )
    }

    private companion object {
        const val LANGUAGE = "language"
        const val THEME = "theme"
        const val AUTO_DELETE = "autoDelete"
        const val MOBILE_DATA = "mobileData"
        const val WELCOMED = "welcomed"
    }
}
