package pl.clipbridge.app.settings

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import pl.clipbridge.app.BuildConfig
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.ClipBridgeTheme
import pl.clipbridge.app.guide.GuideActivity
import pl.clipbridge.app.updates.InstallUpdate

class SettingsActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ClipBridgeApp
        val updates = app.updates
        val actions = SettingsActions(
            back = ::finish,
            setLanguage = { language ->
                app.settings.change { old -> old.copy(language = language) }
                recreateIfLookChanged()
            },
            setTheme = { theme ->
                app.settings.change { old -> old.copy(theme = theme) }
                recreateIfLookChanged()
            },
            setMobileData = { allowed -> app.settings.change { it.copy(mobileData = allowed) } },
            expired = { choice -> choice.ageMs?.let { app.removal.expired(it).size } ?: 0 },
            setAutoDelete = { choice ->
                app.settings.change { it.copy(autoDelete = choice) }
                choice.ageMs?.let { app.scope.launch { app.removal.deleteExpired(it) } }
            },
            openGuide = { startActivity(Intent(this, GuideActivity::class.java)) },
            updateEngine = { app.scope.launch { app.engineStatus.update() } },
            openNotifications = { SystemSettings.notifications(this) },
            openApplication = { SystemSettings.application(this) },
            setAutomatic = updates::setAutomatic,
            // W zakresie aplikacji, bo wyjście z ekranu nie może przerwać pobierania.
            check = { app.scope.launch { updates.check() } },
            update = { app.scope.launch { updates.download() } },
        )
        lifecycleScope.launch {
            // Android nie pozwala otworzyć instalatora z tła, więc gotowy plik czeka na powrót do ekranu.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                updates.toInstall.collect { InstallUpdate.start(this@SettingsActivity, it) }
            }
        }
        if (savedInstanceState == null) app.scope.launch { app.engineStatus.load() }
        setContent {
            ClipBridgeTheme {
                val state by updates.state.collectAsStateWithLifecycle()
                val settings by app.settings.state.collectAsStateWithLifecycle()
                val engine by app.engineStatus.state.collectAsStateWithLifecycle()
                SettingsScreen(settings, engine, permissions(), state, BuildConfig.VERSION_NAME, actions)
            }
        }
    }
}
