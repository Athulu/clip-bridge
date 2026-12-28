package pl.clipbridge.app.settings

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.R
import java.util.Locale

/** Języki aplikacji. [tag] trafia do ustawień, więc nie wolno go zmieniać. */
enum class Language(val tag: String, @get:StringRes val label: Int) {
    ENGLISH("en", R.string.language_english),
    POLISH("pl", R.string.language_polish),
    ;

    /** Zmienia tylko język. Zero oznacza, że wielkość czcionki zostaje z telefonu. */
    internal fun configuration() = Configuration().apply {
        fontScale = 0f
        setLocale(Locale.forLanguageTag(tag))
    }
}

private val Context.settings: SettingsState
    get() = (applicationContext as ClipBridgeApp).settings.state.value

/** Teksty w wybranym języku poza ekranami: w powiadomieniach i komunikatach. */
fun Context.localized(): Context = createConfigurationContext(settings.language.configuration())

/** Krótki komunikat na dole ekranu, w wybranym języku. */
fun Context.toast(@StringRes message: Int, length: Int = Toast.LENGTH_LONG) =
    Toast.makeText(applicationContext, localized().getString(message), length).show()

/**
 * Ekran w wybranym języku i motywie. Po zmianie jednego z nich tworzy się od nowa.
 * Otwarcie i zamknięcie zdejmuje powiadomienia o wynikach, bo użytkownik właśnie zajrzał do aplikacji.
 */
abstract class LocalizedActivity : ComponentActivity() {
    private lateinit var shown: Pair<Language, Theme>

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val (language, theme) = base.settings
        shown = language to theme
        applyOverrideConfiguration(language.configuration().apply { uiMode = theme.night })
    }

    override fun onStart() {
        super.onStart()
        (application as ClipBridgeApp).notifications.clearResults()
        recreateIfLookChanged()
    }

    override fun onStop() {
        (application as ClipBridgeApp).notifications.clearResults()
        super.onStop()
    }

    protected fun recreateIfLookChanged() {
        if (settings.run { language to theme } != shown) recreate()
    }
}
