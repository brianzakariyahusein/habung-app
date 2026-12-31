package id.habung.app.ui.pages.activity

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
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
import id.habung.app.ui.pages.finance.RoutineFormPage
import id.habung.app.ui.pages.finance.RoutineReminderPage
import id.habung.app.ui.sheets.ActivityFilter
import id.habung.app.ui.sheets.FilterSheet
import id.habung.app.ui.sheets.TransactionSheets
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Aktivitas: Transaksi history (grouped by day) and Pembayaran rutin tabs. */
class ActivityFragment : BasePageFragment() {
    private var mode = "transactions"
    private var initialApplied = false
    private var filter = ActivityFilter()
    private var accounts: List<Pair<String, String>> = emptyList()
    private var accountsLoaded = false
    private var requestSerial = 0

    // "Perlu Ditinjau" (auto-detected draft review) state.
    private var reviewExpandedId: String? = null
    private var reviewItems: JSONArray = JSONArray()
    private var reviewAccounts: List<Pair<String, String>> = emptyList()
    private var reviewCategories: List<Triple<String, String, String>> = emptyList()
    private var reviewBody: LinearLayout? = null
    private var reviewSerial = 0

    override fun chrome(): Chrome = Chrome.MAIN
    override fun navTab(): String = "activity"
    override fun buildView(root: android.widget.FrameLayout) {}

    override fun reload() {
        if (!initialApplied) {
            initialApplied = true
            mode = host.activityInitialTab
            // Coming from "Detail akun" -> Aktivitas: start with the account filter applied.
            host.consumePendingActivityAccount()?.let { (id, name) ->
                mode = "transactions"
                filter = ActivityFilter(accountId = id, accountName = name)
            }
        }
        when (mode) {
            "routines" -> loadRoutines()
            "review" -> loadReview()
            else -> loadTransactions()
        }
    }

    // ---------------- shared bits ----------------
    private fun tabChip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tv = k.text(label, 13f, if (selected) k.WHITE else k.PRIMARY, "semi", Gravity.CENTER, maxLines = 1)
        tv.gravity = Gravity.CENTER
        tv.minHeight = k.dp(38)
        tv.setPadding(k.dp(16), k.dp(8), k.dp(16), k.dp(8))
        tv.background = k.rect(if (selected) k.PRIMARY else k.WHITE, 12f, if (selected) null else 0xFFCFE0D6.toInt(), 1f, ripple = true)
        tv.isClickable = true
        tv.setOnClickListener { onClick() }
        return tv
    }

    /** Tab pills for Aktivitas; shrink to equal-width auto-sized chips when the row would overflow. */
    private fun chipRow(): View {
        val r = k.row()
        val chips = ArrayList<TextView>()
        fun addChip(label: String, selected: Boolean, onClick: () -> Unit) {
            val tv = tabChip(label, selected, onClick)
            chips.add(tv)
            r.addView(tv, k.lp(WRAP, WRAP))
        }
        addChip("Transaksi", mode == "transactions") {
            if (mode != "transactions") {
                mode = "transactions"
                reload()
            }
        }
        val routinesActive = mode == "routines"
        addChip("Langganan", routinesActive) {
            if (mode != "routines") {
                mode = "routines"
                reload()
            }
        }
        addChip("Perlu Ditinjau", mode == "review") {
            if (mode != "review") {
                mode = "review"
                reload()
            }
        }
        // Natural width check: if the chips do not fit on one line, share the width equally and
        // auto-size the labels so every tab stays visible on narrow phones / large font scales.
        val natural = chips.sumOf { tv ->
            tv.paint.measureText(tv.text.toString()).toInt() + tv.paddingLeft + tv.paddingRight
        } + k.dp(8) * (chips.size - 1)
        val available = k.dp(k.screenWidthDp() - 32)
        if (natural > available) {
            chips.forEachIndexed { idx, tv ->
                tv.setPadding(k.dp(4), tv.paddingTop, k.dp(4), tv.paddingBottom)
                k.autoSize(tv, 8, 13)
                tv.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                    setMargins(0, 0, if (idx < chips.lastIndex) k.dp(6) else 0, 0)
                }
            }
        } else {
            chips.forEachIndexed { idx, tv ->
                (tv.layoutParams as LinearLayout.LayoutParams).rightMargin = if (idx < chips.lastIndex) k.dp(8) else 0
            }
        }
        return r
    }

    // ---------------- Transaksi tab ----------------
    private fun currentMonthDate(): LocalDate {
        val today = LocalDate.now()
        val month = filter.month ?: today.monthValue
        val year = filter.year ?: today.year
        return LocalDate.of(year, month, 1)
    }

    private fun loadTransactions() {
        val monthDate = currentMonthDate()
        val from = Ui.startOfDayIso(monthDate)
        val to = Ui.endOfMonthIso(monthDate)
        val query = LinkedHashMap<String, String>()
        query["limit"] = "100"
        query["status"] = "POSTED"
        query["from"] = from
        query["to"] = to
        filter.accountId?.let { query["accountId"] = it }
        filter.type?.let { query["type"] = it }

        // First load accounts once for the filter overlay.
        if (!accountsLoaded) {
            apiGet("/accounts", mapOf("limit" to "100")) { res ->
                accountsLoaded = true
                accounts = parseAccounts(res)
            }
        }

        val serial = ++requestSerial
        val (scroll, col) = bareScroll(150, 0)
        col.setPadding(0, 0, 0, 0)
        // Show the header immediately (title + chips) so switching is instant.
        col.addView(buildTransactionsHeader(), k.lp(MATCH, WRAP))
        val bodyHolder = k.column()
        bodyHolder.setPadding(k.dp(16), 0, k.dp(16), 0)
        bodyHolder.addView(k.skeletonCard(2), k.lp(MATCH, WRAP, mt = 14))
        bodyHolder.addView(k.skeletonCard(1), k.lp(MATCH, WRAP, mt = 10))
        col.addView(bodyHolder, k.lp(MATCH, WRAP))
        attachRoot(scroll)

        apiGet("/transactions", query) { res ->
            if (serial != requestSerial || mode != "transactions") return@apiGet
            bodyHolder.removeAllViews()
            if (!res.ok) {
                bodyHolder.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                return@apiGet
            }
            val items = try {
                res.jsonObject().optJSONArray("data") ?: JSONArray()
            } catch (_: Exception) {
                JSONArray()
            }
            // Drafts awaiting review are listed on the Perlu Ditinjau tab instead.
            val posted = JSONArray()
            for (i in 0 until items.length()) {
                val tx = items.optJSONObject(i) ?: continue
                if (Ui.optString(tx, "status").uppercase() == "PENDING_REVIEW") continue
                posted.put(tx)
            }
            renderTransactionsInto(bodyHolder, posted, monthDate)
        }
    }

    private fun buildTransactionsHeader(): LinearLayout {
        val wrap = k.column()
        wrap.setPadding(k.dp(16), k.dp(0), k.dp(16), 0)
        // title row with export
        val titleRow = k.row(Gravity.TOP)
        val titles = k.column()
        titles.addView(k.text("Aktivitas", 28f, k.INK, "bold"))
        titles.addView(k.text("Pantau arus uang dan pembayaran rutin.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))
        titleRow.addView(titles, k.lp(0, WRAP, 1f))

        val exportRow = k.row(Gravity.CENTER)
        exportRow.background = k.rect(k.WHITE, 14f, 0xFFCFE0D6.toInt(), 1f, ripple = true)
        exportRow.setPadding(k.dp(12), k.dp(9), k.dp(12), k.dp(9))
        exportRow.isClickable = true
        exportRow.addView(k.icon(R.drawable.ic_download, 16, k.INK), k.lp(k.dp(16), k.dp(16), mr = 6))
        exportRow.addView(k.text("Download", 12.5f, k.INK, "semi"))
        exportRow.setOnClickListener {
            k.toast("Menyiapkan file CSV transaksi…")
            host.exportCsvAndOpen { status ->
                if (status.contains("http", ignoreCase = true)) {
                    Ui.showMessage(host, "Unduhan CSV", status)
                } else if (status.isNotBlank()) {
                    k.toast(status)
                }
            }
        }
        titleRow.addView(exportRow, k.lp(WRAP, WRAP, ml = 8, mt = 4))
        wrap.addView(titleRow, MATCH, WRAP)
        wrap.addView(chipRow(), k.lp(MATCH, WRAP, mt = 14))
        return wrap
    }

    private fun renderTransactionsInto(bodyHolder: LinearLayout, items: JSONArray, monthDate: LocalDate) {
        // month + filter row
        val monthRow = k.row()
        monthRow.addView(
            k.text("${Ui.MONTHS_FULL[monthDate.monthValue - 1]} ${monthDate.year}", 18f, k.INK, "bold"),
            0, WRAP, 1f,
        )
        val filterRow = k.row()
        filterRow.addView(k.text("Filter", 13f, k.PRIMARY, "semi"), k.lp(WRAP, WRAP, mr = 4))
        filterRow.addView(k.icon(R.drawable.ic_filter, 16, k.PRIMARY), k.lp(k.dp(16), k.dp(16)))
        filterRow.setPadding(k.dp(6), k.dp(6), k.dp(2), k.dp(6))
        filterRow.isClickable = true
        filterRow.setOnClickListener {
            FilterSheet.show(
                host = host,
                current = filter.copy(month = filter.month ?: monthDate.monthValue, year = filter.year ?: monthDate.year),
                accounts = accounts,
                onApply = { applied ->
                    // Keep nulls when the user kept the default month/year.
                    val isDefaultDate = applied.month == monthDate.monthValue && applied.year == monthDate.year && filter.month == null && filter.year == null
                    filter = ActivityFilter(
                        month = if (isDefaultDate) null else applied.month,
                        year = if (isDefaultDate) null else applied.year,
                        accountId = applied.accountId,
                        accountName = applied.accountName,
                        type = applied.type,
                    )
                    reload()
                },
                onReset = {
                    filter = ActivityFilter()
                    reload()
                },
            )
        }
        monthRow.addView(filterRow)
        bodyHolder.addView(monthRow, k.lp(MATCH, WRAP, mt = 16))

        // totals row
        var expense = 0L
        var income = 0L
        val dates = HashMap<LocalDate, Int>()
        val groups = LinkedHashMap<LocalDate, ArrayList<JSONObject>>()
        for (i in 0 until items.length()) {
            val tx = items.optJSONObject(i) ?: continue
            val type = Ui.optString(tx, "type").uppercase()
            val amount = tx.optLong("amountMinor", 0L)
            if (type == "EXPENSE") expense += amount
            if (type == "INCOME") income += amount
            val date = txDate(Ui.optString(tx, "occurredAt"))
            groups.getOrPut(date) { ArrayList() }.add(tx)
        }
        val sortedDates = groups.keys.sortedDescending()
        val totals = k.row()
        val left = k.column()
        left.addView(k.text("Pengeluaran", 11f, k.MUTED))
        left.addView(k.autoSize(k.text("-${Ui.idr(expense)}", 13f, k.RED, "bold", maxLines = 1), 9, 13), k.lp(MATCH, WRAP, mt = 2))
        totals.addView(left, k.lp(0, WRAP, 1f))
        val div = View(k.ctx)
        div.setBackgroundColor(k.LINE)
        totals.addView(div, k.lp(1, k.dp(30), ml = 12, mr = 12))
        val right = k.column()
        right.addView(k.text("Pemasukan", 11f, k.MUTED))
        right.addView(k.autoSize(k.text("+${Ui.idr(income)}", 13f, k.GREEN, "bold", maxLines = 1), 9, 13), k.lp(MATCH, WRAP, mt = 2))
        totals.addView(right, k.lp(0, WRAP, 1f))
        bodyHolder.addView(totals, k.lp(MATCH, WRAP, mt = 8))
        val line = View(k.ctx)
        line.setBackgroundColor(k.LINE)
        bodyHolder.addView(line, k.lp(MATCH, 1, mt = 10))

        if (sortedDates.isEmpty()) {
            val empty = k.column()
            empty.gravity = Gravity.CENTER_HORIZONTAL
            empty.addView(emptyIllustration(R.drawable.ic_nav_activity, 104), k.lp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, mt = 28))
            empty.addView(k.text("Belum ada transaksi", 16f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 14))
            empty.addView(
                k.text(
                    if (filter.isActive) "Tidak ada transaksi yang cocok dengan filter ini."
                    else "Transaksi bulan ini akan muncul di sini setelah kamu mencatatnya.",
                    13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.35f,
                ),
                k.lp(MATCH, WRAP, mt = 6),
            )
            if (filter.isActive) {
                empty.addView(k.btnSoft("Reset filter", 44) { filter = ActivityFilter(); reload() }, k.lp(MATCH, WRAP, mt = 16))
            } else {
                empty.addView(k.btnPrimary("+ Catat transaksi", 46) { TransactionSheets.showChooser(host) }, k.lp(MATCH, WRAP, mt = 16))
            }
            bodyHolder.addView(empty, k.lp(MATCH, WRAP))
            return
        }

        val today = LocalDate.now()
        sortedDates.forEach { date ->
            val list = groups[date] ?: return@forEach
            val group = k.column()
            // header strip
            val header = k.row()
            header.background = k.topRounded(k.PRIMARY, 18f)
            header.setPadding(k.dp(16), k.dp(10), k.dp(16), k.dp(10))
            val dayLabel = when (date) {
                today -> "Hari ini"
                today.minusDays(1) -> "Kemarin"
                else -> dayName(date.dayOfWeek)
            }
            header.addView(k.text(dayLabel, 13.5f, k.WHITE, "bold"), 0, WRAP, 1f)
            header.addView(k.text(Ui.formatDate(date, "d MMM yyyy"), 11.5f, 0xFFC9E7D4.toInt(), "regular"))
            group.addView(header, MATCH, WRAP)
            // white body
            val body = k.column()
            body.background = k.bottomRounded(k.WHITE, 18f)
            body.setPadding(0, k.dp(4), 0, k.dp(4))
            list.forEachIndexed { idx, tx ->
                body.addView(activityRow(tx), MATCH, WRAP)
                if (idx != list.lastIndex) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    body.addView(d, k.lp(MATCH, 1, ml = 16, mr = 16))
                }
            }
            group.addView(body, MATCH, WRAP)
            bodyHolder.addView(group, k.lp(MATCH, WRAP, mt = 14))
        }
    }

    private fun activityRow(tx: JSONObject): LinearLayout {
        val type = tx.optString("type", "EXPENSE")
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val row = k.row()
        row.setPadding(k.dp(16), k.dp(12), k.dp(16), k.dp(12))
        row.addView(
            k.iconTile(TxFormat.icon(type, Ui.optString(cat, "icon")), 0xFFF2F6EF.toInt(), k.PRIMARY, 40, 12f, 20),
            k.lp(k.dp(40), k.dp(40), mr = 12),
        )
        val col = k.column()
        val title = Ui.optString(tx, "description").ifBlank { Ui.optString(cat, "name").orEmpty().ifBlank { "Transaksi" } }
        col.addView(k.text(title, 13.5f, k.INK, "bold", maxLines = 1))
        val sub = TxFormat.subtitle(type, Ui.optString(acc, "name"), Ui.optString(cat, "name")?.takeIf { it.isNotBlank() })
        col.addView(k.text(sub, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(col, k.lp(0, WRAP, 1f))
        row.addView(
            k.endAmount(TxFormat.amount(type, tx.optLong("amountMinor", 0L)), 13f, TxFormat.color(type, k)),
            k.lp(WRAP, WRAP, ml = 8),
        )
        row.isClickable = true
        row.setOnClickListener { host.open(TransactionDetailPage.newInstance(tx)) }
        return row
    }

    private fun txDate(iso: String): LocalDate {
        return try {
            Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
        } catch (_: Exception) {
            Ui.parseDate(iso) ?: LocalDate.now()
        }
    }

    private fun dayName(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Senin"
        DayOfWeek.TUESDAY -> "Selasa"
        DayOfWeek.WEDNESDAY -> "Rabu"
        DayOfWeek.THURSDAY -> "Kamis"
        DayOfWeek.FRIDAY -> "Jumat"
        DayOfWeek.SATURDAY -> "Sabtu"
        DayOfWeek.SUNDAY -> "Minggu"
    }

    private fun parseAccounts(res: id.habung.app.data.ApiResult): List<Pair<String, String>> {
        if (!res.ok) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        try {
            val root = res.body.trim()
            val arr = if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                out.add(Ui.optString(a, "id") to Ui.optString(a, "name"))
            }
        } catch (_: Exception) {
        }
        return out
    }

    // ---------------- Perlu Ditinjau tab ----------------
    private fun reviewHeading(direction: String, desc: String): String = when {
        direction == "TRANSFER" -> "Transfer terdeteksi"
        desc.isBlank() -> "Transaksi terdeteksi"
        desc.startsWith("Transaksi", ignoreCase = true) -> desc
        else -> "Transaksi $desc"
    }

    private fun reviewDateText(iso: String): String {
        return try {
            val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern("d MMM yyyy • HH.mm", Locale("id", "ID")).format(zoned)
        } catch (_: Exception) {
            Ui.formatDate(iso)
        }
    }

    private fun parseReviewCategories(res: id.habung.app.data.ApiResult): List<Triple<String, String, String>> {
        if (!res.ok) return emptyList()
        val out = ArrayList<Triple<String, String, String>>()
        try {
            val root = res.body.trim()
            val arr = if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                val cid = Ui.optString(c, "id")
                if (cid.isBlank()) continue
                val type = if (c.optString("type").uppercase() == "INCOME") "INCOME" else "EXPENSE"
                out.add(Triple(cid, Ui.optString(c, "name").ifBlank { "Kategori" }, type))
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun loadReview() {
        val serial = ++requestSerial
        val (scroll, col) = bareScroll(150, 16)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(16), 0, k.dp(16), 0)
        col.addView(k.text("Perlu Ditinjau", 28f, k.INK, "bold"))
        col.addView(k.text("Periksa transaksi yang terdeteksi otomatis.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))
        col.addView(chipRow(), k.lp(MATCH, WRAP, mt = 14))
        val bodyHolder = k.column()
        bodyHolder.addView(k.skeletonCard(2), k.lp(MATCH, WRAP, mt = 14))
        bodyHolder.addView(k.skeletonCard(1), k.lp(MATCH, WRAP, mt = 10))
        col.addView(bodyHolder, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)
        reviewBody = bodyHolder

        apiGet("/transactions", mapOf("status" to "PENDING_REVIEW", "limit" to "100")) { res ->
            if (serial != requestSerial || mode != "review") return@apiGet
            if (!res.ok) {
                bodyHolder.removeAllViews()
                bodyHolder.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP))
                return@apiGet
            }
            val items = try {
                res.jsonObject().optJSONArray("data") ?: JSONArray()
            } catch (_: Exception) {
                JSONArray()
            }
            apiGet("/accounts", mapOf("limit" to "100")) { accRes ->
                if (serial != requestSerial || mode != "review") return@apiGet
                val accs = parseAccounts(accRes)
                apiGet("/categories", emptyMap()) { catRes ->
                    if (serial != requestSerial || mode != "review") return@apiGet
                    reviewItems = items
                    reviewAccounts = accs
                    reviewCategories = parseReviewCategories(catRes)
                    val ids = (0 until items.length()).map { Ui.optString(items.optJSONObject(it), "id") }
                    if (reviewExpandedId == null || reviewExpandedId !in ids) reviewExpandedId = ids.firstOrNull()
                    renderReview(bodyHolder)
                }
            }
        }
    }

    private fun renderReview(body: LinearLayout) {
        body.removeAllViews()
        val items = reviewItems
        val count = items.length()

        // notice banner
        val banner = k.row(Gravity.CENTER_VERTICAL)
        banner.background = k.rect(k.SOFT, 18f)
        banner.setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12))
        banner.addView(k.iconTile(R.drawable.ic_bell, k.WHITE, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val bCol = k.column()
        bCol.addView(
            k.text(
                if (count > 0) "$count transaksi menunggu konfirmasi" else "Tidak ada transaksi menunggu konfirmasi",
                14f, k.INK, "bold",
            ),
        )
        bCol.addView(
            k.text(
                if (count > 0) "Cek dan lengkapi detail sebelum dicatat."
                else "Semua transaksi otomatis sudah ditinjau.",
                11.5f, k.MUTED,
            ),
            k.lp(MATCH, WRAP, mt = 2),
        )
        banner.addView(bCol, k.lp(0, WRAP, 1f))
        body.addView(banner, MATCH, WRAP)

        if (count == 0) {
            val empty = k.column()
            empty.gravity = Gravity.CENTER_HORIZONTAL
            empty.addView(emptyIllustration(R.drawable.ic_check, 96), k.lp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, mt = 28))
            empty.addView(k.text("Semua transaksi sudah ditinjau", 16f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 14))
            empty.addView(
                k.text(
                    "Transaksi yang terdeteksi otomatis dari notifikasi atau email akan muncul di sini untuk kamu konfirmasi.",
                    13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.35f,
                ),
                k.lp(MATCH, WRAP, mt = 6),
            )
            body.addView(empty, MATCH, WRAP)
            return
        }

        body.addView(k.label("PERLU DITINJAU", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 10))
        for (i in 0 until count) {
            val tx = items.optJSONObject(i) ?: continue
            val id = Ui.optString(tx, "id")
            val card = if (id == reviewExpandedId) reviewExpandedCard(tx) else reviewCollapsedCard(tx)
            body.addView(card, k.lp(MATCH, WRAP, mb = 12))
        }
    }

    private fun reviewCollapsedCard(tx: JSONObject): LinearLayout {
        val id = Ui.optString(tx, "id")
        val desc = Ui.optString(tx, "description")
        val meta = tx.optJSONObject("extractionMetadata")
        val dirHint = Ui.optString(meta, "directionHint").uppercase()
        val type = Ui.optString(tx, "type").uppercase()
        val direction = when {
            dirHint == "TRANSFER" || type.startsWith("TRANSFER") -> "TRANSFER"
            dirHint == "INCOME" || type == "INCOME" -> "INCOME"
            else -> "EXPENSE"
        }
        val amount = tx.optLong("amountMinor", 0L)
        val reason = Ui.optString(meta, "reason").uppercase()
        val subtitle = if (reason == "LOW_CONFIDENCE" || desc.isBlank() || amount <= 0L) {
            "Nama dan nominal belum jelas"
        } else {
            "Perlu dikonfirmasi sebelum dicatat"
        }
        val card = k.card(20f, k.WHITE, 14, 14, k.LINE)
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.addView(k.iconTile(R.drawable.ic_bell, k.SOFT, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val col = k.column()
        col.addView(k.text(reviewHeading(direction, desc), 14.5f, k.INK, "bold", maxLines = 1))
        col.addView(k.text(subtitle, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(col, k.lp(0, WRAP, 1f))
        row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
        card.addView(row, MATCH, WRAP)
        card.isClickable = true
        card.setOnClickListener {
            reviewExpandedId = id
            reviewBody?.let { if (alive) renderReview(it) }
        }
        return card
    }

    private fun reviewExpandedCard(tx: JSONObject): LinearLayout {
        val id = Ui.optString(tx, "id")
        val desc = Ui.optString(tx, "description")
        val type = Ui.optString(tx, "type").uppercase()
        val meta = tx.optJSONObject("extractionMetadata")
        val dirHint = Ui.optString(meta, "directionHint").uppercase()
        val originalAmount = tx.optLong("amountMinor", 0L)
        val occurredAt = Ui.optString(tx, "occurredAt").ifBlank { Ui.nowIso() }
        val txCategoryId = Ui.optString(tx, "categoryId")
        val txAccountId = Ui.optString(tx, "accountId")

        var direction = when {
            dirHint == "TRANSFER" || type.startsWith("TRANSFER") -> "TRANSFER"
            dirHint == "INCOME" || type == "INCOME" -> "INCOME"
            else -> "EXPENSE"
        }
        val accOpts = reviewAccounts.map { it.first to it.second }
        var fromId: String? = txAccountId.takeIf { c -> accOpts.any { it.first == c } } ?: accOpts.firstOrNull()?.first
        var toId: String? = accOpts.firstOrNull { it.first != fromId }?.first ?: accOpts.firstOrNull()?.first
        var categoryId: String? = txCategoryId.takeIf { it.isNotBlank() }
        var amountValue: Long = originalAmount
        // Keep the two-column layout from the design on regular phones, but stack fields on very
        // narrow screens or with large system fonts so inputs stay readable.
        val stackColumns = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f

        val card = k.card(20f, k.WHITE, 14, 14, k.LINE)

        val dynHolder = k.column()

        fun label(t: String) = k.text(t, 12.5f, k.INK, "bold")
        fun renderDynamic() {
            dynHolder.removeAllViews()

            // Row: Nominal | Kategori
            val colNom = k.column()
            colNom.addView(label("Nominal"))
            val amountBox = k.groupedAmountField(amountValue, onText = { amountValue = it })
            colNom.addView(amountBox.root, k.lp(MATCH, WRAP, mt = 6))
            val colCat = k.column()
            colCat.addView(label("Kategori"))
            if (direction == "TRANSFER") {
                val catStatic = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 16, 0, 14f)
                catStatic.background = k.shape(k.WHITE, 14f, k.LINE, 1f)
                catStatic.minimumHeight = k.dp(50)
                catStatic.addView(k.text("Transfer antar akun", 13f, k.INK, "regular", maxLines = 1), 0, WRAP, 1f)
                catStatic.addView(k.icon(R.drawable.ic_chevron_down, 18, k.PRIMARY), k.lp(k.dp(18), k.dp(18)))
                colCat.addView(catStatic, k.lp(MATCH, WRAP, mt = 6))
            } else {
                val opts = reviewCategories.filter { it.third == direction }.map { it.first to Icons.categoryShort(it.second) }
                val picker = k.picker("Pilih kategori", "Kategori")
                picker.valueView.textSize = 13f
                picker.setOptions(opts, selectFirst = false)
                val valid = categoryId?.takeIf { key -> opts.any { it.first == key } }
                if (valid != null) picker.select(valid, opts.first { it.first == valid }.second)
                else {
                    val first = opts.firstOrNull()
                    if (first != null) picker.select(first.first, first.second)
                }
                categoryId = picker.selectedKey
                picker.onPick = { key, _ -> categoryId = key }
                colCat.addView(picker.root, k.lp(MATCH, WRAP, mt = 6))
            }
            if (stackColumns) {
                dynHolder.addView(colNom, k.lp(MATCH, WRAP, mt = 12))
                dynHolder.addView(colCat, k.lp(MATCH, WRAP, mt = 12))
            } else {
                val row1 = k.row(Gravity.TOP)
                row1.addView(colNom, k.lp(0, WRAP, 1f, mr = 5))
                row1.addView(colCat, k.lp(0, WRAP, 1f, ml = 5))
                dynHolder.addView(row1, k.lp(MATCH, WRAP, mt = 12))
            }

            // Row: Asal | Tujuan (Transfer) or Akun (Pemasukan/Pengeluaran)
            if (direction == "TRANSFER") {
                val colFrom = k.column()
                colFrom.addView(label("Asal (bank/e-wallet)"))
                val fromPicker = k.picker("Pilih akun", "Asal (bank/e-wallet)")
                fromPicker.valueView.textSize = 13f
                fromPicker.setOptions(accOpts, selectFirst = false)
                fromPicker.select(fromId, accOpts.firstOrNull { it.first == fromId }?.second)
                fromId = fromPicker.selectedKey
                fromPicker.onPick = { key, _ -> fromId = key }
                colFrom.addView(fromPicker.root, k.lp(MATCH, WRAP, mt = 6))

                val colTo = k.column()
                colTo.addView(label("Tujuan (bank/e-wallet)"))
                val toPicker = k.picker("Pilih tujuan", "Tujuan (bank/e-wallet)")
                toPicker.valueView.textSize = 13f
                toPicker.setOptions(accOpts, selectFirst = false)
                var initialTo = toId?.takeIf { c -> accOpts.any { it.first == c } && c != fromId }
                if (initialTo == null) initialTo = accOpts.firstOrNull { it.first != fromId }?.first
                toId = initialTo
                toPicker.select(initialTo, accOpts.firstOrNull { it.first == initialTo }?.second)
                toPicker.onPick = { key, _ -> toId = key }
                colTo.addView(toPicker.root, k.lp(MATCH, WRAP, mt = 6))

                if (stackColumns) {
                    dynHolder.addView(colFrom, k.lp(MATCH, WRAP, mt = 12))
                    dynHolder.addView(colTo, k.lp(MATCH, WRAP, mt = 12))
                } else {
                    val row2 = k.row(Gravity.TOP)
                    row2.addView(colFrom, k.lp(0, WRAP, 1f, mr = 5))
                    row2.addView(colTo, k.lp(0, WRAP, 1f, ml = 5))
                    dynHolder.addView(row2, k.lp(MATCH, WRAP, mt = 12))
                }
            } else {
                val colAcc = k.column()
                colAcc.addView(label("Akun (bank/e-wallet)"))
                val accPicker = k.picker("Pilih akun", "Akun (bank/e-wallet)")
                accPicker.valueView.textSize = 13f
                accPicker.setOptions(accOpts, selectFirst = false)
                accPicker.select(fromId, accOpts.firstOrNull { it.first == fromId }?.second)
                fromId = accPicker.selectedKey
                accPicker.onPick = { key, _ -> fromId = key }
                colAcc.addView(accPicker.root, k.lp(MATCH, WRAP, mt = 6))
                dynHolder.addView(colAcc, k.lp(MATCH, WRAP, mt = 12))
            }
        }


        // header: icon tile, title + date, "Draf" pill
        val header = k.row(Gravity.CENTER_VERTICAL)
        header.addView(k.iconTile(R.drawable.ic_wallet, k.SOFT, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val headCol = k.column()
        val titleView = k.text(reviewHeading(direction, desc), 15f, k.INK, "bold", maxLines = 1)
        headCol.addView(titleView, MATCH, WRAP)
        headCol.addView(k.text(reviewDateText(occurredAt), 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 2))
        header.addView(headCol, k.lp(0, WRAP, 1f))
        val draftPill = k.text("Draf", 11f, k.PRIMARY, "semi")
        draftPill.setPadding(k.dp(10), k.dp(5), k.dp(10), k.dp(5))
        draftPill.background = k.shape(k.SOFT, 9f)
        header.addView(draftPill, k.lp(WRAP, WRAP, ml = 8))
        card.addView(header, MATCH, WRAP)

        // Nama transaksi
        card.addView(k.text("Nama transaksi", 12.5f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        val nameField = k.field("Nama transaksi", desc)
        card.addView(nameField.root, MATCH, WRAP)

        // Arah transaksi (segmented)
        card.addView(k.text("Arah transaksi", 12.5f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 12, mb = 6))
        val segWrap = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
        val dirOpts = listOf("INCOME" to "Pemasukan", "EXPENSE" to "Pengeluaran", "TRANSFER" to "Transfer")
        val segViews = ArrayList<Pair<String, TextView>>()
        fun styleSegments() {
            segViews.forEach { (code, tv) ->
                val sel = code == direction
                tv.background = k.rect(if (sel) k.PRIMARY else Color.TRANSPARENT, 10f, ripple = true)
                tv.setTextColor(if (sel) k.WHITE else k.INK)
                tv.typeface = k.font(if (sel) "bold" else "semi")
            }
        }
        dirOpts.forEach { (code, text) ->
            val tv = k.autoSize(k.text(text, 12.5f, k.INK, "semi", Gravity.CENTER, maxLines = 1), 9, 12)
            tv.gravity = Gravity.CENTER
            segWrap.addView(tv, k.lp(0, k.dp(40), 1f))
            segViews.add(code to tv)
            tv.setOnClickListener {
                if (direction != code) {
                    direction = code
                    styleSegments()
                    titleView.text = reviewHeading(direction, desc)
                    renderDynamic()
                }
            }
        }
        card.addView(segWrap, MATCH, WRAP)

        card.addView(dynHolder, MATCH, WRAP)

        styleSegments()
        renderDynamic()

        val confirmBtn = k.btnPrimary("Konfirmasi transaksi", 48)
        card.addView(confirmBtn, k.lp(MATCH, WRAP, mt = 14))
        val dismissLink = k.text("Abaikan transaksi", 12f, k.MUTED, "semi", Gravity.CENTER)
        dismissLink.gravity = Gravity.CENTER
        dismissLink.setPadding(k.dp(8), k.dp(10), k.dp(8), k.dp(4))
        dismissLink.isClickable = true
        card.addView(dismissLink, k.lp(MATCH, WRAP, mt = 4))

        var saving = false
        confirmBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val fallbackName = when (direction) {
                "TRANSFER" -> "Transfer"
                "INCOME" -> "Pemasukan"
                else -> "Pengeluaran"
            }
            val name = nameField.text.ifBlank { fallbackName }
            val amt = amountValue
            if (amt <= 0L) {
                k.toast("Masukkan nominal terlebih dahulu.")
                return@setOnClickListener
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
                saving = true
                confirmBtn.isEnabled = false
                confirmBtn.alpha = 0.6f
                Ui.background {
                    val body = JSONObject()
                        .put("fromAccountId", from)
                        .put("toAccountId", to)
                        .put("amountMinor", amt)
                        .put("occurredAt", occurredAt)
                        .put("description", name)
                    val res = host.api.request("POST", "/transfers", body, idempotencyKey = ApiClient.newIdempotencyKey())
                    var dismissed = false
                    if (res.ok) {
                        val dismissRes = host.api.request("POST", "/transactions/$id/dismiss")
                        dismissed = dismissRes.ok
                    }
                    Ui.post {
                        if (!alive) return@post
                        saving = false
                        confirmBtn.isEnabled = true
                        confirmBtn.alpha = 1f
                        if (res.ok) {
                            k.toast(if (dismissed) "Transfer berhasil dikonfirmasi." else "Transfer berhasil dikonfirmasi. Draf lama belum tertutup.")
                            reviewExpandedId = null
                            host.notifyDataChanged()
                        } else {
                            k.toast("Gagal mengonfirmasi: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            } else {
                val acc = fromId
                if (acc.isNullOrBlank()) {
                    k.toast("Pilih akun terlebih dahulu.")
                    return@setOnClickListener
                }
                saving = true
                confirmBtn.isEnabled = false
                confirmBtn.alpha = 0.6f
                Ui.background {
                    val body = JSONObject()
                        .put("type", direction)
                        .put("accountId", acc)
                        .put("amountMinor", amt)
                        .put("occurredAt", occurredAt)
                        .put("description", name)
                    if (!categoryId.isNullOrBlank()) body.put("categoryId", categoryId)
                    val res = host.api.request("POST", "/transactions/$id/confirm", body, idempotencyKey = ApiClient.newIdempotencyKey())
                    Ui.post {
                        if (!alive) return@post
                        saving = false
                        confirmBtn.isEnabled = true
                        confirmBtn.alpha = 1f
                        if (res.ok) {
                            k.toast("Transaksi berhasil dikonfirmasi.")
                            reviewExpandedId = null
                            host.notifyDataChanged()
                        } else {
                            k.toast("Gagal mengonfirmasi: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            }
        }
        dismissLink.setOnClickListener {
            if (saving) return@setOnClickListener
            k.confirm("Abaikan transaksi?", "Draf ini akan dihapus dari daftar Perlu Ditinjau tanpa dicatat.", "Abaikan") {
                Ui.background {
                    val res = host.api.request("POST", "/transactions/$id/dismiss")
                    Ui.post {
                        if (!alive) return@post
                        if (res.ok) {
                            k.toast("Transaksi diabaikan.")
                            reviewExpandedId = null
                            host.notifyDataChanged()
                        } else {
                            k.toast("Gagal mengabaikan: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            }
        }
        return card
    }

    // ---------------- Pembayaran rutin tab ----------------
    private fun loadRoutines() {
        val serial = ++requestSerial
        val (scroll, col) = bareScroll(150, 16)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(16), 0, k.dp(16), 0)
        col.addView(k.text("Langganan", 28f, k.INK, "bold"))
        col.addView(k.text("Lihat tagihan berikutnya dalam satu tempat.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))
        col.addView(chipRow(), k.lp(MATCH, WRAP, mt = 14))
        val bodyHolder = k.column()
        bodyHolder.addView(k.skeletonCard(2), k.lp(MATCH, WRAP, mt = 14))
        bodyHolder.addView(k.skeletonCard(1), k.lp(MATCH, WRAP, mt = 10))
        col.addView(bodyHolder, k.lp(MATCH, WRAP))
        attachRoot(scroll)

        apiGet("/payment-routines/summary") { summaryRes ->
            if (serial != requestSerial || mode != "routines") return@apiGet
            if (!summaryRes.ok) {
                bodyHolder.removeAllViews()
                bodyHolder.addView(errorCard(apiError(summaryRes)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                return@apiGet
            }
            apiGet("/payment-routines/preferences") { prefRes ->
                if (serial != requestSerial || mode != "routines") return@apiGet
                bodyHolder.removeAllViews()
                renderRoutines(bodyHolder, summaryRes.jsonObject(), if (prefRes.ok) prefRes.jsonObject() else JSONObject())
            }
        }
    }

    private fun renderRoutines(col: LinearLayout, summary: JSONObject, prefs: JSONObject) {
        val enabled = summary.optBoolean("enabled", true)
        val estimate = summary.optLong("monthlyEstimateMinor", 0L)
        val activeCount = summary.optInt("activeCount", 0)
        val bills = summary.optJSONArray("nextBills") ?: JSONArray()

        // hero ("Estimasi per bulan"): wave-ribbon gradient card with a calendar glyph on the right.
        val hero = FrameLayout(k.ctx)
        hero.background = k.shape(0xFF003E30.toInt(), 22f)
        hero.clipToOutline = true
        val wave = WaveHeroView(k.ctx).apply {
            cornerRadiusDp = 22f
            startColor = 0xFF003E30.toInt()
            midColor = 0xFF017055.toInt()
            bandColor = 0xFF008064.toInt()
            rightStartColor = 0xFF047B5F.toInt()
            rightEndColor = 0xFF078568.toInt()
            leftTop = 0.70f
            leftBottom = 0.42f
            rightTop = 0.81f
            rightBottom = 0.58f
            baseEnd = 0.62f
        }
        hero.addView(wave, FrameLayout.LayoutParams(MATCH, MATCH))
        val heroCol = k.column()
        heroCol.setPadding(k.dp(18), k.dp(16), k.dp(72), k.dp(16))
        heroCol.minimumHeight = k.dp(112)
        heroCol.addView(k.text("ESTIMASI PER BULAN", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        heroCol.addView(k.autoSize(k.text(Ui.idr(estimate), 28f, k.WHITE, "bold", maxLines = 1), 14, 28), MATCH, WRAP, mt = 8)
        heroCol.addView(
            k.text(
                if (!enabled) "Pembayaran rutin sedang dinonaktifkan"
                else "$activeCount pembayaran rutin aktif",
                12f, k.LIME, "semi",
            ),
            k.lp(MATCH, WRAP, mt = 8),
        )
        hero.addView(heroCol, FrameLayout.LayoutParams(MATCH, WRAP))
        val cal = k.icon(R.drawable.ic_calendar, 46, 0x66D9F7E1.toInt())
        hero.addView(cal, FrameLayout.LayoutParams(k.dp(46), k.dp(46), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = k.dp(20) })
        col.addView(hero, k.lp(MATCH, WRAP, mt = 14))

        col.addView(k.spacer(18) as View)
        col.addView(k.label("PEMBAYARAN BERIKUTNYA", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mb = 10))
        if (bills.length() == 0) {
            val empty = k.card(18f, k.WHITE, 16, 18, k.LINE)
            empty.addView(k.text("Belum ada pembayaran rutin", 14f, k.INK, "bold"))
            empty.addView(
                k.text("Catat tagihan berulang seperti langganan atau cicilan agar jatuh temponya tidak terlewat.", 12f, k.MUTED, lineMult = 1.35f),
                k.lp(MATCH, WRAP, mt = 4),
            )
            col.addView(empty, k.lp(MATCH, WRAP))
        } else {
            for (i in 0 until bills.length()) {
                val bill = bills.optJSONObject(i) ?: continue
                val card = k.card(18f, k.WHITE, 16, 14, k.LINE)
                val top = k.row()
                val nameCol = k.column()
                nameCol.addView(k.text(Ui.optString(bill, "name").ifBlank { "Pembayaran" }, 15f, k.INK, "bold", maxLines = 1))
                nameCol.addView(
                    k.text(Icons.periodLabel(Ui.optString(bill, "periodType")), 12f, k.MUTED),
                    k.lp(WRAP, WRAP, mt = 3),
                )
                top.addView(nameCol, k.lp(0, WRAP, 1f))
                top.addView(k.endAmount(Ui.idr(bill.optLong("amountMinor", 0L)), 14.5f, k.INK), k.lp(WRAP, WRAP, ml = 8))
                card.addView(top, MATCH, WRAP)
                val bottom = k.row(Gravity.CENTER_VERTICAL)
                bottom.setPadding(0, k.dp(14), 0, 0)
                bottom.addView(k.icon(R.drawable.ic_clock, 14, k.MUTED), k.lp(k.dp(14), k.dp(14), mr = 6))
                bottom.addView(k.text("Tagihan berikutnya", 12.5f, k.MUTED), 0, WRAP, 1f)
                val dueDate = Ui.parseDate(Ui.optString(bill, "nextDueDate"))
                val dueText = if (dueDate != null) Ui.formatDate(dueDate, "d MMM yyyy") else "-"
                bottom.addView(k.icon(R.drawable.ic_calendar, 14, k.INK), k.lp(k.dp(14), k.dp(14), mr = 6))
                bottom.addView(k.text(dueText, 12.5f, k.INK, "bold"))
                card.addView(bottom, MATCH, WRAP)
                if (bill.optBoolean("dueSoon", false)) {
                    val chip = k.text("Segera jatuh tempo", 10.5f, k.WARN_DARK, "semi")
                    chip.setPadding(k.dp(8), k.dp(3), k.dp(8), k.dp(3))
                    chip.background = k.shape(k.WARN_SOFT, 8f)
                    card.addView(chip, k.lp(WRAP, WRAP, mt = 10))
                }
                val billId = Ui.optString(bill, "id")
                card.isClickable = true
                card.setOnClickListener { confirmDeleteRoutine(billId, Ui.optString(bill, "name")) }
                col.addView(card, k.lp(MATCH, WRAP, mb = 12))
            }
        }

        val addBtn = k.btnPrimary("+ Tambah pembayaran")
        col.addView(addBtn, k.lp(MATCH, WRAP, mt = 4))
        addBtn.setOnClickListener { host.open(RoutineFormPage()) }

        // reminder card
        val rem = k.row()
        rem.background = k.rect(k.SOFT, 18f, ripple = true)
        rem.setPadding(k.dp(14), k.dp(14), k.dp(14), k.dp(14))
        rem.isClickable = true
        rem.addView(k.iconTile(R.drawable.ic_bell, k.WHITE, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val remCol = k.column()
        remCol.addView(k.text("Pengingat pembayaran", 14f, k.INK, "bold"))
        val r7 = prefs.optBoolean("reminder7dEnabled", true)
        val r1 = prefs.optBoolean("reminder1dEnabled", true)
        val desc = when {
            r7 && r1 -> "7 hari dan 1 hari sebelum jatuh tempo"
            r7 -> "7 hari sebelum jatuh tempo"
            r1 -> "1 hari sebelum jatuh tempo"
            else -> "Pengingat sedang nonaktif"
        }
        remCol.addView(k.text(desc, 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 2))
        rem.addView(remCol, k.lp(0, WRAP, 1f))
        rem.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
        rem.setOnClickListener { host.open(RoutineReminderPage()) }
        col.addView(rem, k.lp(MATCH, WRAP, mt = 14))
    }

    private fun confirmDeleteRoutine(id: String, name: String) {
        if (id.isBlank()) return
        k.confirm("Hapus pembayaran rutin?", "\"$name\" akan dihapus dari daftar pembayaran rutin.", "Hapus") {
            Ui.background {
                val res = host.api.request("DELETE", "/payment-routines/$id")
                Ui.post { if (!alive) return@post
                    if (res.ok) {
                        k.toast("Pembayaran rutin dihapus.")
                        reload()
                        host.refreshUnread()
                    } else {
                        k.toast("Gagal menghapus: " + apiError(res))
                    }
                }
            }
        }
    }
}
