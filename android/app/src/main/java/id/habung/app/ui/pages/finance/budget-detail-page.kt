package id.habung.app.ui.pages.finance

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.TransferHistoryUi
import id.habung.app.ui.common.TxFormat
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.pages.activity.TransactionDetailPage
import org.json.JSONArray
import org.json.JSONObject

/** "Detail anggaran": current period usage and spending history for this category. */
class BudgetDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var budgetId: String = ""
    private var lastOverview: JSONObject? = null
    private var loadingNow = false

    override fun reload() {
        if (budgetId.isBlank()) budgetId = arg("id")
        if (budgetId.isBlank()) return
        if (lastOverview == null) {
            val (scroll, col) = navScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/budgets/$budgetId/overview", emptyMap(), useCache = false) { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    lastOverview = res.jsonObject()
                    render(lastOverview!!)
                } catch (_: Exception) {
                    k.toast("Data anggaran tidak dapat dibaca")
                }
            } else if (lastOverview == null) {
                val (scroll, col) = navScroll(150, 18)
                header(col, "RENCANA KEUANGAN", "Detail anggaran")
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui: " + apiError(res))
            }
        }
    }

    private fun periodLabel(code: String): String = when (code.uppercase()) {
        "WEEKLY" -> "Mingguan"
        "DAILY" -> "Harian"
        else -> "Bulanan"
    }

    private fun render(overview: JSONObject) {
        val budget = overview.optJSONObject("budget") ?: return
        val status = overview.optJSONObject("status") ?: JSONObject()
        val transactions = overview.optJSONObject("transactions")?.optJSONArray("data") ?: JSONArray()
        val category = budget.optJSONObject("category")
        val name = Ui.optString(category, "name").ifBlank { "Anggaran" }
        val limit = budget.optLong("amountMinor", 0L).let { if (it > 0L) it else status.optLong("amountMinor", 0L) }
        val used = status.optLong("usedMinor", 0L)
        val remaining = status.optLong("remainingMinor", limit - used)
        val pct = status.optDouble(
            "utilizationPercent",
            if (limit > 0L) used.toDouble() / limit.toDouble() * 100.0 else 0.0,
        ).toFloat()

        val (scroll, col) = navScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        header(
            col,
            "RENCANA KEUANGAN",
            name,
            "Detail anggaran · ${periodLabel(Ui.optString(budget, "periodType"))}",
        )

        // Summary hero
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        hero.addView(k.text("SISA ANGGARAN", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        hero.addView(
            k.autoSize(k.text(Ui.idr(remaining), 27f, k.WHITE, "bold", maxLines = 1), 15, 27),
            MATCH, WRAP, mt = 8,
        )
        hero.addView(
            k.text(
                "${Ui.idr(used)} terpakai dari ${Ui.idr(limit)}",
                12f,
                if (remaining >= 0) k.LIME else 0xFFFFB4A3.toInt(),
                "semi",
            ),
            k.lp(MATCH, WRAP, mt = 8),
        )
        val fill = when {
            pct > 100f || remaining < 0 -> k.RED
            pct >= 80f -> k.WARN
            else -> k.LIME
        }
        hero.addView(k.progress(pct, fill, 0x33FFFFFF), k.lp(MATCH, k.dp(7), mt = 12))
        hero.addView(
            k.text("${pct.toInt().coerceAtLeast(0)}% terpakai", 11.5f, 0xFFA9C6BA.toInt(), "regular"),
            k.lp(MATCH, WRAP, mt = 7),
        )
        col.addView(hero, k.lp(MATCH, WRAP, mt = 14))

        // Budget info
        val info = k.card(20f, k.WHITE, 16, 6, k.LINE)
        data class InfoRow(val label: String, val value: String)
        val rows = ArrayList<InfoRow>()
        rows.add(InfoRow("Periode", periodLabel(Ui.optString(budget, "periodType"))))
        val start = Ui.optString(budget, "startDate")
        val end = Ui.optString(budget, "endDate")
        if (start.isNotBlank()) {
            val startText = Ui.formatDate(start)
            val endText = if (end.isNotBlank()) " – ${Ui.formatDate(end)}" else ""
            rows.add(InfoRow("Mulai", "$startText$endText"))
        }
        val pStart = Ui.optString(status, "periodStart")
        val pEnd = Ui.optString(status, "periodEnd")
        if (pStart.isNotBlank() && pEnd.isNotBlank()) {
            rows.add(InfoRow("Periode berjalan", "${Ui.formatDate(pStart)} – ${Ui.formatDate(pEnd)}"))
        }
        rows.forEachIndexed { index, r ->
            val row = k.row()
            row.setPadding(0, k.dp(11), 0, k.dp(11))
            row.addView(k.text(r.label, 12.5f, k.MUTED), 0, WRAP, 1f)
            row.addView(k.text(r.value, 13f, k.INK, "bold"))
            info.addView(row, MATCH, WRAP)
            if (index != rows.lastIndex) {
                val d = View(k.ctx)
                d.setBackgroundColor(k.LINE)
                info.addView(d, k.lp(MATCH, 1))
            }
        }
        col.addView(info, k.lp(MATCH, WRAP, mt = 14))

        // Category spending history
        val count = transactions.length()
        val historyHeader = k.row(Gravity.CENTER_VERTICAL)
        historyHeader.addView(k.text("Riwayat transaksi", 18f, k.INK, "bold"), 0, WRAP, 1f)
        if (count > 0) {
            val badge = k.text("$count", 11f, k.PRIMARY, "bold")
            badge.setPadding(k.dp(9), k.dp(4), k.dp(9), k.dp(4))
            badge.background = k.shape(k.SOFT, 9f)
            historyHeader.addView(badge)
        }
        col.addView(historyHeader, k.lp(MATCH, WRAP, mt = 20, mb = 10))

        if (count == 0) {
            val empty = k.card(18f, k.WHITE, 16, 18, k.LINE)
            empty.addView(k.text("Belum ada transaksi", 14f, k.INK, "bold"))
            empty.addView(
                k.text(
                    "Pengeluaran kategori $name akan tampil di sini untuk melihat riwayatnya.",
                    12f, k.MUTED, lineMult = 1.35f,
                ),
                k.lp(MATCH, WRAP, mt = 4),
            )
            col.addView(empty, MATCH, WRAP)
        } else {
            val shown = ArrayList<JSONObject>()
            val seenTransferGroups = HashSet<String>()
            for (i in 0 until count) {
                val tx = transactions.optJSONObject(i) ?: continue
                if (TransferHistoryUi.isDuplicate(tx, seenTransferGroups)) continue
                shown.add(tx)
            }
            val listCard = k.card(18f, k.WHITE, 0, 4, k.LINE)
            shown.forEachIndexed { idx, tx ->
                if (TransferHistoryUi.isTransfer(tx)) {
                    listCard.addView(TransferHistoryUi.row(host, tx), MATCH, WRAP)
                } else {
                    listCard.addView(txRow(tx), MATCH, WRAP)
                }
                if (idx != shown.lastIndex) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    listCard.addView(d, k.lp(MATCH, 1, ml = 16, mr = 16))
                }
            }
            col.addView(listCard, MATCH, WRAP)
        }

        val del = k.btnOutline("Hapus anggaran", 46, k.DANGER) {
            k.confirm("Hapus anggaran?", "Anggaran untuk kategori $name akan dihapus.", "Hapus") {
                Ui.background {
                    val res = host.api.request("DELETE", "/budgets/$budgetId")
                    Ui.post {
                        if (!alive) return@post
                        if (res.ok) {
                            k.toast("Anggaran dihapus.")
                            host.notifyDataChanged()
                            host.onBackPressedDispatcher.onBackPressed()
                        } else {
                            k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            }
        }
        col.addView(del, k.lp(MATCH, WRAP, mt = 18))
        attachRoot(scroll)
    }

    private fun txRow(tx: JSONObject): LinearLayout {
        val type = Ui.optString(tx, "type").ifBlank { "EXPENSE" }
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.setPadding(k.dp(16), k.dp(12), k.dp(16), k.dp(12))
        row.addView(
            k.iconTile(
                TxFormat.icon(type, Ui.optString(cat, "icon")),
                k.TILE_NEUTRAL,
                k.PRIMARY,
                40, 12f, 20,
            ),
            k.lp(k.dp(40), k.dp(40), mr = 12),
        )
        val textCol = k.column()
        val title = Ui.optString(tx, "description").ifBlank { Ui.optString(cat, "name").ifBlank { "Pengeluaran" } }
        textCol.addView(k.text(title, 13.5f, k.INK, "bold", maxLines = 1))
        val date = Ui.formatDateTimeCompact(Ui.optString(tx, "occurredAt"))
            .ifBlank { Ui.formatDate(Ui.optString(tx, "occurredAt"), "d MMM yyyy") }
        val accName = Ui.optString(acc, "name")
        val sub = if (accName.isBlank()) date else "$date · $accName"
        textCol.addView(k.text(sub, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(textCol, k.lp(0, WRAP, 1f))
        row.addView(
            k.endAmount(TxFormat.amount(type, tx.optLong("amountMinor", 0L)), 13f, TxFormat.color(type, k)),
            k.lp(WRAP, WRAP, ml = 8),
        )
        row.isClickable = true
        row.setOnClickListener { host.open(TransactionDetailPage.newInstance(tx)) }
        return row
    }

    companion object {
        fun newInstance(id: String) = BudgetDetailPage().apply {
            arguments = android.os.Bundle().apply { putString("id", id) }
        }
    }
}
