package id.habung.app.capture

import android.app.Notification
import android.service.notification.StatusBarNotification
import java.security.MessageDigest
import java.time.Instant

/**
 * Maps an allowlisted status bar notification to the minimal backend payload.
 * Group summaries, ongoing notifications, and blank notifications are ignored.
 * The full raw notification is never archived on the device.
 */
object NotificationPayloadMapper {
    fun map(sbn: StatusBarNotification): NotificationCandidate? {
        val notification = sbn.notification ?: return null
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        val extras = notification.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank() && bigText.isBlank()) return null

        val rawKey = sbn.key ?: "${sbn.packageName}:${sbn.id}:${sbn.tag ?: ""}"
        return NotificationCandidate(
            packageName = sbn.packageName.take(200),
            notificationKeyHash = sha256Hex(rawKey),
            title = title.take(200).ifBlank { null },
            text = text.take(4000).ifBlank { null },
            bigText = bigText.take(4000).ifBlank { null },
            subText = subText.take(500).ifBlank { null },
            postTime = Instant.ofEpochMilli(sbn.postTime).toString(),
        )
    }

    internal fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }
}
