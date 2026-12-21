// Real-time notification capture: parses notifications from allowed bank/e-wallet
// packages the moment they arrive (requires Notification Access granted by user).
package id.habung.app.harness

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList

const val SHARE_SOURCE = "(share email)"

data class Capture(
    val time: Long,
    val source: String,
    val rawText: String,
    val result: IngestResult,
)

object CaptureLog {
    private const val PREFS = "captures"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 50

    private val entries = CopyOnWriteArrayList<Capture>()
    private var context: Context? = null

    val all: List<Capture> get() = entries

    // shortcut: SharedPreferences stores only raw text and re-runs extraction on load;
    // replace with Room when the app takes shape.
    fun init(ctx: Context) {
        if (context != null) return
        context = ctx.applicationContext
        val raw = context!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val source = item.getString("source")
                val text = item.getString("text")
                val time = item.getLong("time")
                val result = when {
                    source == SHARE_SOURCE -> ingestSharedText(text)
                    source.startsWith(GmailSync.SOURCE_PREFIX) ->
                        ingestEmail(source.removePrefix(GmailSync.SOURCE_PREFIX), null, text)
                    else -> ingestNotification(source, text, Date(time))
                }
                entries.add(Capture(time, source, text, result))
            }
        } catch (_: Exception) {
            entries.clear()
        }
    }

    fun add(capture: Capture) {
        // apps re-post the same text on notification updates; skip consecutive duplicates
        if (entries.firstOrNull()?.let { it.source == capture.source && it.rawText == capture.rawText } == true) return
        entries.add(0, capture)
        while (entries.size > MAX_ENTRIES) entries.removeAt(entries.size - 1)
        persist()
    }

    fun clear() {
        entries.clear()
        persist()
    }

    private fun persist() {
        val ctx = context ?: return
        val array = JSONArray()
        for (entry in entries) {
            array.put(JSONObject().put("time", entry.time).put("source", entry.source).put("text", entry.rawText))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}

class HabungNotificationListener : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        CaptureLog.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        // Gmail notification is not a financial app: it only triggers a Gmail API sync.
        if (pkg == GmailSync.GMAIL_PACKAGE) {
            GmailSync.trigger(this)
            return
        }
        if (!isAllowedPackage(pkg)) return
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = if (bigText.length > text.length) bigText else text
        if (title.isBlank() && body.isBlank()) return
        val full = listOf(title, body).filter { it.isNotBlank() }.joinToString("\n")
        val result = ingestNotification(pkg, full, Date(sbn.postTime))
        CaptureLog.add(Capture(System.currentTimeMillis(), pkg, full, result))
    }
}