package id.habung.app.capture

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads GET /v1/notification-sources and updates the local allowlist.
 * Run after login and whenever the server contract may have changed.
 */
class NotificationSourceSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val api = CaptureRuntime.api() ?: return Result.retry()
        return try {
            val config = api.fetchNotificationSources()
            NotificationSourceAllowlist(applicationContext).save(config)
            Result.success()
        } catch (error: CaptureApiException) {
            when {
                error.statusCode == 401 || error.statusCode == 403 -> Result.retry()
                error.statusCode == 408 || error.statusCode == 429 || error.statusCode >= 500 -> Result.retry()
                else -> Result.failure()
            }
        } catch (_: IOException) {
            Result.retry()
        }
    }
}

object NotificationSourceSyncScheduler {
    private const val UNIQUE_WORK_NAME = "habung-capture-allowlist-sync"

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationSourceSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
