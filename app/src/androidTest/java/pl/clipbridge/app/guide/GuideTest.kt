package pl.clipbridge.app.guide

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.MainActivity
import pl.clipbridge.app.notificationPermission

@RunWith(AndroidJUnit4::class)
class GuideTest {
    @get:Rule(order = 0)
    val permission = notificationPermission()

    @get:Rule(order = 1)
    val rule = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ClipBridgeApp

    private fun waitFor(text: String) = rule.waitUntil(text, 30_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    /** Od pierwszego kroku do ostatniego przycisku. */
    private fun goThrough() {
        listOf("Tap Share under a video", "Choose Share via", "Pick Clip Bridge").forEachIndexed { number, title ->
            waitFor(title)
            rule.waitUntil("krok ${number + 1}", 30_000) {
                rule.onAllNodes(hasContentDescription("Step ${number + 1} of 4")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithText("Next").performClick()
        }
        waitFor("Let's start")
        rule.onNodeWithText("Watch the notifications").assertIsDisplayed()
    }

    @Test
    fun firstRunShowsGuideOnce() {
        app.settings.change { it.copy(welcomed = false) }
        ActivityScenario.launch(MainActivity::class.java).use { screen ->
            goThrough()
            rule.onNodeWithText("Android will now ask", substring = true).assertExists()
            rule.onNodeWithText("Let's start").performClick()
            waitFor("Clip Bridge")
            assertEquals(true, app.settings.state.value.welcomed)
            screen.recreate()
            waitFor("Clip Bridge")
            rule.onAllNodesWithText("Next").assertCountEquals(0)
        }
    }

    @Test
    fun guideFromSettingsGoesBackAndCloses() {
        ActivityScenario.launch(GuideActivity::class.java).use { screen ->
            waitFor("Tap Share under a video")
            rule.onNodeWithText("Next").performClick()
            waitFor("Back")
            rule.onNodeWithText("Back").performClick()
            rule.waitUntil("powrót", 30_000) {
                rule.onAllNodes(hasContentDescription("Step 1 of 4")).fetchSemanticsNodes().isNotEmpty()
            }
            goThrough()
            rule.onAllNodesWithText("Android will now ask", substring = true).assertCountEquals(0)
            rule.onNodeWithText("Let's start").performClick()
            rule.waitUntil("zamknięcie", 30_000) { screen.state == Lifecycle.State.DESTROYED }
        }
    }
}
