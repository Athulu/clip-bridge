package pl.clipbridge.app.downloads

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import kotlinx.coroutines.flow.Flow

/**
 * Każda zmiana tabel wymaga podniesienia [VERSION] i wpisu w [MIGRATIONS].
 * Celowo nie ma tu awaryjnego czyszczenia bazy: bez migracji użytkownik straciłby Historię.
 */
@Database(entities = [Download::class], version = ClipBridgeDatabase.VERSION)
abstract class ClipBridgeDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        const val VERSION = 1
        const val FILE_NAME = "clipbridge.db"
        private val MIGRATIONS = emptyArray<Migration>()

        fun open(context: Context, name: String = FILE_NAME): ClipBridgeDatabase =
            Room.databaseBuilder(context, ClipBridgeDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .build()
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

    @Query("DELETE FROM downloads WHERE status = :status")
    suspend fun deleteAll(status: DownloadStatus)
}
