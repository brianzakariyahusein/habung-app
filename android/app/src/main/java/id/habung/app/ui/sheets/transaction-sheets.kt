package id.habung.app.ui.sheets

import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Bottom sheets for creating expense, income and account-to-account transfers. */
object TransactionSheets {
    private data class Acct(val id: String, val name: String, val label: String, val type: String)
    private data class Cat(val id: String, val name: String, val icon: String)

    private data class ChooserOption(
        val kind: String,
        val title: String,
        val subtitle: String,
        val iconRes: Int,
        val tileBg: Int,
        val tint: Int,
    )

    fun showChooser(host: MainActivity) {
        val k = host.kit
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(28))
        content.addView(k.text("Catat transaksi", 22f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(
            k.text("Pilih jenis transaksi yang ingin dicatat.", 13f, k.MUTED),
            k.lp(MATCH, WRAP, mt = 4, mb = 16),
        )
        val card = k.card(20f, k.WHITE, 0, 4, k.LINE)
        val options = listOf(
            ChooserOption("EXPENSE", "Catat pengeluaran", "Catat pembelian atau tagihan.", R.drawable.ic_arrow_up, k.TILE_AMBER, k.WARN_DARK),
            ChooserOption("INCOME", "Catat pemasukan", "Tambahkan uang yang masuk ke akun.", R.drawable.ic_arrow_dn, k.TILE_TEAL, k.PRIMARY),
            ChooserOption("TRANSFER", "Transfer antar akun", "Pindahkan uang tanpa mengubah total saldo.", R.drawable.ic_swap, k.TILE_BLUE, k.BLUE),
        )
        options.forEachIndexed { index, opt ->
            val row = k.row()
            row.background = k.rect(k.WHITE, 0f, ripple = true)
            row.setPadding(k.dp(16), k.dp(14), k.dp(12), k.dp(14))
            row.isClickable = true
            row.addView(k.iconTile(opt.iconRes, opt.tileBg, opt.tint, 44, 14f, 22), k.lp(k.dp(44), k.dp(44), mr = 12))
            val col = k.column()
            col.addView(k.text(opt.title, 15f, k.INK, "bold"))
            col.addView(k.text(opt.subtitle, 12f, k.MUTED, lineMult = 1.25f), k.lp(MATCH, WRAP, mt = 2))
            row.addView(col, k.lp(0, WRAP, 1f, mr = 6))
            row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18)))
            row.setOnClickListener {
                sheet.dismiss()
                showForm(host, opt.kind)
            }
            card.addView(row, k.lp(MATCH, WRAP))
            if (index != options.lastIndex) {
                val divider = View(k.ctx)
                divider.setBackgroundColor(k.LINE)
                card.addView(divider, k.lp(MATCH, 1, ml = 16, mr = 16))
            }
        }
        content.addView(card, k.lp(MATCH, WRAP))
        sheet.show()
    }

    fun showForm(host: MainActivity, kind: String, presetAccountId: String? = null, presetAccountName: String? = null) {
        val k = host.kit
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(12))
        val isTransfer = kind == "TRANSFER"
        val isIncome = kind == "INCOME"
        val title = when {
            isTransfer -> "Transfer antar akun"
            isIncome -> "Catat pemasukan"
            else -> "Catat pengeluaran"
        }
        val subtitle = when {
            isTransfer -> "Pindahkan uang tanpa mengubah total saldo."
            isIncome -> "Tambahkan uang yang masuk ke salah satu akun."
            else -> "Catat pembelian atau tagihan dari akunmu."
        }
        content.addView(k.text(title, 22f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(k.text(subtitle, 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 4, mb = 14))

        val amountBox = k.amountField(big = true)
        content.addView(k.label("NOMINAL", k.INK, 11f), k.lp(MATCH, WRAP, mb = 6))
        content.addView(amountBox.root, k.lp(MATCH, WRAP, mb = 12))

        var accounts: List<Acct> = emptyList()
        var categories: List<Cat> = emptyList()
        var loading = true
        var saving = false

        val accountPicker = k.picker(if (isTransfer) "Dari akun" else "Pilih akun", "Pilih akun")
        content.addView(k.fieldLabel(if (isTransfer) "Dari akun" else "Akun"), k.lp(MATCH, WRAP, mb = 6))
        content.addView(accountPicker.root, k.lp(MATCH, WRAP, mb = 10))

        val toPicker = if (isTransfer) k.picker("Ke akun", "Pilih akun tujuan") else null
        if (toPicker != null) {
            content.addView(k.fieldLabel("Ke akun"), k.lp(MATCH, WRAP, mb = 6))
            content.addView(toPicker.root, k.lp(MATCH, WRAP, mb = 10))
        }

        var adminFeeValue = 0L
        val feeBox = if (isTransfer) {
            content.addView(k.fieldLabel("Biaya admin", trailing = "Opsional"), k.lp(MATCH, WRAP, mb = 6))
            val box = k.groupedAmountField(0L, onText = { adminFeeValue = it })
            content.addView(box.root, k.lp(MATCH, WRAP, mb = 4))
            content.addView(
                k.text("Biaya admin mengurangi saldo akun asal dan tidak menambah saldo tujuan.", 11.5f, k.MUTED, lineMult = 1.3f),
                k.lp(MATCH, WRAP, mb = 10),
            )
            box
        } else null

        val catPicker = if (isTransfer) null else k.picker("Pilih kategori", "Pilih kategori")
        if (catPicker != null) {
            content.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mb = 6))
            content.addView(catPicker.root, k.lp(MATCH, WRAP, mb = 10))
        }

        val dateField = k.dateField(LocalDate.now())
        val timeField = k.timeField()
        val dateTimeRow = k.row(Gravity.TOP)
        val dateCol = k.column()
        dateCol.addView(k.fieldLabel("Tanggal"), k.lp(MATCH, WRAP, mb = 6))
        dateCol.addView(dateField.root, MATCH, WRAP)
        val timeCol = k.column()
        timeCol.addView(k.fieldLabel("Waktu"), k.lp(MATCH, WRAP, mb = 6))
        timeCol.addView(timeField.root, MATCH, WRAP)
        dateTimeRow.addView(dateCol, k.lp(0, WRAP, 1f, mr = 6))
        dateTimeRow.addView(timeCol, k.lp(0, WRAP, 1f, ml = 6))
        content.addView(dateTimeRow, k.lp(MATCH, WRAP, mb = 12))

        val noteField = k.field(if (isTransfer) "Contoh: Isi saldo GoPay" else if (isIncome) "Contoh: Gaji freelance" else "Contoh: Makan siang")
        content.addView(k.fieldLabel("Catatan (opsional)"), k.lp(MATCH, WRAP, mb = 6))
        content.addView(noteField.root, k.lp(MATCH, WRAP, mb = 14))

        val hint = k.text("", 12f, k.MUTED, lineMult = 1.3f)
        hint.visibility = View.GONE
        val saveBtn = k.btnPrimary(if (isTransfer) "Simpan transfer" else "Simpan transaksi")
        saveBtn.isEnabled = false
        saveBtn.alpha = 0.5f
        val footer = k.column()
        footer.setPadding(k.dp(20), k.dp(8), k.dp(20), k.dp(16))
        footer.addView(hint, k.lp(MATCH, WRAP, mb = 6))
        footer.addView(saveBtn, k.lp(MATCH, WRAP))
        sheet.setFooter(footer)

        fun setHintText(value: String, color: Int = k.MUTED) {
            hint.text = value
            hint.setTextColor(color)
            hint.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        }

        fun updateSaveState() {
            val amount = amountBox.text.toLongOrNull() ?: 0L
            val ready = !loading && !saving && amount > 0 &&
                accountPicker.selectedKey != null &&
                (!isTransfer || (toPicker?.selectedKey != null && toPicker.selectedKey != accountPicker.selectedKey))
            saveBtn.isEnabled = ready
            saveBtn.alpha = if (ready) 1f else 0.5f
        }

        fun renderAccounts() {
            val opts = accounts.map { it.id to it.label }
            val preset = presetAccountId?.takeIf { id -> accounts.any { it.id == id } }
            val presetLabel = accounts.firstOrNull { it.id == preset }?.label
                ?: presetAccountName?.takeIf { it.isNotBlank() }
            accountPicker.setOptions(opts, selectFirst = preset == null)
            if (preset != null) {
                if (accountPicker.selectedKey != preset) {
                    accountPicker.select(preset, presetLabel ?: preset)
                }
                if (!isTransfer) accountPicker.onPick?.invoke(preset, presetLabel ?: preset)
            }
            if (toPicker != null) {
                toPicker.setOptions(opts, selectFirst = false)
                val from = accountPicker.selectedKey
                if (toPicker.selectedKey == null || toPicker.selectedKey == from) {
                    val target = opts.firstOrNull { it.first != from } ?: opts.firstOrNull()
                    target?.let { toPicker.select(it.first, it.second) }
                }
            }
            updateSaveState()
        }

        accountPicker.onPick = { _, _ -> updateSaveState() }
        toPicker?.onPick = { _, _ -> updateSaveState() }
        // amountField has no direct listener hook on InputBox; poll on focus via text watcher
        amountBox.edit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { updateSaveState() }
        })

        setHintText("Memuat akun…")
        Ui.background {
            val accRes = host.api.request("GET", "/accounts", query = mapOf("limit" to "100"))
            val loadedAccounts = ArrayList<Acct>()
            if (accRes.ok) {
                try {
                    var arr: JSONArray? = null
                    val root = accRes.body.trim()
                    if (root.startsWith("[")) arr = JSONArray(root) else arr = accRes.jsonObject().optJSONArray("data") ?: accRes.jsonObject().optJSONArray("items")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val a = arr.optJSONObject(i) ?: continue
                            if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                            val name = Ui.optString(a, "name")
                            val number = Ui.optString(a, "accountNumber")
                            val last4 = number.filter { it.isDigit() }.takeLast(4)
                            val label = if (last4.isNotEmpty()) "$name •• $last4" else name
                            loadedAccounts.add(Acct(Ui.optString(a, "id"), name, label, Ui.optString(a, "type")))
                        }
                    }
                } catch (_: Exception) {
                }
            }
            val loadedCategories = ArrayList<Cat>()
            if (!isTransfer) {
                val catRes = host.api.request("GET", "/categories", query = mapOf("type" to kind))
                if (catRes.ok) {
                    try {
                        var arr: JSONArray? = null
                        val root = catRes.body.trim()
                        if (root.startsWith("[")) arr = JSONArray(root) else arr = catRes.jsonObject().optJSONArray("data")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val c = arr.optJSONObject(i) ?: continue
                                if (Ui.optString(c, "type").uppercase() != kind && Ui.optString(c, "type").isNotBlank()) continue
                                if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                                loadedCategories.add(Cat(Ui.optString(c, "id"), Ui.optString(c, "name"), Ui.optString(c, "icon")))
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
            Ui.post {
                if (!sheet.dialog.isShowing) return@post
                loading = false
                accounts = loadedAccounts
                categories = loadedCategories
                if (!accRes.ok) {
                    setHintText("Gagal memuat akun: " + accRes.errorSummary().lineSequence().first(), k.RED)
                } else if (accounts.isEmpty()) {
                    setHintText("Belum ada akun. Tambahkan akun dulu di tab Kelola.", k.WARN_DARK)
                } else if (isTransfer && accounts.size < 2) {
                    setHintText("Butuh minimal dua akun untuk transfer.", k.WARN_DARK)
                } else {
                    setHintText(if (isTransfer) "Pastikan akun asal dan tujuan berbeda." else "")
                }
                renderAccounts()
                catPicker?.setOptions(categories.map { it.id to it.name }, selectFirst = true)
                updateSaveState()
            }
        }

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val amount = amountBox.text.toLongOrNull() ?: 0L
            if (amount <= 0) {
                k.toast("Masukkan nominal terlebih dahulu")
                return@setOnClickListener
            }
            val accId = accountPicker.selectedKey
            if (accId == null) {
                k.toast("Pilih akun terlebih dahulu")
                return@setOnClickListener
            }
            if (isTransfer) {
                val toId = toPicker?.selectedKey
                if (toId == null) {
                    k.toast("Pilih akun tujuan")
                    return@setOnClickListener
                }
                if (toId == accId) {
                    k.toast("Akun asal dan tujuan tidak boleh sama")
                    return@setOnClickListener
                }
            }
            saving = true
            setHintText("")
            updateSaveState()
            val note = noteField.text
            val occurredAt = Ui.isoForDateTime(dateField.date, timeField.time)
            val body = JSONObject()
            val method = "POST"
            val path: String
            if (isTransfer) {
                path = "/transfers"
                body.put("fromAccountId", accId)
                body.put("toAccountId", toPicker?.selectedKey)
                body.put("amountMinor", amount)
                body.put("occurredAt", occurredAt)
                body.put("adminFeeMinor", adminFeeValue)
                if (note.isNotBlank()) body.put("description", note) else body.put("description", "Transfer")
            } else {
                path = "/transactions"
                body.put("accountId", accId)
                body.put("type", kind)
                body.put("amountMinor", amount)
                body.put("occurredAt", occurredAt)
                catPicker?.selectedKey?.let { body.put("categoryId", it) }
                body.put("description", note.ifBlank { if (isIncome) "Pemasukan" else "Pengeluaran" })
                // The user explicitly submitted this form; a repeated same-amount payment
                // (e.g. paying a friend twice in the same minute) must be saved separately.
                body.put("confirmDuplicate", true)
            }
            Ui.background {
                val res = host.api.request(method, path, body, idempotencyKey = ApiClient.newIdempotencyKey())
                Ui.post {
                    saving = false
                    updateSaveState()
                    if (res.ok) {
                        sheet.dismiss()
                        k.toast(if (isTransfer) "Transfer berhasil disimpan." else "Transaksi berhasil disimpan.")
                        host.notifyDataChanged()
                    } else {
                        setHintText(res.errorSummary().lineSequence().take(2).joinToString(" "), k.RED)
                        k.toast("Gagal menyimpan: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
        sheet.show()
    }
}

/** Budget warning overlay from the "Lembar peringatan" design. */
object WarningSheet {
    fun show(
        host: MainActivity,
        title: String,
        message: String,
        percent: Float,
        primaryLabel: String = "Mengerti",
        onPrimary: (() -> Unit)? = null,
        secondaryLabel: String? = null,
        onSecondary: (() -> Unit)? = null,
    ) {
        val k = host.kit
        val sheet = k.bottomSheet(k.WHITE)
        val content = sheet.content
        content.setPadding(k.dp(22), 0, k.dp(22), k.dp(26))
        val iconWrap = android.widget.FrameLayout(k.ctx)
        val circle = View(k.ctx)
        circle.background = k.circleBg(k.WARN_SOFT, 64, rippleColor = null)
        iconWrap.addView(circle, android.widget.FrameLayout.LayoutParams(k.dp(64), k.dp(64), Gravity.CENTER))
        val iv = k.icon(R.drawable.ic_alert, 28, k.WARN_DARK)
        iconWrap.addView(iv, android.widget.FrameLayout.LayoutParams(k.dp(28), k.dp(28), Gravity.CENTER))
        content.addView(iconWrap, k.lp(MATCH, k.dp(64), mt = 8))
        content.addView(k.text(title, 22f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
        content.addView(k.text(message, 13.5f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f), k.lp(MATCH, WRAP, mt = 8))
        val progress = k.progress(percent.coerceIn(0f, 100f), k.WARN)
        content.addView(progress, k.lp(MATCH, k.dp(6), mt = 18, mb = 20))
        val primary = k.btnPrimary(primaryLabel)
        content.addView(primary, k.lp(MATCH, WRAP))
        primary.setOnClickListener {
            sheet.dismiss()
            onPrimary?.invoke()
        }
        if (secondaryLabel != null) {
            content.addView(
                k.btnOutline(secondaryLabel, 50, k.INK) {
                    sheet.dismiss()
                    onSecondary?.invoke()
                },
                k.lp(MATCH, WRAP, mt = 10),
            )
        }
        sheet.show()
    }
}
