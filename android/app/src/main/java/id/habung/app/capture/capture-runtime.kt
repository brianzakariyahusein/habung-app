package id.habung.app.capture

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
 */
object CaptureRuntime {
    @Volatile
    private var apiProvider: (() -> BackendCaptureApi?)? = null

    fun initialize(baseUrl: String, accessTokenProvider: AccessTokenProvider) {
        val normalized = baseUrl.trim().trimEnd('/')
        apiProvider = { BackendCaptureApi(normalized, accessTokenProvider) }
    }

    fun clear() {
        apiProvider = null
    }

    internal fun api(): BackendCaptureApi? = apiProvider?.invoke()
}
