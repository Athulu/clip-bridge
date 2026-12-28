package pl.clipbridge.app

import android.Manifest
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import pl.clipbridge.app.settings.SettingsState

/** Aplikacja po pierwszym uruchomieniu, z domyślnymi ustawieniami. Bez zgody system zasłania ekran pytaniem. */
fun notificationPermission(): TestRule {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }
    return RuleChain.outerRule(permission).around(settings(SettingsState(welcomed = true)))
}

/** Na czas testu ustawia [state]. */
fun settings(state: SettingsState): TestRule = object : ExternalResource() {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ClipBridgeApp

    override fun before() = app.settings.change { state }

    override fun after() = app.settings.change { SettingsState(welcomed = true) }
}
