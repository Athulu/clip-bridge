package pl.clipbridge.app.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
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
    private val pressed = mutableListOf<String>()

    private fun show() = rule.setContent {
        ClipBridgeTheme {
            SettingsScreen(
                state, "0.2.30",
                SettingsActions(
                    back = { pressed += "Wróć" },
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
        rule.onNodeWithText("Wersja: 0.2.30").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Author: Nikodem Wójciak & Claude").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Wróć").performClick()
        assertEquals(listOf("Wróć"), pressed)
    }

    @Test
    fun automaticCheckCanBeSwitchedOff() {
        show()
        rule.onNode(isToggleable()).assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun leadsFromCheckToUpdate() {
        show()
        rule.onNodeWithText("Sprawdź aktualizacje").performClick()
        state = state.copy(step = UpdateStep.UpToDate)
        rule.onNodeWithText("Masz najnowszą wersję.").assertIsDisplayed()
        state = state.copy(step = UpdateStep.CheckFailed)
        rule.onNodeWithText("Nie udało się sprawdzić aktualizacji", substring = true).assertIsDisplayed()

        state = state.copy(available = release, step = UpdateStep.Idle)
        rule.onNodeWithText("Dostępna wersja 0.2.31").assertIsDisplayed()
        rule.onNodeWithText("Lista nowości").assertIsDisplayed()
        rule.onNodeWithText("Aktualizuj").performClick()
        assertEquals(listOf("Sprawdź", "Aktualizuj"), pressed)

        state = state.copy(step = UpdateStep.Downloading(0.45f))
        rule.onNodeWithText("Pobieranie 45%").assertIsDisplayed()
        rule.onAllNodesWithText("Aktualizuj").assertCountEquals(0)
        state = state.copy(step = UpdateStep.DownloadFailed)
        rule.onNodeWithText("Nie udało się pobrać aktualizacji. Spróbuj ponownie.").assertIsDisplayed()
        rule.onNodeWithText("Aktualizuj").assertIsDisplayed()
    }

    @Test
    fun questionHasTwoAnswers() {
        rule.setContent {
            ClipBridgeTheme { UpdateDialog(release, onUpdate = { pressed += "Tak" }, onDecline = { pressed += "Nie" }) }
        }
        rule.onNodeWithText("Dostępna wersja 0.2.31").assertIsDisplayed()
        rule.onNodeWithText("Aktualizuj").performClick()
        rule.onNodeWithText("Nie teraz").performClick()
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
