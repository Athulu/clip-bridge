package pl.clipbridge.app.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import pl.clipbridge.app.updates.InstallUpdate

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ClipBridgeApp
        val updates = app.updates
        val actions = SettingsActions(
            back = ::finish,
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
        setContent {
            ClipBridgeTheme {
                val state by updates.state.collectAsStateWithLifecycle()
                SettingsScreen(state, BuildConfig.VERSION_NAME, actions)
            }
        }
    }
}
