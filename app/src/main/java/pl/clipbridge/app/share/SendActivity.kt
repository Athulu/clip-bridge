package pl.clipbridge.app.share

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Otwiera wybór czatu w Signalu z gotowym filmem. Nie ma własnego okna. */
class SendActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SignalShare.send(this, intent.data, Intent.FLAG_ACTIVITY_NEW_TASK)
        finish()
    }
}
