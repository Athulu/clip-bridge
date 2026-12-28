package pl.clipbridge.app

import android.app.Application
import androidx.annotation.VisibleForTesting
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pl.clipbridge.app.background.AutoDeleteWorker
import pl.clipbridge.app.background.DownloadNotifications
import pl.clipbridge.app.background.DownloadQueue
import pl.clipbridge.app.background.DownloadWorker
import pl.clipbridge.app.background.Gallery
import pl.clipbridge.app.background.Removal
import pl.clipbridge.app.downloads.ClipBridgeDatabase
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.YtDlpEngine
import pl.clipbridge.app.settings.AppSettings
import pl.clipbridge.app.settings.EngineStatus
import pl.clipbridge.app.updates.AppUpdates
import pl.clipbridge.app.updates.SavedUpdateChoices

class ClipBridgeApp : Application() {
    /** Praca, która ma przetrwać zamknięcie ekranu. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { AppSettings(this) }

    private val ytDlp by lazy { YtDlpEngine(this) }

    /** Zastępczy silnik dla testów całej ścieżki. */
    @VisibleForTesting
    @Volatile
    internal var testEngine: DownloadEngine? = null

    /** Jeden silnik na całą aplikację, bo pilnuje on wspólnych plików yt-dlp. */
    val engine: DownloadEngine get() = testEngine ?: ytDlp

    @VisibleForTesting
    internal val database by lazy { ClipBridgeDatabase.open(this) }

    val downloads: DownloadRepository by lazy {
        DownloadRepository(database)
    }

    val notifications by lazy { DownloadNotifications(this) }

    val queue: DownloadQueue by lazy {
        DownloadQueue(
            repository = downloads,
            engine = { engine },
            gallery = Gallery(contentResolver),
            thumbnails = thumbnails,
            notifications = notifications,
            schedule = { DownloadWorker.schedule(this) },
        )
    }

    private val thumbnails by lazy { filesDir.resolve("thumbnails") }

    val removal by lazy { Removal(downloads, Gallery(contentResolver), thumbnails, notifications) }

    val engineStatus = EngineStatus { engine }

    val updates by lazy {
        AppUpdates(BuildConfig.VERSION_CODE, cacheDir.resolve("updates"), SavedUpdateChoices(this))
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { updates.cleanUp() }
        scope.launch {
            downloads.recover()
            // Zwykle przerwaną pracę wznawia system. To zabezpieczenie, gdyby zlecenie nie zdążyło powstać.
            if (downloads.queued().isNotEmpty()) DownloadWorker.schedule(this@ClipBridgeApp, ExistingWorkPolicy.KEEP)
            removal.sweepThumbnails()
            settings.state.value.autoDelete.ageMs?.let { removal.deleteExpired(it) }
        }
        scope.launch {
            // Pierwsza wartość to stan z poprzedniego uruchomienia. Zlecenia dla niej już są.
            settings.state.map { it.mobileData }.distinctUntilChanged().drop(1).collect {
                // Trwające pobrania wracają do kolejki i ruszają, gdy pozwoli na to sieć.
                if (downloads.observeActive().first().isNotEmpty()) DownloadWorker.schedule(this@ClipBridgeApp, ExistingWorkPolicy.REPLACE)
            }
        }
        scope.launch {
            settings.state.map { it.autoDelete }.distinctUntilChanged().collect {
                AutoDeleteWorker.schedule(this@ClipBridgeApp, it)
            }
        }
        scope.launch {
            notifications.follow(downloads.observeActive(), settings.state)
        }
    }
}
