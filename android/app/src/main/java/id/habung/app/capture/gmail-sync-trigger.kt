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
 * Gmail authorization and sync are backend-owned (TDD 6.4.2/8.8). The device
 * never talks to Gmail APIs directly and never stores Google OAuth tokens or
 * authorization codes. It only asks the backend for an authorization URL and
 * triggers a backend sync when Gmail posts a notification or the user asks.
 * The backend worker additionally polls connected Gmail integrations so email
 * ingestion still happens when the phone is offline or has no Gmail notification.
 */
class GmailSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result =
        if (runNow(applicationContext)) Result.success() else Result.retry()

    companion object {
        private const val TAG = "HabungGmailSync"
        private val syncLock = Any()

        /** Runs one backend Gmail sync attempt. Returns true when no retry is needed. */
        fun runNow(context: Context): Boolean {
            synchronized(syncLock) {
                val api = CaptureRuntime.api() ?: return false
                return try {
                    api.triggerGmailSync()
                    true
                } catch (error: CaptureApiException) {
                    when {
                        error.statusCode == 404 || error.errorCode == "INTEGRATION_DISCONNECTED" -> true
                        error.statusCode == 401 || error.statusCode == 403 -> false
                        error.statusCode == 400 || error.statusCode == 409 || error.statusCode == 503 -> true
                        error.statusCode == 408 || error.statusCode == 429 || error.statusCode >= 500 -> false
                        else -> true
                    }
                } catch (_: IOException) {
                    false
                } catch (error: RuntimeException) {
                    Log.w(TAG, "Gmail sync trigger failed: ${error.javaClass.simpleName}")
                    false
                }
            }
        }
    }
}

object GmailSyncScheduler {
    const val GMAIL_PACKAGE = "com.google.android.gm"

    private const val UNIQUE_WORK_NAME = "habung-capture-gmail-sync"
    private const val PREFERENCES_NAME = "habung-capture-gmail-trigger"
    private const val KEY_LAST_TRIGGER_MS = "last_trigger_ms"
    private const val THROTTLE_MS = 10_000L
    private val immediateExecutor = Executors.newSingleThreadExecutor()

    /**
     * Called by the notification listener when Gmail posts a notification.
     * Throttled; attempts an immediate backend sync and falls back to WorkManager.
     */
    fun onGmailNotification(context: Context) {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = preferences.getLong(KEY_LAST_TRIGGER_MS, 0L)
        if (now - last < THROTTLE_MS) return
        preferences.edit().putLong(KEY_LAST_TRIGGER_MS, now).apply()
        enqueue(appContext)
        syncImmediate(appContext)
    }

    /** Schedules a backend-only Gmail sync. Call after login or from a manual sync action. */
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<GmailSyncWorker>()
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

    /** Best-effort immediate backend sync; WorkManager retries when offline. */
    fun syncImmediate(context: Context) {
        val appContext = context.applicationContext
        immediateExecutor.execute {
            val done = try {
                GmailSyncWorker.runNow(appContext)
            } catch (_: Exception) {
                false
            }
            if (!done) enqueue(appContext)
        }
    }

    /**
     * Requests the backend authorization URL. The caller must run this off the
     * main thread and open [GmailConnectInfo.authorizationUrl] in a browser or
     * Custom Tab. Tokens stay on the backend after the OAuth callback.
     */
    @Throws(CaptureApiException::class)
    fun requestAuthorizationUrl(): GmailConnectInfo {
        val api = CaptureRuntime.api()
            ?: throw CaptureApiException(401, "UNAUTHORIZED", "Capture runtime is not initialized")
        return api.requestGmailConnect()
    }

    /** Disconnects Gmail on the backend; no Google tokens exist on this device. */
    @Throws(CaptureApiException::class)
    fun disconnect(): GmailDisconnectResult {
        val api = CaptureRuntime.api()
            ?: throw CaptureApiException(401, "UNAUTHORIZED", "Capture runtime is not initialized")
        return api.disconnectGmail()
    }
}
