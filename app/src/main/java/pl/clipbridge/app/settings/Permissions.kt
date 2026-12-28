package pl.clipbridge.app.settings

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import pl.clipbridge.app.background.TAG

data class Permissions(val notifications: Boolean, val background: Boolean) {
    companion object {
        fun of(context: Context) = Permissions(
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            background = !context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
        )
    }
}

/** Sprawdza ponownie po każdym powrocie z ustawień telefonu. */
@Composable
fun permissions(): Permissions {
    val context = LocalContext.current
    var permissions by remember { mutableStateOf(Permissions.of(context)) }
    LifecycleResumeEffect(context) {
        permissions = Permissions.of(context)
        onPauseOrDispose {}
    }
    return permissions
}

/** Ekrany ustawień telefonu dla tej aplikacji. */
object SystemSettings {
    fun notifications(context: Context) = context.open(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )

    /** Ograniczenie pracy w tle leży w szczegółach aplikacji, w części o baterii. */
    fun application(context: Context) = context.open(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
    )

    private fun Context.open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Brak ekranu ustawień telefonu", e)
        }
    }
}
