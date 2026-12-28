package pl.clipbridge.app.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeTheme
import pl.clipbridge.app.engine.UpdateOutcome
import pl.clipbridge.app.updates.AppRelease
import pl.clipbridge.app.updates.InstallUpdate
import pl.clipbridge.app.updates.UpdateDialog
import pl.clipbridge.app.updates.UpdateState
import pl.clipbridge.app.updates.UpdateStep
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val release = AppRelease(31, "0.2.31", 80_000_000, "suma", "Lista nowości")
    private var state by mutableStateOf(UpdateState(automatic = true))
    private var settings by mutableStateOf(SettingsState())
    private var engine by mutableStateOf(EngineState())
    private var permissions by mutableStateOf(Permissions(notifications = true, background = true))
    private val pressed = mutableListOf<String>()

    private fun show() = rule.setContent {
        ClipBridgeTheme {
            SettingsScreen(
                settings, engine, permissions, state, "0.2.30",
                SettingsActions(
                    back = { pressed += "Back" },
                    setLanguage = { settings = settings.copy(language = it) },
                    setTheme = { settings = settings.copy(theme = it) },
                    setMobileData = { settings = settings.copy(mobileData = it) },
                    expired = { if (it == AutoDelete.DAY) 2 else 0 },
                    setAutoDelete = { settings = settings.copy(autoDelete = it) },
                    openGuide = { pressed += "Instrukcja" },
                    updateEngine = { pressed += "Silnik" },
                    openNotifications = { pressed += "Powiadomienia" },
                    openApplication = { pressed += "Aplikacja" },
                    setAutomatic = { state = state.copy(automatic = it) },
                    check = { pressed += "Sprawdź" },
                    update = { pressed += "Aktualizuj" },
                ),
            )
        }
    }

    @Test
    fun showsVersionAndAuthors() {
        show()
        rule.onNodeWithText("Version: 0.2.30").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Author: Nikodem Wójciak & Claude").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("Back"), pressed)
    }

    @Test
    fun choosesLanguageThemeAndNetwork() {
        show()
        fun option(text: String) = rule.onNode(isSelectable() and hasText(text)).performScrollTo()
        option("English").assertIsSelected()
        option("Polski").performClick().assertIsSelected()
        assertEquals(Language.POLISH, settings.language)
        option("Same as the phone").assertIsSelected()
        option("Dark").performClick().assertIsSelected()
        assertEquals(Theme.DARK, settings.theme)
        rule.onNode(isToggleable() and hasText("Use mobile data")).performScrollTo().assertIsOn().performClick().assertIsOff()
        rule.onNodeWithText("Show the guide").performScrollTo().performClick()
        assertEquals(listOf("Instrukcja"), pressed)
    }

    @Test
    fun autoDeleteAsksWhenFilmsWouldDisappearAtOnce() {
        show()
        fun option(text: String) = rule.onNode(isSelectable() and hasText(text)).performScrollTo()
        option("Off").assertIsSelected()
        option("After 7 days").performClick()
        rule.waitForIdle()
        assertEquals("Nic nie znika od razu", AutoDelete.WEEK, settings.autoDelete)

        option("After 24 hours").performClick()
        rule.onNodeWithText("2 videos are already older", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(AutoDelete.WEEK, settings.autoDelete)
        option("After 24 hours").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(AutoDelete.DAY, settings.autoDelete)
    }

    @Test
    fun showsEngineAndPermissions() {
        show()
        engine = EngineState(version = "2026.12.12", outcome = UpdateOutcome.UP_TO_DATE)
        rule.onNodeWithText("yt-dlp 2026.12.12").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("The engine is up to date.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Update now").performScrollTo().performClick()
        rule.onAllNodesWithText("Allowed", substring = true).assertCountEquals(2)
        permissions = Permissions(notifications = false, background = false)
        rule.onNodeWithText("Blocked.", substring = true).performScrollTo().performClick()
        rule.onNodeWithText("Restricted.", substring = true).performScrollTo().performClick()
        assertEquals(listOf("Silnik", "Powiadomienia", "Aplikacja"), pressed)
    }

    @Test
    fun automaticCheckCanBeSwitchedOff() {
        show()
        val switch = rule.onNode(isToggleable() and hasText("Check automatically")).performScrollTo()
        switch.assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun leadsFromCheckToUpdate() {
        show()
        rule.onNodeWithText("Check for updates").performScrollTo().performClick()
        state = state.copy(step = UpdateStep.UpToDate)
        rule.onNodeWithText("You have the latest version.").performScrollTo().assertIsDisplayed()
        state = state.copy(step = UpdateStep.CheckFailed)
        rule.onNodeWithText("Couldn't check for updates", substring = true).performScrollTo().assertIsDisplayed()

        state = state.copy(available = release, step = UpdateStep.Idle)
        rule.onNodeWithText("Version 0.2.31 is available").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Lista nowości").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Update").performScrollTo().performClick()
        assertEquals(listOf("Sprawdź", "Aktualizuj"), pressed)

        state = state.copy(step = UpdateStep.Downloading(0.45f))
        rule.onNodeWithText("Downloading 45%").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Update").assertCountEquals(0)
        state = state.copy(step = UpdateStep.DownloadFailed)
        rule.onNodeWithText("Couldn't download the update. Try again.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Update").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun questionHasTwoAnswers() {
        rule.setContent {
            ClipBridgeTheme { UpdateDialog(release, onUpdate = { pressed += "Tak" }, onDecline = { pressed += "Nie" }) }
        }
        rule.onNodeWithText("Version 0.2.31 is available").assertIsDisplayed()
        rule.onNodeWithText("Update").performClick()
        rule.onNodeWithText("Not now").performClick()
        assertEquals(listOf("Tak", "Nie"), pressed)
    }

    /** Samej instalacji nie da się tu przejść, ale system musi umieć otworzyć przekazany plik. */
    @Test
    fun installerCanOpenDownloadedFile() {
        val context = rule.activity
        val file = File(context.cacheDir, "updates/test.apk").apply { parentFile?.mkdirs(); writeText("plik") }
        try {
            val intent = InstallUpdate.intent(context, file)
            assertNotNull(intent.resolveActivity(context.packageManager))
            assertEquals("plik", context.contentResolver.openInputStream(intent.data!!)!!.use { it.readBytes().decodeToString() })
        } finally {
            file.delete()
        }
    }
}
