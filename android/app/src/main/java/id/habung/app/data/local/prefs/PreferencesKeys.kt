package id.habung.app.data.local.prefs

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * DataStore preference keys placeholder.
 * TODO(M1/M12): implement repository + store sensitive tokens via Keystore-backed storage.
 */
object PreferencesKeys {
    val ACCESS_TOKEN = stringPreferencesKey("access_token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val TIMEZONE = stringPreferencesKey("timezone")
    val CURRENCY = stringPreferencesKey("currency")
    val SUBSCRIPTIONS_ENABLED = booleanPreferencesKey("subscriptions_enabled")
}
