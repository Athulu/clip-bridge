package pl.clipbridge.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val model: TrialViewModel by viewModels {
        viewModelFactory { initializer { TrialViewModel((application as ClipBridgeApp).engine) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClipBridgeTheme {
                TrialScreen(model, versionName = BuildConfig.VERSION_NAME)
            }
        }
    }
}
