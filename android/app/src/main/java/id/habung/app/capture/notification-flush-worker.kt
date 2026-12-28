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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Drains queued notification candidates to POST /v1/ingestions/notification.
 * The listener triggers a best-effort immediate flush for near-real-time
 * ingestion; WorkManager supplies network constraints, exponential backoff, and
 * persistence across process death/offline periods (TDD 8.2/8.3). Logs never
 * include payload text or amounts.
 */
class NotificationFlushWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result =
        if (flushNow(applicationContext)) Result.success() else Result.retry()

    companion object {
        private const val TAG = "HabungNotificationFlush"
        private const val BATCH_SIZE = 20
        private val flushLock = Any()

        /**
         * Attempts to drain the outbox once. Returns true when nothing remains
         * (or the remaining items are not retryable), false when a retry is needed.
         */
        fun flushNow(context: Context): Boolean {
            synchronized(flushLock) {
                val appContext = context.applicationContext
                val api = CaptureRuntime.api() ?: return false
                val outbox = FileNotificationOutbox(appContext)
                var shouldRetry = false
                while (true) {
                    val batch = outbox.peek(BATCH_SIZE)
                    if (batch.isEmpty()) break
                    for (item in batch) {
                        try {
                            api.ingestNotification(item.candidate)
                            outbox.acknowledge(setOf(item.queueId))
                        } catch (error: CaptureApiException) {
                            if (error.statusCode == 401 || error.statusCode == 403) {
                                // Session missing/expired: keep the payload queued for a later session.
                                return false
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
                        } catch (_: RuntimeException) {
                            shouldRetry = true
                            break
                        }
                    }
                    if (shouldRetry) break
                }
                return !shouldRetry && outbox.pendingCount() == 0
            }
        }
    }
}

object NotificationFlushScheduler {
    private const val UNIQUE_WORK_NAME = "habung-capture-notification-flush"
    private val immediateExecutor = Executors.newSingleThreadExecutor()

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<NotificationFlushWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Best-effort direct flush right after a notification arrives. Runs on a
     * background thread immediately so ingestion is not delayed by WorkManager
     * scheduling; WorkManager is only enqueued as an offline/retry fallback.
     */
    fun flushImmediate(context: Context) {
        val appContext = context.applicationContext
        immediateExecutor.execute {
            val drained = try {
                NotificationFlushWorker.flushNow(appContext)
            } catch (_: Exception) {
                false
            }
            if (!drained) enqueue(appContext)
        }
    }
}
