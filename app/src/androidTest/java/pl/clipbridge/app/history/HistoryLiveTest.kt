package pl.clipbridge.app.history

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.ControlledEngine
import pl.clipbridge.app.MainActivity
import pl.clipbridge.app.background.DownloadWorker
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.eventually
import pl.clipbridge.app.notificationPermission

/** Prawdziwa aplikacja z otwartą Historią. Zastępczy jest tylko silnik. */
@RunWith(AndroidJUnit4::class)
class HistoryLiveTest {
    @get:Rule(order = 0)
    val permission = notificationPermission()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as ClipBridgeApp
    private val engine = ControlledEngine()

    @Before
    fun setUp() {
        clean()
        app.testEngine = engine
    }

    @After
    fun tearDown() {
        clean()
        app.testEngine = null
        engine.delete()
    }

    private suspend fun entries(): List<Download> = app.downloads.observeAll().first()

    private fun clean() = runBlocking {
        WorkManager.getInstance(app).cancelUniqueWork(DownloadWorker.UNIQUE_NAME).result.get()
        eventually("koniec pracy silnika") { true.takeIf { engine.active.isEmpty() } }
        entries().mapNotNull { it.localPath }.forEach { app.contentResolver.delete(it.toUri(), null, null) }
        app.database.clearAllTables()
        app.filesDir.resolve("thumbnails").deleteRecursively()
        Unit
    }

    private fun waitFor(text: String, count: Int = 1) =
        rule.waitUntil("$text x$count", 30_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().size == count }

    private fun add() = runBlocking { app.queue.add(LINK) }

    @Test
    fun progressIsLiveUntilFilmLandsInHistory() {
        add()
        waitFor("Downloading 45%")
        engine.progress(LINK, EngineProgress.Downloading(0.8f))
        waitFor("Downloading 80%")
        engine.progress(LINK, EngineProgress.Processing(null))
        waitFor("Converting to MP4")
        engine.finish(LINK)
        waitFor("Downloaded")
        waitFor("In progress", 0)
        rule.onNode(hasText("vm.tiktok.com/ZM1") and hasText("MP4 · ", substring = true)).assertExists()
    }

    @Test
    fun fileDeletedOutsideTheAppIsNoticedOnOpenScreen() {
        engine.finish(LINK)
        add()
        waitFor("Downloaded")
        val file = runBlocking { checkNotNull(entries().single().localPath).toUri() }
        app.contentResolver.delete(file, null, null)
        waitFor("File removed from the device")
        rule.onNodeWithText("Download again").performClick()
        waitFor("File removed from the device", 0)
        waitFor("Downloaded")
    }

    @Test
    fun cancelRemovesCardAndFiles() {
        add()
        waitFor("Downloading 45%")
        rule.onNodeWithText("Cancel").performClick()
        waitFor("vm.tiktok.com/ZM1", 0)
        runBlocking { eventually("zniknięcie wpisu") { true.takeIf { entries().isEmpty() } } }
        assertEquals(emptyList<String>(), engine.leftovers)
    }

    @Test
    fun failedTaskCanBeRetriedAndRemoved() {
        engine.fail(LINK, ErrorCode.UNAVAILABLE)
        add()
        waitFor("Failed")
        waitFor("This video was removed or is unavailable.")

        engine.reset(LINK)
        rule.onNodeWithText("Retry").performClick()
        waitFor("Downloading 45%")
        engine.fail(LINK, ErrorCode.GEO_BLOCKED)
        waitFor("This video is not available in your country.")

        rule.onNodeWithText("Remove").performClick()
        waitFor("vm.tiktok.com/ZM1", 0)
        runBlocking { eventually("zniknięcie wpisu") { true.takeIf { entries().isEmpty() } } }
    }

    private companion object {
        const val LINK = "https://vm.tiktok.com/ZM1"
    }
}
