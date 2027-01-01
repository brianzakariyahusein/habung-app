package id.habung.app.ui.sheets

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.WRAP
import java.time.LocalDate

/** Selected transaction filters. Null fields mean "Semua". Month is 1..12. */
data class ActivityFilter(
    val month: Int? = null,
    val year: Int? = null,
    val accountId: String? = null,
    val accountName: String? = null,
    val type: String? = null,
) {
    val isActive: Boolean get() = month != null || year != null || accountId != null || type != null
}

/** "Filter transaksi" overlay from the Aktivitas design. */
object FilterSheet {
    fun show(
        host: MainActivity,
        current: ActivityFilter,
        accounts: List<Pair<String, String>>,
        onApply: (ActivityFilter) -> Unit,
        onReset: () -> Unit,
    ) {
        val k = host.kit
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(24))
        content.addView(k.text("Filter transaksi", 22f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(k.text("Persempit riwayat sesuai kebutuhan.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 4, mb = 16))

        val today = LocalDate.now()
        var month: Int = current.month ?: today.monthValue
        var year: Int = current.year ?: today.year
        var accountId: String? = current.accountId
        var accountName: String? = current.accountName
        var type: String? = current.type

        val monthNames = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")

        // ----- BULAN -----
        content.addView(k.label("BULAN", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mb = 8))
        val months = (0..2).map { today.minusMonths(it.toLong()) }
        val years = listOf(today.year, today.year - 1, today.year - 2)
        val monthRow = k.row()
        val yearRow = k.row()
        val monthChips = ArrayList<TextView>()
        val yearChips = ArrayList<TextView>()
        months.forEachIndexed { i, d ->
            val label = monthNames[d.monthValue - 1]
            val selected = month == d.monthValue && year == d.year
            val chip = k.chip(label, selected) {
                month = d.monthValue
                if (year != d.year) year = d.year
                monthChips.forEachIndexed { idx, tv ->
                    val dd = months[idx]
                    styleChip(tv, host, month == dd.monthValue && year == dd.year)
                }
                yearChips.forEachIndexed { idx, tv -> styleChip(tv, host, year == years[idx]) }
            }
            monthChips.add(chip)
            k.autoSize(chip, 9, 12)
            chip.setPadding(k.dp(4), k.dp(7), k.dp(4), k.dp(7))
            monthRow.addView(chip, k.lp(0, k.dp(38), 1f, ml = if (i == 0) 0 else 8))
        }
        content.addView(monthRow, k.lp(MATCH, WRAP, mb = 14))

        // ----- TAHUN -----
        content.addView(k.label("TAHUN", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mb = 8))
        years.forEachIndexed { idx, y ->
            val chip = k.chip(y.toString(), year == y) {
                year = y
                yearChips.forEachIndexed { i, tv -> styleChip(tv, host, year == years[i]) }
                monthChips.forEachIndexed { i, tv ->
                    val dd = months[i]
                    styleChip(tv, host, month == dd.monthValue && year == dd.year)
                }
            }
            yearChips.add(chip)
            k.autoSize(chip, 9, 12)
            chip.setPadding(k.dp(4), k.dp(7), k.dp(4), k.dp(7))
            yearRow.addView(chip, k.lp(0, k.dp(38), 1f, ml = if (idx == 0) 0 else 8))
        }
        content.addView(yearRow, k.lp(MATCH, WRAP, mb = 14))

        // ----- AKUN -----
        val accHeader = k.row()
        accHeader.addView(k.label("AKUN", k.PRIMARY, 11f), 0, WRAP, 1f)
        val accValue = k.text(accountName ?: "Semua", 12f, k.MUTED)
        accHeader.addView(accValue)
        content.addView(accHeader, k.lp(MATCH, WRAP, mb = 8))

        val accChips = ArrayList<Pair<String?, TextView>>()
        val accContainer = k.column()
        val accOptions: List<Pair<String?, String>> = listOf<Pair<String?, String>>(null to "Semua") + accounts.map { it.first as String? to it.second }
        fun refreshAccChips() {
            accChips.forEach { (id, tv) ->
                val selected = accountId == id
                tv.background = k.rect(if (selected) k.PRIMARY else k.WHITE, 12f, if (selected) null else k.LINE, 1f, ripple = true)
                tv.setTextColor(if (selected) k.WHITE else k.INK)
            }
            val picked = accOptions.firstOrNull { it.first == accountId }?.second
            accValue.text = picked ?: "Semua"
        }
        val perRow = 4
        accOptions.chunked(perRow).forEach { chunk ->
            val r = k.row()
            chunk.forEachIndexed { idx, (id, label) ->
                val short = label.removePrefix("Bank ").substringBefore(" ").ifBlank { label }
                val tv = k.chip(short, accountId == id) {
                    accountId = if (accountId == id) null else id
                    accountName = if (accountId == id) accOptions.firstOrNull { it.first == id }?.second else null
                    refreshAccChips()
                }
                k.autoSize(tv, 8, 12)
                tv.setPadding(k.dp(4), k.dp(7), k.dp(4), k.dp(7))
                accChips.add(id to tv)
                r.addView(tv, k.lp(0, k.dp(38), 1f, ml = if (idx == 0) 0 else 8))
            }
            // Keep the last row aligned with the 4-column grid.
            for (i in chunk.size until perRow) {
                r.addView(View(k.ctx), k.lp(0, k.dp(1), 1f, ml = 8))
            }
            accContainer.addView(r, k.lp(MATCH, WRAP, mb = 8))
        }
        content.addView(accContainer, k.lp(MATCH, WRAP, mb = 6))

        // ----- JENIS TRANSAKSI -----
        val typeHeader = k.row()
        typeHeader.addView(k.label("JENIS TRANSAKSI", k.PRIMARY, 11f), 0, WRAP, 1f)
        val typeValue = k.text(typeLabel(type) ?: "Semua", 12f, k.MUTED)
        typeHeader.addView(typeValue)
        content.addView(typeHeader, k.lp(MATCH, WRAP, mb = 8))

        val typeOptions = listOf<Pair<String?, String>>(
            null to "Semua", "INCOME" to "Pemasukan", "TRANSFER" to "Transfer", "EXPENSE" to "Pengeluaran",
        )
        val typeRow = k.row()
        val typeChips = ArrayList<Pair<String?, TextView>>()
        typeOptions.forEachIndexed { idx, (id, label) ->
            val tv = k.chip(label, type == id) {
                type = if (type == id) null else id
                typeChips.forEach { (cid, ctv) ->
                    val sel = type == cid
                    ctv.background = k.rect(if (sel) k.PRIMARY else k.WHITE, 12f, if (sel) null else k.LINE, 1f, ripple = true)
                    ctv.setTextColor(if (sel) k.WHITE else k.INK)
                }
                typeValue.text = typeLabel(type) ?: "Semua"
            }
            k.autoSize(tv, 8, 12)
            tv.setPadding(k.dp(4), k.dp(7), k.dp(4), k.dp(7))
            typeChips.add(id to tv)
            typeRow.addView(tv, k.lp(0, k.dp(38), 1f, ml = if (idx == 0) 0 else 6))
        }
        content.addView(typeRow, k.lp(MATCH, WRAP, mb = 18))

        val apply = k.btnPrimary("Terapkan filter", 50)
        content.addView(apply, k.lp(MATCH, WRAP))
        val reset = k.btnSoft("Reset filter", 48)
        content.addView(reset, k.lp(MATCH, WRAP, mt = 10))

        apply.setOnClickListener {
            sheet.dismiss()
            onApply(ActivityFilter(month, year, accountId, accountName, type))
        }
        reset.setOnClickListener {
            sheet.dismiss()
            onReset()
        }
        sheet.show()
    }

    private fun styleChip(tv: TextView, host: MainActivity, selected: Boolean) {
        val k = host.kit
        tv.background = k.rect(if (selected) k.PRIMARY else k.WHITE, 12f, if (selected) null else k.LINE, 1f, ripple = true)
        tv.setTextColor(if (selected) k.WHITE else k.INK)
    }

    private fun typeLabel(type: String?): String? = when (type) {
        "INCOME" -> "Pemasukan"
        "EXPENSE" -> "Pengeluaran"
        "TRANSFER" -> "Transfer"
        else -> null
    }
}
