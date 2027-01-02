package id.habung.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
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
import id.habung.app.data.ResponseCache
import id.habung.app.data.SessionStore
import id.habung.app.databinding.ActivityMainBinding
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.ChromeAware
import id.habung.app.ui.common.Kit
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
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
 * bottom nav), the fragment back stack, chrome modes, system bars, session
 * logout and the shared CSV export helper.
 */
class MainActivity : AppCompatActivity() {
    lateinit var session: SessionStore
        private set
    lateinit var api: ApiClient
        private set
    val cache: ResponseCache by lazy { ResponseCache(applicationContext, session) }
    val kit: Kit by lazy { Kit(this) }

    private lateinit var binding: ActivityMainBinding
    var currentTab: String = "home"
        private set
    /** Tab the Aktivitas page should show next time it is created (e.g. after adding a routine). */
    var activityInitialTab: String = "transactions"
    /** Account filter queued for the next Aktivitas page creation (set from Detail akun). */
    private var pendingActivityAccount: Pair<String, String>? = null
    /** Bumped after every successful mutation so visible pages refresh. */
    var dataVersion: Long = 0L
        private set
    /** Budget warning overlay is shown at most once per app session. */
    var warnedBudgetThisSession: Boolean = false
    /** True while the shell (top bar / bottom nav) is shown; drives system-bar inset padding. */
    private var shellMode: Boolean = false
    /** True while the bottom-nav (+) radial quick menu is open. */
    private var navMenuOpen: Boolean = false
    /** Full-screen overlay (scrim + radial actions) drawn above the shell when open. */
    private var navMenuOverlay: FrameLayout? = null
    /** Action buttons currently fanned out, used to animate them back into (+). */
    private var navMenuActions: List<Triple<View, Float, Float>> = emptyList()
    /** Center AI button shown in the (+) slot while the menu is open. */
    private var navMenuCenter: View? = null
    /** Guards menu close animation callbacks against a quick reopen. */
    private var navMenuSerial: Int = 0
    /** Timestamp of the last automatic capture/sync refresh so foreground resumes stay light. */
    private var lastCaptureRefreshAt: Long = 0L
    /** Current system navigation bar / home indicator inset height, used for the (+) menu anchor. */
    private var navBarInsetBottomPx: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as HabungApplication
        session = app.sessionStore
        api = app.apiClient

        // Draw edge-to-edge with a transparent navigation bar so the system gesture bar has no
        // separate coloured background; the shell handles its own system-bar/IME insets.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Inset the shell below the status bar. The bottom area is handled by the bottom
        // navigation background itself (extending behind the gesture pill / 3-button nav) or
        // by the page container when the bottom nav is hidden, so the system indicator keeps
        // the same background colour as the navbar/app.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            if (shellMode) {
                val bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                )
                val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime()) && ime.bottom > 0
                val navInset = if (imeVisible) 0 else navBars.bottom
                navBarInsetBottomPx = navInset
                v.setPadding(bars.left, bars.top, bars.right, if (imeVisible) ime.bottom else 0)
                binding.bottomNav.setBottomInset(navInset)
                val bottomNavShowing = binding.bottomNav.visibility == View.VISIBLE
                val pageBottom = if (imeVisible || bottomNavShowing) 0 else bars.bottom
                binding.pageContainer.setPadding(0, 0, 0, pageBottom)
            } else {
                navBarInsetBottomPx = 0
                v.setPadding(0, 0, 0, 0)
                binding.bottomNav.setBottomInset(0)
                binding.pageContainer.setPadding(0, 0, 0, 0)
            }
            insets
        }
        binding.topBar.onBellClick = { NotificationsSheet.show(this) }
        binding.bottomNav.onTabSelected = { tab ->
            if (tab == "add") openNavMenu() else showTab(tab)
        }
        setupNavMenu()
        supportFragmentManager.addOnBackStackChangedListener {
            refreshChrome()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (navMenuOpen) {
                    closeNavMenu()
                } else if (supportFragmentManager.backStackEntryCount > 0) {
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

    override fun onResume() {
        super.onResume()
        if (!session.isLoggedIn()) return
        val now = System.currentTimeMillis()
        if (now - lastCaptureRefreshAt > CAPTURE_REFRESH_INTERVAL_MS) {
            lastCaptureRefreshAt = now
            NotificationSourceSyncScheduler.enqueue(this)
            NotificationFlushScheduler.enqueue(this)
            GmailSyncScheduler.syncImmediate(this)
            refreshUnread()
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
        closeNavMenu(animated = false)
        binding.topBar.visibility = View.GONE
        binding.bottomNav.visibility = View.GONE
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
        lastCaptureRefreshAt = System.currentTimeMillis()
        NotificationSourceSyncScheduler.enqueue(this)
        NotificationFlushScheduler.enqueue(this)
        GmailSyncScheduler.syncImmediate(this)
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

    private fun setSystemBars(
        statusBar: Int,
        navigationBar: Int,
        lightStatusIcons: Boolean,
        lightNavigationIcons: Boolean,
    ) {
        window.statusBarColor = ContextCompat.getColor(this, statusBar)
        // Always keep the gesture/navigation bar transparent (no coloured strip behind it).
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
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
        closeNavMenu()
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

    /** Opens the Aktivitas tab pre-filtered to a single account (from Detail akun). */
    fun openActivityForAccount(accountId: String, accountName: String) {
        activityInitialTab = "transactions"
        pendingActivityAccount = accountId to accountName
        showTab("activity")
    }

    /** Returns and clears the queued Aktivitas account filter, if any. */
    fun consumePendingActivityAccount(): Pair<String, String>? {
        val pending = pendingActivityAccount
        pendingActivityAccount = null
        return pending
    }

    /** Pushes a sub page on the back stack; its [ChromeAware.chrome] controls the shell. */
    fun open(fragment: Fragment) {
        closeNavMenu()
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
        val navTab = (fragment as? ChromeAware)?.navTab() ?: currentTab
        binding.bottomNav.setActiveTab(navTab)
        if (chrome.topBar || chrome.bottomNav) applyShellSystemBars()
        ViewCompat.requestApplyInsets(binding.root)
    }

    // ---------------- bottom-nav (+) radial quick menu ----------------

    /** Full-screen layer for the (+) menu: transparent tap-catcher, 3 round actions and the AI button. */
    private fun setupNavMenu() {
        val overlay = FrameLayout(this)
        overlay.visibility = View.GONE
        // No dimmed scrim behind the menu (per design revision): tapping outside still closes it.
        overlay.isClickable = true
        overlay.setOnClickListener { closeNavMenu() }
        binding.root.addView(
            overlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        navMenuOverlay = overlay
    }

    private data class NavAction(
        val label: String,
        val iconRes: Int,
        val kind: String,
        val dxDp: Float,
        val dyDp: Float,
        val bgColor: Int,
        val tintColor: Int,
    )

    /**
     * Figma navigation spec: pressing (+) shows three soft-coloured round buttons around the (+)
     * slot (blue transfer on top, red expense on the left, green income on the right) while the (+)
     * itself turns into the AI button. Tapping outside, a nav tab, back, or any action closes it.
     */
    private fun openNavMenu() {
        if (!session.isLoggedIn() || navMenuOpen || binding.bottomNav.visibility != View.VISIBLE) return
        val overlay = navMenuOverlay ?: return
        val k = kit
        val contentW = (binding.root.width - binding.root.paddingLeft - binding.root.paddingRight).toFloat()
        val contentH = (binding.root.height - binding.root.paddingTop - binding.root.paddingBottom).toFloat()
        if (contentW <= 0f || contentH <= 0f) return
        val cx = contentW / 2f
        // Center of the (+) circle: nav height 66dp - half of the 46dp button, above the
        // system navigation bar inset that is padded inside the bottom nav background.
        val cy = contentH - navBarInsetBottomPx - k.dpf(NAV_ADD_CENTER_FROM_BOTTOM_DP)
        val serial = ++navMenuSerial

        overlay.animate().cancel()
        overlay.removeAllViews()
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        overlay.isClickable = true
        overlay.animate().alpha(1f).setDuration(160L).start()

        // Three buttons sit 65dp from the (+) center at 0° / ±60°, as in the Figma spec.
        val radius = 65f
        val sideX = (radius * kotlin.math.sin(Math.toRadians(60.0))).toFloat()
        val sideY = (radius * kotlin.math.cos(Math.toRadians(60.0))).toFloat()
        val actions = listOf(
            NavAction("Transfer antar akun", R.drawable.ic_money_transfer, "TRANSFER", 0f, -radius, 0xFFDFEDFD.toInt(), 0xFF0066BB.toInt()),
            NavAction("Pengeluaran uang", R.drawable.ic_money_out, "EXPENSE", -sideX, -sideY, 0xFFFBE7DC.toInt(), 0xFFDD4726.toInt()),
            NavAction("Penambahan uang", R.drawable.ic_money_in, "INCOME", sideX, -sideY, 0xFFDFF1E3.toInt(), 0xFF00875F.toInt()),
        )
        val buttonDp = 42
        val animated = ArrayList<Pair<View, Pair<Float, Float>>>()
        actions.forEach { action ->
            val button = FrameLayout(this)
            button.background = k.circleBg(action.bgColor, buttonDp, rippleColor = 0x1F000000)
            button.isClickable = true
            button.contentDescription = action.label
            button.addView(
                k.icon(action.iconRes, 24, action.tintColor),
                FrameLayout.LayoutParams(k.dp(24), k.dp(24), Gravity.CENTER),
            )
            button.setOnClickListener {
                closeNavMenu()
                TransactionSheets.showForm(this, action.kind)
            }
            val dxPx = k.dpf(action.dxDp)
            val dyPx = k.dpf(action.dyDp)
            val lp = FrameLayout.LayoutParams(k.dp(buttonDp), k.dp(buttonDp))
            lp.leftMargin = (cx + dxPx - k.dpf(buttonDp / 2f)).toInt()
            lp.topMargin = (cy + dyPx - k.dpf(buttonDp / 2f)).toInt()
            overlay.addView(button, lp)
            animated.add(button to Pair(dxPx, dyPx))
        }

        // The (+) slot turns into the AI button while the menu is open.
        val ai = FrameLayout(this)
        ai.background = k.circleBg(k.LIME, 46, k.WHITE, 2f)
        ai.isClickable = true
        ai.contentDescription = "Chat AI"
        ai.addView(k.icon(R.drawable.ic_sparkle, 22, k.DARK), FrameLayout.LayoutParams(k.dp(22), k.dp(22), Gravity.CENTER))
        ai.setOnClickListener {
            closeNavMenu()
            openChat()
        }
        overlay.addView(ai, FrameLayout.LayoutParams(k.dp(46), k.dp(46)).apply {
            leftMargin = (cx - k.dpf(23f)).toInt()
            topMargin = (cy - k.dpf(23f)).toInt()
        })
        ai.scaleX = 0.55f
        ai.scaleY = 0.55f
        ai.alpha = 0f
        ai.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180L).start()

        // Round actions fan out from the (+) position with a short stagger.
        animated.forEachIndexed { index, (view, offset) ->
            view.alpha = 0f
            view.scaleX = 0.5f
            view.scaleY = 0.5f
            view.translationX = -offset.first
            view.translationY = -offset.second
            view.animate()
                .translationX(0f).translationY(0f)
                .scaleX(1f).scaleY(1f).alpha(1f)
                .setStartDelay(25L + 35L * index)
                .setDuration(220L)
                .start()
        }
        navMenuActions = animated.map { (view, offset) -> Triple(view, offset.first, offset.second) }
        navMenuCenter = ai
        navMenuOpen = true
        if (serial != navMenuSerial) return
    }

    private fun closeNavMenu(animated: Boolean = true) {
        val overlay = navMenuOverlay ?: return
        if (!navMenuOpen) return
        navMenuOpen = false
        val serial = navMenuSerial
        overlay.isClickable = false
        overlay.animate().cancel()

        if (!animated || overlay.visibility != View.VISIBLE) {
            overlay.visibility = View.GONE
            overlay.alpha = 1f
            overlay.removeAllViews()
            overlay.isClickable = true
            navMenuActions = emptyList()
            navMenuCenter = null
            return
        }

        // Reverse animation: the three round buttons fly back into (+) and shrink/fade out.
        val actions = navMenuActions
        actions.forEachIndexed { index, (view, dx, dy) ->
            view.animate().cancel()
            view.animate()
                .translationX(-dx).translationY(-dy)
                .scaleX(0.5f).scaleY(0.5f).alpha(0f)
                .setStartDelay((actions.lastIndex - index) * 18L)
                .setDuration(190L)
                .start()
        }
        navMenuCenter?.let { center ->
            center.animate().cancel()
            center.animate().scaleX(0.55f).scaleY(0.55f).alpha(0f).setDuration(150L).start()
        }
        overlay.animate()
            .alpha(0f)
            .setStartDelay(115L)
            .setDuration(175L)
            .withEndAction {
                if (serial == navMenuSerial && !navMenuOpen) {
                    overlay.visibility = View.GONE
                    overlay.alpha = 1f
                    overlay.removeAllViews()
                    overlay.isClickable = true
                    navMenuActions = emptyList()
                    navMenuCenter = null
                }
            }
            .start()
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
        val k = kit
        val sheet = k.bottomSheet(k.WHITE)
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(26))
        content.addView(k.text("URL Backend", 22f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(
            k.text("Alamat server API yang dipakai aplikasi ini.", 13f, k.MUTED),
            k.lp(MATCH, WRAP, mt = 4, mb = 14),
        )
        val urlField = k.field("https://…", session.baseUrl)
        content.addView(k.fieldLabel("URL Backend"), k.lp(MATCH, WRAP, mb = 6))
        content.addView(urlField.root, k.lp(MATCH, WRAP, mb = 14))
        val save = k.btnPrimary("Simpan")
        content.addView(save, k.lp(MATCH, WRAP))
        save.setOnClickListener {
            val value = urlField.text.trim()
            if (value.isEmpty()) {
                k.toast("URL backend tidak boleh kosong.")
                return@setOnClickListener
            }
            sheet.dismiss()
            session.baseUrl = value
            if (session.isLoggedIn()) {
                initCaptureRuntime()
                NotificationSourceSyncScheduler.enqueue(this)
                showTab(currentTab)
            } else {
                showAuth()
            }
        }
        sheet.show()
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
        cache.clear()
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
        /** Distance of the (+) button center from the bottom of the shell content area (half of 66dp). */
        private const val NAV_ADD_CENTER_FROM_BOTTOM_DP = 33f
        private const val CAPTURE_REFRESH_INTERVAL_MS = 45_000L
    }
}
