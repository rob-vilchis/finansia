package app.finansia.imports

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.finansia.FinansiaApp
import java.util.concurrent.TimeUnit

object ImportJobs {
    private const val SEND = "send-notifications"
    private const val CHECK = "check-import"

    /** Runs as soon as there is a connection, and again with growing pauses if it fails. */
    fun scheduleSend(context: Context) {
        val request = OneTimeWorkRequestBuilder<SendWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setInitialDelay(20, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // KEEP would let a job deep into its pauses hold back a new purchase.
        WorkManager.getInstance(context).enqueueUniqueWork(SEND, ExistingWorkPolicy.REPLACE, request)
    }

    fun schedulePeriodicCheck(context: Context) {
        val request = PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(CHECK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        when ((applicationContext as FinansiaApp).imports.flush()) {
            FlushResult.DONE -> Result.success()
            FlushResult.RETRY -> Result.retry()
            // Saving a new token sends what is waiting; retrying before that is useless.
            FlushResult.NEEDS_TOKEN -> Result.success()
        }
}

class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as FinansiaApp).imports.checkHealth()
        return Result.success()
    }
}

/** After the phone restarts or the app updates, make sure Android listens again. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<CheckWorker>().build())
    }
}
