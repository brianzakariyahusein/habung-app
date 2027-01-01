package id.habung.app.ui.pages.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.TxFormat
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.WaveHeroView
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * "Detail Transaksi" page from the Aktivitas design: a green hero card (category icon, title,
 * category, status pill and nominal) followed by an "Informasi Transaksi" card and a Kembali button.
 * Opened from Beranda (Transaksi terbaru) and Aktivitas (transaction rows).
 */
class TransactionDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    private var txId: String = ""
    private var lastTx: JSONObject? = null
    private var loadingNow = false

    override fun reload() {
        if (txId.isBlank()) txId = arg("id")
        val cached = lastTx ?: try {
            val raw = arg("json")
            if (raw.isNotBlank()) JSONObject(raw) else null
        } catch (_: Exception) {
            null
        }
        if (cached != null) {
            render(cached)
        } else {
            val (scroll, col) = bareScroll(40, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (txId.isBlank() || loadingNow) return
        loadingNow = true
        apiGet("/transactions/$txId") { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    val obj = res.jsonObject()
                    lastTx = obj
                    render(obj)
                } catch (_: Exception) {
                    if (cached == null) showError("Data transaksi tidak dapat dibaca.")
                }
            } else if (cached == null) {
                showError(apiError(res))
            }
        }
    }

    private fun showError(message: String) {
        val (scroll, col) = bareScroll(40, 20)
        col.addView(k.spacer(12) as View)
        header(col, "AKTIVITAS", "Detail Transaksi", null)
        col.addView(errorCard(message) { reload() }, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)
    }

    private fun render(tx: JSONObject) {
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val type = Ui.optString(tx, "type").ifBlank { "EXPENSE" }
        val status = Ui.optString(tx, "status").ifBlank { "POSTED" }.uppercase()
        val amount = tx.optLong("amountMinor", 0L)
        val catName = Ui.optString(cat, "name")
        val catIcon = Ui.optString(cat, "icon")
        val description = Ui.optString(tx, "description").ifBlank { catName.ifBlank { "Transaksi" } }
        val accountName = Ui.optString(acc, "name").ifBlank { "-" }

        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(12), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        // ----- header: back circle + title -----
        val top = k.row()
        top.addView(
            k.circleButton(R.drawable.ic_arrow_left, 38, k.WHITE, k.INK, k.LINE) { host.onBackPressedDispatcher.onBackPressed() },
            k.lp(k.dp(38), k.dp(38)),
        )
        top.addView(k.text("Detail Transaksi", 22f, k.INK, "bold", maxLines = 1), k.lp(0, WRAP, 1f, Gravity.CENTER_VERTICAL, ml = 12))
        col.addView(top, MATCH, WRAP)

        // ----- hero card -----
        val hero = FrameLayout(k.ctx)
        val wave = WaveHeroView(k.ctx)
        wave.cornerRadiusDp = 20f
        wave.startColor = 0xFF003E30.toInt()
        wave.midColor = 0xFF047458.toInt()
        wave.bandColor = 0xFF008064.toInt()
        wave.rightStartColor = 0xFF159B79.toInt()
        wave.rightEndColor = 0xFF159B79.toInt()
        wave.leftTop = 0.71f
        wave.leftBottom = 0.55f
        wave.rightTop = 0.83f
        wave.rightBottom = 0.70f
        wave.baseEnd = 0.74f
        hero.addView(wave, FrameLayout.LayoutParams(MATCH, MATCH))
        hero.clipToOutline = true
        hero.setBackgroundColor(0xFF003E30.toInt())

        // On narrow screens or large font scales the amount moves under the title block so the
        // category name and status pill never get squeezed into ellipsis.
        val compactHero = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        val subtitle = catName.ifBlank { typeLabel(type) }
        val amountText = TxFormat.amount(type, amount)
        val heroInner = k.column()
        heroInner.setPadding(k.dp(14), k.dp(14), k.dp(16), k.dp(14))
        val topRow = k.row(if (compactHero) Gravity.TOP else Gravity.CENTER_VERTICAL)
        topRow.addView(
            k.iconTile(TxFormat.icon(type, catIcon), 0xFFE9F2E6.toInt(), k.PRIMARY, 52, 16f, 24),
            k.lp(k.dp(52), k.dp(52), mr = 12),
        )
        val heroCol = k.column()
        heroCol.addView(k.autoSize(k.text(description, 18f, k.WHITE, "bold", maxLines = 1), 13, 18), MATCH, WRAP)
        heroCol.addView(
            k.text(subtitle, 12f, 0xCCFFFFFF.toInt(), "regular", maxLines = 1),
            k.lp(MATCH, WRAP, mt = 3),
        )
        heroCol.addView(statusPill(status, onHero = true), k.lp(WRAP, WRAP, mt = 8))
        topRow.addView(heroCol, k.lp(0, WRAP, 1f))
        if (!compactHero) {
            val amountTv = k.autoSize(
                k.text(amountText, 21f, k.WHITE, "bold", Gravity.END, maxLines = 1),
                12, 21,
            )
            amountTv.maxWidth = k.dp((k.screenWidthDp() * 0.38f).toInt())
            topRow.addView(amountTv, k.lp(WRAP, WRAP, ml = 8))
        }
        heroInner.addView(topRow, MATCH, WRAP)
        if (compactHero) {
            heroInner.addView(
                k.autoSize(k.text(amountText, 21f, k.WHITE, "bold", maxLines = 1), 13, 21),
                MATCH, WRAP, mt = 10,
            )
        }
        hero.addView(heroInner, FrameLayout.LayoutParams(MATCH, WRAP))
        col.addView(hero, k.lp(MATCH, WRAP, mt = 14))

        // ----- Informasi Transaksi card -----
        val info = k.card(20f, k.WHITE, 16, 16, k.LINE)
        info.addView(k.text("Informasi Transaksi", 15f, k.INK, "bold"))
        val rows = k.column()
        rows.setPadding(0, k.dp(12), 0, 0)

        // Deskripsi / nama transaksi
        rows.addView(infoRow("Deskripsi", description), MATCH, WRAP)

        // Layanan / akun + copy icon
        val layananRow = k.row(Gravity.CENTER_VERTICAL)
        layananRow.setPadding(0, k.dp(7), 0, k.dp(7))
        layananRow.addView(k.text("Akun", 12.5f, k.MUTED), 0, WRAP, 1f)
        layananRow.addView(
            k.autoSize(k.text(accountName, 12.5f, k.INK, "semi", Gravity.END, maxLines = 1), 9, 12),
            k.lp(WRAP, WRAP, ml = 8),
        )
        layananRow.addView(k.icon(R.drawable.ic_copy, 15, k.MUTED), k.lp(k.dp(15), k.dp(15), ml = 6))
        layananRow.isClickable = true
        layananRow.setOnClickListener { copyToClipboard("Akun", accountName) }
        rows.addView(layananRow, MATCH, WRAP)

        // Transfer counterpart (asal / tujuan)
        val counterpart = tx.optJSONObject("transferCounterpart")
        val counterpartName = Ui.optString(counterpart, "name")
        if (counterpartName.isNotBlank()) {
            val isOut = type.uppercase() == "TRANSFER_OUT"
            rows.addView(
                infoRow(if (isOut) "Akun tujuan" else "Akun asal", counterpartName),
                MATCH, WRAP,
            )
        }

        rows.addView(
            infoRow(
                "Kategori",
                if (type.uppercase().startsWith("TRANSFER")) "Transfer antar akun"
                else catName.ifBlank { "Tanpa kategori" },
            ),
            MATCH, WRAP,
        )
        rows.addView(infoRow("Jenis Transaksi", typeLabel(type)), MATCH, WRAP)
        rows.addView(infoRow("Tanggal Transaksi", dateTimeLabel(Ui.optString(tx, "occurredAt"))), MATCH, WRAP)
        rows.addView(infoRow("Metode Pembayaran", Icons.accountTypeLabel(Ui.optString(acc, "type"))), MATCH, WRAP)
        rows.addView(infoRow("Sumber", sourceLabel(Ui.optString(tx, "source"))), MATCH, WRAP)

        // ID transaksi + copy icon
        val txIdValue = Ui.optString(tx, "id").ifBlank { txId }
        val idRow = k.row(Gravity.CENTER_VERTICAL)
        idRow.setPadding(0, k.dp(7), 0, k.dp(7))
        idRow.addView(k.text("ID Transaksi", 12.5f, k.MUTED), 0, WRAP, 1f)
        idRow.addView(
            k.autoSize(k.text(txIdValue.ifBlank { "-" }, 11.5f, k.INK, "semi", Gravity.END, maxLines = 1), 8, 11),
            k.lp(WRAP, WRAP, ml = 8),
        )
        idRow.addView(k.icon(R.drawable.ic_copy, 15, k.MUTED), k.lp(k.dp(15), k.dp(15), ml = 6))
        if (txIdValue.isNotBlank()) {
            idRow.isClickable = true
            idRow.setOnClickListener { copyToClipboard("ID Transaksi", txIdValue) }
        }
        rows.addView(idRow, MATCH, WRAP)

        val createdAt = Ui.optString(tx, "createdAt")
        if (createdAt.isNotBlank()) {
            rows.addView(infoRow("Dibuat pada", dateTimeLabel(createdAt)), MATCH, WRAP)
        }
        val notes = Ui.optString(tx, "notes")
        rows.addView(infoRow("Catatan", notes.ifBlank { "-" }), MATCH, WRAP)

        val divider = View(k.ctx)
        divider.setBackgroundColor(k.LINE)
        rows.addView(divider, k.lp(MATCH, 1, mt = 10, mb = 4))

        val nominalRow = k.row(Gravity.CENTER_VERTICAL)
        nominalRow.setPadding(0, k.dp(8), 0, k.dp(8))
        nominalRow.addView(k.text("Nominal", 12.5f, k.MUTED), 0, WRAP, 1f)
        nominalRow.addView(
            k.autoSize(k.text(TxFormat.amount(type, amount), 13f, k.INK, "semi", Gravity.END, maxLines = 1), 9, 13),
            k.lp(WRAP, WRAP, ml = 8),
        )
        rows.addView(nominalRow, MATCH, WRAP)

        val statusRow = k.row(Gravity.CENTER_VERTICAL)
        statusRow.setPadding(0, k.dp(7), 0, k.dp(7))
        statusRow.addView(k.text("Status", 12.5f, k.MUTED), 0, WRAP, 1f)
        statusRow.addView(statusPill(status, onHero = false), k.lp(WRAP, WRAP, ml = 8))
        rows.addView(statusRow, MATCH, WRAP)

        info.addView(rows, MATCH, WRAP)
        col.addView(info, k.lp(MATCH, WRAP, mt = 14))

        // ----- Edit / Hapus transaksi -----
        val actions = k.row()
        val editBtn = k.btnOutline("Edit transaksi", 46, k.PRIMARY) { openEdit(tx) }
        val deleteBtn = k.btnOutline("Hapus", 46, k.DANGER) { confirmDelete(tx) }
        actions.addView(editBtn, k.lp(0, WRAP, 1f, mr = 6))
        actions.addView(deleteBtn, k.lp(0, WRAP, 1f, ml = 6))
        col.addView(actions, k.lp(MATCH, WRAP, mt = 14))

        // ----- Kembali button -----
        val back = k.btnPrimary("Kembali", 46) { host.onBackPressedDispatcher.onBackPressed() }
        back.textSize = 13.5f
        col.addView(back, k.lp(MATCH, WRAP, mt = 12))

        attachRoot(scroll)
    }

    private fun openEdit(tx: JSONObject) {
        Ui.background {
            val accRes = host.api.request("GET", "/accounts", query = mapOf("limit" to "100"))
            val catRes = host.api.request("GET", "/categories")
            val accounts = ArrayList<Pair<String, String>>()
            if (accRes.ok) {
                try {
                    val root = accRes.body.trim()
                    val arr = if (root.startsWith("[")) JSONArray(root) else accRes.jsonObject().optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i) ?: continue
                        if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                        val id = Ui.optString(a, "id")
                        if (id.isNotBlank()) accounts.add(id to Ui.optString(a, "name").ifBlank { "Akun" })
                    }
                } catch (_: Exception) {
                }
            }
            val categories = ArrayList<Triple<String, String, String>>()
            if (catRes.ok) {
                try {
                    val root = catRes.body.trim()
                    val arr = if (root.startsWith("[")) JSONArray(root) else catRes.jsonObject().optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val c = arr.optJSONObject(i) ?: continue
                        if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                        val id = Ui.optString(c, "id")
                        if (id.isBlank()) continue
                        val tType = if (c.optString("type").uppercase() == "INCOME") "INCOME" else "EXPENSE"
                        categories.add(Triple(id, Ui.optString(c, "name").ifBlank { "Kategori" }, tType))
                    }
                } catch (_: Exception) {
                }
            }
            Ui.post {
                if (!alive) return@post
                showEditSheet(tx, accounts, categories)
            }
        }
    }

    private fun showEditSheet(
        tx: JSONObject,
        accounts: List<Pair<String, String>>,
        categories: List<Triple<String, String, String>>,
    ) {
        val id = Ui.optString(tx, "id").ifBlank { txId }
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(24))

        val originalType = Ui.optString(tx, "type").uppercase().ifBlank { "EXPENSE" }
        val isTransfer = originalType == "TRANSFER_IN" || originalType == "TRANSFER_OUT"
        var type = if (originalType == "INCOME") "INCOME" else "EXPENSE"
        var amountValue = tx.optLong("amountMinor", 0L)
        val originalOccurred = Ui.optString(tx, "occurredAt").ifBlank { Ui.nowIso() }
        val originalDate = try {
            Instant.parse(originalOccurred).atZone(ZoneId.systemDefault()).toLocalDate()
        } catch (_: Exception) {
            Ui.parseDate(originalOccurred) ?: LocalDate.now()
        }
        val originalAccountId = Ui.optString(tx, "accountId").ifBlank { Ui.optString(tx.optJSONObject("account"), "id") }
        var accountId: String? = originalAccountId.takeIf { a -> accounts.any { it.first == a } } ?: accounts.firstOrNull()?.first
        var categoryId: String? = Ui.optString(tx, "categoryId").takeIf { it.isNotBlank() }

        content.addView(k.text("Edit transaksi", 21f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(
            k.text(
                if (isTransfer) "Perbarui nominal, tanggal, nama, atau catatan transfer."
                else "Perbarui detail transaksi lalu simpan perubahan.",
                12.5f, k.MUTED,
            ),
            k.lp(MATCH, WRAP, mt = 4, mb = 14),
        )

        content.addView(k.fieldLabel("Nominal"), k.lp(MATCH, WRAP, mb = 6))
        val amountBox = k.groupedAmountField(amountValue, onText = { amountValue = it })
        content.addView(amountBox.root, k.lp(MATCH, WRAP, mb = 12))

        val categoryHolder = k.column()
        val accountHolder = k.column()

        fun validCategory(dir: String): String? {
            val current = categoryId ?: return null
            return current.takeIf { cid -> categories.any { it.first == cid && it.third == dir } }
        }

        fun renderCategory() {
            categoryHolder.removeAllViews()
            if (isTransfer || type == "TRANSFER") {
                categoryHolder.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mb = 6))
                val info = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 14, 0, 14f)
                info.background = k.shape(k.WHITE, 14f, k.LINE, 1f)
                info.minimumHeight = k.dp(50)
                info.addView(k.text("Transfer antar akun", 13.5f, k.INK, "regular", maxLines = 1), 0, WRAP, 1f)
                info.addView(k.icon(R.drawable.ic_swap, 18, k.PRIMARY))
                categoryHolder.addView(info, MATCH, WRAP)
                return
            }
            categoryHolder.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mb = 6))
            val opts = categories.filter { it.third == type }.map { it.first to it.second }
            val picker = k.picker("Pilih kategori", "Kategori")
            picker.valueView.textSize = 13.5f
            picker.setOptions(opts, selectFirst = false)
            val valid = validCategory(type)
            categoryId = valid
            if (valid != null) opts.firstOrNull { it.first == valid }?.let { picker.select(valid, it.second) }
            else picker.select(null, null)
            picker.onPick = { key, _ -> categoryId = key }
            categoryHolder.addView(picker.root, MATCH, WRAP)
        }

        fun renderAccounts() {
            accountHolder.removeAllViews()
            if (isTransfer) return
            accountHolder.addView(k.fieldLabel("Akun"), k.lp(MATCH, WRAP, mb = 6))
            val accOpts = accounts.map { it.first to it.second }
            if (accOpts.isEmpty()) {
                accountHolder.addView(k.text("Belum ada akun tersedia.", 12.5f, k.MUTED), MATCH, WRAP)
                return
            }
            val picker = k.picker("Pilih akun", "Akun")
            picker.valueView.textSize = 13.5f
            picker.setOptions(accOpts, selectFirst = false)
            accountId = accountId?.takeIf { a -> accOpts.any { it.first == a } } ?: accOpts.first().first
            accountId?.let { selected -> accOpts.firstOrNull { it.first == selected }?.let { picker.select(it.first, it.second) } }
            picker.onPick = { key, _ -> accountId = key }
            accountHolder.addView(picker.root, MATCH, WRAP)
        }

        if (!isTransfer) {
            content.addView(k.fieldLabel("Jenis transaksi"), k.lp(MATCH, WRAP, mb = 6))
            val segWrap = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
            val segViews = ArrayList<Pair<String, android.widget.TextView>>()
            fun styleSegments() {
                segViews.forEach { (code, tv) ->
                    val selected = code == type
                    tv.background = k.rect(if (selected) k.PRIMARY else android.graphics.Color.TRANSPARENT, 10f, ripple = true)
                    tv.setTextColor(if (selected) k.WHITE else k.INK)
                    tv.typeface = k.font(if (selected) "bold" else "semi")
                }
            }
            listOf("EXPENSE" to "Pengeluaran", "INCOME" to "Pemasukan").forEach { (code, label) ->
                val tv = k.autoSize(k.text(label, 12.5f, k.INK, "semi", Gravity.CENTER, maxLines = 1), 9, 12)
                tv.gravity = Gravity.CENTER
                segWrap.addView(tv, k.lp(0, k.dp(40), 1f))
                segViews.add(code to tv)
                tv.setOnClickListener {
                    if (type != code) {
                        type = code
                        if (validCategory(type) == null) categoryId = null
                        styleSegments()
                        renderCategory()
                    }
                }
            }
            content.addView(segWrap, k.lp(MATCH, WRAP, mb = 12))
            styleSegments()
        }

        content.addView(categoryHolder, k.lp(MATCH, WRAP, mb = 12))
        content.addView(accountHolder, k.lp(MATCH, WRAP, mb = 12))

        content.addView(k.fieldLabel("Tanggal"), k.lp(MATCH, WRAP, mb = 6))
        val dateField = k.dateField(originalDate)
        content.addView(dateField.root, k.lp(MATCH, WRAP, mb = 12))

        content.addView(k.fieldLabel("Nama transaksi"), k.lp(MATCH, WRAP, mb = 6))
        val nameField = k.field("Nama transaksi", Ui.optString(tx, "description"))
        content.addView(nameField.root, k.lp(MATCH, WRAP, mb = 10))
        content.addView(k.fieldLabel("Catatan (opsional)"), k.lp(MATCH, WRAP, mb = 6))
        val notesField = k.field("Tambahkan catatan", Ui.optString(tx, "notes"))
        content.addView(notesField.root, k.lp(MATCH, WRAP, mb = 14))

        val saveBtn = k.btnPrimary("Simpan perubahan")
        content.addView(saveBtn, k.lp(MATCH, WRAP))

        renderCategory()
        renderAccounts()

        var saving = false
        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            if (amountValue <= 0L) {
                k.toast("Masukkan nominal terlebih dahulu.")
                return@setOnClickListener
            }
            val occurredAt = if (dateField.date == originalDate) originalOccurred else Ui.isoForDate(dateField.date)
            val body = JSONObject()
                .put("amountMinor", amountValue)
                .put("occurredAt", occurredAt)
                .put("description", nameField.text)
                .put("notes", notesField.text)
            if (!isTransfer) {
                val acc = accountId
                if (acc.isNullOrBlank()) {
                    k.toast("Pilih akun terlebih dahulu.")
                    return@setOnClickListener
                }
                val cat = validCategory(type)
                if (cat.isNullOrBlank()) {
                    k.toast("Pilih kategori terlebih dahulu.")
                    return@setOnClickListener
                }
                body.put("type", type)
                body.put("accountId", acc)
                body.put("categoryId", cat)
            }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            Ui.background {
                val res = host.api.request(
                    "PATCH",
                    "/transactions/$id",
                    body,
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    if (sheet.dialog.isShowing) {
                        saving = false
                        saveBtn.isEnabled = true
                        saveBtn.alpha = 1f
                    }
                    if (res.ok) {
                        if (sheet.dialog.isShowing) sheet.dismiss()
                        lastTx = try { res.jsonObject() } catch (_: Exception) { null }
                        k.toast("Transaksi berhasil diperbarui.")
                        lastTx?.let { render(it) }
                        host.notifyDataChanged()
                    } else if (sheet.dialog.isShowing) {
                        k.toast("Gagal menyimpan: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
        sheet.show()
    }

    private fun confirmDelete(tx: JSONObject) {
        val id = Ui.optString(tx, "id").ifBlank { txId }
        if (id.isBlank()) return
        val isTransfer = Ui.optString(tx, "type").uppercase().startsWith("TRANSFER")
        k.confirm(
            "Hapus transaksi?",
            if (isTransfer) "Kedua sisi transaksi transfer ini akan dihapus dan saldo akun disesuaikan kembali."
            else "Transaksi ini akan dihapus dari riwayat dan saldo akun disesuaikan kembali.",
            "Hapus",
        ) {
            Ui.background {
                val res = host.api.request("DELETE", "/transactions/$id")
                Ui.post {
                    if (!alive) return@post
                    if (res.ok) {
                        k.toast("Transaksi dihapus.")
                        host.notifyDataChanged()
                        host.onBackPressedDispatcher.onBackPressed()
                    } else {
                        k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
    }

    private fun sourceLabel(source: String): String = when (source.uppercase()) {
        "MANUAL" -> "Manual"
        "NOTIFICATION" -> "Notifikasi"
        "EMAIL" -> "Email"
        "RECEIPT" -> "Struk"
        "CHAT" -> "Chat AI"
        "VOICE" -> "Suara"
        "TRANSFER" -> "Transfer"
        else -> source.ifBlank { "-" }
    }

    private fun infoRow(label: String, value: String): LinearLayout {
        // Stack label above value on narrow phones / large fonts so neither column gets crushed.
        val compact = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        if (compact) {
            val col = k.column()
            col.setPadding(0, k.dp(7), 0, k.dp(7))
            col.addView(k.text(label, 12f, k.MUTED), MATCH, WRAP)
            col.addView(k.text(value, 13f, k.INK, "semi"), k.lp(MATCH, WRAP, mt = 2))
            return col
        }
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.setPadding(0, k.dp(7), 0, k.dp(7))
        val labelTv = k.text(label, 12.5f, k.MUTED)
        labelTv.setMinWidth(k.dp(120))
        row.addView(labelTv, k.lp(WRAP, WRAP, 1f))
        val valueTv = k.text(value, 12.5f, k.INK, "semi", Gravity.END, maxLines = 5)
        valueTv.maxWidth = k.dp((k.screenWidthDp() * 0.55f).toInt())
        row.addView(valueTv, k.lp(WRAP, WRAP, ml = 10))
        return row
    }

    private fun typeLabel(type: String): String = when (type.uppercase()) {
        "INCOME" -> "Pemasukan"
        "EXPENSE" -> "Pengeluaran"
        "TRANSFER_IN" -> "Transfer masuk"
        "TRANSFER_OUT" -> "Transfer keluar"
        else -> type
    }

    /** "20 Des 2018 • 07:30 WIB" in the device time zone. */
    private fun dateTimeLabel(iso: String): String {
        if (iso.isBlank()) return "-"
        return try {
            val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
            val date = zoned.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID")))
            val time = zoned.format(DateTimeFormatter.ofPattern("HH:mm", Locale("id", "ID")))
            val zone = TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT, Locale("id", "ID"))
            "$date • $time $zone"
        } catch (_: Exception) {
            Ui.parseDate(iso)?.let { Ui.formatDateFull(it) } ?: iso
        }
    }

    /** Status pill: green "Berhasil" for POSTED, amber "Menunggu" for PENDING_REVIEW, muted for VOIDED. */
    private fun statusPill(status: String, onHero: Boolean): LinearLayout {
        val bg: Int
        val fg: Int
        val iconRes: Int
        val iconCircleBg: Int
        val iconTint: Int
        val label: String
        when (status) {
            "PENDING_REVIEW" -> {
                bg = k.WARN_SOFT
                fg = k.WARN_DARK
                iconRes = R.drawable.ic_clock
                iconCircleBg = k.WARN
                iconTint = k.WHITE
                label = "Menunggu"
            }
            "VOIDED" -> {
                bg = if (onHero) 0x33FFFFFF else k.TILE_RED
                fg = if (onHero) k.WHITE else k.RED
                iconRes = R.drawable.ic_close
                iconCircleBg = if (onHero) 0x33FFFFFF else k.RED
                iconTint = if (onHero) k.WHITE else k.WHITE
                label = "Dibatalkan"
            }
            else -> {
                bg = 0xFF008064.toInt()
                fg = k.WHITE
                iconRes = R.drawable.ic_check
                iconCircleBg = 0xFF003E30.toInt()
                iconTint = k.LIME
                label = "Berhasil"
            }
        }
        val pill = k.row(Gravity.CENTER_VERTICAL)
        pill.background = k.shape(bg, 20f)
        pill.setPadding(k.dp(8), k.dp(4), k.dp(11), k.dp(4))
        val circle = FrameLayout(k.ctx)
        circle.background = k.circleBg(iconCircleBg, 14, rippleColor = null)
        circle.addView(k.icon(iconRes, 9, iconTint), FrameLayout.LayoutParams(k.dp(9), k.dp(9), Gravity.CENTER))
        pill.addView(circle, k.lp(k.dp(14), k.dp(14), mr = 5))
        pill.addView(k.text(label, 10.5f, fg, "semi", maxLines = 1))
        return pill
    }

    private fun copyToClipboard(label: String, value: String) {
        try {
            val cm = k.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            k.toast("$label disalin: $value")
        } catch (_: Exception) {
            k.toast("Gagal menyalin")
        }
    }

    companion object {
        fun newInstance(tx: JSONObject): TransactionDetailPage {
            val id = Ui.optString(tx, "id")
            return TransactionDetailPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("id", id)
                    putString("json", tx.toString())
                }
            }
        }
    }
}
