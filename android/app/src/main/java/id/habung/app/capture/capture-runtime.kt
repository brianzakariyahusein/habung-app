package id.habung.app.capture

import id.habung.app.data.ApiClient
import id.habung.app.data.SessionStore

/**
 * Session boundary owned by the app/data layer (authentication + Android Keystore).
 * Capture components never persist tokens; they read a short-lived access token at
 * request time through this provider.
 */
fun interface AccessTokenProvider {
    fun accessToken(): String?
}

/**
 * Wires the capture components to the backend client. The app layer calls
 * [initialize] once the backend base URL is known (and clears it on logout).
 * [refreshSession] is optional and lets workers recover from a 401 response once
 * before giving up and retrying later.
 */
object CaptureRuntime {
    @Volatile
    private var apiProvider: (() -> BackendCaptureApi?)? = null

    fun initialize(
        baseUrl: String,
        accessTokenProvider: AccessTokenProvider,
        refreshSession: (() -> Boolean)? = null,
    ) {
        val normalized = baseUrl.trim().trimEnd('/')
        apiProvider = {
            BackendCaptureApi(normalized, accessTokenProvider, refreshSession)
        }
    }

    fun initializeFor(session: SessionStore) {
        val api = ApiClient(session)
        initialize(
            baseUrl = session.baseUrl,
            accessTokenProvider = AccessTokenProvider { session.accessToken() },
            refreshSession = { api.refreshSession() },
        )
    }

    fun clear() {
        apiProvider = null
    }

    internal fun api(): BackendCaptureApi? = apiProvider?.invoke()
}
