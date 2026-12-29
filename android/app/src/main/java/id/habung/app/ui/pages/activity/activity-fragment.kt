package id.habung.app.ui.pages.activity

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.graphics.Color
import android.view.Gravity
import android.view.View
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

/** Aktivitas: Transaksi history (grouped by day) and Pembayaran rutin tabs. */
class ActivityFragment : BasePageFragment() {
    private var mode = "transactions"
    private var initialApplied = false
    private var filter = ActivityFilter()
    private var accounts: List<Pair<String, String>> = emptyList()
    private var accountsLoaded = false
    private var requestSerial = 0

    override fun chrome(): Chrome = Chrome.MAIN
    override fun navTab(): String = "activity"
    override fun buildView(root: android.widget.FrameLayout) {}

    override fun reload() {
        if (!initialApplied) {
            initialApplied = true
            mode = host.activityInitialTab
        }
        if (mode == "routines") loadRoutines() else loadTransactions()
    }

    // ---------------- shared bits ----------------
    private fun tabChip(label: String, selected: Boolean, onClick: () -> Unit): View {
        val tv = k.text(label, 13f, if (selected) k.WHITE else k.PRIMARY, "semi", Gravity.CENTER, maxLines = 1)
        tv.gravity = Gravity.CENTER
        tv.minHeight = k.dp(38)
        tv.setPadding(k.dp(16), k.dp(8), k.dp(16), k.dp(8))
        tv.background = k.rect(if (selected) k.PRIMARY else k.WHITE, 12f, if (selected) null else 0xFFCFE0D6.toInt(), 1f, ripple = true)
        tv.isClickable = true
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun chipRow(): LinearLayout {
        val r = k.row()
        r.addView(tabChip("Transaksi", mode == "transactions") {
            if (mode != "transactions") {
                mode = "transactions"
                reload()
            }
        }, k.lp(WRAP, WRAP, mr = 8))
        r.addView(tabChip(if (mode == "routines") "Pembayaran Rutin" else "Langganan", mode == "routines") {
            if (mode != "routines") {
                mode = "routines"
                reload()
            }
        }, k.lp(WRAP, WRAP))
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
        val loading = k.text("Memuat transaksi…", 13f, k.MUTED, gravity = Gravity.CENTER)
        loading.setPadding(0, k.dp(36), 0, k.dp(36))
        bodyHolder.addView(loading, k.lp(MATCH, WRAP))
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
            renderTransactionsInto(bodyHolder, items, monthDate)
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
        row.setOnClickListener { showTxDetail(tx) }
        return row
    }

    private fun showTxDetail(tx: JSONObject) {
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val type = tx.optString("type", "EXPENSE")
        val lines = ArrayList<String>()
        lines.add("Jenis: " + when (type.uppercase()) {
            "INCOME" -> "Pemasukan"
            "EXPENSE" -> "Pengeluaran"
            "TRANSFER_IN" -> "Transfer masuk"
            "TRANSFER_OUT" -> "Transfer keluar"
            else -> type
        })
        lines.add("Nominal: " + TxFormat.amount(type, tx.optLong("amountMinor", 0L)))
        Ui.optString(acc, "name")?.takeIf { it.isNotBlank() }?.let { lines.add("Akun: $it") }
        Ui.optString(cat, "name")?.takeIf { it.isNotBlank() }?.let { lines.add("Kategori: $it") }
        val date = Ui.parseDate(Ui.optString(tx, "occurredAt")) ?: txDate(Ui.optString(tx, "occurredAt"))
        lines.add("Tanggal: " + Ui.formatDateFull(date))
        Ui.optString(tx, "notes").takeIf { it.isNotBlank() }?.let { lines.add("Catatan: $it") }
        k.alert(Ui.optString(tx, "description").ifBlank { "Detail transaksi" }, lines.joinToString("\n"))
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

    // ---------------- Pembayaran rutin tab ----------------
    private fun loadRoutines() {
        val serial = ++requestSerial
        val (scroll, col) = bareScroll(150, 16)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(16), 0, k.dp(16), 0)
        col.addView(k.text("Pembayaran rutin", 28f, k.INK, "bold"))
        col.addView(k.text("Lihat tagihan berikutnya dalam satu tempat.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))
        col.addView(chipRow(), k.lp(MATCH, WRAP, mt = 14))
        val bodyHolder = k.column()
        val loading = k.text("Memuat pembayaran rutin…", 13f, k.MUTED, gravity = Gravity.CENTER)
        loading.setPadding(0, k.dp(36), 0, k.dp(36))
        bodyHolder.addView(loading, k.lp(MATCH, WRAP))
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

        // hero
        val hero = k.gradientCard(intArrayOf(0xFF004031.toInt(), 0xFF068366.toInt()), 22f, 18, 18)
        hero.minimumHeight = k.dp(124)
        hero.addView(k.text("ESTIMASI PER BULAN", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        hero.addView(k.autoSize(k.text(Ui.idr(estimate), 26f, k.WHITE, "bold", maxLines = 1), 14, 26), MATCH, WRAP, mt = 8)
        hero.addView(
            k.text(
                if (!enabled) "Pembayaran rutin sedang dinonaktifkan"
                else "$activeCount pembayaran rutin aktif",
                12f, k.LIME, "semi",
            ),
            k.lp(WRAP, WRAP, mt = 8),
        )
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
                val bottom = k.row()
                bottom.setPadding(0, k.dp(14), 0, 0)
                bottom.addView(k.text("Tagihan berikutnya", 12.5f, k.MUTED), 0, WRAP, 1f)
                val dueDate = Ui.parseDate(Ui.optString(bill, "nextDueDate"))
                val dueText = if (dueDate != null) Ui.formatDate(dueDate, "d MMM yyyy") else "-"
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
