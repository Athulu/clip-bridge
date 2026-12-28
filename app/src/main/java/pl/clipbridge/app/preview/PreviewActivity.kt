package pl.clipbridge.app.preview

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.ClipBridgeTheme
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.share.OpenDownload
import pl.clipbridge.app.share.SignalShare
import pl.clipbridge.app.share.signalInstalled

/** Podgląd jednego pobranego filmu. */
class PreviewActivity : ComponentActivity() {
    private var download by mutableStateOf<Download?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            download = intent.getStringExtra(ID)?.let { (application as ClipBridgeApp).downloads.get(it) }
            // Wpis mógł zniknąć, zanim system odtworzył ten ekran.
            if (download?.localPath == null) finish()
        }
        setContent {
            ClipBridgeTheme {
                val shown = download
                val video = shown?.localPath?.toUri()
                if (video != null) {
                    PreviewScreen(
                        download = shown,
                        video = video,
                        signalInstalled = signalInstalled(),
                        onBack = ::finish,
                        onSend = { SignalShare.send(this, video) },
                        onOpenLink = { OpenDownload.link(this, shown) },
                    )
                }
            }
        }
    }

    companion object {
        private const val ID = "id"

        fun intent(context: Context, id: String): Intent = Intent(context, PreviewActivity::class.java)
            .putExtra(ID, id)
            // Szybkie podwójne dotknięcie nie otwiera dwóch podglądów.
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
