package pl.clipbridge.app.updates

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import pl.clipbridge.app.R
import pl.clipbridge.app.background.TAG
import java.io.File

/** Otwiera systemowy instalator. Za pierwszym razem system sam prosi o zgodę na instalowanie z tej aplikacji. */
object InstallUpdate {
    fun start(context: Context, apk: File) {
        try {
            context.startActivity(intent(context, apk))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Brak instalatora", e)
            Toast.makeText(context.applicationContext, R.string.update_no_installer, Toast.LENGTH_LONG).show()
        }
    }

    internal fun intent(context: Context, apk: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
            "application/vnd.android.package-archive",
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
