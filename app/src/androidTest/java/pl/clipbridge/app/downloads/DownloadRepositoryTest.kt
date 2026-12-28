package pl.clipbridge.app.downloads

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.engine.DownloadResult
import pl.clipbridge.app.engine.EngineProgress
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.MediaType
import pl.clipbridge.app.message
import pl.clipbridge.app.settings.Language
import java.io.File

/** Prawdziwa baza w pliku. Ponowne otwarcie udaje zamknięcie i start aplikacji. */
@RunWith(AndroidJUnit4::class)
class DownloadRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var time = 1_000L
    private lateinit var database: ClipBridgeDatabase
    private lateinit var repository: DownloadRepository

    private val result = DownloadResult(
        File("/brak/clip.mp4"), null, MediaType.GIF, sizeBytes = 1_500_000, durationSec = 7,
        width = 720, height = 1280, hasAudio = false, converted = false,
    )

    @Before
    fun setUp() {
        context.deleteDatabase(DATABASE)
        open()
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(DATABASE)
    }

    private fun open() {
        database = ClipBridgeDatabase.open(context, DATABASE)
        repository = DownloadRepository(database, now = { time })
    }

    private fun restartApp() {
        database.close()
        open()
    }

    private suspend fun get(id: String) = database.downloads().get(id)

    private suspend fun add(url: String = "https://x.com/a/status/1") = checkNotNull(repository.add(url)).id

    /** Wpis z każdym polem wypełnionym, żeby było widać, co operacja zmienia. */
    private fun entry(id: String, status: DownloadStatus) = Download(
        id = id,
        sourceUrl = "https://x.com/a/status/1",
        platform = Platform.X_TWITTER,
        createdAt = 5,
        status = status,
        progress = 0.5f,
        mediaType = MediaType.VIDEO_MP4,
        localPath = "content://media/1",
        fileMissing = true,
        thumbnailPath = "/brak/1.jpg",
        fileSizeBytes = 10,
        durationSec = 3,
        errorCode = ErrorCode.NETWORK,
        completedAt = 6,
    )

    @Test
    fun everyOperationInEveryStatusChangesOnlyWhatIsAllowed() = runBlocking {
        repository.recover()
        val operations: Map<DownloadStatus, suspend (String) -> Boolean> = mapOf(
            DownloadStatus.QUEUED to { repository.retry(it) },
            DownloadStatus.DOWNLOADING to { repository.start(it) },
            DownloadStatus.PROCESSING to { repository.reportProgress(it, EngineProgress.Processing(null)) },
            DownloadStatus.SAVING to { repository.startSaving(it, "content://media/2") },
            DownloadStatus.COMPLETED to { repository.complete(it, result, "content://media/2", null) },
            DownloadStatus.FAILED to { repository.fail(it, ErrorCode.UNKNOWN) },
            DownloadStatus.CANCELLED to { repository.cancel(it) },
        )
        assertEquals(DownloadStatus.entries.toSet(), operations.keys)
        for (from in DownloadStatus.entries) {
            for ((to, operation) in operations) {
                val before = entry("$from-$to", from)
                database.downloads().insert(before)
                val updatesProgress = from == DownloadStatus.PROCESSING && to == from
                val expected = from.canMoveTo(to) || updatesProgress
                assertEquals("$from -> $to", expected, operation(before.id))
                val after = get(before.id)
                if (expected) assertEquals("$from -> $to", to, after?.status) else assertEquals("$from -> $to", before, after)
            }
        }
    }

    @Test
    fun unknownTaskChangesNothing() = runBlocking {
        assertFalse(repository.start("brak"))
        assertFalse(repository.cancel("brak"))
        assertFalse(repository.retry("brak"))
        assertFalse(repository.removeCancelled("brak"))
        assertEquals(emptyList<Download>(), repository.observeAll().first())
    }

    @Test
    fun addsTaskFromSharedText() = runBlocking {
        val added = checkNotNull(repository.add("Zobacz! https://vm.tiktok.com/ZM1/ #fyp"))
        assertEquals("https://vm.tiktok.com/ZM1/", added.sourceUrl)
        assertEquals(Platform.TIKTOK, added.platform)
        assertEquals(DownloadStatus.QUEUED, added.status)
        assertEquals(1_000L, added.createdAt)
        assertEquals(added, get(added.id))

        assertNull(repository.add("bez linku"))
        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun goesThroughWholeDownload() = runBlocking {
        val id = add()
        assertTrue(repository.start(id))
        assertTrue(repository.reportProgress(id, EngineProgress.Downloading(0.45f)))
        assertEquals(DownloadStatus.DOWNLOADING to 0.45f, get(id)?.let { it.status to it.progress })
        assertTrue(repository.reportProgress(id, EngineProgress.Processing(null)))
        assertEquals(DownloadStatus.PROCESSING to null, get(id)?.let { it.status to it.progress })
        assertFalse("Status nie może się cofnąć", repository.reportProgress(id, EngineProgress.Downloading(0.1f)))
        assertTrue(repository.startSaving(id, "content://media/7"))
        assertEquals("content://media/7", get(id)?.localPath)
        time = 9_000
        assertTrue(repository.complete(id, result, "content://media/7", "/miniatury/7.jpg"))
        assertEquals(
            Download(
                id, "https://x.com/a/status/1", Platform.X_TWITTER, createdAt = 1_000, status = DownloadStatus.COMPLETED,
                mediaType = MediaType.GIF, localPath = "content://media/7", thumbnailPath = "/miniatury/7.jpg",
                fileSizeBytes = 1_500_000, durationSec = 7, completedAt = 9_000,
            ),
            get(id),
        )
    }

    @Test
    fun retryAfterFailureStartsClean() = runBlocking {
        val id = add()
        val fresh = get(id)
        repository.start(id)
        repository.fail(id, ErrorCode.LOGIN_REQUIRED)
        val failed = checkNotNull(get(id))
        assertEquals(ErrorCode.LOGIN_REQUIRED, failed.errorCode)

        time = 9_000
        assertTrue(repository.retry(id))
        assertEquals("Czas dodania zostaje, a błąd znika", fresh, get(id))
    }

    @Test
    fun downloadsAgainOnlyWhenFileIsMissing() = runBlocking {
        val thumbnail = File.createTempFile("miniatura", ".jpg", context.cacheDir)
        val done = entry("gotowe", DownloadStatus.COMPLETED).copy(fileMissing = false, thumbnailPath = thumbnail.path)
        database.downloads().insert(done)
        assertFalse(repository.retry(done.id))
        assertEquals(done, get(done.id))
        assertTrue(thumbnail.exists())

        database.downloads().update(done.copy(fileMissing = true))
        assertTrue(repository.retry(done.id))
        assertEquals(Download(done.id, done.sourceUrl, done.platform, done.createdAt), get(done.id))
        assertFalse("Stara miniatura nie może zostać", thumbnail.exists())
    }

    @Test
    fun cancelledTaskIsRemovedOnlyAfterCleanup() = runBlocking {
        val id = add()
        repository.start(id)
        assertFalse(repository.removeCancelled(id))
        assertTrue(repository.cancel(id))
        assertFalse("Spóźniony postęp", repository.reportProgress(id, EngineProgress.Downloading(0.9f)))
        assertFalse(repository.retry(id))
        assertNotNull(get(id))
        assertTrue(repository.removeCancelled(id))
        assertNull(get(id))
    }

    @Test
    fun removesOnlyFailedEntries() = runBlocking {
        val dao = database.downloads()
        DownloadStatus.entries.forEach { dao.insert(entry(it.name, it)) }
        repository.recover()
        val removed = DownloadStatus.entries.filter { repository.removeFailed(it.name) }
        assertEquals(listOf(DownloadStatus.FAILED), removed)
        assertNull(get("FAILED"))
        // Anulowany wpis zniknął wcześniej, w recover().
        assertEquals(DownloadStatus.entries.size - 2, repository.observeAll().first().size)
    }

    @Test
    fun tasksSurviveClosingTheApp() = runBlocking {
        val entries = DownloadStatus.entries.map { entry(it.name, it) }
        entries.forEach { database.downloads().insert(it) }

        restartApp()
        repository.recover()

        val interrupted = setOf(DownloadStatus.DOWNLOADING, DownloadStatus.PROCESSING, DownloadStatus.SAVING)
        val expected = entries.filter { it.status != DownloadStatus.CANCELLED }.map {
            if (it.status in interrupted) it.copy(status = DownloadStatus.QUEUED, progress = null) else it
        }
        assertEquals(expected.sortedBy { it.id }, repository.observeAll().first())
        assertEquals(interrupted.map { it.name }.toSet() + "QUEUED", repository.queued().map { it.id }.toSet())
    }

    @Test
    fun interruptedTaskReturnsToQueueAndForgetsUnfinishedFileOnStart() = runBlocking {
        val id = add()
        assertFalse("Zadanie jeszcze nie ruszyło", repository.interrupt(id))
        repository.start(id)
        repository.startSaving(id, "content://media/7")
        assertTrue(repository.interrupt(id))
        assertEquals(DownloadStatus.QUEUED to "content://media/7", get(id)?.let { it.status to it.localPath })

        assertTrue(repository.start(id))
        assertNull(get(id)?.localPath)
        repository.cancel(id)
        assertFalse("Anulowane zadanie nie może wrócić", repository.interrupt(id))
    }

    @Test
    fun recoveryRunsOnceAndBeforeFirstChange() = runBlocking {
        val first = add()
        val second = add()
        repository.start(first)

        restartApp()
        assertTrue("Przerwane zadanie musi dać się od razu uruchomić", repository.start(first))
        assertTrue(repository.start(second))
        repository.recover()
        assertEquals(DownloadStatus.DOWNLOADING, get(first)?.status)
        assertEquals(DownloadStatus.DOWNLOADING, get(second)?.status)
    }

    @Test
    fun ordersHistoryAndQueue() = runBlocking {
        val ids = (1..3).map {
            time = it * 1_000L
            add()
        }
        assertEquals(ids.reversed(), repository.observeAll().first().map { it.id })
        assertEquals(ids, repository.queued().map { it.id })
    }

    @Test
    fun everyErrorHasItsOwnMessageInEveryLanguage() {
        val messages = Language.entries.flatMap { language ->
            val texts = context.createConfigurationContext(language.configuration())
            ErrorCode.entries.map { texts.getString(it.message) }
        }
        assertTrue(messages.all { it.isNotBlank() })
        assertEquals(messages.size, messages.toSet().size)
    }

    @Test
    fun missingFileConcernsOnlyTheSameFinishedFile() = runBlocking {
        val done = entry("gotowe", DownloadStatus.COMPLETED).copy(fileMissing = false)
        val queued = entry("czeka", DownloadStatus.QUEUED).copy(fileMissing = false)
        listOf(done, queued).forEach { database.downloads().insert(it) }
        assertFalse(repository.setMissing(done.id, "content://media/inny", true))
        assertFalse(repository.setMissing(queued.id, "content://media/1", true))
        assertTrue(repository.setMissing(done.id, "content://media/1", true))
        assertEquals(done.copy(fileMissing = true), get(done.id))
        assertFalse(repository.removeCompleted(queued.id))
        assertTrue(repository.removeCompleted(done.id))
        assertNull(get(done.id))
    }

    private companion object {
        const val DATABASE = "test-zadania.db"
    }
}
