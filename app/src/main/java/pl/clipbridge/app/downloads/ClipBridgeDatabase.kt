package pl.clipbridge.app.downloads

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.AutoMigrationSpec
import kotlinx.coroutines.flow.Flow

/**
 * Każda zmiana tabel wymaga podniesienia [VERSION] i migracji.
 * Celowo nie ma tu awaryjnego czyszczenia bazy: bez migracji użytkownik straciłby Historię.
 */
@Database(
    entities = [Download::class],
    version = ClipBridgeDatabase.VERSION,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = ClipBridgeDatabase.WithoutErrorMessage::class)],
)
abstract class ClipBridgeDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    /** Opis błędu powstaje z kodu przy wyświetlaniu, bo zapisany zostałby w dawnym języku. */
    @DeleteColumn(tableName = "downloads", columnName = "errorMessage")
    class WithoutErrorMessage : AutoMigrationSpec

    companion object {
        const val VERSION = 2
        const val FILE_NAME = "clipbridge.db"

        fun open(context: Context, name: String = FILE_NAME): ClipBridgeDatabase =
            Room.databaseBuilder(context, ClipBridgeDatabase::class.java, name).build()
    }
}

/** Statusy zmienia tylko [DownloadRepository], bo pilnuje dozwolonych przejść. */
@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC, id")
    fun observeAll(): Flow<List<Download>>

    @Query("SELECT * FROM downloads WHERE status IN (:statuses) ORDER BY createdAt, id")
    suspend fun withStatus(vararg statuses: DownloadStatus): List<Download>

    @Query("SELECT * FROM downloads WHERE status IN (:statuses) ORDER BY createdAt, id")
    fun observeWithStatus(vararg statuses: DownloadStatus): Flow<List<Download>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: String): Download?

    @Insert
    suspend fun insert(download: Download)

    @Update
    suspend fun update(download: Download)

    @Query("DELETE FROM downloads WHERE id = :id AND status = :status")
    suspend fun delete(id: String, status: DownloadStatus): Int

    @Query("SELECT id FROM downloads")
    suspend fun ids(): List<String>

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun observe(id: String): Flow<Download?>

    @Query("DELETE FROM downloads WHERE status = :status")
    suspend fun deleteAll(status: DownloadStatus)
}
