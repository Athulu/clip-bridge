package pl.clipbridge.app.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pl.clipbridge.app.ClipBridgeApp
import pl.clipbridge.app.settings.AutoDelete
import java.util.concurrent.TimeUnit

/** Usuwa filmy starsze, niż pozwalają Ustawienia. */
class AutoDeleteWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val app = context.applicationContext as ClipBridgeApp

    override suspend fun doWork(): Result {
        app.settings.state.value.autoDelete.ageMs?.let { app.removal.deleteExpired(it) }
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "auto-delete"

        /** Sprawdza co godzinę, więc film znika najwyżej godzinę po terminie, gdy telefon nie śpi. */
        fun schedule(context: Context, autoDelete: AutoDelete) {
            val work = WorkManager.getInstance(context)
            if (autoDelete == AutoDelete.OFF) {
                work.cancelUniqueWork(UNIQUE_NAME)
            } else {
                val request = PeriodicWorkRequestBuilder<AutoDeleteWorker>(1, TimeUnit.HOURS).build()
                work.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}
