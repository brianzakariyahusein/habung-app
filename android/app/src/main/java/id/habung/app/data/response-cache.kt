package id.habung.app.data

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Local JSON response cache for GET pages so previously loaded data renders
 * instantly (including offline). Entries are scoped by user + backend base URL
 * and expire after [TTL_MS]; the network refresh still runs in the background
 * and replaces the cached body when it changes.
 */
class ResponseCache(context: Context, private val session: SessionStore) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun get(path: String, query: Map<String, String> = emptyMap()): ApiResult? {
        val key = cacheKey(path, query)
        val raw = preferences.getString(key, null) ?: return null
        return try {
            val json = JSONObject(raw)
            val savedAt = json.optLong("savedAt", 0L)
            if (savedAt <= 0L || System.currentTimeMillis() - savedAt > TTL_MS) {
                preferences.edit().remove(key).apply()
                return null
            }
            val body = json.optString("body")
            if (body.isBlank()) null else ApiResult(200, body)
        } catch (_: Exception) {
            null
        }
    }

    fun put(path: String, query: Map<String, String> = emptyMap(), result: ApiResult) {
        if (!result.ok || result.body.isBlank() || result.body.length > MAX_BODY_CHARS) return
        val key = cacheKey(path, query)
        val json = JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("body", result.body)
        preferences.edit().putString(key, json.toString()).apply()
        if (preferences.all.size > MAX_ENTRIES) prune()
    }

    @Synchronized
    fun clear() {
        preferences.edit().clear().apply()
    }

    private fun cacheKey(path: String, query: Map<String, String>): String {
        val queryString = query.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        val raw = "${session.userId().orEmpty()}|${session.baseUrl}|$path|$queryString"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return "c_" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun prune() {
        val now = System.currentTimeMillis()
        val editor = preferences.edit()
        val entries = preferences.all.entries.sortedBy { (it.value as? String)?.length ?: 0 }
        var expired = 0
        for ((key, value) in entries) {
            try {
                val savedAt = JSONObject(value as String).optLong("savedAt", 0L)
                if (now - savedAt > TTL_MS || entries.size - expired > MAX_ENTRIES) {
                    editor.remove(key)
                    expired++
                }
            } catch (_: Exception) {
                editor.remove(key)
                expired++
            }
        }
        editor.apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "habung-response-cache"
        private const val TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_BODY_CHARS = 400_000
        private const val MAX_ENTRIES = 120
    }
}
