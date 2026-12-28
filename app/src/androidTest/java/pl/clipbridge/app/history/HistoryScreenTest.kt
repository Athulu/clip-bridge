package pl.clipbridge.app.history

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeTheme
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.MediaType

private const val EMPTY = "Share a video from X, Instagram, TikTok, YouTube or Facebook and choose Clip Bridge. It will appear here and in your gallery. " +
    "You can also tap the plus and paste a link."

/** Sam ekran, z podanymi wpisami. Drogę od Udostępnij do kart sprawdza [HistoryLiveTest]. */
@RunWith(AndroidJUnit4::class)
class HistoryScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var history by mutableStateOf<History?>(null)
    private var signalInstalled by mutableStateOf(true)
    private var dark by mutableStateOf(false)
    private val pressed = mutableListOf<String>()

    private val actions = HistoryActions(
        cancel = { pressed += "Anuluj ${it.id}" },
        retry = { pressed += "Ponów ${it.id}" },
        removeFailed = { pressed += "Usuń ${it.id}" },
        play = { pressed += "Film ${it.id}" },
        send = { pressed += "Wyślij ${it.id}" },
        openLink = { pressed += "Post ${it.id}" },
        openSettings = { pressed += "Settings" },
        add = { pressed += "Dodaj $it" },
        delete = { pressed += "Skasuj ${it.id}" },
        clear = { files -> pressed += "Wyczyść $files" },
    )

    private fun show(vararg downloads: Download) {
        history = History.of(downloads.toList())
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.DarkMode(dark)) {
                ClipBridgeTheme {
                    HistoryScreen(history, actions, signalInstalled)
                }
            }
        }
    }

    private fun current(status: DownloadStatus, progress: Float? = null) =
        Download("zadanie", "https://www.tiktok.com/@a/video/7?_r=1", Platform.TIKTOK, createdAt = 1, status = status, progress = progress)

    private fun finished(number: Int, platform: Platform = Platform.TIKTOK) = Download(
        id = "film-$number",
        sourceUrl = "https://www.example.com/video/$number",
        platform = platform,
        createdAt = 1_000L - number,
        status = DownloadStatus.COMPLETED,
        mediaType = MediaType.VIDEO_MP4,
        fileSizeBytes = 3_300_000,
        durationSec = 74,
        completedAt = 1_798_000_000_000,
    )

    private fun assertStatus(download: Download, text: String, bar: ProgressBarRangeInfo?, vararg buttons: String) {
        history = History.of(listOf(download))
        rule.onNodeWithText("In progress").assertExists()
        rule.onNodeWithText("tiktok.com/@a/video/7").assertIsDisplayed()
        rule.onNodeWithText(text).assertIsDisplayed()
        val bars = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        bars.assertCountEquals(if (bar == null) 0 else 1)
        if (bar != null) rule.onNode(hasProgressBarRangeInfo(bar)).assertIsDisplayed()
        listOf("Cancel", "Retry", "Remove").forEach {
            rule.onAllNodesWithText(it).assertCountEquals(if (it in buttons) 1 else 0)
        }
        rule.onAllNodesWithText("Downloaded").assertCountEquals(0)
    }

    @Test
    fun cardShowsEveryStatus() {
        show()
        val unknown = ProgressBarRangeInfo.Indeterminate
        assertStatus(current(DownloadStatus.QUEUED), "Queued", null, "Cancel")
        assertStatus(current(DownloadStatus.DOWNLOADING, 0.45f), "Downloading 45%", ProgressBarRangeInfo(0.45f, 0f..1f), "Cancel")
        assertStatus(current(DownloadStatus.PROCESSING), "Converting to MP4", unknown, "Cancel")
        assertStatus(current(DownloadStatus.SAVING), "Saving", unknown)
        val failed = current(DownloadStatus.FAILED).copy(errorCode = ErrorCode.UNAVAILABLE)
        assertStatus(failed, "Failed", null, "Retry", "Remove")
        rule.onNodeWithText("This video was removed or is unavailable.").assertIsDisplayed()
    }

    @Test
    fun buttonsConcernTheirCard() {
        show(current(DownloadStatus.DOWNLOADING), current(DownloadStatus.FAILED).copy(id = "nieudane"))
        listOf("Cancel", "Retry", "Remove").forEach { rule.onNodeWithText(it).performClick() }
        assertEquals(listOf("Anuluj zadanie", "Ponów nieudane", "Usuń nieudane"), pressed)
    }

    /** Na karcie z krótkim tekstem przycisk stał kiedyś na środku. */
    @Test
    fun buttonsStayAtTheSameEdge() {
        fun rightEdge() = rule.onNodeWithText("Cancel").getBoundsInRoot().right.value
        show(current(DownloadStatus.DOWNLOADING, 0.45f))
        val expected = rightEdge()
        history = History.of(listOf(current(DownloadStatus.QUEUED).copy(sourceUrl = "https://x.com/a")))
        rule.onNodeWithText("Queued").assertIsDisplayed()
        assertEquals(expected, rightEdge(), 1f)
    }

    @Test
    fun finishedCardShowsDetails() {
        show(finished(1), finished(2).copy(mediaType = MediaType.GIF, durationSec = null))
        rule.onNodeWithText("Downloaded").assertIsDisplayed()
        rule.onAllNodesWithText("In progress").assertCountEquals(0)
        rule.onNode(
            hasText("TikTok") and hasText("example.com/video/1") and hasText("MP4 · ", substring = true) and
                hasText(" · 01:14", substring = true),
        ).assertIsDisplayed()
        rule.onNode(hasText("example.com/video/2") and hasText("GIF · ", substring = true)).assertIsDisplayed()
    }

    @Test
    fun pictureOpensFilmAndTheRestOfCardOpensPost() {
        show(finished(1), current(DownloadStatus.FAILED))
        rule.onNodeWithContentDescription("Play video").performClick()
        assertEquals(listOf("Film film-1"), pressed)
        rule.onNodeWithText("example.com/video/1").performClick()
        // Liczy się cała prawa część, także przy samej krawędzi i obok przycisku.
        rule.onNodeWithText("example.com/video/1").performTouchInput { click(topRight + Offset(-5f, 5f)) }
        rule.onNodeWithText("example.com/video/1").performTouchInput { click(bottomLeft + Offset(5f, -5f)) }
        rule.onNodeWithText("tiktok.com/@a/video/7").performClick()
        assertEquals(listOf("Film film-1", "Post film-1", "Post film-1", "Post film-1", "Post zadanie"), pressed)
    }

    /** Obrazek był wyśrodkowany w karcie, więc ikona serwisu zaczynała się wyżej niż on. */
    @Test
    fun pictureStartsLevelWithPlatform() {
        show(finished(1))
        // Obrazek ma 12 dp marginesu, który też można dotknąć.
        val picture = rule.onNodeWithContentDescription("Play video").getBoundsInRoot().top.value + 12
        val platform = rule.onNodeWithText("TikTok", useUnmergedTree = true).getBoundsInRoot().top.value
        assertEquals(picture, platform, 3f)
    }

    @Test
    fun finishedCardSendsItsFilm() {
        show(finished(1), current(DownloadStatus.DOWNLOADING))
        rule.onNodeWithText("Send to Signal").performClick()
        assertEquals("Przycisk nie otwiera przy okazji posta", listOf("Wyślij film-1"), pressed)
        signalInstalled = false
        rule.onAllNodesWithText("Send to Signal").assertCountEquals(0)
        rule.onNodeWithText("Share").performClick()
        assertEquals(listOf("Wyślij film-1", "Wyślij film-1"), pressed)
    }

    @Test
    fun thumbnailIsShownAndReplacedAfterDownloadingAgain() {
        val file = File(rule.activity.cacheDir, "miniatura-test.jpg")
        fun paint(color: Int) = file.outputStream().use { out ->
            Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                .compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        fun count(matches: (Int) -> Boolean): Int {
            val image = rule.onNodeWithContentDescription("Play video").captureToImage().asAndroidBitmap()
            return (0 until image.height step 4).sumOf { y -> (0 until image.width step 4).count { x -> matches(image.getPixel(x, y)) } }
        }
        val red = { pixel: Int -> Color.red(pixel) > 200 && Color.green(pixel) < 60 && Color.blue(pixel) < 60 }
        val green = { pixel: Int -> Color.green(pixel) > 200 && Color.red(pixel) < 60 && Color.blue(pixel) < 60 }
        try {
            paint(Color.RED)
            show(finished(1).copy(thumbnailPath = file.path))
            rule.waitUntil(10_000) { count(red) > 100 }
            paint(Color.GREEN)
            history = History.of(listOf(finished(1).copy(thumbnailPath = file.path, completedAt = 1_798_000_060_000)))
            rule.waitUntil(10_000) { count(green) > 100 }
        } finally {
            file.delete()
        }
    }

    @Test
    fun filtersByPlatform() {
        show(
            current(DownloadStatus.QUEUED),
            finished(1), finished(2, Platform.X_TWITTER), finished(3, Platform.X_TWITTER),
        )
        fun chip(text: String) = rule.onNode(hasText(text) and isSelectable())
        chip("All").assertIsSelected()
        chip("X").performClick().assertIsSelected()
        rule.onNodeWithText("example.com/video/2").assertIsDisplayed()
        rule.onNodeWithText("example.com/video/3").assertExists()
        rule.onAllNodesWithText("example.com/video/1").assertCountEquals(0)
        rule.onNodeWithText("Queued").assertIsDisplayed()

        // Ostatni film z X zniknął, więc wracają wszystkie, a filtr nie jest już potrzebny.
        history = History.of(listOf(finished(1)))
        rule.onNodeWithText("example.com/video/1").assertIsDisplayed()
        rule.onAllNodes(isSelectable()).assertCountEquals(0)
    }

    @Test
    fun deletingAlwaysAsksFirst() {
        show(finished(1))
        rule.onNodeWithText("Delete").performClick()
        rule.onNodeWithText("Delete this video?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onAllNodesWithText("Delete this video?").assertCountEquals(0)

        // Przesunięta karta też tylko pyta, a po Anuluj stoi na swoim miejscu.
        rule.onNodeWithText("example.com/video/1").performTouchInput { swipeLeft() }
        rule.onNodeWithText("Delete this video?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("example.com/video/1").assertIsDisplayed()
        assertEquals(emptyList<String>(), pressed)

        rule.onNodeWithText("Delete").performClick()
        rule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf("Skasuj film-1"), pressed)
        rule.onAllNodesWithText("Delete this video?").assertCountEquals(0)
    }

    @Test
    fun missingFileCanBeDownloadedAgainOrRemoved() {
        show(finished(1).copy(fileMissing = true))
        rule.onNodeWithText("File removed from the device", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Share").assertCountEquals(0)
        rule.onAllNodes(hasContentDescription("Play video")).assertCountEquals(0)
        rule.onNodeWithText("Download again").performClick()
        rule.onNodeWithText("Remove").performClick()
        assertEquals("Bez pliku nie ma o co pytać", listOf("Ponów film-1", "Skasuj film-1"), pressed)
    }

    @Test
    fun clearingLetsKeepFiles() {
        show(finished(1))
        fun choose(answer: String) {
            rule.onNodeWithContentDescription("Clear all").performClick()
            rule.onNodeWithText(answer).performClick()
            rule.onAllNodesWithText("Clear all?").assertCountEquals(0)
        }
        choose("Cancel")
        choose("Delete history only")
        choose("Delete history and files")
        assertEquals(listOf("Wyczyść false", "Wyczyść true"), pressed)

        history = History.of(listOf(current(DownloadStatus.DOWNLOADING)))
        rule.onAllNodes(hasContentDescription("Clear all")).assertCountEquals(0)
    }

    @Test
    fun plusDownloadsPastedLink() {
        show()
        val field = hasSetTextAction()
        rule.onNodeWithContentDescription("Add a link").performClick()
        rule.onNodeWithText("Download").assertIsNotEnabled()
        rule.onNode(field).performTextInput("to nie link")
        rule.onNodeWithText("Download").performClick()
        rule.onNodeWithText("This is not a valid link.").assertIsDisplayed()

        val clipboard = InstrumentationRegistry.getInstrumentation().targetContext.getSystemService(ClipboardManager::class.java)
        rule.runOnUiThread { clipboard.setPrimaryClip(ClipData.newPlainText("link", "Zobacz: https://x.com/a/status/1")) }
        rule.onNodeWithText("Paste").performClick()
        rule.onNodeWithText("This is not a valid link.").assertDoesNotExist()
        rule.onNodeWithText("Download").performClick()
        rule.onAllNodes(field).assertCountEquals(0)
        assertEquals(listOf("Dodaj https://x.com/a/status/1"), pressed)

        rule.onNodeWithContentDescription("Add a link").performClick()
        rule.onNode(field).performTextInput("youtu.be/b")
        rule.onNode(field).performImeAction()
        assertEquals("Dodaj https://youtu.be/b", pressed.last())
        rule.onNodeWithContentDescription("Add a link").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(2, pressed.size)
    }

    @Test
    fun settingsAreInTheTopBar() {
        show()
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(listOf("Settings"), pressed)
    }

    @Test
    fun emptyListExplainsWhatToDo() {
        show()
        rule.onNodeWithText(EMPTY).assertIsDisplayed()
        history = null
        rule.onAllNodesWithText(EMPTY).assertCountEquals(0)
        history = History.of(listOf(finished(1)))
        rule.onAllNodesWithText(EMPTY).assertCountEquals(0)
    }

    @Test
    fun followsSystemColorMode() {
        show(current(DownloadStatus.DOWNLOADING, 0.45f), finished(1))
        fun background(): Float = rule.onRoot().captureToImage().asAndroidBitmap().let { Color.luminance(it.getPixel(4, it.height / 2)) }
        val light = background()
        dark = true
        rule.onNodeWithText("Downloading 45%").assertIsDisplayed()
        val night = background()
        assertTrue("Tło w trybie jasnym: $light, w ciemnym: $night", light > 0.8f && night < 0.05f)
    }

    /** Zadanie dodane, gdy lista jest na samej górze, musi się od razu pojawić, a nie schować nad ekranem. */
    @Test
    fun newTaskAppearsAtTheTop() {
        val old = (1..50).map { finished(it) }
        show(*old.toTypedArray())
        rule.onNodeWithText("example.com/video/1").assertIsDisplayed()
        history = History.of(listOf(current(DownloadStatus.QUEUED)) + old)
        rule.onNodeWithText("Queued").assertIsDisplayed()
        rule.onNodeWithText("In progress").assertIsDisplayed()
    }

    @Test
    fun longListCreatesOnlyVisibleCards() {
        show(*Array(500) { finished(it) })
        val list = rule.onNode(hasScrollToIndexAction())
        fun cards() = rule.onAllNodesWithText("example.com/video/", substring = true).fetchSemanticsNodes().size
        assertTrue(cards() in 1..30)
        list.performScrollToNode(hasText("example.com/video/499"))
        rule.onNodeWithText("example.com/video/499").assertIsDisplayed()
        assertTrue(cards() in 1..30)
    }
}
