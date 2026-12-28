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

private val Context.language: Language
    get() = (applicationContext as ClipBridgeApp).settings.state.value.language

/** Teksty w wybranym języku poza ekranami: w powiadomieniach i komunikatach. */
fun Context.localized(): Context = createConfigurationContext(language.configuration())

/** Krótki komunikat na dole ekranu, w wybranym języku. */
fun Context.toast(@StringRes message: Int, length: Int = Toast.LENGTH_LONG) =
    Toast.makeText(applicationContext, localized().getString(message), length).show()

/**
 * Ekran w wybranym języku. Po zmianie języka tworzy się od nowa.
 * Otwarcie i zamknięcie zdejmuje powiadomienia o wynikach, bo użytkownik właśnie zajrzał do aplikacji.
 */
abstract class LocalizedActivity : ComponentActivity() {
    private lateinit var shown: Language

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        shown = base.language
        applyOverrideConfiguration(shown.configuration())
    }

    override fun onStart() {
        super.onStart()
        (application as ClipBridgeApp).notifications.clearResults()
        recreateIfLanguageChanged()
    }

    override fun onStop() {
        (application as ClipBridgeApp).notifications.clearResults()
        super.onStop()
    }

    protected fun recreateIfLanguageChanged() {
        if (language != shown) recreate()
    }
}
