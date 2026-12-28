package pl.clipbridge.app.background

import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadRepository
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.downloads.Platform
import pl.clipbridge.app.settings.AutoDelete
import java.io.File

/** Prawdziwa baza i galeria. Po każdej operacji nie może zostać plik ani miniatura bez wpisu. */
@RunWith(AndroidJUnit4::class)
class RemovalTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as ClipBridgeApp
    private val gallery = Gallery(app.contentResolver)
    private val thumbnails = File(app.cacheDir, "miniatury-testu").apply { mkdirs() }
    private val repository = DownloadRepository(app.database)
    private var time = 1_000_000_000L
    private val removal = Removal(repository, gallery, thumbnails, app.notifications) { time }
    private val created = mutableListOf<Uri>()
    private var foreign: Uri? = null

    @Before
    fun setUp() = app.database.clearAllTables()

    @After
    fun tearDown() = runBlocking {
        created.forEach { gallery.delete(it) }
        foreign?.let { shell("content delete --uri $it") }
        thumbnails.deleteRecursively()
        app.database.clearAllTables()
    }

    private suspend fun saveFile(id: String): Uri {
        val clip = File(app.cacheDir, "$id.mp4")
        instrumentation.context.assets.open("clip.mp4").use { input -> clip.outputStream().use(input::copyTo) }
        return gallery.create(id, Platform.TIKTOK).also {
            created += it
            gallery.write(it, clip)
            clip.delete()
        }
    }

    private suspend fun film(id: String, completedAt: Long = time, file: Uri? = null): Download {
        val thumbnail = File(thumbnails, "$id.jpg").apply { writeText("miniatura") }
        val saved = file ?: saveFile(id)
        return Download(
            id, "https://vm.tiktok.com/$id", Platform.TIKTOK, createdAt = 1, status = DownloadStatus.COMPLETED,
            localPath = saved.toString(), thumbnailPath = thumbnail.path, completedAt = completedAt,
        ).also { app.database.downloads().insert(it) }
    }

    private suspend fun entries() = repository.observeAll().first().map { it.id }.toSet()
    private fun pictures() = thumbnails.list()!!.map { it.removeSuffix(".jpg") }.toSet()
    private suspend fun exists(film: Download) = gallery.missing(listOf(film.localPath!!.toUri()))!!.isEmpty()

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }

    /** Polecenie czyta treść aż do zamknięcia wejścia. Nowszy Android zostawia je otwarte, więc trzeba je zamknąć. */
    private fun writeByShell(file: Uri) {
        val command = "content write --uri $file"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            shell(command)
            return
        }
        val (output, input, errors) = instrumentation.uiAutomation.executeShellCommandRwe(command)
        ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write("film".toByteArray()) }
        listOf(output, errors).forEach { stream -> ParcelFileDescriptor.AutoCloseInputStream(stream).use { it.readBytes() } }
    }

    /** Film, którego właścicielem jest powłoka systemu, a nie ta aplikacja. */
    private fun foreignFile(): Uri {
        val name = "cudzy-${System.nanoTime()}.mp4"
        val collection = "content://media/external_primary/video/media"
        shell("content insert --uri $collection --bind _display_name:s:$name --bind mime_type:s:video/mp4 --bind relative_path:s:Movies/")
        val row = shell("content query --uri $collection --projection _id:_display_name").lines().first { name in it }
        val id = checkNotNull(Regex("_id=(\\d+)").find(row)).groupValues[1].toLong()
        return ContentUris.withAppendedId(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), id).also {
            foreign = it
            writeByShell(it)
        }
    }

    @Test
    fun deletesOnlyChosenFilm() = runBlocking {
        val (first, second) = listOf(film("a"), film("b"))
        assertNull(removal.delete(listOf("a")))
        assertEquals(setOf("b"), entries())
        assertEquals(setOf("b"), pictures())
        assertFalse(exists(first))
        assertEquals(true, exists(second))
    }

    @Test
    fun clearingKeepsActiveTasksAndForeignFiles() = runBlocking {
        val film = film("a")
        val dao = app.database.downloads()
        val others = listOf(DownloadStatus.QUEUED, DownloadStatus.FAILED).map {
            Download(it.name, "https://x.com/1", Platform.X_TWITTER, createdAt = 2, status = it)
        }
        others.forEach { dao.insert(it) }
        val stranger = foreignFile()
        assertNull(removal.clear(files = true))
        assertEquals(setOf("QUEUED"), entries())
        assertEquals(emptySet<String>(), pictures())
        assertFalse(exists(film))
        assertEquals("Cudzy plik jest nietknięty", emptySet<Uri>(), gallery.missing(listOf(stranger)))
    }

    @Test
    fun clearingHistoryOnlyLeavesFiles() = runBlocking {
        val film = film("a")
        assertNull(removal.clear(files = false))
        assertEquals(emptySet<String>(), entries())
        assertEquals(emptySet<String>(), pictures())
        assertEquals(true, exists(film))
    }

    @Test
    fun entryStaysUntilSystemAgrees() = runBlocking {
        val stranger = foreignFile()
        film("obcy", file = stranger)
        film("a")
        val consent = checkNotNull(removal.delete(listOf("obcy", "a")))
        assertEquals(listOf("obcy"), consent.ids)
        // Android 10 pozwala zapytać tylko o pliki, które aplikacja może czytać.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) assertNotNull(consent.sender)
        assertEquals("Odmowa zostawia wpis", setOf("obcy"), entries())
        assertEquals(setOf("obcy"), pictures())

        removal.deleteExpired(0)
        assertEquals("Automat też go nie rusza", setOf("obcy"), entries())

        // Po zgodzie plik znika, a powtórzone usuwanie zdejmuje wpis.
        shell("content delete --uri $stranger")
        assertNull(removal.delete(consent.ids))
        assertEquals(emptySet<String>(), entries())
        assertEquals(emptySet<String>(), pictures())
    }

    @Test
    fun automaticDeletionRespectsLimitsToTheMillisecond() = runBlocking {
        for (choice in listOf(AutoDelete.DAY, AutoDelete.WEEK)) {
            val age = checkNotNull(choice.ageMs)
            val old = film("stary", completedAt = time - age)
            val fresh = film("nowy", completedAt = time - age + 1)
            assertEquals(listOf("stary"), removal.expired(age).map { it.id })
            removal.deleteExpired(age)
            assertEquals("$choice", setOf("nowy"), entries())
            assertFalse(exists(old))
            assertEquals(true, exists(fresh))
            time += 1
            removal.deleteExpired(age)
            assertEquals("$choice", emptySet<String>(), entries())
        }
    }

    @Test
    fun noticesFileRemovedOutsideTheApp() = runBlocking {
        val gone = film("a")
        film("b")
        film("obcy", file = foreignFile())
        gallery.delete(gone.localPath!!.toUri())
        removal.refreshMissing()
        val missing = repository.observeAll().first().filter { it.fileMissing }.map { it.id }
        assertEquals(listOf("a"), missing)
        assertEquals("Wpis bez pliku da się usunąć", null, removal.delete(listOf("a")))
        assertEquals(setOf("b", "obcy"), entries())
    }

    @Test
    fun sweepsThumbnailsWithoutEntry() = runBlocking {
        film("a")
        File(thumbnails, "sierota.jpg").writeText("miniatura")
        removal.sweepThumbnails()
        assertEquals(setOf("a"), pictures())
    }
}
