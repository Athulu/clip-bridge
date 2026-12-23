package pl.clipbridge.app.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class YtDlpUpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var binary: File
    private val gate = EngineGate()
    private var clock = 1_800_000_000_000L
    private var release = "nowy".toByteArray()
    private var published: String? = null
    private var online = true
    private var checks = 0

    private val fetcher = Fetcher { url, target ->
        if (!online) throw IOException("offline")
        if (url.endsWith("SUMS")) {
            checks++
            val sum = published ?: sha256(release)
            target.writeText("${"0".repeat(64)}  yt-dlp.exe\n$sum  yt-dlp\n")
        } else {
            target.writeBytes(release)
        }
    }

    private fun updater() = YtDlpUpdater(binary, File(folder.root, "stan"), gate, fetcher) { clock }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Before
    fun setUp() {
        binary = folder.newFile("yt-dlp").apply { writeText("stary") }
    }

    @Test
    fun installsNewReleaseOnce() = runTest {
        assertEquals(UpdateOutcome.UPDATED, updater().update())
        assertEquals("nowy", binary.readText())
        assertEquals(UpdateOutcome.UP_TO_DATE, updater().update())
        assertEquals("Bez plików tymczasowych", setOf("yt-dlp", "stan"), folder.root.list()!!.toSet())
    }

    @Test
    fun keepsOldFileWhenChecksumIsWrong() = runTest {
        published = sha256("inny".toByteArray())
        assertEquals(UpdateOutcome.FAILED, updater().update())
        assertEquals("stary", binary.readText())
    }

    @Test
    fun checksOnceADay() = runTest {
        updater().updateIfStale()
        clock += YtDlpUpdater.CHECK_INTERVAL_MS - 1
        updater().updateIfStale()
        assertEquals(1, checks)
        clock += 1
        updater().updateIfStale()
        assertEquals(2, checks)
    }

    @Test
    fun retriesAnHourAfterFailure() = runTest {
        online = false
        updater().updateIfStale()
        online = true
        updater().updateIfStale()
        assertEquals(0, checks)
        clock += YtDlpUpdater.RETRY_INTERVAL_MS
        updater().updateIfStale()
        assertEquals("nowy", binary.readText())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun waitsUntilNobodyUsesTheEngine() = runTest {
        val downloading = CompletableDeferred<Unit>()
        launch { gate.use { downloading.await() } }
        runCurrent()
        val replaced = async { gate.replace { "podmieniono" } }
        runCurrent()
        assertFalse(replaced.isCompleted)
        downloading.complete(Unit)
        assertEquals("podmieniono", replaced.await())
    }

    @Test
    fun readsVersionFromArchive() {
        binary.outputStream().use { output ->
            // Prawdziwy plik ma przed archiwum wiersz uruchamiający Pythona.
            output.write("#!/usr/bin/env python3\n".toByteArray())
            ZipOutputStream(output).use {
                it.putNextEntry(ZipEntry("yt_dlp/version.py"))
                it.write("__version__ = '2026.12.12'\n".toByteArray())
            }
        }
        assertEquals("2026.12.12", updater().version())
    }
}
