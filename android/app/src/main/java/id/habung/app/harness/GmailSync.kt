// Gmail API integration (TDD §6.3.2): OAuth 2.0 via Google Identity Services
// (AuthorizationClient, on-device, no backend) + Gmail REST read-only.
// Real-time trigger: an incoming Gmail notification (com.google.android.gm) starts a sync.
package id.habung.app.harness

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean

data class GmailSyncOutcome(val totalListed: Int, val newMessages: Int)

object GmailSync {
    const val GMAIL_PACKAGE = "com.google.android.gm"
    const val GMAIL_READONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
    const val SOURCE_PREFIX = "gmail: "

    private const val PREFS = "gmail"
    private const val KEY_TOKEN = "access_token"
    private const val KEY_TOKEN_AT = "access_token_at"
    private const val KEY_SEEN = "seen_ids"
    private const val TOKEN_TTL_MS = 50 * 60 * 1000L // Google access token ~1h; re-authorize before that
    private const val MAX_SEEN = 300
    private const val TRIGGER_THROTTLE_MS = 15_000L

    private val running = AtomicBoolean(false)

    @Volatile
    private var lastTriggerAt = 0L

    // shortcut: access token is stored in app-private SharedPreferences (not EncryptedSharedPreferences yet);
    // acceptable for the test harness, replace when moving to hardening.
    fun cachedToken(ctx: Context): String? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        val at = prefs.getLong(KEY_TOKEN_AT, 0L)
        return if (System.currentTimeMillis() - at < TOKEN_TTL_MS) token else null
    }

    fun saveToken(ctx: Context, token: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_TOKEN_AT, System.currentTimeMillis())
            .apply()
    }

    fun clearToken(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_TOKEN).remove(KEY_TOKEN_AT).apply()
    }

    fun isConnected(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_TOKEN)

    fun buildRequest(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(GMAIL_READONLY_SCOPE)))
        .build()

    // true when a token was returned; false when user consent UI is still needed
    fun handleAuthorizationResult(ctx: Context, result: AuthorizationResult): Boolean {
        if (result.hasResolution()) return false
        val token = result.accessToken ?: return false
        if (token.isBlank()) return false
        saveToken(ctx, token)
        return true
    }

    // Re-acquire an access token without UI. Works with app context and only when consent still exists.
    fun refreshSilently(ctx: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = ctx.applicationContext
        Identity.getAuthorizationClient(app).authorize(buildRequest())
            .addOnSuccessListener { result -> onDone?.invoke(handleAuthorizationResult(app, result)) }
            .addOnFailureListener { onDone?.invoke(false) }
    }

    // Real-time trigger from notification listener: throttled, silent refresh + sync.
    fun trigger(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - lastTriggerAt < TRIGGER_THROTTLE_MS) return
        lastTriggerAt = now
        val app = ctx.applicationContext
        if (cachedToken(app) != null) {
            syncInBackground(app, null)
        } else {
            refreshSilently(app) { ok -> if (ok) syncInBackground(app, null) }
        }
    }

    fun syncInBackground(ctx: Context, onDone: ((GmailSyncOutcome?, String?) -> Unit)?) {
        val app = ctx.applicationContext
        val token = cachedToken(app)
        if (token == null) {
            onDone?.invoke(null, "no token yet / expired — open the app then tap Sync Gmail")
            return
        }
        if (!running.compareAndSet(false, true)) return
        Thread {
            try {
                val outcome = performSync(app, token)
                Handler(Looper.getMainLooper()).post { onDone?.invoke(outcome, null) }
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                if (msg.startsWith("HTTP 401")) clearToken(app)
                Handler(Looper.getMainLooper()).post { onDone?.invoke(null, msg) }
            } finally {
                running.set(false)
            }
        }.start()
    }

    private fun performSync(ctx: Context, token: String): GmailSyncOutcome {
        val query = "from:(" + ALLOWED_EMAIL_DOMAINS.joinToString(" OR ") + ") newer_than:7d"
        val listUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=10&q=" +
            URLEncoder.encode(query, "UTF-8")
        val messages = JSONObject(httpGet(listUrl, token)).optJSONArray("messages")
            ?: return GmailSyncOutcome(0, 0)

        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN, emptySet())!!.toMutableSet()
        var newMessages = 0
        // oldest first, so CaptureLog (newest on top) reads naturally
        for (i in messages.length() - 1 downTo 0) {
            val id = messages.getJSONObject(i).getString("id")
            if (id in seen) continue
            val message = JSONObject(
                httpGet("https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=full", token),
            )
            val email = extractEmail(message)
            val result = ingestEmail(email.from, email.subject, email.body)
            val raw = listOf(email.subject, email.body).filter { it.isNotBlank() }.joinToString("\n")
            CaptureLog.add(Capture(System.currentTimeMillis(), "$SOURCE_PREFIX${email.from}", raw, result))
            seen.add(id)
            newMessages++
        }
        if (newMessages > 0 || seen.size > MAX_SEEN) {
            val trimmed = if (seen.size > MAX_SEEN) seen.toList().takeLast(MAX_SEEN).toSet() else seen
            prefs.edit().putStringSet(KEY_SEEN, trimmed).apply()
        }
        return GmailSyncOutcome(messages.length(), newMessages)
    }

    private data class EmailText(val from: String, val subject: String, val body: String)

    private fun extractEmail(message: JSONObject): EmailText {
        val payload = message.getJSONObject("payload")
        val headers = payload.optJSONArray("headers") ?: JSONArray()
        var fromHeader = ""
        var subject = ""
        for (i in 0 until headers.length()) {
            val header = headers.getJSONObject(i)
            when (header.getString("name").lowercase()) {
                "from" -> fromHeader = header.getString("value")
                "subject" -> subject = header.getString("value")
            }
        }
        // "BCA <noreply@bca.co.id>" -> "noreply@bca.co.id"
        val from = Regex("<([^>]+)>").find(fromHeader)?.groupValues?.get(1)?.trim() ?: fromHeader.trim()
        val plain = StringBuilder()
        val html = StringBuilder()
        collectBodies(payload, plain, html)
        val body = if (plain.isNotBlank()) plain.toString() else stripHtml(html.toString())
        return EmailText(from, subject, body)
    }

    private fun collectBodies(part: JSONObject, plain: StringBuilder, html: StringBuilder) {
        val mime = part.optString("mimeType")
        val data = part.optJSONObject("body")?.optString("data").orEmpty()
        if (data.isNotEmpty()) {
            val text = String(Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
            when {
                mime == "text/plain" -> plain.append(text).append('\n')
                mime == "text/html" -> html.append(text).append('\n')
            }
        }
        val parts = part.optJSONArray("parts") ?: return
        for (i in 0 until parts.length()) collectBodies(parts.getJSONObject(i), plain, html)
    }

    private fun stripHtml(html: String): String =
        html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun httpGet(url: String, token: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${text.take(200)}")
            return text
        } finally {
            conn.disconnect()
        }
    }
}