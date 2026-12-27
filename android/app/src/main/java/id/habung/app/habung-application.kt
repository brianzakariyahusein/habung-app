package id.habung.app

import android.app.Application
import id.habung.app.capture.AccessTokenProvider
import id.habung.app.capture.CaptureRuntime
import id.habung.app.data.ApiClient
import id.habung.app.data.SessionStore
import id.habung.app.data.SessionTokenRefresher

/**
 * Process-level wiring. Capture runtime is initialized here (not only in
 * MainActivity) so notification listeners and background workers keep working
 * after the UI is closed or the process is restarted.
 */
class HabungApplication : Application() {
    val sessionStore: SessionStore by lazy { SessionStore(this) }
    val tokenRefresher: SessionTokenRefresher by lazy { SessionTokenRefresher(sessionStore) }
    val apiClient: ApiClient by lazy { ApiClient(sessionStore, tokenRefresher) }

    override fun onCreate() {
        super.onCreate()
        CaptureRuntime.initialize(
            baseUrlProvider = { sessionStore.baseUrl },
            accessTokenProvider = AccessTokenProvider { sessionStore.accessToken() },
            tokenRefresher = { tokenRefresher.refresh() },
        )
    }
}
