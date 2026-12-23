package pl.clipbridge.app.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG
import java.io.IOException

/** Otwiera wybór czatu w Signalu z gotowym filmem. Nie ma własnego okna. */
class SendActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val video = intent.data
        if (video == null || !exists(video)) {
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

    private fun exists(video: Uri): Boolean = try {
        contentResolver.openFileDescriptor(video, "r")?.use { true } ?: false
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun tell(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}
