package pl.clipbridge.app.history

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import java.io.File

private const val EMPTY = "Udostępnij film z X, Instagrama, TikToka, YouTube lub Facebooka i wybierz Clip Bridge, a pojawi się tutaj i w galerii."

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
        openSettings = { pressed += "Ustawienia" },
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
        rule.onNodeWithText("Pobieranie").assertExists()
        rule.onNodeWithText("tiktok.com/@a/video/7").assertIsDisplayed()
        rule.onNodeWithText(text).assertIsDisplayed()
        val bars = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        bars.assertCountEquals(if (bar == null) 0 else 1)
        if (bar != null) rule.onNode(hasProgressBarRangeInfo(bar)).assertIsDisplayed()
        listOf("Anuluj", "Ponów", "Usuń").forEach {
            rule.onAllNodesWithText(it).assertCountEquals(if (it in buttons) 1 else 0)
        }
        rule.onAllNodesWithText("Historia pobranych").assertCountEquals(0)
    }

    @Test
    fun cardShowsEveryStatus() {
        show()
        val unknown = ProgressBarRangeInfo.Indeterminate
        assertStatus(current(DownloadStatus.QUEUED), "W kolejce", null, "Anuluj")
        assertStatus(current(DownloadStatus.DOWNLOADING, 0.45f), "Pobieranie 45%", ProgressBarRangeInfo(0.45f, 0f..1f), "Anuluj")
        assertStatus(current(DownloadStatus.PROCESSING), "Konwersja do MP4", unknown, "Anuluj")
        assertStatus(current(DownloadStatus.SAVING), "Zapisywanie", unknown)
        val failed = current(DownloadStatus.FAILED).copy(errorCode = ErrorCode.UNAVAILABLE, errorMessage = "Film został usunięty.")
        assertStatus(failed, "Nie udało się", null, "Ponów", "Usuń")
        rule.onNodeWithText("Film został usunięty.").assertIsDisplayed()
    }

    @Test
    fun buttonsConcernTheirCard() {
        show(current(DownloadStatus.DOWNLOADING), current(DownloadStatus.FAILED).copy(id = "nieudane"))
        listOf("Anuluj", "Ponów", "Usuń").forEach { rule.onNodeWithText(it).performClick() }
        assertEquals(listOf("Anuluj zadanie", "Ponów nieudane", "Usuń nieudane"), pressed)
    }

    /** Na karcie z krótkim tekstem przycisk stał kiedyś na środku. */
    @Test
    fun buttonsStayAtTheSameEdge() {
        fun rightEdge() = rule.onNodeWithText("Anuluj").getBoundsInRoot().right.value
        show(current(DownloadStatus.DOWNLOADING, 0.45f))
        val expected = rightEdge()
        history = History.of(listOf(current(DownloadStatus.QUEUED).copy(sourceUrl = "https://x.com/a")))
        rule.onNodeWithText("W kolejce").assertIsDisplayed()
        assertEquals(expected, rightEdge(), 1f)
    }

    @Test
    fun finishedCardShowsDetails() {
        show(finished(1), finished(2).copy(mediaType = MediaType.GIF, durationSec = null))
        rule.onNodeWithText("Historia pobranych").assertIsDisplayed()
        rule.onAllNodesWithText("Pobieranie").assertCountEquals(0)
        rule.onNode(
            hasText("TikTok") and hasText("example.com/video/1") and hasText("MP4 · ", substring = true) and
                hasText(" · 01:14", substring = true),
        ).assertIsDisplayed()
        rule.onNode(hasText("example.com/video/2") and hasText("GIF · ", substring = true)).assertIsDisplayed()
    }

    @Test
    fun pictureOpensFilmAndTheRestOfCardOpensPost() {
        show(finished(1), current(DownloadStatus.FAILED))
        rule.onNodeWithContentDescription("Odtwórz film").performClick()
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
        val picture = rule.onNodeWithContentDescription("Odtwórz film").getBoundsInRoot().top.value + 12
        val platform = rule.onNodeWithText("TikTok", useUnmergedTree = true).getBoundsInRoot().top.value
        assertEquals(picture, platform, 3f)
    }

    @Test
    fun finishedCardSendsItsFilm() {
        show(finished(1), current(DownloadStatus.DOWNLOADING))
        rule.onNodeWithText("Wyślij na Signal").performClick()
        assertEquals("Przycisk nie otwiera przy okazji posta", listOf("Wyślij film-1"), pressed)
        signalInstalled = false
        rule.onAllNodesWithText("Wyślij na Signal").assertCountEquals(0)
        rule.onNodeWithText("Udostępnij").performClick()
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
            val image = rule.onNodeWithContentDescription("Odtwórz film").captureToImage().asAndroidBitmap()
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
        chip("Wszystkie").assertIsSelected()
        chip("X").performClick().assertIsSelected()
        rule.onNodeWithText("example.com/video/2").assertIsDisplayed()
        rule.onNodeWithText("example.com/video/3").assertExists()
        rule.onAllNodesWithText("example.com/video/1").assertCountEquals(0)
        rule.onNodeWithText("W kolejce").assertIsDisplayed()

        // Ostatni film z X zniknął, więc wracają wszystkie, a filtr nie jest już potrzebny.
        history = History.of(listOf(finished(1)))
        rule.onNodeWithText("example.com/video/1").assertIsDisplayed()
        rule.onAllNodes(isSelectable()).assertCountEquals(0)
    }

    @Test
    fun settingsAreInTheTopBar() {
        show()
        rule.onNodeWithContentDescription("Ustawienia").performClick()
        assertEquals(listOf("Ustawienia"), pressed)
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
        rule.onNodeWithText("Pobieranie 45%").assertIsDisplayed()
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
        rule.onNodeWithText("W kolejce").assertIsDisplayed()
        rule.onNodeWithText("Pobieranie").assertIsDisplayed()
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
