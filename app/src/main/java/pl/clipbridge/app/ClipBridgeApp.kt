package pl.clipbridge.app

import android.app.Application
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.YtDlpEngine

class ClipBridgeApp : Application() {
    /** Jeden silnik na całą aplikację, bo pilnuje on wspólnych plików yt-dlp. */
    val engine: DownloadEngine by lazy { YtDlpEngine(this) }
}
