package id.habung.app.capture

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Capture-only notification listener (TDD 8.3/8.8). It filters by the
 * server-synced package allowlist, drops group summaries/ongoing notifications,
 * enqueues only candidate payloads to the app-private outbox, and triggers a
 * best-effort immediate flush plus a WorkManager retry with network constraints.
 * It never stores OAuth/Gmail tokens.
 */
class HabungNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val appContext = applicationContext
        if (sbn.packageName == GmailSyncScheduler.GMAIL_PACKAGE) {
            GmailSyncScheduler.onGmailNotification(appContext)
            return
        }
        if (!NotificationSourceAllowlist(appContext).isAllowedPackage(sbn.packageName)) return
        val candidate = NotificationPayloadMapper.map(sbn) ?: return
        val outbox = FileNotificationOutbox(appContext)
        if (outbox.enqueue(candidate)) {
            // Flush on a background thread immediately. Calling WorkManager on the
            // main thread here used to delay the network request; flushImmediate
            // schedules WorkManager only as an offline/retry fallback.
            NotificationFlushScheduler.flushImmediate(appContext)
        }
    }
}
