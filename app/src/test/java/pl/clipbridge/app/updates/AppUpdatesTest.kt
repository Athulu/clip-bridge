package pl.clipbridge.app.updates

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pl.clipbridge.app.engine.Fetcher
import java.io.File
import java.io.IOException
import java.security.MessageDigest

private const val INSTALLED = 30

class AppUpdatesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Choices : UpdateChoices {
        override var automatic = true
        override var declined = 0
    }

    private val choices = Choices()
    private var latest = 31
    private var online = true
    private var sum: String? = null
    private val apk = "nowa aplikacja".toByteArray()
    private val fetched = mutableListOf<String>()
    private var beforeFetch: suspend (File) -> Unit = {}

    private val fetcher = Fetcher { url, target ->
        fetched += url
        beforeFetch(target)
        if (!online) throw IOException("offline")
        if (url.endsWith(".json")) {
            target.writeText(
                """{"versionCode":$latest,"versionName":"0.2.$latest","size":${apk.size},"sha256":"${sum ?: sha256(apk)}","notes":"Nowości\n"}""",
            )
        } else {
            target.writeBytes(apk)
        }
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Każde wywołanie to nowe uruchomienie aplikacji. */
    private fun start() = AppUpdates(INSTALLED, folder.root, choices, fetcher)

    private suspend fun launched() = start().also { it.checkOnLaunch() }

    @Test
    fun asksAboutNewReleaseUntilDeclined() = runTest {
        assertTrue(launched().state.value.asking)
        val updates = launched()
        assertTrue("Bez odpowiedzi pyta dalej", updates.state.value.asking)
        updates.decline()
        assertFalse(updates.state.value.asking)
        assertFalse("Po odmowie nie pyta o to samo", launched().state.value.asking)
        latest = 32
        assertTrue("O następne wydanie pyta znowu", launched().state.value.asking)
    }

    @Test
    fun declinedReleaseIsStillAvailableInSettings() = runTest {
        launched().decline()
        assertEquals(31, launched().state.value.available?.versionCode)
        val updates = start()
        updates.check()
        assertEquals(31, updates.state.value.available?.versionCode)
        assertFalse(updates.state.value.asking)
    }

    @Test
    fun doesNotAskAboutInstalledOrOlderVersion() = runTest {
        for (code in listOf(INSTALLED, INSTALLED - 1)) {
            latest = code
            assertEquals(UpdateState(automatic = true), launched().state.value)
        }
        val updates = start()
        updates.check()
        assertEquals(UpdateStep.UpToDate, updates.state.value.step)
    }

    @Test
    fun switchedOffNeverConnectsByItself() = runTest {
        start().setAutomatic(false)
        val updates = launched()
        assertEquals(emptyList<String>(), fetched)
        assertFalse(updates.state.value.automatic)
        updates.check()
        assertEquals("Ręczne sprawdzenie nadal działa", 31, updates.state.value.available?.versionCode)
        assertFalse(updates.state.value.asking)
    }

    @Test
    fun switchingOffDuringCheckPreventsQuestion() = runTest {
        val updates = start()
        beforeFetch = { updates.setAutomatic(false) }
        updates.checkOnLaunch()
        assertFalse(updates.state.value.asking)
    }

    @Test
    fun offlineIsSilentOnLaunchAndVisibleInSettings() = runTest {
        online = false
        val updates = launched()
        assertEquals(UpdateState(automatic = true), updates.state.value)
        updates.check()
        assertEquals(UpdateStep.CheckFailed, updates.state.value.step)
        online = true
        assertTrue(launched().state.value.asking)
    }

    @Test
    fun downloadsVerifiedFileOnce() = runTest {
        val updates = launched()
        updates.download()
        val file = updates.toInstall.first()
        assertEquals("nowa aplikacja", file.readText())
        assertEquals(UpdateStep.Idle, updates.state.value.step)
        assertFalse(updates.state.value.asking)
        updates.download()
        assertEquals("Drugi raz tylko otwiera instalator", file, updates.toInstall.first())
        assertEquals(
            listOf("https://github.com/Athulu/clip-bridge/releases/download/v0.2.31/clip-bridge-0.2.31.apk"),
            fetched.filter { it.endsWith(".apk") },
        )
        assertEquals("Bez plików tymczasowych", listOf("31.apk"), folder.root.list()!!.toList())
    }

    @Test
    fun rejectsFileWithWrongChecksum() = runTest {
        sum = "0".repeat(64)
        val updates = launched()
        updates.download()
        assertEquals(UpdateStep.DownloadFailed, updates.state.value.step)
        assertNull(withTimeoutOrNull(100) { updates.toInstall.first() })
        assertEquals(0, folder.root.list()!!.size)
    }

    @Test
    fun showsProgress() = runTest {
        val updates = launched()
        val halfway = CompletableDeferred<Unit>()
        beforeFetch = {
            it.writeBytes(apk.copyOf(apk.size / 2))
            halfway.await()
        }
        val download = async { updates.download() }
        updates.state.first { it.step == UpdateStep.Downloading(0.5f) }
        halfway.complete(Unit)
        download.await()
        assertEquals(UpdateStep.Idle, updates.state.value.step)
    }

    @Test
    fun cleanUpKeepsOnlyFileWaitingForInstallation() = runTest {
        listOf("29.apk", "$INSTALLED.apk", "31.apk", "31.part", "wersja1.json").forEach { folder.newFile(it) }
        start().cleanUp()
        assertEquals(listOf("31.apk"), folder.root.list()!!.toList())
    }

    @Test
    fun rejectsUnreadableDescription() {
        val bad = listOf(
            "<html>", "{}",
            """{"versionCode":31,"versionName":"../../inne","size":1,"sha256":"a","notes":""}""",
        )
        for (text in bad) {
            assertTrue(text, runCatching { AppRelease.parse(text) }.exceptionOrNull() is IOException)
        }
    }
}
