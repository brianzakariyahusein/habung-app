package id.habung.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Outbox sync worker placeholder (M12, TDD §8.2).
 * TODO: push queued offline mutations to POST /v1/sync/push with Idempotency-Key,
 * exponential backoff, conflict handling, and dead-letter status.
 */
class OutboxSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        // Placeholder: no-op.
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "habung-outbox-sync"
    }
}
