package pl.clipbridge.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import pl.clipbridge.app.history.HistoryActions
import pl.clipbridge.app.history.HistoryScreen
import pl.clipbridge.app.history.HistoryViewModel
import pl.clipbridge.app.preview.PreviewActivity
import pl.clipbridge.app.settings.SettingsActivity
import pl.clipbridge.app.share.OpenDownload
import pl.clipbridge.app.share.SignalShare
import pl.clipbridge.app.share.signalInstalled
import pl.clipbridge.app.updates.UpdateDialog

class MainActivity : ComponentActivity() {
    private val model: HistoryViewModel by viewModels {
        val app = application as ClipBridgeApp
        viewModelFactory { initializer { HistoryViewModel(app.downloads, app.queue, app.scope) } }
    }

    private val actions by lazy {
        HistoryActions(
            cancel = { model.cancel(it.id) },
            retry = { model.retry(it.id) },
            removeFailed = { model.removeFailed(it.id) },
            play = { startActivity(PreviewActivity.intent(this, it.id)) },
            send = { SignalShare.send(this, it.localPath?.toUri()) },
            openLink = { OpenDownload.link(this, it) },
            openSettings = ::openSettings,
        )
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
        val app = application as ClipBridgeApp
        // Wersje do testów i pomiarów mają inny identyfikator, więc wydanie by ich nie zaktualizowało.
        if (savedInstanceState == null && BuildConfig.BUILD_TYPE == "release") {
            app.scope.launch { app.updates.checkOnLaunch() }
        }
        setContent {
            ClipBridgeTheme {
                val history by model.history.collectAsStateWithLifecycle()
                HistoryScreen(history, actions, signalInstalled())

                val updates by app.updates.state.collectAsStateWithLifecycle()
                val release = updates.available
                if (updates.asking && release != null) {
                    UpdateDialog(
                        release,
                        onUpdate = {
                            app.scope.launch { app.updates.download() }
                            // Tam widać postęp i stamtąd otwiera się instalator.
                            openSettings()
                        },
                        onDecline = app.updates::decline,
                    )
                }
            }
        }
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))
}
