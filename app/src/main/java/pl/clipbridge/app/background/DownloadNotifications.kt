package pl.clipbridge.app.background

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.text.format.Formatter
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pl.clipbridge.app.MainActivity
import pl.clipbridge.app.R
import pl.clipbridge.app.downloads.Download
import pl.clipbridge.app.downloads.DownloadStatus
import pl.clipbridge.app.engine.ErrorCode
import pl.clipbridge.app.label
import pl.clipbridge.app.message
import pl.clipbridge.app.percent
import pl.clipbridge.app.settings.SettingsState
import pl.clipbridge.app.settings.localized
import pl.clipbridge.app.share.SignalShare
import pl.clipbridge.app.statusText

/** Powiadomienia o zadaniach. Każde zadanie ma własne, rozpoznawane po jego identyfikatorze. */
class DownloadNotifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)
    private val systemManager = context.getSystemService(NotificationManager::class.java)
    private val shown = mutableSetOf<String>()

    /** W wybranym języku. Tylko do tekstów. */
    private val texts get() = context.localized()

    init {
        nameChannels()
        // Istniejącego kanału nie da się wyłączyć z licznika na ikonie, stąd nowy identyfikator.
        manager.deleteNotificationChannel(OLD_PROGRESS_CHANNEL)
    }

    private fun nameChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                channel(PROGRESS_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW, R.string.notification_channel_progress),
                channel(RESULT_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.notification_channel_results),
            ),
        )
    }

    private fun channel(id: String, importance: Int, name: Int) =
        NotificationChannelCompat.Builder(id, importance).setName(texts.getString(name))
            // Licznik na ikonie mówi o nowych wynikach, a nie o trwającej pracy.
            .setShowBadge(id == RESULT_CHANNEL)
            .build()

    /**
     * Pokazuje postęp zadań z [active] i zdejmuje powiadomienia zadań, których już tam nie ma.
     * Po zmianie języka w [settings] opisuje je od nowa.
     */
    suspend fun follow(active: Flow<List<Download>>, settings: Flow<SettingsState>) = coroutineScope {
        launch { settings.map { it.language }.distinctUntilChanged().collect { nameChannels() } }
        combine(active, settings.map { it.language }.distinctUntilChanged()) { downloads, _ -> downloads }
            .conflate()
            .collect(::showProgress)
    }

    private suspend fun showProgress(downloads: List<Download>) {
        // Lista z systemu obejmuje też powiadomienia sprzed zamknięcia aplikacji.
        val previous = systemManager.activeNotifications.filter { it.id == PROGRESS_ID }.mapNotNull { it.tag } + shown
        (previous.toSet() - downloads.map { it.id }.toSet()).forEach { manager.cancel(it, PROGRESS_ID) }
        shown.clear()
        val current = downloads.associate { it.id to progress(it) }
        current.forEach { (id, notification) -> show(id, PROGRESS_ID, notification) }
        shown += current.keys
        // Android po cichu odrzuca zbyt częste aktualizacje, a następnej może długo nie być.
        delay(UPDATE_INTERVAL_MS)
        repeat(MAX_REPEATS) {
            val rejected = current.filter { (id, notification) -> visibleTitle(id).let { it != null && it != notification.title } }
            if (rejected.isEmpty()) return
            rejected.forEach { (id, notification) -> show(id, PROGRESS_ID, notification) }
            delay(UPDATE_INTERVAL_MS)
        }
    }

    /** Null, gdy powiadomienia nie ma, na przykład dlatego, że użytkownik je odrzucił. */
    private fun visibleTitle(id: String) =
        systemManager.activeNotifications.firstOrNull { it.tag == id && it.id == PROGRESS_ID }?.notification?.title

    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    /** Powiadomienie usługi. Zbiera w jedną grupę powiadomienia zadań. */
    fun working(): Notification = builder(PROGRESS_CHANNEL)
        .setContentTitle(texts.getString(R.string.notification_working))
        .setOngoing(true)
        .setSilent(true)
        .setGroup(PROGRESS_GROUP)
        .setGroupSummary(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    /** Wynik zadania: gotowy film albo błąd. */
    fun showResult(download: Download) {
        val notification = when (download.status) {
            DownloadStatus.COMPLETED -> completed(download)
            DownloadStatus.FAILED -> failed(download)
            else -> return
        }
        show(download.id, RESULT_ID, notification)
    }

    fun clearResult(id: String) = manager.cancel(id, RESULT_ID)

    /** Zdejmuje wszystkie wyniki, a z nimi licznik na ikonie. Postęp trwających zadań zostaje. */
    fun clearResults() = systemManager.activeNotifications.filter { it.id == RESULT_ID }.forEach { manager.cancel(it.tag, it.id) }

    private fun progress(download: Download): Notification {
        val percent = download.percent
        val builder = builder(PROGRESS_CHANNEL)
            .setContentTitle(download.statusText(texts.resources))
            .setContentText(texts.getString(download.platform.label))
            .setWhen(download.createdAt)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(PROGRESS_GROUP)
        if (download.status != DownloadStatus.QUEUED) builder.setProgress(100, percent ?: 0, percent == null)
        // Zapisu do galerii nie da się już przerwać.
        if (download.status != DownloadStatus.SAVING) {
            builder.addAction(0, texts.getString(R.string.action_cancel), action(NotificationActionReceiver.CANCEL, download.id))
        }
        return builder.build()
    }

    private fun completed(download: Download): Notification {
        val size = Formatter.formatShortFileSize(texts, download.fileSizeBytes ?: 0)
        val label = SignalShare.label(SignalShare.isInstalled(context))
        return builder(RESULT_CHANNEL)
            .setContentTitle(texts.getString(R.string.notification_done))
            .setContentText(texts.getString(R.string.notification_details, texts.getString(download.platform.label), size))
            .setLargeIcon(download.thumbnailPath?.let(BitmapFactory::decodeFile))
            .setAutoCancel(true)
            .addAction(0, texts.getString(label), send(checkNotNull(download.localPath)))
            .build()
    }

    private fun failed(download: Download): Notification {
        val reason = texts.getString((download.errorCode ?: ErrorCode.UNKNOWN).message)
        return builder(RESULT_CHANNEL)
            .setContentTitle(texts.getString(R.string.notification_failed))
            .setContentText(reason)
            .setSubText(texts.getString(download.platform.label))
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setAutoCancel(true)
            .addAction(0, texts.getString(R.string.action_retry), action(NotificationActionReceiver.RETRY, download.id))
            .build()
    }

    private fun builder(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    // Adres w danych odróżnia od siebie przyciski różnych zadań.
    private fun action(name: String, id: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, NotificationActionReceiver::class.java).setAction(name).setData("clipbridge:$id".toUri()),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun send(localPath: String): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        SignalShare.sendActivity(context, localPath.toUri()),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun show(tag: String, id: Int, notification: Notification) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) manager.notify(tag, id, notification)
    }

    companion object {
        const val WORKING_ID = 1
        const val PROGRESS_ID = 2
        const val RESULT_ID = 3
        private const val PROGRESS_CHANNEL = "downloading"
        private const val OLD_PROGRESS_CHANNEL = "progress"
        private const val RESULT_CHANNEL = "results"
        private const val PROGRESS_GROUP = "progress"
        private const val UPDATE_INTERVAL_MS = 500L
        private const val MAX_REPEATS = 3
    }
}
