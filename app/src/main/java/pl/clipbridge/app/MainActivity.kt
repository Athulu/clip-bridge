package pl.clipbridge.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
import pl.clipbridge.app.guide.GuideScreen
import pl.clipbridge.app.history.HistoryActions
import pl.clipbridge.app.history.HistoryScreen
import pl.clipbridge.app.history.HistoryViewModel
import pl.clipbridge.app.preview.PreviewActivity
import pl.clipbridge.app.settings.LocalizedActivity
import pl.clipbridge.app.settings.SettingsActivity
import pl.clipbridge.app.share.OpenDownload
import pl.clipbridge.app.share.SignalShare
import pl.clipbridge.app.share.signalInstalled
import pl.clipbridge.app.updates.UpdateDialog

class MainActivity : LocalizedActivity() {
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
            add = { model.add(it) },
            delete = { film -> deleting.start { delete(listOf(film.id)) } },
            clear = { files -> deleting.start { clear(files) } },
        )
    }

    private val deleting = DeleteFlow(this)

    private val app get() = application as ClipBridgeApp

    // Odmowa niczego nie blokuje: pobieranie działa, ale po cichu. Zgodę można dać później w Ustawieniach.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Wersje do testów i pomiarów mają inny identyfikator, więc wydanie by ich nie zaktualizowało.
        if (savedInstanceState == null && BuildConfig.BUILD_TYPE == "release") {
            app.scope.launch { app.updates.checkOnLaunch() }
        }
        // Instrukcja jest dla nowych użytkowników, a nie dla tych, którzy tylko zaktualizowali aplikację.
        if (wasUpdated() && !app.settings.state.value.welcomed) app.settings.change { it.copy(welcomed = true) }
        setContent {
            ClipBridgeTheme {
                val settings by app.settings.state.collectAsStateWithLifecycle()
                if (!settings.welcomed) {
                    GuideScreen(firstRun = true, onDone = ::finishWelcome)
                    return@ClipBridgeTheme
                }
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

    override fun onStart() {
        super.onStart()
        app.notifications.clearResults()
        // Użytkownik mógł usunąć film w galerii. Wersja do pomiarów ma wpisy bez plików.
        if (BuildConfig.BUILD_TYPE != "perf") app.scope.launch { app.removal.refreshMissing() }
    }

    override fun onStop() {
        // Wyniki, które przyszły przy otwartej Historii, też są już obejrzane.
        app.notifications.clearResults()
        super.onStop()
    }

    private fun wasUpdated(): Boolean = packageManager.getPackageInfo(packageName, 0).run { lastUpdateTime > firstInstallTime }

    private fun finishWelcome() {
        app.settings.change { it.copy(welcomed = true) }
        // Gdy zgoda już jest, system nic nie pokazuje.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))
}
