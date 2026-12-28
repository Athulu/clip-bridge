package pl.clipbridge.app.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG

/** Przekazywanie filmu z galerii do Signala, a bez Signala do systemowego menu Udostępnij. */
object SignalShare {
    const val PACKAGE = "org.thoughtcrime.securesms"

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getApplicationInfo(PACKAGE, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Bez Signala ten sam przycisk otwiera zwykłe udostępnianie. */
    @StringRes
    fun label(signalInstalled: Boolean): Int = if (signalInstalled) R.string.action_send_to_signal else R.string.action_share

    /** Otwiera wybór czatu z gotowym filmem. Bez [flags] przycisk Wstecz wraca do ekranu, z którego film wysłano. */
    fun send(context: Context, video: Uri?, flags: Int = 0) {
        if (video == null || !videoExists(context.contentResolver, video)) {
            context.tell(R.string.send_file_missing)
            return
        }
        try {
            context.startActivity(intent(video, isInstalled(context)).addFlags(flags))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Brak aplikacji do wysłania filmu", e)
            context.tell(R.string.send_no_app)
        }
    }

    private fun Context.tell(@StringRes message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()

    /** Otwiera wysyłanie z powiadomienia. O Signalu decyduje dopiero po dotknięciu przycisku. */
    fun sendActivity(context: Context, video: Uri): Intent =
        Intent(context, SendActivity::class.java).setData(video).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun intent(video: Uri, signalInstalled: Boolean): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, video)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Prawo odczytu obejmuje tylko adresy z danych i ClipData.
        send.clipData = ClipData.newRawUri(null, video)
        return if (signalInstalled) send.setPackage(PACKAGE) else Intent.createChooser(send, null)
    }
}

/** Czy Signal jest zainstalowany. Sprawdza ponownie po każdym powrocie do aplikacji. */
@Composable
fun signalInstalled(): Boolean {
    val context = LocalContext.current
    var installed by remember { mutableStateOf(SignalShare.isInstalled(context)) }
    LifecycleStartEffect(context) {
        installed = SignalShare.isInstalled(context)
        onStopOrDispose {}
    }
    return installed
}
