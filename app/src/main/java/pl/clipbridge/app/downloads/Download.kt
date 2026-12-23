package pl.clipbridge.app.downloads

import androidx.room.Entity
import androidx.room.PrimaryKey
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.engine.MediaType

/** Jedno zadanie i zarazem jeden wpis w Historii. Czasy są w milisekundach od 1970 roku. */
@Entity(tableName = "downloads")
data class Download(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val platform: Platform,
    val createdAt: Long,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    /** Ułamek 0.0–1.0 albo null, gdy postęp jest nieokreślony. */
    val progress: Float? = null,
    /** Null, dopóki film się nie pobierze. */
    val mediaType: MediaType? = null,
    /**
     * URI pliku w MediaStore. Przed ukończeniem wskazuje plik, który powstaje w galerii,
     * a w kolejce plik niedokończony przed zamknięciem aplikacji, do usunięcia przed startem.
     */
    val localPath: String? = null,
    /** Plik skasowany poza aplikacją. */
    val fileMissing: Boolean = false,
    val thumbnailPath: String? = null,
    val fileSizeBytes: Long? = null,
    val durationSec: Int? = null,
    val errorCode: ErrorCode? = null,
    val errorMessage: String? = null,
    val completedAt: Long? = null,
)
