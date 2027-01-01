package id.habung.app.ui.common

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Shared payload for the "Perlu Ditinjau" list on Beranda and Aktivitas. */
data class ReviewBundle(
    val items: List<JSONObject>,
    val accounts: List<Pair<String, String>>,
    val categories: List<Triple<String, String, String>>,
)

/**
 * Pending-review cards and the correction bottom sheet shared by Beranda and
 * Aktivitas so both screens stay consistent and in sync after every action.
 */
object PendingReviewUi {
    fun errorCode(res: ApiResult): String = try {
        res.jsonObject().optJSONObject("error")?.optString("code").orEmpty()
    } catch (_: Exception) {
        ""
    }

    fun parseBundle(res: ApiResult): ReviewBundle? {
        if (!res.ok) return null
        val root = try {
            res.jsonObject()
        } catch (_: Exception) {
            return null
        }
        val txRoot = root.optJSONObject("transactions")
        val txArr = txRoot?.optJSONArray("data") ?: root.optJSONArray("data") ?: JSONArray()
        val items = ArrayList<JSONObject>()
        for (i in 0 until txArr.length()) {
            txArr.optJSONObject(i)?.let { items.add(it) }
        }
        val accounts = ArrayList<Pair<String, String>>()
        val accArr = arrayFrom(root, "accounts")
        for (i in 0 until accArr.length()) {
            val a = accArr.optJSONObject(i) ?: continue
            if (Ui.optString(a, "status").uppercase() == "ARCHIVED") continue
            val id = Ui.optString(a, "id")
            if (id.isBlank()) continue
            accounts.add(id to Ui.optString(a, "name").ifBlank { "Akun" })
        }
        val categories = ArrayList<Triple<String, String, String>>()
        val catArr = arrayFrom(root, "categories")
        for (i in 0 until catArr.length()) {
            val c = catArr.optJSONObject(i) ?: continue
            if (Ui.optString(c, "status").uppercase() == "ARCHIVED") continue
            val id = Ui.optString(c, "id")
            if (id.isBlank()) continue
            val type = if (Ui.optString(c, "type").uppercase() == "INCOME") "INCOME" else "EXPENSE"
            categories.add(Triple(id, Ui.optString(c, "name").ifBlank { "Kategori" }, type))
        }
        return ReviewBundle(items, accounts, categories)
    }

    private fun arrayFrom(root: JSONObject, key: String): JSONArray {
        return when (val value = root.opt(key)) {
            is JSONArray -> value
            is JSONObject -> value.optJSONArray("data") ?: JSONArray()
            else -> JSONArray()
        }
    }

    fun direction(tx: JSONObject): String {
        val meta = tx.optJSONObject("extractionMetadata")
        val hint = Ui.optString(meta, "directionHint").uppercase()
        val type = Ui.optString(tx, "type").uppercase()
        return when {
            hint == "TRANSFER" || type.startsWith("TRANSFER") -> "TRANSFER"
            hint == "INCOME" || type == "INCOME" -> "INCOME"
            else -> "EXPENSE"
        }
    }

    private fun heading(direction: String, desc: String): String = when {
        direction == "TRANSFER" -> if (desc.startsWith("Transfer", ignoreCase = true)) desc else "Transfer terdeteksi"
        desc.isBlank() -> "Transaksi terdeteksi"
        desc.startsWith("Transaksi", ignoreCase = true) -> desc
        else -> "Transaksi $desc"
    }

    private fun dateText(iso: String): String {
        return try {
            val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID")).format(zoned)
        } catch (_: Exception) {
            Ui.formatDate(iso)
        }
    }

    private fun compactSubtitle(tx: JSONObject, direction: String): String {
        val parts = ArrayList<String>()
        val amount = tx.optLong("amountMinor", 0L)
        if (amount > 0L) {
            val sign = when (direction) {
                "INCOME" -> "+"
                "EXPENSE" -> "-"
                else -> ""
            }
            parts.add(sign + Ui.idr(amount))
        }
        if (direction == "TRANSFER") {
            val meta = tx.optJSONObject("extractionMetadata")
            val fromName = Ui.optString(meta, "transferFromName")
            val toName = Ui.optString(meta, "transferToName")
            if (fromName.isNotBlank() && toName.isNotBlank()) parts.add("$fromName → $toName")
        } else {
            val acc = tx.optJSONObject("account")
            val accName = Ui.optString(acc, "name")
            if (accName.isNotBlank()) parts.add(accName)
        }
        val occurred = Ui.optString(tx, "occurredAt")
        if (occurred.isNotBlank()) parts.add(dateText(occurred))
        return parts.joinToString(" · ").ifBlank { "Perlu dikonfirmasi" }
    }

    private fun actionButton(
        host: MainActivity,
        iconRes: Int,
        bg: Int,
        tint: Int,
        description: String,
        onClick: () -> Unit,
    ): FrameLayout {
        val k = host.kit
        val button = FrameLayout(k.ctx)
        button.background = k.circleBg(bg, 38, rippleColor = 0x1F000000)
        button.addView(
            k.icon(iconRes, 18, tint),
            FrameLayout.LayoutParams(k.dp(18), k.dp(18), Gravity.CENTER),
        )
        button.contentDescription = description
        button.isClickable = true
        button.isFocusable = true
        button.setOnClickListener { onClick() }
        return button
    }

    /** Compact review row with quick check (post now) and cross (open correction sheet). */
    fun compactCard(
        host: MainActivity,
        tx: JSONObject,
        accounts: List<Pair<String, String>>,
        categories: List<Triple<String, String, String>>,
    ): LinearLayout {
        val k = host.kit
        val dir = direction(tx)
        val desc = Ui.optString(tx, "description")
        val card = k.card(18f, k.WHITE, 12, 12, k.LINE)
        val row = k.row(Gravity.CENTER_VERTICAL)
        val iconRes = when (dir) {
            "TRANSFER" -> R.drawable.ic_swap
            "INCOME" -> R.drawable.ic_arrow_dn
            else -> R.drawable.ic_arrow_up
        }
        val tileBg = when (dir) {
            "INCOME" -> k.TILE_TEAL
            "TRANSFER" -> k.TILE_BLUE
            else -> k.TILE_AMBER
        }
        val tint = when (dir) {
            "INCOME" -> k.PRIMARY
            "TRANSFER" -> k.BLUE
            else -> k.WARN_DARK
        }
        row.addView(k.iconTile(iconRes, tileBg, tint, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 10))
        val col = k.column()
        col.addView(k.text(heading(dir, desc), 13.5f, k.INK, "bold", maxLines = 1))
        col.addView(k.text(compactSubtitle(tx, dir), 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(col, k.lp(0, WRAP, 1f, mr = 8))

        var busy = false
        lateinit var checkBtn: FrameLayout
        checkBtn = actionButton(host, R.drawable.ic_check, k.SOFT, k.PRIMARY, "Konfirmasi transaksi") {
            if (busy) return@actionButton
            busy = true
            checkBtnAlpha(checkBtn, 0.45f)
            quickConfirm(
                host = host,
                tx = tx,
                accounts = accounts,
                categories = categories,
                onNeedsEditor = {
                    busy = false
                    checkBtnAlpha(checkBtn, 1f)
                    openEditor(host, tx, accounts, categories)
                },
                onFinished = {
                    busy = false
                    checkBtnAlpha(checkBtn, 1f)
                },
            )
        }
        val crossBtn = actionButton(host, R.drawable.ic_close, k.TILE_NEUTRAL, k.INK, "Perbaiki transaksi") {
            if (busy) return@actionButton
            openEditor(host, tx, accounts, categories)
        }
        row.addView(checkBtn, k.lp(k.dp(38), k.dp(38), mr = 4))
        row.addView(crossBtn, k.lp(k.dp(38), k.dp(38)))
        card.addView(row, MATCH, WRAP)
        card.isClickable = true
        card.setOnClickListener {
            if (!busy) openEditor(host, tx, accounts, categories)
        }
        return card
    }

    private fun checkBtnAlpha(button: View, alpha: Float) {
        button.alpha = alpha
        button.isEnabled = alpha > 0.9f
    }

    private fun transferAccounts(tx: JSONObject, accounts: List<Pair<String, String>>): Pair<String, String>? {
        val meta = tx.optJSONObject("extractionMetadata") ?: return null
        val from = Ui.optString(meta, "transferFromAccountId").ifBlank { Ui.optString(meta, "fromAccountId") }
        val to = Ui.optString(meta, "transferToAccountId").ifBlank { Ui.optString(meta, "toAccountId") }
        if (from.isBlank() || to.isBlank() || from == to) return null
        if (accounts.none { it.first == from } || accounts.none { it.first == to }) return null
        return from to to
    }

    /** Quick confirm uses the predicted/existing category; backend returns CATEGORY_REQUIRED if absent. */
    fun quickConfirm(
        host: MainActivity,
        tx: JSONObject,
        accounts: List<Pair<String, String>>,
        categories: List<Triple<String, String, String>>,
        onNeedsEditor: () -> Unit,
        onFinished: () -> Unit,
    ) {
        val k = host.kit
        val id = Ui.optString(tx, "id")
        if (id.isBlank()) {
            k.toast("Transaksi tidak valid.")
            onFinished()
            return
        }
        val dir = direction(tx)
        if (dir == "TRANSFER") {
            val pair = transferAccounts(tx, accounts)
            if (pair == null) {
                onNeedsEditor()
                return
            }
            val amount = tx.optLong("amountMinor", 0L)
            if (amount <= 0L) {
                onNeedsEditor()
                return
            }
            val occurredAt = Ui.optString(tx, "occurredAt").ifBlank { Ui.nowIso() }
            val description = Ui.optString(tx, "description").ifBlank { "Transfer" }
            val notes = Ui.optString(tx, "notes")
            Ui.background {
                val body = JSONObject()
                    .put("fromAccountId", pair.first)
                    .put("toAccountId", pair.second)
                    .put("amountMinor", amount)
                    .put("occurredAt", occurredAt)
                    .put("description", description)
                    .put("notes", notes)
                    .put("adminFeeMinor", tx.optLong("adminFeeMinor", 0L))
                val res = host.api.request(
                    "POST",
                    "/transactions/$id/confirm-transfer",
                    body,
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    onFinished()
                    if (res.ok) {
                        k.toast("Transfer berhasil dikonfirmasi.")
                        host.notifyDataChanged()
                    } else {
                        k.toast("Gagal mengonfirmasi transfer: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
            return
        }
        if (accounts.isEmpty()) {
            onNeedsEditor()
            return
        }
        val type = if (dir == "INCOME") "INCOME" else "EXPENSE"
        val accountId = Ui.optString(tx, "accountId").ifBlank { Ui.optString(tx.optJSONObject("account"), "id") }
        val categoryId = Ui.optString(tx, "categoryId")
            .takeIf { cid -> cid.isNotBlank() && (categories.isEmpty() || categories.any { it.first == cid && it.third == type }) }
        Ui.background {
            val body = JSONObject().put("type", type)
            if (accountId.isNotBlank()) body.put("accountId", accountId)
            if (!categoryId.isNullOrBlank()) body.put("categoryId", categoryId)
            val res = host.api.request(
                "POST",
                "/transactions/$id/confirm",
                body,
                idempotencyKey = ApiClient.newIdempotencyKey(),
            )
            Ui.post {
                onFinished()
                if (res.ok) {
                    k.toast("Transaksi berhasil dikonfirmasi.")
                    host.notifyDataChanged()
                } else if (errorCode(res) == "CATEGORY_REQUIRED") {
                    k.toast("Pilih kategori terlebih dahulu.")
                    onNeedsEditor()
                } else {
                    k.toast("Gagal mengonfirmasi: " + res.errorSummary().lineSequence().first())
                }
            }
        }
    }

    /** Bottom-sheet editor for nominal, type, category, account(s), description/notes and date. */
    fun openEditor(
        host: MainActivity,
        tx: JSONObject,
        accounts: List<Pair<String, String>>,
        categories: List<Triple<String, String, String>>,
    ) {
        val k = host.kit
        val id = Ui.optString(tx, "id")
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(24))

        val originalDir = direction(tx)
        var direction = originalDir
        var amountValue = tx.optLong("amountMinor", 0L)
        val originalOccurred = Ui.optString(tx, "occurredAt").ifBlank { Ui.nowIso() }
        val originalZoned = try {
            Instant.parse(originalOccurred).atZone(ZoneId.systemDefault())
        } catch (_: Exception) {
            null
        }
        val originalDate = originalZoned?.toLocalDate() ?: Ui.parseDate(originalOccurred) ?: LocalDate.now()
        val originalTime = originalZoned?.toLocalTime()?.withNano(0) ?: java.time.LocalTime.now().withNano(0)
        val originalAccountId = Ui.optString(tx, "accountId").ifBlank { Ui.optString(tx.optJSONObject("account"), "id") }
        val metaTransfer = transferAccounts(tx, accounts)
        var accountId: String? = originalAccountId.takeIf { a -> accounts.any { it.first == a } } ?: accounts.firstOrNull()?.first
        var fromId: String? = if (originalDir == "TRANSFER" && metaTransfer != null) metaTransfer.first else accountId
        var toId: String? = if (originalDir == "TRANSFER" && metaTransfer != null) metaTransfer.second
            else accounts.firstOrNull { it.first != fromId }?.first ?: accounts.firstOrNull()?.first
        var categoryId: String? = Ui.optString(tx, "categoryId").takeIf { it.isNotBlank() }
        var adminFeeValue = tx.optLong("adminFeeMinor", 0L)

        // Header
        val head = k.row(Gravity.CENTER_VERTICAL)
        val titleCol = k.column()
        titleCol.addView(k.text("Perbaiki transaksi", 22f, k.INK, "bold"), MATCH, WRAP)
        titleCol.addView(
            k.text("Sesuaikan detail sebelum dicatat.", 12.5f, k.MUTED),
            k.lp(MATCH, WRAP, mt = 3),
        )
        head.addView(titleCol, k.lp(0, WRAP, 1f, mr = 8))
        val draftPill = k.text("Draf", 11f, k.PRIMARY, "semi")
        draftPill.setPadding(k.dp(10), k.dp(5), k.dp(10), k.dp(5))
        draftPill.background = k.shape(k.SOFT, 9f)
        head.addView(draftPill)
        content.addView(head, k.lp(MATCH, WRAP, mb = 14))

        // Nominal
        content.addView(k.fieldLabel("Nominal"), k.lp(MATCH, WRAP, mb = 6))
        val amountBox = k.groupedAmountField(amountValue, onText = { amountValue = it })
        content.addView(amountBox.root, k.lp(MATCH, WRAP, mb = 12))

        // Direction segmented
        content.addView(k.fieldLabel("Jenis transaksi"), k.lp(MATCH, WRAP, mb = 6))
        val segWrap = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
        val dirOpts = listOf("INCOME" to "Pemasukan", "EXPENSE" to "Pengeluaran", "TRANSFER" to "Transfer")
        val segViews = ArrayList<Pair<String, TextView>>()
        fun styleSegments() {
            segViews.forEach { (code, tv) ->
                val selected = code == direction
                tv.background = k.rect(if (selected) k.PRIMARY else Color.TRANSPARENT, 10f, ripple = true)
                tv.setTextColor(if (selected) k.WHITE else k.INK)
                tv.typeface = k.font(if (selected) "bold" else "semi")
            }
        }
        fun categoriesFor(dir: String): List<Triple<String, String, String>> = categories.filter { it.third == dir }
        fun validCategory(dir: String): String? {
            val current = categoryId ?: return null
            return current.takeIf { cid -> categoriesFor(dir).any { it.first == cid } }
        }

        val categoryHolder = k.column()
        val accountHolder = k.column()
        val feeHolder = k.column()
        fun renderFee() {
            feeHolder.removeAllViews()
            if (direction != "TRANSFER") return
            feeHolder.addView(k.fieldLabel("Biaya admin", trailing = "Opsional"), k.lp(MATCH, WRAP, mb = 6))
            val box = k.groupedAmountField(adminFeeValue, onText = { adminFeeValue = it })
            feeHolder.addView(box.root, k.lp(MATCH, WRAP, mb = 4))
            feeHolder.addView(
                k.text("Biaya admin mengurangi saldo akun asal dan tidak menambah saldo tujuan.", 11.5f, k.MUTED, lineMult = 1.3f),
                k.lp(MATCH, WRAP, mb = 10),
            )
        }
        fun renderCategory() {
            categoryHolder.removeAllViews()
            categoryHolder.addView(k.fieldLabel("Kategori (wajib)"), k.lp(MATCH, WRAP, mb = 6))
            if (direction == "TRANSFER") {
                val info = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 14, 0, 14f)
                info.background = k.shape(k.WHITE, 14f, k.LINE, 1f)
                info.minimumHeight = k.dp(50)
                info.addView(k.text("Transfer antar akun", 13.5f, k.INK, "regular", maxLines = 1), 0, WRAP, 1f)
                info.addView(k.icon(R.drawable.ic_swap, 18, k.PRIMARY))
                categoryHolder.addView(info, MATCH, WRAP)
                return
            }
            val opts = categoriesFor(direction).map { it.first to it.second }
            val picker = k.picker("Pilih kategori (wajib)", "Kategori")
            picker.valueView.textSize = 13.5f
            picker.setOptions(opts, selectFirst = false)
            val valid = validCategory(direction)
            categoryId = valid
            if (valid != null) {
                opts.firstOrNull { it.first == valid }?.let { picker.select(valid, it.second) }
            } else {
                picker.select(null, null)
            }
            picker.onPick = { key, _ -> categoryId = key }
            categoryHolder.addView(picker.root, MATCH, WRAP)
        }
        fun renderAccounts() {
            accountHolder.removeAllViews()
            val accOpts = accounts.map { it.first to it.second }
            if (direction == "TRANSFER") {
                if (accOpts.isEmpty()) {
                    accountHolder.addView(k.text("Belum ada akun tersedia.", 12.5f, k.MUTED), MATCH, WRAP)
                    return
                }
                fromId = fromId?.takeIf { f -> accOpts.any { it.first == f } } ?: accOpts.first().first
                if (toId == null || toId == fromId || accOpts.none { it.first == toId }) {
                    toId = accOpts.firstOrNull { it.first != fromId }?.first ?: accOpts.firstOrNull()?.first
                }
                accountHolder.addView(k.fieldLabel("Akun asal"), k.lp(MATCH, WRAP, mb = 6))
                val fromPicker = k.picker("Pilih akun asal", "Akun asal")
                fromPicker.valueView.textSize = 13.5f
                fromPicker.setOptions(accOpts, selectFirst = false)
                fromPicker.select(fromId, accOpts.firstOrNull { it.first == fromId }?.second)
                fromPicker.onPick = { key, _ ->
                    fromId = key
                    if (toId == fromId) toId = accOpts.firstOrNull { it.first != fromId }?.first
                }
                accountHolder.addView(fromPicker.root, k.lp(MATCH, WRAP, mb = 10))
                accountHolder.addView(k.fieldLabel("Akun tujuan"), k.lp(MATCH, WRAP, mb = 6))
                val toPicker = k.picker("Pilih akun tujuan", "Akun tujuan")
                toPicker.valueView.textSize = 13.5f
                toPicker.setOptions(accOpts, selectFirst = false)
                toPicker.select(toId, accOpts.firstOrNull { it.first == toId }?.second)
                toPicker.onPick = { key, _ -> toId = key }
                accountHolder.addView(toPicker.root, MATCH, WRAP)
            } else {
                accountHolder.addView(k.fieldLabel("Akun"), k.lp(MATCH, WRAP, mb = 6))
                val picker = k.picker("Pilih akun", "Akun")
                picker.valueView.textSize = 13.5f
                picker.setOptions(accOpts, selectFirst = false)
                accountId = accountId?.takeIf { a -> accOpts.any { it.first == a } } ?: accOpts.firstOrNull()?.first
                accountId?.let { selected -> accOpts.firstOrNull { it.first == selected }?.let { picker.select(it.first, it.second) } }
                picker.onPick = { key, _ -> accountId = key }
                accountHolder.addView(picker.root, MATCH, WRAP)
            }
        }

        dirOpts.forEach { (code, label) ->
            val tv = k.autoSize(k.text(label, 12.5f, k.INK, "semi", Gravity.CENTER, maxLines = 1), 9, 12)
            tv.gravity = Gravity.CENTER
            tv.maxLines = 1
            segWrap.addView(tv, k.lp(0, k.dp(40), 1f))
            segViews.add(code to tv)
            tv.setOnClickListener {
                if (direction != code) {
                    direction = code
                    // A predicted category from another type must not carry over.
                    if (direction == "TRANSFER" || validCategory(direction) == null) categoryId = null
                    styleSegments()
                    renderCategory()
                    renderAccounts()
                    renderFee()
                }
            }
        }
        content.addView(segWrap, k.lp(MATCH, WRAP, mb = 12))

        content.addView(categoryHolder, k.lp(MATCH, WRAP, mb = 12))
        content.addView(accountHolder, k.lp(MATCH, WRAP, mb = 12))
        content.addView(feeHolder, k.lp(MATCH, WRAP))

        // Date & time
        val dateField = k.dateField(originalDate)
        val timeField = k.timeField(originalTime)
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

        // Description & notes
        content.addView(k.fieldLabel("Nama transaksi"), k.lp(MATCH, WRAP, mb = 6))
        val nameField = k.field("Nama transaksi", Ui.optString(tx, "description"))
        content.addView(nameField.root, k.lp(MATCH, WRAP, mb = 10))
        content.addView(k.fieldLabel("Catatan (opsional)"), k.lp(MATCH, WRAP, mb = 6))
        val notesField = k.field("Tambahkan catatan", Ui.optString(tx, "notes"))
        content.addView(notesField.root, k.lp(MATCH, WRAP, mb = 14))

        val saveBtn = k.btnPrimary(if (direction == "TRANSFER") "Simpan transfer" else "Konfirmasi transaksi")
        content.addView(saveBtn, k.lp(MATCH, WRAP))
        val dismissLink = k.text("Abaikan transaksi", 12f, k.MUTED, "semi", Gravity.CENTER)
        dismissLink.gravity = Gravity.CENTER
        dismissLink.setPadding(k.dp(8), k.dp(12), k.dp(8), k.dp(4))
        dismissLink.isClickable = true
        content.addView(dismissLink, k.lp(MATCH, WRAP, mt = 4))

        styleSegments()
        renderCategory()
        renderAccounts()
        renderFee()

        var saving = false
        fun setSaving(on: Boolean) {
            saving = on
            saveBtn.isEnabled = !on
            saveBtn.alpha = if (on) 0.6f else 1f
        }

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val amt = amountValue
            if (amt <= 0L) {
                k.toast("Masukkan nominal terlebih dahulu.")
                return@setOnClickListener
            }
            val fallbackName = when (direction) {
                "TRANSFER" -> "Transfer"
                "INCOME" -> "Pemasukan"
                else -> "Pengeluaran"
            }
            val name = nameField.text.ifBlank { fallbackName }
            val notes = notesField.text
            val occurredAt = if (dateField.date == originalDate && timeField.time == originalTime) {
                originalOccurred
            } else {
                Ui.isoForDateTime(dateField.date, timeField.time)
            }
            if (direction == "TRANSFER") {
                val from = fromId
                val to = toId
                if (from.isNullOrBlank() || to.isNullOrBlank()) {
                    k.toast("Pilih akun asal dan tujuan.")
                    return@setOnClickListener
                }
                if (from == to) {
                    k.toast("Akun asal dan tujuan tidak boleh sama.")
                    return@setOnClickListener
                }
                setSaving(true)
                Ui.background {
                    val body = JSONObject()
                        .put("fromAccountId", from)
                        .put("toAccountId", to)
                        .put("amountMinor", amt)
                        .put("occurredAt", occurredAt)
                        .put("description", name)
                        .put("notes", notes)
                        .put("adminFeeMinor", adminFeeValue)
                    val res = host.api.request(
                        "POST",
                        "/transactions/$id/confirm-transfer",
                        body,
                        idempotencyKey = ApiClient.newIdempotencyKey(),
                    )
                    Ui.post {
                        if (sheet.dialog.isShowing) setSaving(false)
                        if (res.ok) {
                            if (sheet.dialog.isShowing) sheet.dismiss()
                            k.toast("Transfer berhasil dikonfirmasi.")
                            host.notifyDataChanged()
                        } else if (sheet.dialog.isShowing) {
                            k.toast("Gagal menyimpan transfer: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            } else {
                val acc = accountId
                if (acc.isNullOrBlank()) {
                    k.toast("Pilih akun terlebih dahulu.")
                    return@setOnClickListener
                }
                val cat = validCategory(direction)
                categoryId = cat
                if (cat.isNullOrBlank()) {
                    k.toast("Pilih kategori terlebih dahulu.")
                    return@setOnClickListener
                }
                setSaving(true)
                Ui.background {
                    val body = JSONObject()
                        .put("type", direction)
                        .put("accountId", acc)
                        .put("amountMinor", amt)
                        .put("occurredAt", occurredAt)
                        .put("description", name)
                        .put("notes", notes)
                        .put("categoryId", cat)
                    val res = host.api.request(
                        "POST",
                        "/transactions/$id/confirm",
                        body,
                        idempotencyKey = ApiClient.newIdempotencyKey(),
                    )
                    Ui.post {
                        if (sheet.dialog.isShowing) setSaving(false)
                        if (res.ok) {
                            if (sheet.dialog.isShowing) sheet.dismiss()
                            k.toast("Transaksi berhasil dikonfirmasi.")
                            host.notifyDataChanged()
                        } else if (sheet.dialog.isShowing) {
                            val message = when (errorCode(res)) {
                                "CATEGORY_REQUIRED" -> "Pilih kategori terlebih dahulu."
                                else -> "Gagal mengonfirmasi: " + res.errorSummary().lineSequence().first()
                            }
                            k.toast(message)
                        }
                    }
                }
            }
        }

        dismissLink.setOnClickListener {
            if (saving) return@setOnClickListener
            k.confirm("Abaikan transaksi?", "Draf ini akan dihapus dari daftar Perlu Ditinjau tanpa dicatat.", "Abaikan") {
                setSaving(true)
                Ui.background {
                    val res = host.api.request("POST", "/transactions/$id/dismiss")
                    Ui.post {
                        if (sheet.dialog.isShowing) setSaving(false)
                        if (res.ok) {
                            if (sheet.dialog.isShowing) sheet.dismiss()
                            k.toast("Transaksi diabaikan.")
                            host.notifyDataChanged()
                        } else if (sheet.dialog.isShowing) {
                            k.toast("Gagal mengabaikan: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            }
        }

        sheet.show()
    }
}
