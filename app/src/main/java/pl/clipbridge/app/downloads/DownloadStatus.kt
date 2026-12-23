package pl.clipbridge.app.downloads

/** Stan zadania. Trafia do bazy, więc nazw nie wolno zmieniać. */
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PROCESSING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED,
    ;

    /**
     * Zwykłe przejścia z tabeli statusów w specyfikacji. Powrót przerwanego zadania do [QUEUED]
     * po zamknięciu aplikacji to osobny przypadek: [DownloadRepository.recover].
     */
    fun canMoveTo(next: DownloadStatus): Boolean = next in when (this) {
        QUEUED -> setOf(DOWNLOADING, FAILED, CANCELLED)
        DOWNLOADING -> setOf(PROCESSING, SAVING, FAILED, CANCELLED)
        PROCESSING -> setOf(SAVING, FAILED, CANCELLED)
        SAVING -> setOf(COMPLETED, FAILED)
        COMPLETED, FAILED -> setOf(QUEUED)
        CANCELLED -> emptySet()
    }
}
