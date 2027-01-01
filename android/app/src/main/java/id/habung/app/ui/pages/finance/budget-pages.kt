package id.habung.app.ui.pages.finance

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Anggaran: monthly/weekly/daily budget overview from GET /budgets/status. */
class BudgetPage : BasePageFragment() {
    private var period = "MONTHLY"
    private var lastStatus: JSONObject? = null
    private var requestSerial = 0

    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    override fun reload() {
        if (lastStatus == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        loadStatus()
    }

    private fun loadStatus() {
        val serial = ++requestSerial
        apiGet("/budgets/status", mapOf("period" to period)) { res ->
            if (serial != requestSerial) return@apiGet
            if (res.ok) {
                lastStatus = res.jsonObject()
                render(lastStatus!!)
            } else if (lastStatus == null) {
                val (scroll, col) = bareScroll(150, 18)
                header(col, "RENCANA KEUANGAN", "Anggaran", null)
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memuat anggaran: " + apiError(res))
            }
        }
    }

    private fun render(status: JSONObject) {
        val summary = status.optJSONObject("summary") ?: JSONObject()
        val items = status.optJSONArray("items") ?: JSONArray()
        val now = LocalDate.now()
        val monthLabel = "${Ui.MONTHS_FULL[now.monthValue - 1]} ${now.year}"
        val count = summary.optInt("budgetCount", items.length())
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)

        if (count == 0 && items.length() == 0) {
            header(col, "RENCANA KEUANGAN", "Anggaran bulanan", "Belum ada batas pengeluaran · $monthLabel")
            col.addView(k.spacer(8) as View)
            val card = k.card(22f, k.WHITE, 20, 22, k.LINE)
            card.gravity = Gravity.CENTER_HORIZONTAL
            val tile = k.iconTile(R.drawable.ic_bars, k.LIME, k.DARK, 64, 20f, 30)
            card.addView(tile, k.lp(k.dp(64), k.dp(64), gravity = Gravity.CENTER_HORIZONTAL))
            card.addView(k.text("Belum ada anggaran", 18f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 14))
            card.addView(
                k.text("Buat batas pengeluaran bulanan untuk mulai memantau belanjamu.", 12.5f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
                k.lp(MATCH, WRAP, mt = 6, mb = 16),
            )
            card.addView(k.btnPrimary("+ Tambah anggaran") { host.open(BudgetAddPage()) }, k.lp(MATCH, WRAP))
            col.addView(card, k.lp(MATCH, WRAP, mt = 12))
            attachRoot(scroll)
            return
        }

        header(col, "RENCANA KEUANGAN", "Anggaran", "Batas pengeluaran · $monthLabel")
        col.addView(k.spacer(14) as View)

        // hero
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        hero.addView(k.text("SISA ANGGARAN", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        val remaining = summary.optLong("remainingMinor", 0L)
        hero.addView(k.autoSize(k.text(Ui.idr(remaining), 27f, k.WHITE, "bold", maxLines = 1), 15, 27), MATCH, WRAP, mt = 8)
        val used = summary.optLong("totalUsedMinor", 0L)
        val limit = summary.optLong("totalLimitMinor", 0L)
        hero.addView(
            k.text("${Ui.idr(used)} terpakai dari ${Ui.idr(limit)}", 12f, if (remaining >= 0) k.LIME else 0xFFFFB4A3.toInt(), "semi"),
            k.lp(MATCH, WRAP, mt = 8),
        )
        col.addView(hero, k.lp(MATCH, WRAP))

        // period selector
        col.addView(k.spacer(14) as View)
        val periods = listOf("MONTHLY" to "Bulanan", "WEEKLY" to "Mingguan", "DAILY" to "Harian")
        val segRow = k.row()
        periods.forEach { (code, label) ->
            val selected = period == code
            val tv = k.text(label, 13f, if (selected) k.INK else k.MUTED, if (selected) "bold" else "semi", Gravity.CENTER, maxLines = 1)
            tv.gravity = Gravity.CENTER
            tv.minHeight = k.dp(46)
            tv.background = k.rect(if (selected) k.SOFT_STRONG else k.WHITE, 13f, if (selected) 0xFF9CC7B5.toInt() else k.LINE, 1f, ripple = true)
            tv.isClickable = true
            tv.setOnClickListener {
                if (period != code) {
                    period = code
                    loadStatus()
                }
            }
            segRow.addView(tv, k.lp(0, k.dp(46), 1f, ml = if (periods.first().first == code) 0 else 8))
        }
        col.addView(segRow, k.lp(MATCH, WRAP, mt = 2))

        // budget cards
        col.addView(k.spacer(14) as View)
        if (items.length() == 0) {
            val empty = k.card(18f, k.WHITE, 16, 16, k.LINE)
            empty.addView(k.text("Belum ada anggaran untuk periode ini", 14f, k.INK, "bold"))
            empty.addView(k.text("Tambahkan batas pengeluaran untuk kategori yang paling sering kamu pakai.", 12f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 4))
            col.addView(empty, k.lp(MATCH, WRAP))
        }
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val cat = item.optJSONObject("category")
            val name = Ui.optString(cat, "name").orEmpty().ifBlank { "Anggaran" }
            val amount = item.optLong("amountMinor", 0L)
            val usedItem = item.optLong("usedMinor", 0L)
            val sisa = item.optLong("remainingMinor", amount - usedItem)
            val pct = item.optDouble("utilizationPercent", 0.0).toFloat()
            val card = k.card(18f, k.WHITE, 16, 14, k.LINE)
            val top = k.row()
            top.addView(k.text(name, 14.5f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
            top.addView(k.text("${pct.toInt().coerceAtLeast(0)}%", 12.5f, if (sisa < 0) k.RED else k.PRIMARY, "bold"))
            card.addView(top, MATCH, WRAP)
            val fill = when {
                pct > 100f || sisa < 0 -> k.RED
                pct >= 80f -> k.WARN
                else -> k.PRIMARY
            }
            card.addView(k.progress(pct, fill), k.lp(MATCH, k.dp(6), mt = 8))
            val bottom = k.row()
            bottom.setPadding(0, k.dp(9), 0, 0)
            bottom.addView(k.text("${Ui.idr(usedItem)} / ${Ui.idr(amount)}", 11.5f, k.MUTED), 0, WRAP, 1f)
            bottom.addView(
                k.endAmount(if (sisa >= 0) "Sisa ${Ui.idr(sisa)}" else "Lewat ${Ui.idr(-sisa)}", 11.5f, if (sisa >= 0) k.PRIMARY else k.RED, 8),
            )
            card.addView(bottom, MATCH, WRAP)
            val budgetId = Ui.optString(item, "budgetId").ifBlank { Ui.optString(item, "id") }
            if (budgetId.isNotBlank()) {
                card.isClickable = true
                card.setOnClickListener { host.open(BudgetDetailPage.newInstance(budgetId)) }
            }
            col.addView(card, k.lp(MATCH, WRAP, mb = 12))
        }

        val addBtn = k.btnPrimary("+ Tambah anggaran") { host.open(BudgetAddPage()) }
        col.addView(addBtn, k.lp(MATCH, WRAP, mt = 2))

        val catLink = k.row()
        catLink.background = k.rect(k.SOFT, 16f, ripple = true)
        catLink.setPadding(k.dp(16), k.dp(14), k.dp(16), k.dp(14))
        catLink.isClickable = true
        catLink.addView(k.text("Kelola kategori pengeluaran", 12.5f, k.PRIMARY, "bold"), 0, WRAP, 1f)
        catLink.addView(k.icon(R.drawable.ic_chevron_right, 16, k.PRIMARY), k.lp(k.dp(16), k.dp(16)))
        catLink.setOnClickListener { host.open(CategoriesPage()) }
        col.addView(catLink, k.lp(MATCH, WRAP, mt = 14))

        attachRoot(scroll)
    }

    private fun showBudgetActions(item: JSONObject, name: String) {
        val id = Ui.optString(item, "budgetId").ifBlank { Ui.optString(item, "id") }
        val choices = arrayOf("Hapus anggaran")
        android.app.AlertDialog.Builder(k.ctx)
            .setTitle(name)
            .setItems(choices) { _, _ ->
                k.confirm("Hapus anggaran?", "Anggaran untuk kategori $name akan dihapus.", "Hapus") {
                    Ui.background {
                        val res = host.api.request("DELETE", "/budgets/$id")
                        Ui.post { if (!alive) return@post
                            if (res.ok) {
                                k.toast("Anggaran dihapus.")
                                host.notifyDataChanged()
                                loadStatus()
                            } else {
                                k.toast("Gagal menghapus: " + apiError(res))
                            }
                        }
                    }
                }
            }
            .show()
    }
}

/** Form "Tambah anggaran" (POST /budgets). */
class BudgetAddPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var categories: List<Pair<String, String>> = emptyList()
    private var categoryId: String? = null

    override fun reload() {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(12), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "ANGGARAN BULANAN", "Tambah anggaran", "Tentukan batas untuk satu kategori belanja.")

        val catPicker = k.picker("Pilih kategori", "Kategori pengeluaran")
        col.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(catPicker.root, k.lp(MATCH, WRAP))

        val periodPicker = k.picker("Pilih periode", "Periode anggaran")
        periodPicker.setOptions(listOf("MONTHLY" to "Bulanan", "WEEKLY" to "Mingguan", "DAILY" to "Harian"), selectFirst = false)
        col.addView(k.fieldLabel("Periode"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(periodPicker.root, k.lp(MATCH, WRAP))

        val amount = k.amountField()
        col.addView(k.fieldLabel("Batas anggaran"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(amount.root, k.lp(MATCH, WRAP))

        col.addView(k.spacer(16) as View)
        val tip = k.row(Gravity.TOP)
        tip.background = k.shape(k.SOFT, 18f)
        tip.setPadding(k.dp(14), k.dp(14), k.dp(14), k.dp(14))
        val tipIcon = FrameLayout(k.ctx)
        tipIcon.background = k.shape(k.LIME, 12f)
        tipIcon.addView(k.icon(R.drawable.ic_shield, 20, k.DARK), FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
        tip.addView(tipIcon, k.lp(k.dp(40), k.dp(40), mr = 12))
        val tipCol = k.column()
        tipCol.addView(k.text("Tetapkan batas yang realistis", 13.5f, k.INK, "bold"))
        tipCol.addView(
            k.text("Anggaran membantu melihat sisa uang yang bisa dibelanjakan setiap bulan.", 11.5f, k.MUTED, lineMult = 1.35f),
            k.lp(MATCH, WRAP, mt = 3),
        )
        tip.addView(tipCol, k.lp(0, WRAP, 1f))
        col.addView(tip, k.lp(MATCH, WRAP))

        val btn = k.btnPrimary("Simpan anggaran")
        btn.isEnabled = false
        btn.alpha = 0.5f
        col.addView(btn, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)

        var saving = false
        fun refreshBtn() {
            val ready = !saving && categoryId != null && periodPicker.selectedKey != null && (amount.text.toLongOrNull() ?: 0L) > 0
            btn.isEnabled = ready
            btn.alpha = if (ready) 1f else 0.5f
        }
        amount.edit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { refreshBtn() }
        })
        catPicker.onPick = { id, _ -> categoryId = id; refreshBtn() }
        periodPicker.onPick = { _, _ -> refreshBtn() }
        catPicker.setHint("Memuat kategori…")
        refreshBtn()

        apiGet("/categories", mapOf("type" to "EXPENSE")) { res ->
            if (!res.ok) {
                catPicker.setHint("Gagal memuat kategori")
                k.toast("Gagal memuat kategori: " + apiError(res))
                return@apiGet
            }
            val opts = ArrayList<Pair<String, String>>()
            try {
                val root = res.body.trim()
                val arr = if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONObject(i) ?: continue
                    if (Ui.optString(c, "type").uppercase() != "EXPENSE") continue
                    if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                    opts.add(Ui.optString(c, "id") to Ui.optString(c, "name"))
                }
            } catch (_: Exception) {
            }
            categories = opts
            catPicker.placeholder = if (opts.isEmpty()) "Belum ada kategori pengeluaran" else "Pilih kategori"
            catPicker.setOptions(opts, selectFirst = false)
            if (opts.isEmpty()) {
                // refresh placeholder text even when no selection
                catPicker.select(null, null)
            }
        }

        btn.setOnClickListener {
            val cat = categoryId
            val per = periodPicker.selectedKey
            val amt = amount.text.toLongOrNull() ?: 0L
            if (cat == null) { k.toast("Pilih kategori terlebih dahulu"); return@setOnClickListener }
            if (per == null) { k.toast("Pilih periode anggaran"); return@setOnClickListener }
            if (amt <= 0) { k.toast("Masukkan batas anggaran"); return@setOnClickListener }
            saving = true
            refreshBtn()
            val body = JSONObject()
                .put("categoryId", cat)
                .put("amountMinor", amt)
                .put("periodType", per)
                .put("startDate", LocalDate.now().toString())
                .put("currency", "IDR")
            apiCall("POST", "/budgets", body) { res ->
                saving = false
                refreshBtn()
                if (res.ok) {
                    k.toast("Anggaran berhasil disimpan.")
                    host.notifyDataChanged()
                    host.onBackPressedDispatcher.onBackPressed()
                } else {
                    k.toast("Gagal menyimpan: " + apiError(res))
                }
            }
        }
    }
}
