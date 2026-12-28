package pl.clipbridge.app.preview

import android.app.Instrumentation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.MainActivity
import pl.clipbridge.app.background.Gallery
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.MediaType
import pl.clipbridge.app.notificationPermission
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Prawdziwy film z galerii w prawdziwym odtwarzaczu. */
@RunWith(AndroidJUnit4::class)
class PreviewTest {
    @get:Rule(order = 0)
    val permission = notificationPermission()

    @get:Rule(order = 1)
    val rule = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as ClipBridgeApp
    private val gallery = Gallery(app.contentResolver)
    private val saved = mutableListOf<Uri>()
    private val opened = mutableListOf<Intent>()

    /** Zatrzymuje inne aplikacje, żeby nie zasłoniły następnych testów. */
    private val monitor = object : Instrumentation.ActivityMonitor() {
        override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
            if (intent.action != Intent.ACTION_CHOOSER && intent.action != Intent.ACTION_VIEW) return null
            synchronized(opened) { opened += intent }
            return Instrumentation.ActivityResult(0, null)
        }
    }

    @Before
    fun setUp() {
        app.database.clearAllTables()
        instrumentation.addMonitor(monitor)
    }

    @After
    fun tearDown() = runBlocking {
        instrumentation.removeMonitor(monitor)
        saved.forEach { gallery.delete(it) }
        app.database.clearAllTables()
    }

    private fun save(asset: String, type: MediaType, durationSec: Int): Download = runBlocking {
        val clip = File(app.cacheDir, "podglad-$asset")
        instrumentation.context.assets.open(asset).use { input -> clip.outputStream().use(input::copyTo) }
        val video = gallery.create("podglad", Platform.X_TWITTER)
        saved += video
        gallery.write(video, clip)
        clip.delete()
        Download(
            "film", POST, Platform.X_TWITTER,
            createdAt = 1, status = DownloadStatus.COMPLETED, mediaType = type, localPath = video.toString(), durationSec = durationSec,
        ).also { app.database.downloads().insert(it) }
    }

    private fun preview(download: Download): ActivityScenario<PreviewActivity> =
        ActivityScenario.launch(PreviewActivity.intent(app, download.id))

    private fun View.playerView(): PlayerView? = when (this) {
        is PlayerView -> this
        is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).playerView() }
        else -> null
    }

    /** Wykonuje [read] w głównym wątku, bo tylko z niego wolno pytać odtwarzacz. */
    private fun <T> ActivityScenario<PreviewActivity>.view(read: (PlayerView) -> T): T? {
        var result: T? = null
        onActivity { activity -> result = activity.window.decorView.playerView()?.let(read) }
        return result
    }

    private fun <T> ActivityScenario<PreviewActivity>.player(read: (Player) -> T): T? = view { it.player?.let(read) }

    // W testach Compose rysuje kolejne klatki tylko podczas czekania przez regułę.
    private fun waitUntil(what: String, condition: () -> Boolean) = rule.waitUntil(what, 30_000, condition)

    private fun ActivityScenario<PreviewActivity>.assertLoops() {
        val repeats = AtomicInteger()
        waitUntil("odtwarzacz") {
            player {
                it.addListener(object : Player.Listener {
                    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) repeats.incrementAndGet()
                    }
                })
                true
            } == true
        }
        waitUntil("obraz na ekranie") { player { it.isPlaying && it.videoSize.width > 0 } == true }
        waitUntil("dwa powtórzenia") { repeats.get() >= 2 }
        assertEquals("Po pierwszym razie ekran może zgasnąć", false, view { it.keepScreenOn })
    }

    @Test
    fun shortClipPlaysInLoop() {
        preview(save("clip.mp4", MediaType.VIDEO_MP4, 3)).use { it.assertLoops() }
    }

    @Test
    fun gifPlaysInLoop() {
        preview(save("gif.mp4", MediaType.GIF, 2)).use { it.assertLoops() }
    }

    @Test
    fun longFilmPlaysOnce() {
        // Plik jest krótki, ale o zapętlaniu decyduje czas trwania z bazy.
        preview(save("clip.mp4", MediaType.VIDEO_MP4, 61)).use { screen ->
            waitUntil("odtwarzanie z włączonym ekranem") { screen.view { it.player?.isPlaying == true && it.keepScreenOn } == true }
            waitUntil("koniec filmu") { screen.player { it.playbackState == Player.STATE_ENDED } == true }
            assertEquals(false, screen.view { it.keepScreenOn })
        }
    }

    @Test
    fun keepsPlaceWhenHiddenAndRotated() {
        preview(save("clip.mp4", MediaType.VIDEO_MP4, 3)).use { screen ->
            waitUntil("odtwarzanie") { screen.player { it.isPlaying } == true }
            screen.player {
                it.pause()
                it.seekTo(1_500)
            }
            var before: Player? = null
            screen.player { before = it }
            screen.moveToState(Lifecycle.State.CREATED)
            screen.moveToState(Lifecycle.State.RESUMED)
            waitUntil("nowy odtwarzacz") { screen.player { it !== before } == true }
            assertEquals(1_500L, screen.player { it.currentPosition })

            // Prawdziwy obrót, bo w poziomie ekran ma inny układ.
            listOf(
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE to Configuration.ORIENTATION_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT to Configuration.ORIENTATION_PORTRAIT,
            ).forEach { (request, orientation) ->
                screen.onActivity { it.requestedOrientation = request }
                waitUntil("odtwarzacz po obrocie") {
                    screen.view { it.player != null && it.resources.configuration.orientation == orientation } == true
                }
                assertEquals(1_500L, screen.player { it.currentPosition })
            }
            assertEquals("Zatrzymany film nie rusza sam", false, screen.player { it.playWhenReady })
        }
    }

    @Test
    fun missingFileIsExplained() {
        val download = save("clip.mp4", MediaType.VIDEO_MP4, 3)
        runBlocking { assertTrue(gallery.delete(saved.single())) }
        preview(download).use { screen ->
            waitUntil("komunikat") {
                screen.view {
                    it.findViewById<TextView>(androidx.media3.ui.R.id.exo_error_message).run { text.toString().takeIf { isShown } }
                } == "This video is no longer in the gallery."
            }
            rule.onNodeWithText("Share").performClick()
            instrumentation.waitForIdleSync()
            assertEquals("Skasowanego filmu nie ma czego wysyłać", emptyList<Intent>(), opened)
        }
    }

    @Test
    fun deletingFromPreviewRemovesFileAndClosesScreen() {
        val download = save("clip.mp4", MediaType.VIDEO_MP4, 3)
        preview(download).use { screen ->
            rule.waitUntil("przycisk", 30_000) { rule.onAllNodesWithText("Delete").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Delete").performClick()
            rule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
            waitUntil("zamknięcie") { screen.state == Lifecycle.State.DESTROYED }
        }
        runBlocking { assertEquals(setOf(saved.single()), gallery.missing(saved)) }
    }

    @Test
    fun removedEntryClosesPreview() {
        ActivityScenario.launch<PreviewActivity>(PreviewActivity.intent(app, "nie ma")).use { screen ->
            waitUntil("zamknięcie") { screen.state == Lifecycle.State.DESTROYED }
        }
    }

    private fun assertSends(video: Uri) {
        waitUntil("menu Udostępnij") { synchronized(opened) { opened.isNotEmpty() } }
        val chooser = opened.single()
        assertEquals("Emulator nie ma Signala", Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Wstecz ma wracać do aplikacji", 0, chooser.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        val send = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(video, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
    }

    @Test
    fun previewSendsFilmAndOpensPost() {
        val download = save("clip.mp4", MediaType.VIDEO_MP4, 3)
        preview(download).use { screen ->
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Share").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Share").performClick()
            assertSends(saved.single())
            opened.clear()

            rule.onNodeWithText("Open original link").performClick()
            waitUntil("post") { synchronized(opened) { opened.isNotEmpty() } }
            assertEquals(POST, opened.first().dataString)

            rule.onNodeWithContentDescription("Back").performClick()
            waitUntil("zamknięcie") { screen.state == Lifecycle.State.DESTROYED }
        }
    }

    @Test
    fun historyCardOpensPreviewAndSends() {
        save("clip.mp4", MediaType.VIDEO_MP4, 3)
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Share").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Share").performClick()
            assertSends(saved.single())

            rule.onNodeWithContentDescription("Play video").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Open original link").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Back").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Open original link").fetchSemanticsNodes().isEmpty() }
            rule.onNodeWithContentDescription("Play video").assertExists()
        }
    }

    private companion object {
        const val POST = "https://x.com/a/status/1"
    }
}
