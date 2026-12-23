package pl.clipbridge.app

import android.Manifest
import android.os.Build
import androidx.test.rule.GrantPermissionRule

/** Bez tej zgody system zasłania ekran pytaniem i nie pokazuje powiadomień. */
fun notificationPermission(): GrantPermissionRule =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }
