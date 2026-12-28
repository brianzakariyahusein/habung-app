package id.habung.app.ui.pages.manage

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.view.Gravity
import android.view.View
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.pages.finance.AccountDetailPage
import id.habung.app.ui.pages.finance.AccountFormPage
import id.habung.app.ui.pages.finance.BudgetPage
import id.habung.app.ui.pages.finance.CategoriesPage
import id.habung.app.ui.pages.finance.InvestmentsPage
import id.habung.app.ui.pages.finance.SavingsPage
import org.json.JSONArray
import org.json.JSONObject

/** Kelola hub: bank & e-wallet accounts + financial plan shortcuts. */
class ManageFragment : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.MAIN
    override fun navTab(): String = "manage"
    override fun buildView(root: android.widget.FrameLayout) {}
    private var lastAccounts: JSONArray? = null
    private var loadingNow = false

    override fun reload() {
        val cached = lastAccounts
        if (cached == null) {
            attachRoot(k.scroll(loadingView(), 150, 16, 12))
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/accounts", mapOf("limit" to "100")) { res ->
            loadingNow = false
            if (res.ok) {
                val arr = try {
                    val root = res.body.trim()
                    if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
                } catch (_: Exception) {
                    JSONArray()
                }
                val active = ArrayList<JSONObject>()
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                    active.add(a)
                }
                lastAccounts = JSONArray(active)
                render(lastAccounts!!)
            } else if (lastAccounts == null) {
                val (scroll, col) = bareScroll(120, 18)
                col.addView(k.spacer(40) as View)
                col.addView(errorCard(apiError(res)) { reload() }, MATCH, WRAP)
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui akun: " + apiError(res))
            }
        }
    }

    private fun render(accounts: JSONArray) {
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        col.addView(k.text("Kelola", 28f, k.INK, "bold"))
        col.addView(k.text("Atur akun dan rencana finansialmu.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))

        // ----- Bank & e-wallet -----
        col.addView(k.spacer(20) as View)
        val accHeader = k.row()
        accHeader.addView(k.text("Bank & e-wallet", 19f, k.INK, "bold"), 0, WRAP, 1f)
        val addChip = k.text("+ Tambah akun", 12f, k.PRIMARY, "semi")
        addChip.setPadding(k.dp(12), k.dp(7), k.dp(12), k.dp(7))
        addChip.background = k.rect(k.WHITE, 12f, ripple = true)
        addChip.isClickable = true
        addChip.setOnClickListener { host.open(AccountFormPage()) }
        accHeader.addView(addChip)
        col.addView(accHeader, k.lp(MATCH, WRAP))

        val accCard = k.card(20f, k.WHITE, 0, 4, k.LINE)
        if (accounts.length() == 0) {
            val empty = k.column()
            empty.setPadding(k.dp(16), k.dp(16), k.dp(16), k.dp(16))
            empty.addView(k.text("Belum ada akun", 14f, k.INK, "bold"))
            empty.addView(
                k.text("Tambahkan rekening bank, e-wallet, atau uang tunai untuk mulai mencatat.", 12f, k.MUTED, lineMult = 1.35f),
                k.lp(MATCH, WRAP, mt = 4),
            )
            empty.addView(k.btnSoft("+ Tambah akun", 42) { host.open(AccountFormPage()) }, k.lp(MATCH, WRAP, mt = 12))
            accCard.addView(empty, MATCH, WRAP)
        } else {
            for (i in 0 until accounts.length()) {
                val a = accounts.optJSONObject(i) ?: continue
                val row = k.row()
                row.setPadding(k.dp(14), k.dp(12), k.dp(10), k.dp(12))
                row.isClickable = true
                val type = Ui.optString(a, "type").uppercase()
                val iconRes = when (type) {
                    "EWALLET" -> R.drawable.ic_wallet
                    "CASH" -> R.drawable.ic_coin
                    "CREDIT" -> R.drawable.ic_card
                    else -> R.drawable.ic_bank
                }
                row.addView(k.iconTile(iconRes, Icons.accountTileBg(Ui.optString(a, "institutionCode")), k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
                val c = k.column()
                c.addView(k.text(Ui.optString(a, "name"), 14f, k.INK, "bold", maxLines = 1))
                val holder = Ui.optString(a, "institutionName").ifBlank { Icons.accountTypeLabel(Ui.optString(a, "type")) }
                val digits = Ui.optString(a, "accountNumber").filter { it.isDigit() }.takeLast(4)
                val sub = if (digits.isNotEmpty()) "$holder · •• $digits" else holder
                c.addView(k.text(sub, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
                row.addView(c, k.lp(0, WRAP, 1f))
                row.addView(k.text(Ui.idr(a.optLong("currentBalanceMinor", 0L)), 13.5f, k.INK, "bold", Gravity.END), k.lp(WRAP, WRAP, ml = 8))
                row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 4))
                val id = Ui.optString(a, "id")
                row.setOnClickListener { host.open(AccountDetailPage.newInstance(id)) }
                accCard.addView(row, k.lp(MATCH, WRAP))
                if (i != accounts.length() - 1) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    accCard.addView(d, k.lp(MATCH, 1, ml = 14, mr = 14))
                }
            }
        }
        col.addView(accCard, k.lp(MATCH, WRAP, mt = 10))

        // ----- Rencana keuangan -----
        col.addView(k.spacer(18) as View)
        col.addView(k.text("Rencana keuangan", 19f, k.INK, "bold"))
        val planCard = k.card(20f, k.WHITE, 0, 4, k.LINE)
        data class Plan(val title: String, val subtitle: String, val icon: Int, val bg: Int, val openPage: () -> Unit)

        val plans = listOf(
            Plan("Anggaran", "Tetapkan batas pengeluaran bulanan", R.drawable.ic_bars, k.TILE_TEAL) { host.open(BudgetPage()) },
            Plan("Tabungan", "Pantau kemajuan setiap tujuan", R.drawable.ic_savings, k.TILE_AMBER) { host.open(SavingsPage()) },
            Plan("Investasi", "Lihat nilai portofolio dan alokasi", R.drawable.ic_trending, k.TILE_BLUE) { host.open(InvestmentsPage()) },
            Plan("Kategori", "Atur kategori pengeluaran", R.drawable.ic_bag, k.SOFT) { host.open(CategoriesPage()) },
        )
        plans.forEachIndexed { index, plan ->
            val row = k.row()
            row.setPadding(k.dp(14), k.dp(13), k.dp(14), k.dp(13))
            row.isClickable = true
            row.addView(k.iconTile(plan.icon, plan.bg, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
            val c = k.column()
            c.addView(k.text(plan.title, 14.5f, k.INK, "bold"))
            c.addView(k.text(plan.subtitle, 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 2))
            row.addView(c, k.lp(0, WRAP, 1f))
            row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
            row.setOnClickListener { plan.openPage() }
            planCard.addView(row, k.lp(MATCH, WRAP))
            if (index != plans.lastIndex) {
                val d = View(k.ctx)
                d.setBackgroundColor(k.LINE)
                planCard.addView(d, k.lp(MATCH, 1, ml = 14, mr = 14))
            }
        }
        col.addView(planCard, k.lp(MATCH, WRAP, mt = 10))
        attachRoot(scroll)
    }
}
