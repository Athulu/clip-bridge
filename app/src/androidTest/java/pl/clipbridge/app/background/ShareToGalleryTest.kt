package pl.clipbridge.app.background

import android.app.Notification
import android.app.NotificationManager
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.service.notification.StatusBarNotification
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.ControlledEngine
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.eventually
import pl.clipbridge.app.notificationPermission
import java.io.File

/** Cała ścieżka w prawdziwej aplikacji: Udostępnij, WorkManager, baza, galeria i powiadomienia. Silnik jest zastępczy. */
@RunWith(AndroidJUnit4::class)
class ShareToGalleryTest {
    @get:Rule
    val permission = notificationPermission()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as ClipBridgeApp
    private val resolver = app.contentResolver
    private val system = app.getSystemService(NotificationManager::class.java)
    private val engine = ControlledEngine()

    @Before
    fun setUp() = runBlocking {
        clean()
        app.testEngine = engine
    }

    @After
    fun tearDown() = runBlocking {
        clean()
        app.testEngine = null
        engine.delete()
    }

    private suspend fun clean() {
        stopWork()
        app.downloads.recover()
        app.database.clearAllTables()
        files().forEach { resolver.delete(it, null, null) }
        File(app.filesDir, "thumbnails").deleteRecursively()
        system.cancelAll()
    }

    private suspend fun stopWork() {
        val work = WorkManager.getInstance(app)
        work.cancelUniqueWork(DownloadWorker.UNIQUE_NAME).result.get()
        // Przerwany przebieg kończy sprzątanie chwilę później.
        eventually("koniec pracy silnika") { true.takeIf { engine.active.isEmpty() } }
        eventually("koniec pracy w tle") {
            true.takeIf {
                val working = setOf(DownloadStatus.DOWNLOADING, DownloadStatus.PROCESSING, DownloadStatus.SAVING)
                app.downloads.observeActive().first().none { it.status in working }
            }
        }
    }

    /** Pliki aplikacji w albumie, razem z niedokończonymi. */
    @Suppress("DEPRECATION") // Następca działa od Androida 11, a testujemy też 10.
    private fun files(): List<Uri> {
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.query(
            MediaStore.setIncludePending(collection),
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(Gallery.FOLDER),
            null,
        )!!.use { cursor ->
            buildList { while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0))) }
        }
    }

    private fun share(text: String?) {
        app.startActivity(
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .setPackage(app.packageName)
                .putExtra(Intent.EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private suspend fun entry(url: String) = app.downloads.observeAll().first().firstOrNull { it.sourceUrl == url }

    private suspend fun waitFor(url: String, status: DownloadStatus): Download =
        eventually("$url w stanie $status") { entry(url)?.takeIf { it.status == status } }

    private suspend fun notification(id: String, kind: Int, matches: (StatusBarNotification) -> Boolean = { true }): Notification =
        eventually("powiadomienie $kind") {
            system.activeNotifications.firstOrNull { it.tag == id && it.id == kind && matches(it) }?.notification
        }

    private suspend fun noNotification(id: String, kind: Int) = eventually("brak powiadomienia $kind") {
        true.takeIf { system.activeNotifications.none { it.tag == id && it.id == kind } }
    }

    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.press(label: String) {
        val action = actions.orEmpty().firstOrNull { it.title == label }
        checkNotNull(action) { "Brak przycisku $label" }.actionIntent.send()
    }

    @Test
    fun sharedLinkEndsInGallery() = runBlocking {
        share("Zobacz ten film! $TIKTOK #fyp")
        val working = waitFor(TIKTOK, DownloadStatus.DOWNLOADING)
        val progress = notification(working.id, DownloadNotifications.PROGRESS_ID) { it.notification.title == "Pobieranie 45%" }
        assertEquals("Anuluj", progress.actions.single().title)
        eventually("powiadomienie usługi") {
            system.activeNotifications.firstOrNull { it.id == DownloadNotifications.WORKING_ID }
        }

        val before = System.currentTimeMillis()
        engine.finish(TIKTOK)
        val done = waitFor(TIKTOK, DownloadStatus.COMPLETED)
        val file = checkNotNull(done.localPath).toUri()
        assertEquals(listOf(file), files())
        resolver.query(
            file,
            arrayOf(
                MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
            ),
            null, null, null,
        )!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
            assertEquals("video/mp4", it.getString(1))
            assertEquals("ClipBridge", it.getString(2))
            assertEquals(done.fileSizeBytes, it.getLong(3))
        }
        assertDateTaken(file, before)
        val original = instrumentation.context.assets.open("clip.mp4").use { it.readBytes() }
        val saved = resolver.openInputStream(file)!!.use { it.readBytes() }
        assertEquals("Zmienia się tylko data", original.size, saved.size)
        assertEquals("miniatura", File(checkNotNull(done.thumbnailPath)).readText())
        // Folder roboczy znika tuż po ukończeniu zadania, więc baza bywa szybsza.
        eventually("zniknięcie plików roboczych") { true.takeIf { engine.leftovers.isEmpty() } }

        val result = notification(done.id, DownloadNotifications.RESULT_ID)
        assertEquals("Film jest w galerii", result.title)
        assertEquals("Emulator nie ma Signala", "Udostępnij", result.actions.single().title)
        noNotification(done.id, DownloadNotifications.PROGRESS_ID)
        eventually("koniec usługi") {
            true.takeIf { system.activeNotifications.none { it.id == DownloadNotifications.WORKING_ID } }
        }
        Unit
    }

    /** Galeria sortuje według tej daty, więc nowy film musi mieć dzisiejszą, a nie datę publikacji. */
    private suspend fun assertDateTaken(file: Uri, notBefore: Long) {
        val taken = eventually("data w galerii") {
            resolver.query(file, arrayOf(MediaStore.MediaColumns.DATE_TAKEN), null, null, null)!!.use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
        }
        assertTrue("Data filmu: $taken, zapis: $notBefore", taken >= notBefore - 2_000)
    }

    @Test
    fun cancelFromNotificationRemovesEverything() = runBlocking {
        share(TIKTOK)
        val id = waitFor(TIKTOK, DownloadStatus.DOWNLOADING).id
        notification(id, DownloadNotifications.PROGRESS_ID).press("Anuluj")
        eventually("zniknięcie wpisu") { true.takeIf { entry(TIKTOK) == null } }
        noNotification(id, DownloadNotifications.PROGRESS_ID)
        assertEquals(emptySet<String>(), engine.active)
        assertEquals(emptyList<String>(), engine.leftovers)
        assertEquals(emptyList<Uri>(), files())
        assertTrue(system.activeNotifications.none { it.id == DownloadNotifications.RESULT_ID })
    }

    @Test
    fun failureShowsReasonAndRetryWorks() = runBlocking {
        engine.fail(TIKTOK, ErrorCode.LOGIN_REQUIRED)
        share(TIKTOK)
        val id = waitFor(TIKTOK, DownloadStatus.FAILED).id
        val failure = notification(id, DownloadNotifications.RESULT_ID)
        assertEquals("Nie udało się pobrać filmu", failure.title)
        assertEquals(
            "Film wymaga zalogowania. Aplikacja pobiera tylko publiczne materiały.",
            failure.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertEquals(emptyList<Uri>(), files())

        engine.reset(TIKTOK)
        engine.finish(TIKTOK)
        failure.press("Ponów")
        assertEquals(id, waitFor(TIKTOK, DownloadStatus.COMPLETED).id)
        notification(id, DownloadNotifications.RESULT_ID) { it.notification.title == "Film jest w galerii" }
        assertEquals(1, files().size)
    }

    @Test
    fun runsTwoTasksAtOnceAndTakesLaterOnes() = runBlocking {
        share("$TIKTOK/1")
        waitFor("$TIKTOK/1", DownloadStatus.DOWNLOADING)
        share("$TIKTOK/2")
        waitFor("$TIKTOK/2", DownloadStatus.DOWNLOADING)
        share("$TIKTOK/3")
        val third = waitFor("$TIKTOK/3", DownloadStatus.QUEUED)
        assertEquals("W kolejce", notification(third.id, DownloadNotifications.PROGRESS_ID).title)
        delay(1_000)
        assertEquals(setOf("$TIKTOK/1", "$TIKTOK/2"), engine.active.toSet())

        engine.finish("$TIKTOK/2")
        waitFor("$TIKTOK/3", DownloadStatus.DOWNLOADING)
        engine.finish("$TIKTOK/1")
        engine.finish("$TIKTOK/3")
        (1..3).forEach { waitFor("$TIKTOK/$it", DownloadStatus.COMPLETED) }
        assertEquals(3, files().size)
        assertEquals("Każdy link pobrany raz", 3, engine.requests.size)
    }

    /** Pliki o tej samej nazwie nadpisywały się, gdy dwa filmy kończyły się w tej samej sekundzie. */
    @Test
    fun filesSavedInTheSameSecondDoNotReplaceEachOther() = runBlocking {
        val gallery = Gallery(resolver, now = { 1_798_000_000_000 })
        val clips = listOf("aaaaaaaa", "bbbbbbbb").map { it to File(app.cacheDir, "$it.mp4") }
        try {
            val saved = clips.map { (id, clip) ->
                instrumentation.context.assets.open("clip.mp4").use { input -> clip.outputStream().use(input::copyTo) }
                gallery.create(id, Platform.TIKTOK) to clip
            }
            saved.forEach { (target, clip) -> gallery.write(target, clip) }
            assertEquals(saved.map { it.first }.toSet(), files().toSet())
        } finally {
            clips.forEach { it.second.delete() }
        }
    }

    @Test
    fun cancelsTaskWaitingInQueue() = runBlocking {
        share("$TIKTOK/1")
        waitFor("$TIKTOK/1", DownloadStatus.DOWNLOADING)
        share("$TIKTOK/2")
        waitFor("$TIKTOK/2", DownloadStatus.DOWNLOADING)
        share("$TIKTOK/3")
        val id = waitFor("$TIKTOK/3", DownloadStatus.QUEUED).id
        notification(id, DownloadNotifications.PROGRESS_ID).press("Anuluj")
        eventually("zniknięcie wpisu") { true.takeIf { entry("$TIKTOK/3") == null } }
        engine.finish("$TIKTOK/1")
        engine.finish("$TIKTOK/2")
        waitFor("$TIKTOK/1", DownloadStatus.COMPLETED)
        waitFor("$TIKTOK/2", DownloadStatus.COMPLETED)
        assertFalse(engine.requests.contains("$TIKTOK/3"))
    }

    @Test
    fun workStoppedBySystemReturnsToQueueAndFinishesLater() = runBlocking {
        share(TIKTOK)
        waitFor(TIKTOK, DownloadStatus.DOWNLOADING)
        stopWork()
        assertEquals(DownloadStatus.QUEUED, entry(TIKTOK)?.status)
        assertEquals(emptyList<String>(), engine.leftovers)

        engine.finish(TIKTOK)
        DownloadWorker.schedule(app)
        waitFor(TIKTOK, DownloadStatus.COMPLETED)
        assertEquals(1, files().size)
    }

    @Test
    fun removesFileLeftByInterruptedSave() = runBlocking {
        val gallery = Gallery(resolver)
        val unfinished = gallery.create("przerwane", Platform.TIKTOK)
        assertEquals(listOf(unfinished), files())
        app.database.downloads().insert(
            Download("przerwane", TIKTOK, Platform.TIKTOK, createdAt = 1, localPath = unfinished.toString()),
        )
        engine.finish(TIKTOK)
        DownloadWorker.schedule(app)
        val done = waitFor(TIKTOK, DownloadStatus.COMPLETED)
        assertEquals(listOf(done.localPath), files().map { it.toString() })
        assertFalse(done.localPath == unfinished.toString())
    }

    @Test
    fun textWithoutLinkAddsNothing() = runBlocking {
        share("bez linku")
        share(null)
        delay(2_000)
        assertEquals(emptyList<Download>(), app.downloads.observeAll().first())
        val runs = WorkManager.getInstance(app).getWorkInfosForUniqueWork(DownloadWorker.UNIQUE_NAME).get()
        assertTrue(runs.all { it.state.isFinished })
    }

    @Test
    fun oldPublicationDateDoesNotHideNewFile() = runBlocking {
        val video = File(app.cacheDir, "stary.mp4")
        instrumentation.context.assets.open("clip.mp4").use { input -> video.outputStream().use(input::copyTo) }
        try {
            assertTrue(setMp4Date(video, 1_500_000_000_000))
            val before = System.currentTimeMillis()
            val gallery = Gallery(resolver)
            val target = gallery.create("stary", Platform.OTHER)
            gallery.write(target, video)
            assertDateTaken(target, before)
            assertTrue(gallery.delete(target))
            assertFalse("Drugie usunięcie nic nie robi", gallery.delete(target))
        } finally {
            video.delete()
        }
        Unit
    }

    private companion object {
        const val TIKTOK = "https://vm.tiktok.com/ZM1"
    }
}
