package id.habung.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import id.habung.app.capture.AccessTokenProvider
import id.habung.app.capture.CaptureRuntime
import id.habung.app.capture.FileNotificationOutbox
import id.habung.app.capture.GmailSyncScheduler
import id.habung.app.capture.NotificationFlushScheduler
import id.habung.app.capture.NotificationSourceAllowlist
import id.habung.app.capture.NotificationSourceSyncScheduler
import id.habung.app.data.ApiClient
import id.habung.app.data.SessionStore
import id.habung.app.databinding.ActivityMainBinding
import id.habung.app.ui.actions.CaptureActions
import id.habung.app.ui.actions.DebugActions
import id.habung.app.ui.actions.ManageActions
import id.habung.app.ui.actions.TransactionActions
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.ChromeAware
import id.habung.app.ui.common.Kit
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import id.habung.app.ui.pages.activity.ActivityFragment
import id.habung.app.ui.pages.auth.AuthFragment
import id.habung.app.ui.pages.auth.SplashFragment
import id.habung.app.ui.pages.chat.ChatFragment
import id.habung.app.ui.pages.home.HomeFragment
import id.habung.app.ui.pages.manage.ManageFragment
import id.habung.app.ui.pages.profile.ProfileFragment
import id.habung.app.ui.sheets.NotificationsSheet
import id.habung.app.ui.sheets.TransactionSheets
import org.json.JSONObject

/**
 * Single-activity host: owns the floating shell (top bar, page container,
 * bottom nav, Chat AI pill), the fragment back stack, chrome modes, system
 * bars, session logout and the shared CSV export helper.
 */
class MainActivity : AppCompatActivity() {
    lateinit var session: SessionStore
        private set
    lateinit var api: ApiClient
        private set
    lateinit var transactionActions: TransactionActions
        private set
    lateinit var manageActions: ManageActions
        private set
    lateinit var captureActions: CaptureActions
        private set
    lateinit var debugActions: DebugActions
        private set
    val kit: Kit by lazy { Kit(this) }

    private lateinit var binding: ActivityMainBinding
    var currentTab: String = "home"
        private set
    /** Tab the Aktivitas page should show next time it is created (e.g. after adding a routine). */
    var activityInitialTab: String = "transactions"
    /** Bumped after every successful mutation so visible pages refresh. */
    var dataVersion: Long = 0L
        private set
    /** Budget warning overlay is shown at most once per app session. */
    var warnedBudgetThisSession: Boolean = false
    /** True while the shell (top bar / bottom nav) is shown; drives system-bar inset padding. */
    private var shellMode: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as HabungApplication
        session = app.sessionStore
        api = app.apiClient
        transactionActions = TransactionActions(this, api)
        manageActions = ManageActions(this, api)
        captureActions = CaptureActions(this, api)
        debugActions = DebugActions(this, api)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // targetSdk 35+ draws edge-to-edge: inset the shell below the status bar and above the
        // navigation bar / keyboard. Auth + splash screens handle their own insets in XML.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            if (shellMode) {
                val bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            } else {
                v.setPadding(0, 0, 0, 0)
            }
            insets
        }
        binding.topBar.onBellClick = { NotificationsSheet.show(this) }
        binding.bottomNav.onTabSelected = { tab ->
            if (tab == "add") TransactionSheets.showChooser(this) else showTab(tab)
        }
        binding.chatFab.setOnClickListener { openChat() }
        supportFragmentManager.addOnBackStackChangedListener { refreshChrome() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                } else if (!session.isLoggedIn()) {
                    finish()
                } else if (currentTab != "home") {
                    showTab("home")
                } else {
                    finish()
                }
            }
        })

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getString(KEY_TAB, "home")
            if (session.isLoggedIn()) {
                initCaptureRuntime()
                setShellMode(true)
                refreshChrome()
            } else {
                val onSplash = supportFragmentManager.findFragmentById(R.id.pageContainer) is SplashFragment
                hideShell()
                if (onSplash) applySplashSystemBars() else applyAuthSystemBars()
            }
        } else if (session.isLoggedIn()) {
            enterShell(coldStart = true)
        } else {
            showSplash()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTab)
    }

    private fun replacePage(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.pageContainer, fragment)
            .commit()
        try {
            supportFragmentManager.executePendingTransactions()
        } catch (_: Exception) {
        }
    }

    /** Brand splash from the Auth Page design, shown on cold start while logged out. */
    private fun showSplash() {
        hideShell()
        applySplashSystemBars()
        replacePage(SplashFragment())
    }

    /** Login / register screen from the Auth Page design (also used after logout). */
    fun showAuth() {
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        hideShell()
        applyAuthSystemBars()
        replacePage(AuthFragment())
    }

    private fun hideShell() {
        binding.topBar.visibility = View.GONE
        binding.bottomNav.visibility = View.GONE
        binding.chatFab.visibility = View.GONE
        binding.bottomNav.setActiveTab("")
        shellMode = false
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun setShellMode(on: Boolean) {
        if (shellMode != on) {
            shellMode = on
            ViewCompat.requestApplyInsets(binding.root)
        }
    }

    fun onAuthenticated() {
        enterShell(coldStart = false)
    }

    private fun enterShell(coldStart: Boolean) {
        initCaptureRuntime()
        applyShellSystemBars()
        currentTab = "home"
        showTab("home")
        NotificationSourceSyncScheduler.enqueue(this)
        NotificationFlushScheduler.enqueue(this)
        GmailSyncScheduler.enqueue(this)
        refreshUnread()
        if (coldStart) applyPreferredHome()
    }

    /** Applies the "Halaman awal" preference + date format on a cold start. */
    private fun applyPreferredHome() {
        Ui.background {
            val res = api.request("GET", "/users/me")
            if (!res.ok) return@background
            val prefs = try {
                res.jsonObject().optJSONObject("preferences")
            } catch (_: Exception) {
                null
            } ?: return@background
            Ui.post {
                Ui.optString(prefs, "dateFormat").takeIf { it.isNotBlank() }?.let { Ui.dateStyle = it }
                val home = when (Ui.optString(prefs, "homePage").uppercase()) {
                    "AKTIVITAS", "ACTIVITY" -> "activity"
                    "KELOLA", "MANAGE" -> "manage"
                    "PROFILE", "PROFIL" -> "profile"
                    else -> "home"
                }
                if (home != "home" && currentTab == "home" && supportFragmentManager.backStackEntryCount == 0 && session.isLoggedIn()) {
                    showTab(home)
                }
            }
        }
    }

    private fun applySplashSystemBars() {
        setSystemBars(R.color.habung_auth_splash_bg, R.color.habung_auth_splash_bg, lightStatusIcons = false, lightNavigationIcons = false)
    }

    private fun applyAuthSystemBars() {
        setSystemBars(R.color.habung_auth_bg, R.color.habung_auth_bg, lightStatusIcons = true, lightNavigationIcons = true)
    }

    private fun applyShellSystemBars() {
        setSystemBars(R.color.hb_bg, R.color.hb_bg, lightStatusIcons = true, lightNavigationIcons = true)
    }

    @Suppress("DEPRECATION")
    private fun setSystemBars(
        statusBar: Int,
        navigationBar: Int,
        lightStatusIcons: Boolean,
        lightNavigationIcons: Boolean,
    ) {
        window.statusBarColor = ContextCompat.getColor(this, statusBar)
        window.navigationBarColor = ContextCompat.getColor(this, navigationBar)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = lightStatusIcons
        controller.isAppearanceLightNavigationBars = lightNavigationIcons
    }

    private fun initCaptureRuntime() {
        val app = application as HabungApplication
        CaptureRuntime.initialize(
            baseUrlProvider = { session.baseUrl },
            accessTokenProvider = AccessTokenProvider { session.accessToken() },
            tokenRefresher = { app.tokenRefresher.refresh() },
        )
    }

    // ---------------- navigation ----------------
    fun showTab(tab: String) {
        if (!session.isLoggedIn()) {
            showAuth()
            return
        }
        supportFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        currentTab = when (tab) {
            "activity", "manage", "profile" -> tab
            else -> "home"
        }
        val fragment = when (currentTab) {
            "activity" -> ActivityFragment()
            "manage" -> ManageFragment()
            "profile" -> ProfileFragment()
            else -> HomeFragment()
        }
        setShellMode(true)
        replacePage(fragment)
        binding.bottomNav.setActiveTab(currentTab)
        refreshChrome()
        refreshUnread()
    }

    /** Pushes a sub page on the back stack; its [ChromeAware.chrome] controls the shell. */
    fun open(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.pageContainer, fragment)
            .addToBackStack(null)
            .commit()
        try {
            supportFragmentManager.executePendingTransactions()
        } catch (_: Exception) {
        }
        refreshChrome()
    }

    /** Opens the Habung AI chat as a pushed page (keeps the current tab highlighted on return). */
    fun openChat(prompt: String? = null) {
        val fragment = ChatFragment().apply {
            if (!prompt.isNullOrBlank()) arguments = Bundle().apply { putString(ChatFragment.ARG_PROMPT, prompt) }
        }
        open(fragment)
    }

    fun refreshChrome() {
        if (!session.isLoggedIn()) return
        val fragment = supportFragmentManager.findFragmentById(R.id.pageContainer)
        val chrome = (fragment as? ChromeAware)?.chrome() ?: Chrome.MAIN
        binding.topBar.visibility = if (chrome.topBar) View.VISIBLE else View.GONE
        binding.bottomNav.visibility = if (chrome.bottomNav) View.VISIBLE else View.GONE
        binding.chatFab.visibility = if (chrome.chatFab) View.VISIBLE else View.GONE
        val navTab = (fragment as? ChromeAware)?.navTab() ?: currentTab
        binding.bottomNav.setActiveTab(navTab)
        if (chrome.topBar || chrome.bottomNav || chrome.chatFab) applyShellSystemBars()
    }

    fun refreshUnread() {
        if (!session.isLoggedIn()) return
        Ui.background {
            val res = api.request("GET", "/notifications/unread-count")
            if (!res.ok) return@background
            val count = try {
                res.jsonObject().optInt("unreadCount")
            } catch (_: Exception) {
                0
            }
            Ui.post { binding.topBar.setUnreadCount(count) }
        }
    }

    fun notifyDataChanged() {
        dataVersion++
        val fragment = supportFragmentManager.findFragmentById(R.id.pageContainer)
        (fragment as? id.habung.app.ui.common.BasePageFragment)?.onHostDataChanged()
        refreshUnread()
    }

    fun editBaseUrlDialog() {
        Ui.form(
            this,
            "URL Backend",
            listOf(FormField("baseUrl", "URL Backend", FormFieldType.TEXT, session.baseUrl)),
            "Simpan",
        ) { values ->
            val value = values["baseUrl"].orEmpty()
            if (value.isNotEmpty()) {
                session.baseUrl = value
                if (session.isLoggedIn()) {
                    initCaptureRuntime()
                    NotificationSourceSyncScheduler.enqueue(this)
                    showTab(currentTab)
                } else {
                    showAuth()
                }
            }
        }
    }

    /** Legacy JSON submit helper kept for the old test actions (ManageActions/TransactionActions/CaptureActions). */
    fun submitRequest(
        method: String,
        path: String,
        body: JSONObject,
        title: String,
        reloadTab: String? = null,
    ) {
        val idempotencyKey = if (method == "POST") ApiClient.newIdempotencyKey() else null
        Ui.background {
            val result = api.request(method, path, body, idempotencyKey = idempotencyKey)
            Ui.post {
                if (result.ok) {
                    Ui.showPretty(this, "$title berhasil", result.pretty())
                    notifyDataChanged()
                    if (reloadTab != null && currentTab == reloadTab) showTab(reloadTab)
                } else {
                    Ui.showPretty(
                        this,
                        "$title gagal (${result.status})",
                        result.errorSummary() + "\n\n" + result.pretty(),
                    )
                }
            }
        }
    }

    // ---------------- export helper ----------------
    /**
     * Creates an ACTIVITY CSV export, waits briefly for the job, requests a
     * download URL and opens it in the browser. Runs entirely off the main thread.
     */
    fun exportCsvAndOpen(onStatus: (String) -> Unit) {
        Ui.background {
            var res = api.request(
                "POST",
                "/exports",
                JSONObject().put("source", "ACTIVITY").put("format", "CSV"),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            )
            if (!res.ok) {
                Ui.post { onStatus("Gagal membuat ekspor: " + res.errorSummary().lineSequence().first()) }
                return@background
            }
            val job = res.jsonObject()
            val id = Ui.optString(job, "id")
            var status = Ui.optString(job, "status")
            var attempts = 0
            while (status != "READY" && status != "FAILED" && attempts < 6) {
                Thread.sleep(600)
                res = api.request("GET", "/exports/$id")
                status = if (res.ok) Ui.optString(res.jsonObject(), "status") else ""
                attempts++
            }
            if (status != "READY") {
                Ui.post { onStatus(if (status == "FAILED") "Ekspor gagal diproses." else "Ekspor sedang diproses. Coba lagi sebentar lagi.") }
                return@background
            }
            val urlRes = api.request("POST", "/exports/$id/download-url", JSONObject(), idempotencyKey = ApiClient.newIdempotencyKey())
            if (!urlRes.ok) {
                Ui.post { onStatus("Gagal mengambil tautan unduhan: " + urlRes.errorSummary().lineSequence().first()) }
                return@background
            }
            val json = urlRes.jsonObject()
            val url = Ui.optString(json, "url")
            Ui.post {
                onStatus("Ekspor siap (${json.optLong("rowCount")} baris). Membuka tautan unduhan…")
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                    Ui.showMessage(this, "Tautan unduhan", url)
                }
            }
        }
    }

    // ---------------- logout ----------------
    private fun clearLocalSession() {
        session.clearAuth()
        CaptureRuntime.clear()
        NotificationSourceAllowlist(this).clear()
        FileNotificationOutbox(this).clear()
    }

    fun logout() {
        val refreshToken = session.refreshToken()
        Ui.background {
            if (refreshToken != null) {
                api.request("POST", "/auth/logout", JSONObject().put("refreshToken", refreshToken))
            }
            Ui.post {
                clearLocalSession()
                showAuth()
                kit.toast("Kamu sudah keluar.")
            }
        }
    }

    fun logoutAll() {
        Ui.background {
            api.request("POST", "/auth/logout-all", JSONObject(), idempotencyKey = ApiClient.newIdempotencyKey())
            Ui.post {
                clearLocalSession()
                showAuth()
                kit.toast("Semua perangkat telah dikeluarkan.")
            }
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        Ui.background {
            val res = api.request("DELETE", "/users/me")
            Ui.post {
                if (res.ok) {
                    clearLocalSession()
                    showAuth()
                    onDone()
                } else {
                    Ui.showMessage(this, "Gagal menghapus akun", res.errorSummary())
                }
            }
        }
    }

    companion object {
        private const val KEY_TAB = "current_tab"
    }
}
