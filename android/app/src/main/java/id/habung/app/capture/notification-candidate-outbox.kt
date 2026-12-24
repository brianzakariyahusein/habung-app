package id.habung.app.capture

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Payload accepted by POST /v1/ingestions/notification. Field names and
 * limits mirror the backend DTO; no extra device-only fields are sent.
 */
data class NotificationCandidate(
    val packageName: String,
    val notificationKeyHash: String,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    val postTime: String? = null,
)

fun NotificationCandidate.toBackendJson(): JSONObject {
    val json = JSONObject()
        .put("packageName", packageName)
        .put("notificationKeyHash", notificationKeyHash)
    title?.takeIf { it.isNotBlank() }?.let { json.put("title", it) }
    text?.takeIf { it.isNotBlank() }?.let { json.put("text", it) }
    bigText?.takeIf { it.isNotBlank() }?.let { json.put("bigText", it) }
    subText?.takeIf { it.isNotBlank() }?.let { json.put("subText", it) }
    postTime?.takeIf { it.isNotBlank() }?.let { json.put("postTime", it) }
    return json
}

data class QueuedNotificationCandidate(
    val queueId: String,
    val candidate: NotificationCandidate,
)

private fun JSONObject.optionalString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

private fun NotificationCandidate.toStorageJson(queueId: String): JSONObject {
    val json = toBackendJson()
    json.put("queueId", queueId)
    return json
}

private fun JSONObject.toQueuedCandidate(): QueuedNotificationCandidate? {
    val queueId = optionalString("queueId") ?: return null
    val packageName = optionalString("packageName") ?: return null
    val notificationKeyHash = optionalString("notificationKeyHash") ?: return null
    return QueuedNotificationCandidate(
        queueId = queueId,
        candidate = NotificationCandidate(
            packageName = packageName,
            notificationKeyHash = notificationKeyHash,
            title = optionalString("title"),
            text = optionalString("text"),
            bigText = optionalString("bigText"),
            subText = optionalString("subText"),
            postTime = optionalString("postTime"),
        ),
    )
}

/**
 * Bounded, app-private FIFO outbox for candidate notification payloads.
 * Only allowlisted, non-financial-agnostic candidate payloads reach this store;
 * the backend makes the final POSTED/PENDING_REVIEW/MERGED/DUPLICATE/REJECTED
 * decision. Replace with a Room-backed outbox when the app data layer lands;
 * [NotificationFlushWorker] only depends on this class API.
 */
class FileNotificationOutbox(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "capture").apply { mkdirs() }
    private val file = File(directory, "notification-outbox.json")

    @Synchronized
    fun enqueue(candidate: NotificationCandidate): Boolean {
        val entries = read().toMutableList()
        val newest = entries.lastOrNull()?.candidate
        if (newest != null && newest.sameNotification(candidate)) return false
        entries.add(QueuedNotificationCandidate(UUID.randomUUID().toString(), candidate))
        while (entries.size > MAX_ENTRIES) entries.removeAt(0)
        write(entries)
        return true
    }

    @Synchronized
    fun peek(limit: Int): List<QueuedNotificationCandidate> = read().take(limit.coerceAtLeast(1))

    @Synchronized
    fun acknowledge(queueIds: Set<String>) {
        if (queueIds.isEmpty()) return
        write(read().filterNot { it.queueId in queueIds })
    }

    @Synchronized
    fun pendingCount(): Int = read().size

    @Synchronized
    fun clear() {
        write(emptyList())
    }

    private fun read(): List<QueuedNotificationCandidate> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.toQueuedCandidate()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun write(entries: List<QueuedNotificationCandidate>) {
        val array = JSONArray()
        for (entry in entries) {
            array.put(entry.candidate.toStorageJson(entry.queueId))
        }
        file.writeText(array.toString(), Charsets.UTF_8)
    }

    private fun NotificationCandidate.sameNotification(other: NotificationCandidate): Boolean {
        return packageName == other.packageName &&
            notificationKeyHash == other.notificationKeyHash &&
            title == other.title &&
            text == other.text &&
            bigText == other.bigText &&
            subText == other.subText &&
            postTime == other.postTime
    }

    companion object {
        const val MAX_ENTRIES = 200
    }
}
