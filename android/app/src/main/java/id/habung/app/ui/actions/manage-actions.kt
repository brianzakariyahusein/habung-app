package id.habung.app.ui.actions

import id.habung.app.MainActivity
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Create/record forms for Kelola (accounts, categories, budgets, savings,
 * routines, investment transactions). Reusable dialog components come from
 * ui/components; this class only owns field definitions and API payloads.
 */
class ManageActions(
    private val activity: MainActivity,
    private val api: ApiClient,
) {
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
        Ui.form(activity, "Tambah Akun", fields) { values ->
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
            activity.submitRequest("POST", "/accounts", body, "Tambah Akun", "manage")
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
        Ui.form(activity, "Tambah Kategori", fields) { values ->
            val body = JSONObject()
                .put("name", values["name"])
                .put("type", values["type"])
                .put("icon", values["icon"].orEmpty().ifBlank { "tag" })
                .put("color", values["color"].orEmpty().ifBlank { "#0EA5E9" })
            values["description"]?.takeIf { it.isNotBlank() }?.let { body.put("description", it) }
            activity.submitRequest("POST", "/categories", body, "Tambah Kategori", "manage")
        }
    }

    fun showCreateBudgetDialog() {
        loadCategories("EXPENSE") { categories ->
            if (categories.isEmpty()) {
                Ui.showMessage(activity, "Belum ada kategori pengeluaran", "Buat kategori pengeluaran dulu.")
                return@loadCategories
            }
            val periods = listOf("MONTHLY" to "Bulanan", "WEEKLY" to "Mingguan", "DAILY" to "Harian")
            val fields = listOf(
                FormField("categoryId", "Kategori", FormFieldType.CHOICE, categories.first().first, categories),
                FormField("amountMinor", "Batas (Rp)", FormFieldType.TEXT, "500000", numeric = true),
                FormField("periodType", "Periode", FormFieldType.CHOICE, "MONTHLY", periods),
                FormField("startDate", "Tanggal mulai (YYYY-MM-DD)", FormFieldType.TEXT, LocalDate.now().toString()),
            )
            Ui.form(activity, "Tambah Anggaran", fields) { values ->
                val amount = values["amountMinor"]?.toLongOrNull()
                if (amount == null || amount <= 0) {
                    Ui.showMessage(activity, "Nominal tidak valid", "Isi batas anggaran.")
                    return@form
                }
                val body = JSONObject()
                    .put("categoryId", values["categoryId"])
                    .put("amountMinor", amount)
                    .put("periodType", values["periodType"])
                    .put("startDate", values["startDate"])
                    .put("currency", "IDR")
                activity.submitRequest("POST", "/budgets", body, "Tambah Anggaran", "manage")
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
        Ui.form(activity, "Tambah Target Tabungan", fields) { values ->
            val target = values["targetAmountMinor"]?.toLongOrNull()
            if (target == null || target <= 0) {
                Ui.showMessage(activity, "Nominal tidak valid", "Isi target tabungan.")
                return@form
            }
            val body = JSONObject()
                .put("name", values["name"])
                .put("targetAmountMinor", target)
                .put("icon", values["icon"].orEmpty().ifBlank { "shield" })
                .put("currency", "IDR")
            values["targetDate"]?.takeIf { it.isNotBlank() }?.let { body.put("targetDate", it) }
            activity.submitRequest("POST", "/savings-goals", body, "Tambah Target", "manage")
        }
    }

    fun showAddSavingsContributionDialog() {
        Ui.background {
            val result = api.request("GET", "/savings-goals")
            Ui.post {
                val goals = Ui.parseIdNameList(result, "name")
                if (!result.ok) {
                    Ui.showMessage(activity, "Gagal memuat target", result.errorSummary())
                    return@post
                }
                if (goals.isEmpty()) {
                    Ui.showMessage(activity, "Belum ada target", "Buat target tabungan dulu.")
                    return@post
                }
                val fields = listOf(
                    FormField("goalId", "Target tabungan", FormFieldType.CHOICE, goals.first().first, goals),
                    FormField("amountMinor", "Nominal setoran (Rp)", FormFieldType.TEXT, "100000", numeric = true),
                    FormField("contributedAt", "Tanggal (YYYY-MM-DD)", FormFieldType.TEXT, LocalDate.now().toString()),
                    FormField("note", "Catatan (opsional)", FormFieldType.TEXT),
                )
                Ui.form(activity, "Setor Tabungan", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(activity, "Nominal tidak valid", "Isi nominal setoran.")
                        return@form
                    }
                    val body = JSONObject()
                        .put("amountMinor", amount)
                        .put("contributedAt", values["contributedAt"])
                    values["note"]?.takeIf { it.isNotBlank() }?.let { body.put("note", it) }
                    activity.submitRequest(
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
            Ui.form(activity, "Tambah Pembayaran Rutin", fields) { values ->
                val amount = values["amountMinor"]?.toLongOrNull()
                if (amount == null || amount <= 0) {
                    Ui.showMessage(activity, "Nominal tidak valid", "Isi nominal tagihan.")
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
                activity.submitRequest("POST", "/payment-routines", body, "Tambah Rutin", "manage")
            }
        }
    }

    fun showInvestmentTransactionDialog() {
        Ui.background {
            val result = api.request("GET", "/instruments")
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(activity, "Gagal memuat instrumen", result.errorSummary())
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
                    Ui.showMessage(activity, "Tidak ada instrumen", "Jalankan seed lalu muat ulang.")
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
                Ui.form(activity, "Catat Investasi", fields) { values ->
                    val body = JSONObject()
                        .put("instrumentId", values["instrumentId"])
                        .put("side", values["side"])
                        .put("occurredAt", Instant.now().toString())
                    if (values["side"] == "BUY") {
                        val amount = values["amountMinor"]?.toLongOrNull()
                        if (amount == null || amount <= 0) {
                            Ui.showMessage(activity, "Nominal tidak valid", "Isi nominal beli.")
                            return@form
                        }
                        body.put("amountMinor", amount)
                    } else {
                        val quantity = values["quantity"]?.toDoubleOrNull()
                        if (quantity == null || quantity <= 0) {
                            Ui.showMessage(activity, "Jumlah tidak valid", "Isi jumlah unit untuk penjualan.")
                            return@form
                        }
                        body.put("quantity", quantity)
                    }
                    values["note"]?.takeIf { it.isNotBlank() }?.let { body.put("note", it) }
                    activity.submitRequest("POST", "/investments/transactions", body, "Catat Investasi", "manage")
                }
            }
        }
    }

    private fun loadCategories(type: String, onLoaded: (List<Pair<String, String>>) -> Unit) {
        Ui.background {
            val result = api.request("GET", "/categories", query = mapOf("type" to type))
            Ui.post {
                if (!result.ok) {
                    Ui.showMessage(activity, "Gagal memuat kategori", result.errorSummary())
                    return@post
                }
                onLoaded(Ui.parseIdNameList(result, "name"))
            }
        }
    }
}
