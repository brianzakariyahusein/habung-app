package id.habung.app

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.EditText
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import id.habung.app.capture.CaptureApiException
import id.habung.app.capture.CaptureRuntime
import id.habung.app.capture.FileNotificationOutbox
import id.habung.app.capture.GmailSyncScheduler
import id.habung.app.capture.NotificationFlushScheduler
import id.habung.app.capture.NotificationSourceAllowlist
import id.habung.app.capture.NotificationSourceConfig
import id.habung.app.capture.NotificationSourceSyncScheduler
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import id.habung.app.data.SessionStore
import id.habung.app.databinding.ActivityMainBinding
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import id.habung.app.ui.pages.activity.ActivityFragment
import id.habung.app.ui.pages.auth.AuthFragment
import id.habung.app.ui.pages.chat.ChatFragment
import id.habung.app.ui.pages.home.HomeFragment
import id.habung.app.ui.pages.manage.ManageFragment
import id.habung.app.ui.pages.profile.ProfileFragment
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Thin host activity: top bar, bottom navigation, Chat FAB, and page fragments.
 * Layout lives in res/layout/activity_main.xml; pages live in ui/pages.
 */
class MainActivity : FragmentActivity() {
    lateinit var session: SessionStore
        private set
    lateinit var api: ApiClient
        private set
    private lateinit var binding: ActivityMainBinding
    private var currentTab = "home"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = SessionStore(this)
        api = ApiClient(session)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.topBar.setOnUrlClickListener { editBaseUrlDialog() }
        binding.bottomNav.setOnTabSelectedListener { tab ->
            if (tab == "add") openAddMenu() else showTab(tab)
        }
        binding.chatFab.setOnClickListener { showTab("chat") }

        if (session.isLoggedIn()) {
            initCaptureRuntime()
            enterShell()
        } else {
            showAuthScreen()
        }
    }

    fun saveAuth(result: ApiResult): Boolean {
        return try {
            val json = result.jsonObject()
            val user = json.optJSONObject("user")
            session.saveAuth(
                json.getString("accessToken"),
                json.getString("refreshToken"),
                user?.optString("id") ?: "",
                user?.optString("email"),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun editBaseUrlDialog() {
        val input = EditText(this).apply {
            hint = "https://xxxx.trycloudflare.com/v1"
            setText(session.baseUrl)
        }
        AlertDialog.Builder(this)
            .setTitle("URL Backend")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) {
                    session.baseUrl = value
                    api = ApiClient(session)
                    if (session.isLoggedIn()) {
                        initCaptureRuntime()
                        enterShell()
                    } else {
                        showAuthScreen()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showAuthScreen() {
        binding.bottomNav.visibility = android.view.View.GONE
        binding.chatFab.visibility = android.view.View.GONE
        binding.topBar.setTitle("Habung Test")
        showFragment(AuthFragment(), addToBackStack = false)
    }

    fun enterShell() {
        initCaptureRuntime()
        binding.bottomNav.visibility = android.view.View.VISIBLE
        binding.chatFab.visibility = android.view.View.VISIBLE
        NotificationSourceSyncScheduler.enqueue(this)
        NotificationFlushScheduler.enqueue(this)
        showTab("home")
    }

    fun initCaptureRuntime() {
        CaptureRuntime.initializeFor(session)
    }

    fun showTab(tab: String) {
        if (!session.isLoggedIn()) {
            showAuthScreen()
            return
        }
        currentTab = tab
        val title = when (tab) {
            "activity" -> "Aktivitas"
            "manage" -> "Kelola"
            "profile" -> "Profil"
            "chat" -> "Chat AI"
            else -> "Beranda"
        }
        binding.topBar.setTitle(title)
        val fragment: Fragment = when (tab) {
            "activity" -> ActivityFragment()
            "manage" -> ManageFragment()
            "profile" -> ProfileFragment()
            "chat" -> ChatFragment()
            else -> HomeFragment()
        }
        showFragment(fragment, addToBackStack = tab != "home")
    }

    private fun showFragment(fragment: Fragment, addToBackStack: Boolean) {
        val transaction = supportFragmentManager.beginTransaction()
            .replace(R.id.screen_container, fragment)
        if (addToBackStack) transaction.addToBackStack(null)
        transaction.commit()
    }

    private fun openAddMenu() {
        val options = arrayOf("Uang Masuk", "Uang Keluar", "Transfer Uang")
        AlertDialog.Builder(this)
            .setTitle("Tambah")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openTransactionForm("INCOME")
                    1 -> openTransactionForm("EXPENSE")
                    2 -> openTransferForm()
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    fun openTransactionForm(type: String) {
        Ui.background {
            val accountsResult = api.request("GET", "/accounts")
            val categoriesResult = api.request("GET", "/categories", query = mapOf("type" to type))
            Ui.post {
                val accounts = parseIdNameList(accountsResult, "name")
                val categories = parseIdNameList(categoriesResult, "name")
                if (!accountsResult.ok) {
                    Ui.showMessage(this, "Gagal memuat akun", accountsResult.errorSummary())
                    return@post
                }
                if (!categoriesResult.ok) {
                    Ui.showMessage(this, "Gagal memuat kategori", categoriesResult.errorSummary())
                    return@post
                }
                if (accounts.isEmpty()) {
                    Ui.showMessage(this, "Belum ada akun", "Buat akun dulu di tab Kelola.")
                    return@post
                }
                if (categories.isEmpty()) {
                    Ui.showMessage(this, "Belum ada kategori", "Kategori $type tidak tersedia.")
                    return@post
                }
                val fields = listOf(
                    FormField("accountId", "Akun", FormFieldType.CHOICE, accounts.first().first, accounts),
                    FormField("categoryId", "Kategori", FormFieldType.CHOICE, categories.first().first, categories),
                    FormField("amountMinor", "Nominal (Rp)", FormFieldType.TEXT, "", numeric = true),
                    FormField(
                        "description",
                        "Deskripsi",
                        FormFieldType.TEXT,
                        if (type == "INCOME") "Pemasukan manual" else "Pengeluaran manual",
                    ),
                    FormField("notes", "Catatan (opsional)", FormFieldType.TEXT),
                    FormField("confirmDuplicate", "Konfirmasi duplikat", FormFieldType.CHECKBOX, "false"),
                )
                Ui.form(this, if (type == "INCOME") "Uang Masuk" else "Uang Keluar", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(this, "Nominal tidak valid", "Isi nominal dalam Rupiah, contoh 25000.")
                        return@form
                    }
                    val body = JSONObject()
                        .put("accountId", values["accountId"])
                        .put("type", type)
                        .put("amountMinor", amount)
                        .put("occurredAt", Instant.now().toString())
                        .put("categoryId", values["categoryId"])
                        .put("description", values["description"])
                        .put("notes", values["notes"])
                    if (values["confirmDuplicate"] == "true") body.put("confirmDuplicate", true)
                    submitRequest("POST", "/transactions", body, "Transaksi", "activity")
                }
            }
        }
    }

    fun openTransferForm() {
        Ui.background {
            val result = api.request("GET", "/accounts")
            Ui.post {
                val accounts = parseIdNameList(result, "name")
                if (!result.ok) {
                    Ui.showMessage(this, "Gagal memuat akun", result.errorSummary())
                    return@post
                }
                if (accounts.size < 2) {
                    Ui.showMessage(this, "Butuh 2 akun", "Buat minimal dua akun di tab Kelola.")
                    return@post
                }
                val fields = listOf(
                    FormField("fromAccountId", "Dari akun", FormFieldType.CHOICE, accounts.first().first, accounts),
                    FormField(
                        "toAccountId",
                        "Ke akun",
                        FormFieldType.CHOICE,
                        accounts.getOrNull(1)?.first ?: accounts.first().first,
                        accounts,
                    ),
                    FormField("amountMinor", "Nominal (Rp)", FormFieldType.TEXT, "", numeric = true),
                    FormField("description", "Deskripsi", FormFieldType.TEXT, "Transfer manual"),
                )
                Ui.form(this, "Transfer Uang", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(this, "Nominal tidak valid", "Isi nominal dalam Rupiah, contoh 50000.")
                        return@form
                    }
                    val body = JSONObject()
                        .put("fromAccountId", values["fromAccountId"])
                        .put("toAccountId", values["toAccountId"])
                        .put("amountMinor", amount)
                        .put("occurredAt", Instant.now().toString())
                        .put("description", values["description"])
                    submitRequest("POST", "/transfers", body, "Transfer", "activity")
                }
            }
        }
    }

    fun showCreateAccountDialog() {
        val types = listOf(
            "DEBIT" to "DEBIT (rekening)",
            "EWALLET" to "EWALLET (GoPay/OVO/DANA)",
            "CASH" to "CASH (tunai)",
            "CREDIT" to "CREDIT",
            "OTHER" to "OTHER",
        )
        val fields = listOf(
            FormField("name", "Nama akun", FormFieldType.TEXT, "Akun Test"),
            FormField("institutionCode", "Kode institusi (BCA/GOPAY/dll)", FormFieldType.TEXT, "BCA"),
            FormField("type", "Jenis akun", FormFieldType.CHOICE, "DEBIT", types),
            FormField("initialBalanceMinor", "Saldo awal (Rp)", FormFieldType.TEXT, "1000000", numeric = true),
            FormField("color", "Warna", FormFieldType.TEXT, "#0060AF"),
            FormField("icon", "Ikon", FormFieldType.TEXT, "wallet"),
        )
        Ui.form(this, "Tambah Akun", fields) { values ->
            val balance = values["initialBalanceMinor"]?.toLongOrNull() ?: 0L
            val body = JSONObject()
                .put("name", values["name"])
                .put("type", values["type"])
                .put("color", values["color"])
                .put("icon", values["icon"])
                .put("currency", "IDR")
                .put("initialBalanceMinor", balance)
                .put("initialBalanceDate", Instant.now().toString())
            val code = values["institutionCode"].orEmpty().trim()
            if (code.isNotEmpty()) body.put("institutionCode", code)
            submitRequest("POST", "/accounts", body, "Tambah Akun", "manage")
        }
    }

    fun showCreateCategoryDialog() {
        val types = listOf("EXPENSE" to "Pengeluaran", "INCOME" to "Pemasukan")
        val fields = listOf(
            FormField("name", "Nama kategori", FormFieldType.TEXT, "Kategori Test"),
            FormField("type", "Jenis", FormFieldType.CHOICE, "EXPENSE", types),
            FormField("icon", "Ikon", FormFieldType.TEXT, "tag"),
            FormField("color", "Warna", FormFieldType.TEXT, "#0EA5E9"),
            FormField("description", "Deskripsi (opsional)", FormFieldType.TEXT),
        )
        Ui.form(this, "Tambah Kategori", fields) { values ->
            val body = JSONObject()
                .put("name", values["name"])
                .put("type", values["type"])
                .put("icon", values["icon"].orEmpty().ifBlank { "tag" })
                .put("color", values["color"].orEmpty().ifBlank { "#0EA5E9" })
            values["description"]?.takeIf { it.isNotBlank() }?.let { body.put("description", it) }
            submitRequest("POST", "/categories", body, "Tambah Kategori", "manage")
        }
    }

    fun showCreateBudgetDialog() {
        loadCategories("EXPENSE") { categories ->
            if (categories.isEmpty()) {
                Ui.showMessage(this, "Belum ada kategori pengeluaran", "Buat kategori pengeluaran dulu.")
                return@loadCategories
            }
            val periods = listOf("MONTHLY" to "Bulanan", "WEEKLY" to "Mingguan", "DAILY" to "Harian")
            val fields = listOf(
                FormField("categoryId", "Kategori", FormFieldType.CHOICE, categories.first().first, categories),
                FormField("amountMinor", "Batas (Rp)", FormFieldType.TEXT, "500000", numeric = true),
                FormField("periodType", "Periode", FormFieldType.CHOICE, "MONTHLY", periods),
                FormField("startDate", "Tanggal mulai (YYYY-MM-DD)", FormFieldType.TEXT, LocalDate.now().toString()),
            )
            Ui.form(this, "Tambah Anggaran", fields) { values ->
                val amount = values["amountMinor"]?.toLongOrNull()
                if (amount == null || amount <= 0) {
                    Ui.showMessage(this, "Nominal tidak valid", "Isi batas anggaran.")
                    return@form
                }
                val body = JSONObject()
                    .put("categoryId", values["categoryId"])
                    .put("amountMinor", amount)
                    .put("periodType", values["periodType"])
                    .put("startDate", values["startDate"])
                    .put("currency", "IDR")
                submitRequest("POST", "/budgets", body, "Tambah Anggaran", "manage")
            }
        }
    }

    fun showCreateSavingsGoalDialog() {
        val fields = listOf(
            FormField("name", "Nama target", FormFieldType.TEXT, "Dana Darurat"),
            FormField("targetAmountMinor", "Target (Rp)", FormFieldType.TEXT, "1000000", numeric = true),
            FormField("targetDate", "Tanggal target (YYYY-MM-DD, opsional)", FormFieldType.TEXT, ""),
            FormField("icon", "Ikon", FormFieldType.TEXT, "shield"),
        )
        Ui.form(this, "Tambah Target Tabungan", fields) { values ->
            val target = values["targetAmountMinor"]?.toLongOrNull()
            if (target == null || target <= 0) {
                Ui.showMessage(this, "Nominal tidak valid", "Isi target tabungan.")
                return@form
            }
            val body = JSONObject()
                .put("name", values["name"])
                .put("targetAmountMinor", target)
                .put("icon", values["icon"].orEmpty().ifBlank { "shield" })
                .put("currency", "IDR")
            values["targetDate"]?.takeIf { it.isNotBlank() }?.let { body.put("targetDate", it) }
            submitRequest("POST", "/savings-goals", body, "Tambah Target", "manage")
        }
    }

    fun showAddSavingsContributionDialog() {
        Ui.background {
            val result = api.request("GET", "/savings-goals")
            Ui.post {
                val goals = parseIdNameList(result, "name")
                if (!result.ok) {
                    Ui.showMessage(this, "Gagal memuat target", result.errorSummary())
                    return@post
                }
                if (goals.isEmpty()) {
                    Ui.showMessage(this, "Belum ada target", "Buat target tabungan dulu.")
                    return@post
                }
                val fields = listOf(
                    FormField("goalId", "Target tabungan", FormFieldType.CHOICE, goals.first().first, goals),
                    FormField("amountMinor", "Nominal setoran (Rp)", FormFieldType.TEXT, "100000", numeric = true),
                    FormField("contributedAt", "Tanggal (YYYY-MM-DD)", FormFieldType.TEXT, LocalDate.now().toString()),
                    FormField("note", "Catatan (opsional)", FormFieldType.TEXT),
                )
                Ui.form(this, "Setor Tabungan", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(this, "Nominal tidak valid", "Isi nominal setoran.")
                        return@form
                    }
                    val body = JSONObject()
                        .put("amountMinor", amount)
                        .put("contributedAt", values["contributedAt"])
                    values["note"]?.takeIf { it.isNotBlank() }?.let { body.put("note", it) }
                    submitRequest(
                        "POST",
                        "/savings-goals/${values["goalId"]}/contributions",
                        body,
                        "Setor Tabungan",
                        "manage",
                    )
                }
            }
        }
    }

    fun showCreateRoutineDialog() {
        loadCategories("EXPENSE") { categories ->
            val options = listOf("" to "Tanpa kategori") + categories
            val periods = listOf(
                "MONTHLY" to "Bulanan",
                "WEEKLY" to "Mingguan",
                "DAILY" to "Harian",
                "YEARLY" to "Tahunan",
            )
            val fields = listOf(
                FormField("name", "Nama tagihan", FormFieldType.TEXT, "Internet Rumah"),
                FormField("amountMinor", "Nominal (Rp)", FormFieldType.TEXT, "150000", numeric = true),
                FormField("periodType", "Periode", FormFieldType.CHOICE, "MONTHLY", periods),
                FormField("startDate", "Tanggal mulai (YYYY-MM-DD)", FormFieldType.TEXT, LocalDate.now().toString()),
                FormField("categoryId", "Kategori (opsional)", FormFieldType.CHOICE, "", options),
            )
            Ui.form(this, "Tambah Pembayaran Rutin", fields) { values ->
                val amount = values["amountMinor"]?.toLongOrNull()
                if (amount == null || amount <= 0) {
                    Ui.showMessage(this, "Nominal tidak valid", "Isi nominal tagihan.")
                    return@form
                }
                val body = JSONObject()
                    .put("name", values["name"])
                    .put("amountMinor", amount)
                    .put("currency", "IDR")
                    .put("periodType", values["periodType"])
                    .put("startDate", values["startDate"])
                    .put("reminder7dEnabled", true)
                    .put("reminder1dEnabled", true)
                values["categoryId"]?.takeIf { it.isNotBlank() }?.let { body.put("categoryId", it) }
                submitRequest("POST", "/payment-routines", body, "Tambah Rutin", "manage")
            }
        }
    }

    fun showInvestmentTransactionDialog() {
        Ui.background {
            val result = api.request("GET", "/instruments")
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(this, "Gagal memuat instrumen", result.errorSummary())
                    return@post
                }
                val instruments = try {
                    val data = result.jsonObject().optJSONArray("data") ?: JSONArray()
                    (0 until data.length()).mapNotNull { index ->
                        val item = data.optJSONObject(index) ?: return@mapNotNull null
                        if (!item.optBoolean("isTradable")) return@mapNotNull null
                        val id = item.optString("id")
                        val symbol = item.optString("symbol")
                        val name = item.optString("name")
                        val price = item.optString("price")
                        if (id.isBlank()) null else Pair(id, "$symbol - $name (Rp$price)")
                    }
                } catch (_: Exception) {
                    emptyList()
                }
                if (instruments.isEmpty()) {
                    Ui.showMessage(this, "Tidak ada instrumen", "Jalankan seed lalu muat ulang.")
                    return@post
                }
                val sides = listOf("BUY" to "Beli", "SELL" to "Jual")
                val fields = listOf(
                    FormField("side", "Aksi", FormFieldType.CHOICE, "BUY", sides),
                    FormField("instrumentId", "Instrumen", FormFieldType.CHOICE, instruments.first().first, instruments),
                    FormField("amountMinor", "Nominal beli (Rp, untuk BUY)", FormFieldType.TEXT, "100000", numeric = true),
                    FormField("quantity", "Jumlah unit (untuk SELL)", FormFieldType.TEXT, "", numeric = true),
                    FormField("note", "Catatan (opsional)", FormFieldType.TEXT),
                )
                Ui.form(this, "Catat Investasi", fields) { values ->
                    val body = JSONObject()
                        .put("instrumentId", values["instrumentId"])
                        .put("side", values["side"])
                        .put("occurredAt", Instant.now().toString())
                    if (values["side"] == "BUY") {
                        val amount = values["amountMinor"]?.toLongOrNull()
                        if (amount == null || amount <= 0) {
                            Ui.showMessage(this, "Nominal tidak valid", "Isi nominal beli.")
                            return@form
                        }
                        body.put("amountMinor", amount)
                    } else {
                        val quantity = values["quantity"]?.toDoubleOrNull()
                        if (quantity == null || quantity <= 0) {
                            Ui.showMessage(this, "Jumlah tidak valid", "Isi jumlah unit untuk penjualan.")
                            return@form
                        }
                        body.put("quantity", quantity)
                    }
                    values["note"]?.takeIf { it.isNotBlank() }?.let { body.put("note", it) }
                    submitRequest("POST", "/investments/transactions", body, "Catat Investasi", "manage")
                }
            }
        }
    }

    fun showIngestionTestDialog() {
        val fields = listOf(
            FormField("packageName", "Package notifikasi", FormFieldType.TEXT, "com.gojek.gopay"),
            FormField("title", "Judul", FormFieldType.TEXT, "GoPay"),
            FormField(
                "text",
                "Isi notifikasi",
                FormFieldType.TEXT,
                "Transaksi berhasil. Rp15.500 ke TOKO SIAP. Saldo Rp340.500",
            ),
        )
        Ui.form(this, "Kirim Notifikasi Uji", fields) { values ->
            val body = JSONObject()
                .put("packageName", values["packageName"])
                .put("notificationKeyHash", "test-" + System.currentTimeMillis())
                .put("title", values["title"])
                .put("text", values["text"])
                .put("postTime", Instant.now().toString())
            submitRequest("POST", "/ingestions/notification", body, "Hasil Notifikasi", "profile")
        }
    }

    fun triggerGmailConnect() {
        Ui.background {
            try {
                val info = GmailSyncScheduler.requestAuthorizationUrl()
                Ui.post {
                    AlertDialog.Builder(this)
                        .setTitle("Hubungkan Gmail")
                        .setMessage(info.authorizationUrl)
                        .setPositiveButton("Buka Browser") { _, _ ->
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.authorizationUrl)))
                            } catch (_: Exception) {
                                Ui.showMessage(this, "Gagal membuka browser", "Salin URL dari pesan ini.")
                            }
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
            } catch (error: Exception) {
                Ui.post {
                    val code = (error as? CaptureApiException)?.errorCode
                    Ui.showMessage(
                        this,
                        "Gagal meminta URL OAuth",
                        "${code ?: "ERROR"}: ${error.message ?: "unknown"}",
                    )
                }
            }
        }
    }

    fun syncNotificationSources() {
        Ui.background {
            val result = api.request("GET", "/notification-sources")
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(this, "Gagal sync allowlist", result.errorSummary())
                    return@post
                }
                try {
                    val json = result.jsonObject()
                    val packages = stringSet(json.optJSONArray("packageNames"))
                    val domains = stringSet(json.optJSONArray("emailDomains"))
                    NotificationSourceAllowlist(this).save(
                        NotificationSourceConfig(packages, domains, json.optString("parserVersion")),
                    )
                    Ui.showMessage(
                        this,
                        "Allowlist tersimpan",
                        "Paket: ${packages.size}\nDomain email: ${domains.size}\nParser: ${json.optString("parserVersion")}",
                    )
                } catch (error: Exception) {
                    Ui.showMessage(this, "Gagal menyimpan allowlist", error.message ?: "unknown")
                }
            }
        }
    }

    private fun stringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }.toSet()
    }

    fun openNotificationAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            Ui.showMessage(this, "Tidak bisa membuka pengaturan", "Buka pengaturan Notification Access manual.")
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
                showAuthScreen()
                Ui.showMessage(this, "Sesi berakhir", "Token sudah dihapus dari perangkat.")
            }
        }
    }

    private fun submitRequest(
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

    fun showRawRequestDialog() {
        val methods = listOf("GET" to "GET", "POST" to "POST", "PATCH" to "PATCH", "DELETE" to "DELETE")
        val fields = listOf(
            FormField("method", "Method", FormFieldType.CHOICE, "GET", methods),
            FormField("path", "Path (mulai /)", FormFieldType.TEXT, "/dashboard/home"),
            FormField("body", "JSON body (opsional)", FormFieldType.TEXT, ""),
        )
        Ui.form(this, "Request Manual", fields, "Kirim") { values ->
            val method = values["method"] ?: "GET"
            val path = values["path"].orEmpty().let { if (it.startsWith("/")) it else "/$it" }
            val rawBody = values["body"].orEmpty().trim()
            val body = if (rawBody.isEmpty()) null else try {
                JSONObject(rawBody)
            } catch (_: Exception) {
                Ui.showMessage(this, "JSON tidak valid", "Body harus berupa objek JSON.")
                return@form
            }
            Ui.background {
                val result = api.request(
                    method,
                    path,
                    body,
                    idempotencyKey = if (method == "POST") ApiClient.newIdempotencyKey() else null,
                )
                Ui.post {
                    Ui.showPretty(this, "$method $path (${result.status})", result.pretty())
                }
            }
        }
    }

    private fun loadCategories(type: String, onLoaded: (List<Pair<String, String>>) -> Unit) {
        Ui.background {
            val result = api.request("GET", "/categories", query = mapOf("type" to type))
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(this, "Gagal memuat kategori", result.errorSummary())
                    return@post
                }
                onLoaded(parseIdNameList(result, "name"))
            }
        }
    }

    private fun parseIdNameList(result: ApiResult, field: String): List<Pair<String, String>> {
        if (!result.ok) return emptyList()
        return try {
            val array = result.jsonArray()
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                var label = item.optString(field).ifBlank { id }
                val detail = when {
                    item.has("currentBalanceMinor") -> " (${Ui.idr(item.optLong("currentBalanceMinor"))})"
                    item.has("institutionCode") && item.optString("institutionCode").isNotBlank() ->
                        " [${item.optString("institutionCode")}]"
                    else -> ""
                }
                if (!detail.isBlank() && !label.contains(detail.trim())) label += detail
                Pair(id, label)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
