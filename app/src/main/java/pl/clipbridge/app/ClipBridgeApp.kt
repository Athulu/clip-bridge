package pl.clipbridge.app

import android.app.Application
import androidx.annotation.VisibleForTesting
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pl.clipbridge.app.background.DownloadNotifications
import pl.clipbridge.app.background.DownloadQueue
import pl.clipbridge.app.background.DownloadWorker
import pl.clipbridge.app.background.Gallery
import pl.clipbridge.app.downloads.ClipBridgeDatabase
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.YtDlpEngine
import pl.clipbridge.app.updates.AppUpdates
import pl.clipbridge.app.updates.SavedUpdateChoices

class ClipBridgeApp : Application() {
    /** Praca, która ma przetrwać zamknięcie ekranu. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
        DownloadRepository(database, errorMessage = { getString(it.message) })
    }

    val notifications by lazy { DownloadNotifications(this) }

    val queue: DownloadQueue by lazy {
        DownloadQueue(
            repository = downloads,
            engine = { engine },
            gallery = Gallery(contentResolver),
            thumbnails = filesDir.resolve("thumbnails"),
            notifications = notifications,
            schedule = { DownloadWorker.schedule(this) },
        )
    }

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
            notifications.follow(downloads.observeActive())
        }
    }
}
