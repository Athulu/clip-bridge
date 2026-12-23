package pl.clipbridge.app.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** Przekazywanie filmu z galerii do Signala, a bez Signala do systemowego menu Udostępnij. */
object SignalShare {
    const val PACKAGE = "org.thoughtcrime.securesms"

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getApplicationInfo(PACKAGE, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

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
        val target = if (signalInstalled) send.setPackage(PACKAGE) else Intent.createChooser(send, null)
        return target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
