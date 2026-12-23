package pl.clipbridge.app.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import pl.clipbridge.app.ClipBridgeApp

/** Przyciski Anuluj i Ponów w powiadomieniach. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart ?: return
        val app = context.applicationContext as ClipBridgeApp
        val pending = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    CANCEL -> app.queue.cancel(id)
                    RETRY -> app.queue.retry(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val CANCEL = "pl.clipbridge.app.CANCEL"
        const val RETRY = "pl.clipbridge.app.RETRY"
    }
}
