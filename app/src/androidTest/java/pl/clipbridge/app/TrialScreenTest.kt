package pl.clipbridge.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.engine.DownloadEngine
import pl.clipbridge.app.engine.DownloadException
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.MediaType
import pl.clipbridge.app.engine.UpdateOutcome
import java.io.File

/** Zastępczy silnik: test sam decyduje, kiedy i czym kończy się pobieranie. */
private class FakeEngine : DownloadEngine {
    val outcome = CompletableDeferred<DownloadResult>()
    var requested: String? = null
    var cancelled = false

    override suspend fun download(url: String, onProgress: (EngineProgress) -> Unit): DownloadResult {
        requested = url
        onProgress(EngineProgress.Downloading(0.45f))
        try {
            return outcome.await()
        } finally {
            cancelled = !outcome.isCompleted
        }
    }

    override suspend fun update() = UpdateOutcome.UP_TO_DATE
    override suspend fun version() = "2026.12.12"
}

@RunWith(AndroidJUnit4::class)
class TrialScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val engine = FakeEngine()

    @Before
    fun setUp() {
        val model = TrialViewModel(engine)
        rule.setContent { ClipBridgeTheme { TrialScreen(model, versionName = "0.1.1") } }
    }

    private fun start() {
        rule.onNodeWithText("Pobierz").assertIsNotEnabled()
        rule.onNodeWithText("Link do filmu").performTextInput("https://example.com/1")
        rule.onNodeWithText("Pobierz").performClick()
        rule.onNodeWithText("Pobieranie 45%").assertIsDisplayed()
        assertEquals("https://example.com/1", engine.requested)
    }

    @Test
    fun showsProgressAndResult() {
        start()
        engine.outcome.complete(
            DownloadResult(File("/brak/clip.mp4"), null, MediaType.GIF, 1_500_000, 7, 720, 1280, hasAudio = false, converted = false),
        )
        rule.onNodeWithText("Gotowe: GIF, 720x1280, 7 s", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Pobierz").assertIsDisplayed()
    }

    @Test
    fun showsErrorCode() {
        start()
        engine.outcome.completeExceptionally(DownloadException(ErrorCode.LOGIN_REQUIRED))
        rule.onNodeWithText("Nie udało się: LOGIN_REQUIRED").assertIsDisplayed()
    }

    @Test
    fun cancels() {
        start()
        rule.onNodeWithText("Anuluj").performClick()
        rule.onNodeWithText("Pobierz").assertIsDisplayed()
        assertTrue(engine.cancelled)
    }

    @Test
    fun showsEngineVersionAndUpdates() {
        rule.onNodeWithText("Silnik yt-dlp: 2026.12.12").assertIsDisplayed()
        rule.onNodeWithText("Aktualizuj silnik").performClick()
        rule.onNodeWithText("Silnik jest aktualny.").assertIsDisplayed()
    }
}
