package pl.clipbridge.app.engine

import java.io.File

/** Oddziela silnik pobierania od reszty aplikacji. Testy używają zastępczego silnika. */
interface DownloadEngine {
    /**
     * Pobiera film spod [url] i zwraca gotowy MP4 (H.264, AAC) w prywatnym folderze aplikacji.
     * Folder [DownloadResult.directory] należy od tej chwili do wywołującego.
     *
     * Anulowanie korutyny przerywa pracę i usuwa pliki częściowe.
     * [onProgress] może być wywoływane z dowolnego wątku.
     *
     * @throws DownloadException gdy filmu nie da się pobrać
     */
    suspend fun download(url: String, onProgress: (EngineProgress) -> Unit): DownloadResult

    /** Sprawdza od razu, czy jest nowszy yt-dlp, i go instaluje. */
    suspend fun update(): UpdateOutcome

    /** Wersja yt-dlp albo null, gdy nie da się jej odczytać. */
    suspend fun version(): String?

    /** Kiedy ostatnio udało się sprawdzić, czy jest nowszy yt-dlp. Null, gdy jeszcze nigdy. */
    suspend fun lastCheck(): Long?
}

/** Ułamek 0.0–1.0 albo null, gdy postęp jest nieokreślony. */
sealed interface EngineProgress {
    val fraction: Float?

    data class Downloading(override val fraction: Float?) : EngineProgress
    data class Processing(override val fraction: Float?) : EngineProgress
}

enum class MediaType { VIDEO_MP4, GIF }

data class DownloadResult(
    val file: File,
    val thumbnail: File?,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val durationSec: Int?,
    val width: Int,
    val height: Int,
    val hasAudio: Boolean,
    val converted: Boolean,
) {
    val directory: File get() = checkNotNull(file.parentFile)
}

enum class UpdateOutcome { UPDATED, UP_TO_DATE, FAILED }
