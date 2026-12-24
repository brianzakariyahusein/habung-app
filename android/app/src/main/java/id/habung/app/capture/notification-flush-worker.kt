package id.habung.app.capture

import android.content.Context
import android.util.Log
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
 * Drains queued notification candidates to POST /v1/ingestions/notification.
 * WorkManager supplies network constraints, exponential backoff, and persistence
 * across process death (TDD 8.2/8.3). Logs never include payload text or amounts.
 */
class NotificationFlushWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val api = CaptureRuntime.api() ?: return Result.retry()
        val outbox = FileNotificationOutbox(applicationContext)
        val batch = outbox.peek(BATCH_SIZE)
        if (batch.isEmpty()) return Result.success()

        var shouldRetry = false
        for (item in batch) {
            try {
                api.ingestNotification(item.candidate)
                outbox.acknowledge(setOf(item.queueId))
            } catch (error: CaptureApiException) {
                if (error.statusCode == 401 || error.statusCode == 403) {
                    // Session missing/expired: keep the payload queued for a later session.
                    return Result.retry()
                }
                if (error.statusCode == 408 || error.statusCode == 429 || error.statusCode >= 500) {
                    shouldRetry = true
                    break
                }
                // Backend rejected this payload as invalid; drop it so it cannot
                // block the rest of the queue.
                Log.w(TAG, "Dropping rejected notification candidate: ${error.errorCode}")
                outbox.acknowledge(setOf(item.queueId))
            } catch (_: IOException) {
                shouldRetry = true
                break
            }
        }
        return if (shouldRetry || outbox.pendingCount() > 0) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "HabungNotificationFlush"
        private const val BATCH_SIZE = 20
    }
}

object NotificationFlushScheduler {
    private const val UNIQUE_WORK_NAME = "habung-capture-notification-flush"

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationFlushWorker>()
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
