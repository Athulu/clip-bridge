package pl.clipbridge.app.downloads

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tworzy bazę w każdej wydanej wersji i otwiera ją dzisiejszym kodem. Room sprawdza wtedy wszystkie kolumny. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, ClipBridgeDatabase::class.java)

    @After
    fun tearDown() {
        instrumentation.targetContext.deleteDatabase(DATABASE)
    }

    @Test
    fun keepsHistoryFromEveryVersion() = runBlocking {
        for (version in 1..ClipBridgeDatabase.VERSION) {
            instrumentation.targetContext.deleteDatabase(DATABASE)
            helper.createDatabase(DATABASE, version).use {
                // Kolumny z wersji 1. Nowsze wersje muszą dać nowym kolumnom wartości domyślne.
                it.execSQL(
                    "INSERT INTO downloads (id, sourceUrl, platform, createdAt, status, fileMissing, localPath, completedAt) " +
                        "VALUES ('a', 'https://x.com/a', 'X_TWITTER', 5, 'COMPLETED', 0, 'content://media/1', 6)",
                )
                if (version == 1) it.execSQL("UPDATE downloads SET errorMessage = 'opis'")
            }
            val database = ClipBridgeDatabase.open(instrumentation.targetContext, DATABASE)
            try {
                val expected = Download(
                    "a", "https://x.com/a", Platform.X_TWITTER, createdAt = 5, status = DownloadStatus.COMPLETED,
                    localPath = "content://media/1", completedAt = 6,
                )
                assertEquals("Wersja $version", listOf(expected), database.downloads().observeAll().first())
            } finally {
                database.close()
            }
        }
    }

    private companion object {
        const val DATABASE = "test-migracje.db"
    }
}
