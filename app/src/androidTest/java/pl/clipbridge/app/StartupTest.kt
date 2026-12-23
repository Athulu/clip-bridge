package pl.clipbridge.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupTest {
    @get:Rule(order = 0)
    val permission = notificationPermission()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun startsAndShowsNameAndVersion() {
        rule.onNodeWithText("Clip Bridge").assertIsDisplayed()
        rule.onNodeWithText("Wersja ${BuildConfig.VERSION_NAME}").assertIsDisplayed()
    }

    @Test
    fun survivesRecreation() {
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Clip Bridge").assertIsDisplayed()
    }
}
