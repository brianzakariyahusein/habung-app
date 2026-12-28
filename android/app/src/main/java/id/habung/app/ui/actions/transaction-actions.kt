package id.habung.app.ui.actions

import id.habung.app.MainActivity
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import id.habung.app.ui.components.FormField
import id.habung.app.ui.components.FormFieldType
import org.json.JSONObject
import java.time.Instant

/**
 * Form flows for manual income/expense/transfer. Kept out of MainActivity so
 * pages stay view-only and the hub only handles navigation/shell concerns.
 */
class TransactionActions(
    private val activity: MainActivity,
    private val api: ApiClient,
) {
    fun openTransactionForm(type: String) {
        Ui.background {
            val accountsResult = api.request("GET", "/accounts")
            val categoriesResult = api.request("GET", "/categories", query = mapOf("type" to type))
            Ui.post {
                val accounts = Ui.parseIdNameList(accountsResult, "name")
                val categories = Ui.parseIdNameList(categoriesResult, "name")
                if (!accountsResult.ok) {
                    Ui.showMessage(activity, "Gagal memuat akun", accountsResult.errorSummary())
                    return@post
                }
                if (!categoriesResult.ok) {
                    Ui.showMessage(activity, "Gagal memuat kategori", categoriesResult.errorSummary())
                    return@post
                }
                if (accounts.isEmpty()) {
                    Ui.showMessage(activity, "Belum ada akun", "Buat akun dulu di tab Kelola.")
                    return@post
                }
                if (categories.isEmpty()) {
                    Ui.showMessage(activity, "Belum ada kategori", "Kategori $type tidak tersedia.")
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
                Ui.form(activity, if (type == "INCOME") "Uang Masuk" else "Uang Keluar", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(activity, "Nominal tidak valid", "Isi nominal dalam Rupiah, contoh 25000.")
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
                    activity.submitRequest("POST", "/transactions", body, "Transaksi", "activity")
                }
            }
        }
    }

    fun openTransferForm() {
        Ui.background {
            val result = api.request("GET", "/accounts")
            Ui.post {
                val accounts = Ui.parseIdNameList(result, "name")
                if (!result.ok) {
                    Ui.showMessage(activity, "Gagal memuat akun", result.errorSummary())
                    return@post
                }
                if (accounts.size < 2) {
                    Ui.showMessage(activity, "Butuh 2 akun", "Buat minimal dua akun di tab Kelola.")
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
                Ui.form(activity, "Transfer Uang", fields) { values ->
                    val amount = values["amountMinor"]?.toLongOrNull()
                    if (amount == null || amount <= 0) {
                        Ui.showMessage(activity, "Nominal tidak valid", "Isi nominal dalam Rupiah, contoh 50000.")
                        return@form
                    }
                    val body = JSONObject()
                        .put("fromAccountId", values["fromAccountId"])
                        .put("toAccountId", values["toAccountId"])
                        .put("amountMinor", amount)
                        .put("occurredAt", Instant.now().toString())
                        .put("description", values["description"])
                    activity.submitRequest("POST", "/transfers", body, "Transfer", "activity")
                }
            }
        }
    }
}
