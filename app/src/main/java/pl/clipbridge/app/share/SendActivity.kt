package pl.clipbridge.app.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG

/** Otwiera wybór czatu w Signalu z gotowym filmem. Nie ma własnego okna. */
class SendActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val video = intent.data
        if (video == null || !videoExists(contentResolver, video)) {
            tell(R.string.send_file_missing)
        } else {
            try {
                startActivity(SignalShare.intent(video, SignalShare.isInstalled(this)))
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "Brak aplikacji do wysłania filmu", e)
                tell(R.string.send_no_app)
            }
        }
        finish()
    }

    private fun tell(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}
