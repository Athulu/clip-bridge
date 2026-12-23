package pl.clipbridge.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pl.clipbridge.app.downloads.ClipBridgeDatabase
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.YtDlpEngine

class ClipBridgeApp : Application() {
    /** Jeden silnik na całą aplikację, bo pilnuje on wspólnych plików yt-dlp. */
    val engine: DownloadEngine by lazy { YtDlpEngine(this) }

    val downloads: DownloadRepository by lazy {
        DownloadRepository(ClipBridgeDatabase.open(this), errorMessage = { getString(it.message) })
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        scope.launch { downloads.recover() }
    }
}
