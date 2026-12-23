package pl.clipbridge.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val model: TrialViewModel by viewModels {
        viewModelFactory { initializer { TrialViewModel((application as ClipBridgeApp).engine) } }
    }

    // Etap 7 zastąpi to ekranem pierwszego uruchomienia. Bez zgody pobieranie działa, ale po cichu.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Gdy zgoda już jest albo użytkownik odmówił na stałe, system nic nie pokazuje.
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            ClipBridgeTheme {
                TrialScreen(model, versionName = BuildConfig.VERSION_NAME)
            }
        }
    }
}
