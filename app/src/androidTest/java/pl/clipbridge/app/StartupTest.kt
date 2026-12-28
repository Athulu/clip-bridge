package pl.clipbridge.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
    fun startsWithNameAndHistory() {
        rule.onNodeWithText("Clip Bridge").assertIsDisplayed()
        // Baza odpowiada chwilę po starcie. Inne testy sprzątają po sobie, więc Historia jest pusta.
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Udostępnij film", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun survivesRecreation() {
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Clip Bridge").assertIsDisplayed()
    }
}
