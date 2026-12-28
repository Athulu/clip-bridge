package pl.clipbridge.app.background

import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pl.clipbridge.app.ClipBridgeApp

/** Trzyma aplikację przy życiu, dopóki kolejka ma zadania. Po zabiciu procesu system uruchamia go ponownie. */
class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val app = context.applicationContext as ClipBridgeApp

    override suspend fun doWork(): Result {
        // Zwykła sytuacja: zadanie zdążył przejąć poprzedni przebieg.
        if (app.downloads.queued().isEmpty()) return Result.success()
        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // Android odmawia usługi, gdy praca wznawia się w tle albo minął dobowy limit 6 godzin.
            // Zadanie systemowe i tak daje kilka minut, a przerwane pobranie wraca do kolejki.
            Log.w(TAG, "Praca bez usługi pierwszoplanowej", e)
        }
        app.queue.drain()
        return Result.success()
    }

    override suspend fun getForegroundInfo() = ForegroundInfo(
        DownloadNotifications.WORKING_ID,
        app.notifications.working(),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )

    companion object {
        const val UNIQUE_NAME = "downloads"

        /**
         * Domyślnie dokłada przebieg za trwającym, więc zadanie dodane w ostatniej chwili nie przepadnie.
         * Bez internetu praca czeka na połączenie, a gdy użytkownik tak wybrał, na sieć bez limitu danych.
         */
        fun schedule(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
            val mobileData = (context.applicationContext as ClipBridgeApp).settings.state.value.mobileData
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(Constraints(requiredNetworkType = if (mobileData) NetworkType.CONNECTED else NetworkType.UNMETERED))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, request)
        }
    }
}
