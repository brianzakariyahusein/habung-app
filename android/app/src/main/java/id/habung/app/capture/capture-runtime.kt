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
 * Wires the capture components to the backend client. Initialized once in
 * [id.habung.app.HabungApplication] using providers so background workers and
 * notification listeners work even when MainActivity was never opened.
 */
object CaptureRuntime {
    @Volatile
    private var apiFactory: (() -> BackendCaptureApi?)? = null

    fun initialize(
        baseUrlProvider: () -> String,
        accessTokenProvider: AccessTokenProvider,
        tokenRefresher: (() -> Boolean)? = null,
    ) {
        apiFactory = {
            val baseUrl = baseUrlProvider().trim().trimEnd('/')
            if (baseUrl.isBlank()) null else BackendCaptureApi(baseUrl, accessTokenProvider, tokenRefresher)
        }
    }

    fun clear() {
        apiFactory = null
    }

    internal fun api(): BackendCaptureApi? = apiFactory?.invoke()
}
