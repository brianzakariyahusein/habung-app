package id.habung.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import id.habung.app.capture.CaptureRuntime
import id.habung.app.capture.NotificationFlushScheduler
import id.habung.app.capture.NotificationSourceSyncScheduler
import id.habung.app.data.SessionStore

/**
 * Application entrypoint used by WorkManager workers and the notification
 * listener even when MainActivity has not been opened. It rehydrates the
 * encrypted session into [CaptureRuntime] so capture workers can flush queued
 * notifications and trigger Gmail sync without the UI being visible.
 */
class HabungApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val session = SessionStore(this)
        if (session.isLoggedIn()) {
            CaptureRuntime.initializeFor(session)
            NotificationSourceSyncScheduler.enqueue(this)
            NotificationFlushScheduler.enqueue(this)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Habung capture",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Background notification capture status"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "habung-capture"
    }
}
