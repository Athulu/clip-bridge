package pl.clipbridge.app.share

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.launch
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.findLink
import pl.clipbridge.app.settings.toast

/** Przyjmuje link z menu Udostępnij i od razu znika. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ClipBridgeApp
        val text = if (intent.action == Intent.ACTION_SEND) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() else null
        val link = text?.let(::findLink)
        // Zadanie dodaje aplikacja, bo ta aktywność kończy się, zanim baza odpowie.
        if (link != null) app.scope.launch { app.queue.add(link) }
        toast(if (link != null) R.string.share_added else R.string.share_no_link, Toast.LENGTH_SHORT)
        finish()
    }
}
