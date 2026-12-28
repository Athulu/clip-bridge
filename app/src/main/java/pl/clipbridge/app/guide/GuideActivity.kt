package pl.clipbridge.app.guide

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import pl.clipbridge.app.ClipBridgeTheme
import pl.clipbridge.app.settings.LocalizedActivity

/** Instrukcja otwarta z Ustawień. Przy pierwszym uruchomieniu pokazuje ją główny ekran. */
class GuideActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClipBridgeTheme { GuideScreen(firstRun = false, onDone = ::finish) }
        }
    }
}
