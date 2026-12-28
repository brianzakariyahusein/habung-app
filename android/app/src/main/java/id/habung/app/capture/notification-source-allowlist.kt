package id.habung.app.capture

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Package allowlist used by [HabungNotificationListenerService]. The list is
 * synced from GET /v1/notification-sources and cached as non-sensitive config
 * in app-private SharedPreferences. Without a synced list the listener fails
 * closed: no notification is captured.
 */
class NotificationSourceAllowlist(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun save(config: NotificationSourceConfig) {
        val json = JSONObject()
            .put("packageNames", JSONArray(config.packageNames.sorted()))
            .put("emailDomains", JSONArray(config.emailDomains.sorted()))
            .put("parserVersion", config.parserVersion)
        preferences.edit().putString(KEY_CONFIG, json.toString()).apply()
    }

    @Synchronized
    fun load(): NotificationSourceConfig? {
        val raw = preferences.getString(KEY_CONFIG, null) ?: return null
        return try {
            val json = JSONObject(raw)
            NotificationSourceConfig(
                packageNames = readStrings(json.optJSONArray("packageNames")).toSet(),
                emailDomains = readStrings(json.optJSONArray("emailDomains")).toSet(),
                parserVersion = json.optString("parserVersion"),
            )
        } catch (_: Exception) {
            null
        }
    }

    fun isAllowedPackage(packageName: String): Boolean {
        val config = load() ?: return false
        return packageName in config.packageNames
    }

    fun hasSynced(): Boolean = load() != null

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_CONFIG).apply()
    }

    private fun readStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }
    }

    companion object {
        private const val PREFERENCES_NAME = "habung-capture-allowlist"
        private const val KEY_CONFIG = "config"
    }
}
