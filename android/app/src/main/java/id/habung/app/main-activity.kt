package id.habung.app

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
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
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import id.habung.app.ui.pages.activity.ActivityFragment
import id.habung.app.ui.pages.auth.AuthFragment
import id.habung.app.ui.pages.chat.ChatFragment
import id.habung.app.ui.pages.home.HomeFragment
import id.habung.app.ui.pages.manage.ManageFragment
import id.habung.app.ui.pages.profile.ProfileFragment
import org.json.JSONObject

/**
 * Main page hub: owns the shell (top bar, page container, bottom nav, Chat AI
 * button), switches pages (fragments), and exposes shared actions to pages.
 * Page layouts live in res/layout/fragment_*.xml, reusable components in
 * ui/components, styles in res/values, API/capture logic outside ui/pages.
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

    private lateinit var binding: ActivityMainBinding
    var currentTab: String = "home"
        private set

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
        binding.topBar.setOnUrlClickListener { editBaseUrlDialog() }
        binding.bottomNav.onTabSelected = { tab ->
            if (tab == "add") openAddMenu() else showTab(tab)
        }
        binding.chatFab.setOnClickListener { showTab("chat") }

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getString(KEY_TAB, "home")
            val loggedIn = session.isLoggedIn()
            binding.bottomNav.visibility = if (loggedIn) View.VISIBLE else View.GONE
            binding.chatFab.visibility = if (loggedIn) View.VISIBLE else View.GONE
            if (loggedIn) {
                initCaptureRuntime()
                binding.bottomNav.setActiveTab(currentTab)
            }
        } else if (session.isLoggedIn()) {
            enterShell()
        } else {
            showAuth()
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
    }

    private fun showAuth() {
        binding.bottomNav.visibility = View.GONE
        binding.chatFab.visibility = View.GONE
        binding.bottomNav.setActiveTab("")
        replacePage(AuthFragment())
    }

    fun onAuthenticated() {
        enterShell()
    }

    private fun enterShell() {
        initCaptureRuntime()
        binding.bottomNav.visibility = View.VISIBLE
        binding.chatFab.visibility = View.VISIBLE
        NotificationSourceSyncScheduler.enqueue(this)
        NotificationFlushScheduler.enqueue(this)
        GmailSyncScheduler.enqueue(this)
        showTab("home")
    }

    private fun initCaptureRuntime() {
        val app = application as HabungApplication
        CaptureRuntime.initialize(
            baseUrlProvider = { session.baseUrl },
            accessTokenProvider = AccessTokenProvider { session.accessToken() },
            tokenRefresher = { app.tokenRefresher.refresh() },
        )
    }

    fun showTab(tab: String) {
        if (!session.isLoggedIn()) {
            showAuth()
            return
        }
        currentTab = when (tab) {
            "activity", "manage", "profile", "chat" -> tab
            else -> "home"
        }
        binding.bottomNav.setActiveTab(currentTab)
        val fragment = when (currentTab) {
            "activity" -> ActivityFragment()
            "manage" -> ManageFragment()
            "profile" -> ProfileFragment()
            "chat" -> ChatFragment()
            else -> HomeFragment()
        }
        replacePage(fragment)
    }

    private fun openAddMenu() {
        val options = arrayOf("Uang Masuk", "Uang Keluar", "Transfer Uang")
        AlertDialog.Builder(this)
            .setTitle("Tambah")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> transactionActions.openTransactionForm("INCOME")
                    1 -> transactionActions.openTransactionForm("EXPENSE")
                    2 -> transactionActions.openTransferForm()
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun editBaseUrlDialog() {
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

    fun logout() {
        val refreshToken = session.refreshToken()
        Ui.background {
            if (refreshToken != null) {
                api.request("POST", "/auth/logout", JSONObject().put("refreshToken", refreshToken))
            }
            Ui.post {
                session.clearAuth()
                CaptureRuntime.clear()
                NotificationSourceAllowlist(this).clear()
                FileNotificationOutbox(this).clear()
                showAuth()
                Ui.showMessage(this, "Sesi berakhir", "Token sudah dihapus dari perangkat.")
            }
        }
    }

    companion object {
        private const val KEY_TAB = "current_tab"
    }
}
