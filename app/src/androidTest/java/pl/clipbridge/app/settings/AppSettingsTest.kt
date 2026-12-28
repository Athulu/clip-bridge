package pl.clipbridge.app.settings

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.MainActivity
import pl.clipbridge.app.R
import pl.clipbridge.app.background.AutoDeleteWorker
import pl.clipbridge.app.background.DownloadWorker
import pl.clipbridge.app.eventually
import pl.clipbridge.app.formatMoment
import pl.clipbridge.app.guide.GuideActivity
import pl.clipbridge.app.notificationPermission

@RunWith(AndroidJUnit4::class)
class AppSettingsTest {
    @get:Rule(order = 0)
    val permission = notificationPermission()

    @get:Rule(order = 1)
    val rule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as ClipBridgeApp

    // Przy tworzeniu ekranu od nowa i otwieraniu następnego przez chwilę nie ma na wierzchu żadnego.
    private fun waitFor(text: String) = rule.waitUntil(text, 30_000) {
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }

    @Test
    fun choicesSurviveClosingTheApp() {
        val name = "test-ustawienia"
        context.deleteSharedPreferences(name)
        try {
            assertEquals("Domyślnie po angielsku i w motywie telefonu", SettingsState(Language.ENGLISH, Theme.SYSTEM, AutoDelete.OFF, true, false), AppSettings(context, name).state.value)
            val chosen = SettingsState(Language.POLISH, Theme.DARK, AutoDelete.WEEK, mobileData = false, welcomed = true)
            AppSettings(context, name).change { chosen }
            assertEquals(chosen, AppSettings(context, name).state.value)
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test
    fun languageChangesScreensMessagesAndDates() {
        val fontScale = context.resources.configuration.fontScale
        ActivityScenario.launch(SettingsActivity::class.java).use { screen ->
            waitFor("Language")
            rule.onNode(isSelectable() and hasText("Polski")).performScrollTo().performClick()
            waitFor("Język")
            screen.onActivity { assertEquals("Wielkość czcionki zostaje z telefonu", fontScale, it.resources.configuration.fontScale) }
        }
        ActivityScenario.launch(MainActivity::class.java).use { waitFor("Udostępnij film") }
        assertEquals("Nie udało się pobrać filmu", context.localized().getString(R.string.notification_failed))
        assertEquals("28 gru", formatMoment(context.localized(), 1_798_459_200_000).take(6))

        app.settings.change { it.copy(language = Language.ENGLISH) }
        assertEquals("The video could not be downloaded", context.localized().getString(R.string.notification_failed))
        ActivityScenario.launch(MainActivity::class.java).use { waitFor("Share a video") }
    }

    @Test
    fun themeChangesScreens() {
        fun Context.night() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val phone = context.night()
        listOf(
            "Dark" to Configuration.UI_MODE_NIGHT_YES,
            "Light" to Configuration.UI_MODE_NIGHT_NO,
            "Same as the phone" to phone,
        ).forEach { (choice, night) ->
            ActivityScenario.launch(SettingsActivity::class.java).use { screen ->
                waitFor("Appearance")
                rule.onNode(isSelectable() and hasText(choice)).performScrollTo().performClick()
                rule.waitUntil(choice, 30_000) {
                    var shown = -1
                    screen.onActivity { shown = it.night() }
                    shown == night
                }
            }
            // Ekran otwarty później też ma ten motyw. Test otwiera go po zamknięciu poprzedniego, bo inaczej by go zniszczył.
            ActivityScenario.launch(GuideActivity::class.java).use { screen ->
                screen.onActivity { assertEquals(choice, night, it.night()) }
            }
        }
        assertEquals("Reszta telefonu bez zmian", phone, context.night())
    }

    @Test
    fun networkChoiceReachesTheSystem() = runBlocking {
        val work = WorkManager.getInstance(app)
        suspend fun network(): NetworkType {
            work.cancelUniqueWork(DownloadWorker.UNIQUE_NAME).result.get()
            DownloadWorker.schedule(app)
            return eventually("zlecenie") { work.getWorkInfosForUniqueWork(DownloadWorker.UNIQUE_NAME).get().lastOrNull() }
                .constraints.requiredNetworkType
        }
        assertEquals(NetworkType.CONNECTED, network())
        app.settings.change { it.copy(mobileData = false) }
        assertEquals(NetworkType.UNMETERED, network())
        work.cancelUniqueWork(DownloadWorker.UNIQUE_NAME).result.get()
        Unit
    }

    @Test
    fun automaticDeletionRunsOnlyWhenChosen() = runBlocking {
        val work = WorkManager.getInstance(app)
        suspend fun waitForWork(planned: Boolean) = eventually("zlecenie: $planned") {
            val states = work.getWorkInfosForUniqueWork(AutoDeleteWorker.UNIQUE_NAME).get().map { it.state }
            true.takeIf { states.any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.RUNNING } == planned }
        }
        app.settings.change { it.copy(autoDelete = AutoDelete.DAY) }
        waitForWork(true)
        app.settings.change { it.copy(autoDelete = AutoDelete.OFF) }
        waitForWork(false)
        Unit
    }
}
