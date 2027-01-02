package id.habung.app.ui.pages.finance

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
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

/** "Detail langganan": routine info, next due date and payment history. */
class RoutineDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    private var routineId: String = ""
    private var lastOverview: JSONObject? = null
    private var loadingNow = false

    override fun reload() {
        if (routineId.isBlank()) routineId = arg("id")
        if (routineId.isBlank()) return
        if (lastOverview == null) {
            val (scroll, col) = bareScroll(40, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/payment-routines/$routineId/overview", emptyMap(), useCache = false) { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    lastOverview = res.jsonObject()
                    render(lastOverview!!)
                } catch (_: Exception) {
                    k.toast("Data langganan tidak dapat dibaca")
                }
            } else if (lastOverview == null) {
                val (scroll, col) = bareScroll(40, 20)
                header(col, "LANGGANAN", "Detail langganan")
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui: " + apiError(res))
            }
        }
    }

    private fun render(overview: JSONObject) {
        val routine = overview.optJSONObject("routine") ?: return
        val summary = overview.optJSONObject("paymentSummary") ?: JSONObject()
        val transactions = overview.optJSONObject("transactions")?.optJSONArray("data") ?: JSONArray()
        val category = routine.optJSONObject("category")
        val categoryName = Ui.optString(category, "name")

        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(
            col,
            "LANGGANAN",
            Ui.optString(routine, "name").ifBlank { "Pembayaran rutin" },
            Icons.periodLabel(Ui.optString(routine, "periodType")) + (if (categoryName.isNotBlank()) " · $categoryName" else ""),
        )

        // Hero summary
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        hero.addView(k.text("NOMINAL PEMBAYARAN", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        hero.addView(
            k.autoSize(k.text(Ui.idr(routine.optLong("amountMinor", 0L)), 27f, k.WHITE, "bold", maxLines = 1), 15, 27),
            MATCH, WRAP, mt = 8,
        )
        val dueDate = Ui.parseDate(Ui.optString(routine, "nextDueDate"))
        val dueText = if (dueDate != null) Ui.formatDate(dueDate, "d MMMM yyyy") else "-"
        val dueRow = k.row(Gravity.CENTER_VERTICAL)
        dueRow.setPadding(0, k.dp(12), 0, 0)
        dueRow.addView(k.icon(R.drawable.ic_calendar, 15, k.LIME), k.lp(k.dp(15), k.dp(15), mr = 6))
        dueRow.addView(
            k.text("Tagihan berikutnya · $dueText", 12.5f, k.LIME, "semi", maxLines = 1),
            0, WRAP, 1f,
        )
        hero.addView(dueRow, MATCH, WRAP)
        if (routine.optBoolean("dueSoon", false)) {
            val chip = k.text("Segera jatuh tempo", 10.5f, k.DARK, "bold")
            chip.setPadding(k.dp(8), k.dp(4), k.dp(8), k.dp(4))
            chip.background = k.shape(k.LIME, 8f)
            hero.addView(chip, k.lp(WRAP, WRAP, mt = 10))
        }
        col.addView(hero, k.lp(MATCH, WRAP, mt = 14))

        // Routine info
        val info = k.card(20f, k.WHITE, 16, 6, k.LINE)
        data class InfoRow(val label: String, val value: String)
        val rows = ArrayList<InfoRow>()
        rows.add(InfoRow("Periode", Icons.periodLabel(Ui.optString(routine, "periodType"))))
        rows.add(InfoRow("Tanggal mulai", Ui.formatDate(Ui.optString(routine, "startDate"))))
        if (categoryName.isNotBlank()) rows.add(InfoRow("Kategori", categoryName))
        rows.add(InfoRow("Total dibayar", Ui.idr(summary.optLong("totalPaidMinor", 0L))))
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

        // Payment history
        val count = transactions.length()
        val historyHeader = k.row(Gravity.CENTER_VERTICAL)
        historyHeader.addView(k.text("Riwayat pembayaran", 18f, k.INK, "bold"), 0, WRAP, 1f)
        if (count > 0) {
            val badge = k.text("$count", 11f, k.PRIMARY, "bold")
            badge.setPadding(k.dp(9), k.dp(4), k.dp(9), k.dp(4))
            badge.background = k.shape(k.SOFT, 9f)
            historyHeader.addView(badge)
        }
        col.addView(historyHeader, k.lp(MATCH, WRAP, mt = 20, mb = 10))

        if (count == 0) {
            val empty = k.card(18f, k.WHITE, 16, 18, k.LINE)
            empty.addView(k.text("Belum ada riwayat pembayaran", 14f, k.INK, "bold"))
            empty.addView(
                k.text(
                    "Pembayaran untuk langganan ini akan tampil di sini setelah transaksi tercatat.",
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

        val deleteLink = k.btnOutline("Hapus pembayaran rutin", 46, k.DANGER) {
            val routineName = Ui.optString(routine, "name").ifBlank { "Pembayaran ini" }
            k.confirm(
                "Hapus pembayaran rutin?",
                "\"$routineName\" akan dihapus dari daftar pembayaran rutin.",
                "Hapus",
            ) {
                Ui.background {
                    val res = host.api.request("DELETE", "/payment-routines/$routineId")
                    Ui.post {
                        if (!alive) return@post
                        if (res.ok) {
                            k.toast("Pembayaran rutin dihapus.")
                            host.notifyDataChanged()
                            host.onBackPressedDispatcher.onBackPressed()
                        } else {
                            k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                        }
                    }
                }
            }
        }
        col.addView(deleteLink, k.lp(MATCH, WRAP, mt = 18))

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
        val title = Ui.optString(tx, "description").ifBlank { Ui.optString(cat, "name").ifBlank { "Pembayaran" } }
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
        fun newInstance(id: String) = RoutineDetailPage().apply {
            arguments = android.os.Bundle().apply { putString("id", id) }
        }
    }
}
