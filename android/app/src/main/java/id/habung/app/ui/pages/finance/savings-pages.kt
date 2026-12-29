package id.habung.app.ui.pages.finance

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.app.DatePickerDialog
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.RingProgressView
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Tabungan: list of savings goals with totals. */
class SavingsPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var lastGoals: JSONArray? = null
    private var loadingNow = false

    override fun reload() {
        if (lastGoals == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/savings-goals") { res ->
            loadingNow = false
            if (res.ok) {
                val arr = try {
                    if (res.body.trim().startsWith("[")) res.jsonArray() else res.jsonObject().optJSONArray("data") ?: JSONArray()
                } catch (_: Exception) {
                    JSONArray()
                }
                val active = ArrayList<JSONObject>()
                for (i in 0 until arr.length()) {
                    val g = arr.optJSONObject(i) ?: continue
                    if (g.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                    active.add(g)
                }
                lastGoals = JSONArray(active)
                render(lastGoals!!)
            } else if (lastGoals == null) {
                val (scroll, col) = bareScroll(150, 18)
                header(col, "RENCANA KEUANGAN", "Tabungan", null)
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui tabungan: " + apiError(res))
            }
        }
    }

    private fun render(goals: JSONArray) {
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        if (goals.length() == 0) {
            header(col, "RENCANA KEUANGAN", "Tabungan", "Satu kantong untuk setiap tujuan.")
            col.addView(emptyIllustration(R.drawable.ic_savings, 110), k.lp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, mt = 32))
            col.addView(k.text("Belum ada target tabungan", 18f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
            col.addView(
                k.text("Buat target pertamamu, tentukan nominalnya, lalu pantau kemajuannya di sini.", 13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
                k.lp(MATCH, WRAP, mt = 8, mb = 18),
            )
            col.addView(k.btnPrimary("+ Buat target tabungan") { host.open(SavingsTargetFormPage()) }, k.lp(MATCH, WRAP))
            attachRoot(scroll)
            return
        }

        header(col, "RENCANA KEUANGAN", "Tabungan", "Satu kantong untuk setiap tujuan.")
        var totalCollected = 0L
        var totalTarget = 0L
        for (i in 0 until goals.length()) {
            val g = goals.optJSONObject(i) ?: continue
            val p = g.optJSONObject("progress") ?: JSONObject()
            totalCollected += p.optLong("totalConfirmedMinor", 0L)
            totalTarget += g.optLong("targetAmountMinor", 0L)
        }
        col.addView(k.spacer(14) as View)
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        hero.addView(k.text("TOTAL TERKUMPUL", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        hero.addView(k.autoSize(k.text(Ui.idr(totalCollected), 27f, k.WHITE, "bold", maxLines = 1), 15, 27), MATCH, WRAP, mt = 8)
        hero.addView(k.text("Dari total target ${Ui.idr(totalTarget)}", 12f, k.LIME, "semi"), k.lp(MATCH, WRAP, mt = 8))
        col.addView(hero, k.lp(MATCH, WRAP))

        val tileBgs = listOf(k.SOFT, k.TILE_AMBER, k.TILE_TEAL, k.TILE_BLUE)
        for (i in 0 until goals.length()) {
            val g = goals.optJSONObject(i) ?: continue
            val p = g.optJSONObject("progress") ?: JSONObject()
            val name = Ui.optString(g, "name").ifBlank { "Target" }
            val icon = Ui.optString(g, "icon")
            val target = g.optLong("targetAmountMinor", 0L)
            val collected = p.optLong("totalConfirmedMinor", 0L)
            val pct = p.optDouble("percentage", 0.0).toFloat()
            val reached = p.optBoolean("reached", pct >= 100f)
            val card = k.card(20f, k.WHITE, 14, 14, k.LINE)
            val row = k.row(Gravity.CENTER_VERTICAL)
            row.addView(k.iconTile(Icons.category(icon), tileBgs[i % tileBgs.size], k.PRIMARY, 48, 16f, 24), k.lp(k.dp(48), k.dp(48), mr = 12))
            if (reached) {
                row.addView(k.text(name, 14f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
                row.addView(k.endAmount("${Ui.idr(collected)} terkumpul", 11.5f, k.PRIMARY, 8), k.lp(WRAP, WRAP, ml = 8))
            } else {
                val c = k.column()
                val top = k.row()
                top.addView(k.text(name, 14f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
                top.addView(k.text("${pct.toInt()}%", 12.5f, k.INK, "bold"), k.lp(WRAP, WRAP, ml = 8))
                c.addView(top, MATCH, WRAP)
                c.addView(k.text("Target ${Ui.idr(target)}", 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 2))
                c.addView(k.progress(pct, k.PRIMARY), k.lp(MATCH, k.dp(6), mt = 8))
                c.addView(k.text("${Ui.idr(collected)} terkumpul", 11.5f, k.PRIMARY, "semi"), k.lp(MATCH, WRAP, mt = 7))
                row.addView(c, k.lp(0, WRAP, 1f))
            }
            card.addView(row, MATCH, WRAP)
            val id = Ui.optString(g, "id")
            card.isClickable = true
            card.setOnClickListener { host.open(SavingsDetailPage.newInstance(id, name, icon)) }
            col.addView(card, k.lp(MATCH, WRAP, mt = 12))
        }

        val addBtn = k.btnPrimary("+ Target tabungan baru") { host.open(SavingsTargetFormPage()) }
        col.addView(addBtn, k.lp(MATCH, WRAP, mt = 16))

        val infoLink = k.row()
        infoLink.background = k.rect(k.SOFT, 16f, ripple = true)
        infoLink.setPadding(k.dp(16), k.dp(14), k.dp(16), k.dp(14))
        infoLink.isClickable = true
        infoLink.addView(k.text("Lihat kondisi tanpa tabungan", 12.5f, k.PRIMARY, "bold"), 0, WRAP, 1f)
        infoLink.addView(k.icon(R.drawable.ic_chevron_right, 16, k.PRIMARY), k.lp(k.dp(16), k.dp(16)))
        infoLink.setOnClickListener {
            k.alert(
                "Kantong tabungan",
                "Kamu punya ${goals.length()} target tabungan dengan total terkumpul ${Ui.idr(totalCollected)} dari target ${Ui.idr(totalTarget)}.",
            )
        }
        col.addView(infoLink, k.lp(MATCH, WRAP, mt = 14))
        attachRoot(scroll)
    }
}

/** "Target baru" form (POST /savings-goals). */
class SavingsTargetFormPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var iconKey = Icons.SAVINGS_KEYS.first()
    private var targetDate: LocalDate = LocalDate.now().plusMonths(3)
    private var saving = false

    override fun reload() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "TABUNGAN", "Target baru", null)

        val nameField = k.field("Contoh: Laptop baru", onText = {})
        col.addView(k.fieldLabel("Nama target"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(nameField.root, k.lp(MATCH, WRAP))
        // focus highlight on the first field
        nameField.edit.setOnFocusChangeListener { _, hasFocus ->
            nameField.edit.background = if (hasFocus) k.shape(k.WHITE, 14f, k.PRIMARY, 1.5f) else k.shape(k.WHITE, 14f, k.LINE, 1f)
        }
        nameField.edit.requestFocus()

        val amountField = k.amountField()
        col.addView(k.fieldLabel("Nominal target", "Opsional"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(amountField.root, k.lp(MATCH, WRAP))

        val dateText = k.text("", 14f, k.INK, "regular")
        val dateBox = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 16, 0, 14f)
        dateBox.background = k.rect(k.WHITE, 14f, k.LINE, 1f)
        dateBox.minimumHeight = k.dp(50)
        dateBox.isClickable = true
        dateText.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        dateBox.addView(dateText)
        dateBox.addView(k.icon(R.drawable.ic_calendar, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
        fun renderDate() { dateText.text = Ui.formatDateFull(targetDate) }
        renderDate()
        dateBox.setOnClickListener {
            DatePickerDialog(
                k.ctx,
                { _, y, m, d ->
                    targetDate = LocalDate.of(y, m + 1, d)
                    renderDate()
                },
                targetDate.year, targetDate.monthValue - 1, targetDate.dayOfMonth,
            ).show()
        }
        col.addView(k.fieldLabel("Tenggat waktu", "Opsional"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(dateBox, k.lp(MATCH, WRAP))

        col.addView(k.label("PILIH IKON", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 8))
        val iconRow = k.row()
        val iconViews = ArrayList<Pair<String, FrameLayout>>()
        Icons.SAVINGS_KEYS.forEach { key ->
            val box = FrameLayout(k.ctx)
            box.isClickable = true
            box.setOnClickListener {
                iconKey = key
                iconViews.forEach { (kk, v) ->
                    val sel = kk == iconKey
                    v.background = k.shape(if (sel) k.PRIMARY else k.SOFT, 14f)
                    (v.getChildAt(0) as android.widget.ImageView).imageTintList =
                        android.content.res.ColorStateList.valueOf(if (sel) k.LIME else k.PRIMARY)
                }
            }
            val iv = k.icon(Icons.category(key), 22, k.PRIMARY)
            box.addView(iv, FrameLayout.LayoutParams(k.dp(22), k.dp(22), Gravity.CENTER))
            iconViews.add(key to box)
            iconRow.addView(box, k.lp(0, k.dp(48), 1f, ml = if (key == Icons.SAVINGS_KEYS.first()) 0 else 8))
        }
        col.addView(iconRow, MATCH, WRAP)
        iconViews.forEach { (key, view) ->
            val sel = key == iconKey
            view.background = k.shape(if (sel) k.PRIMARY else k.SOFT, 14f)
            (view.getChildAt(0) as android.widget.ImageView).imageTintList =
                android.content.res.ColorStateList.valueOf(if (sel) k.LIME else k.PRIMARY)
        }

        val saveBtn = k.btnPrimary("Simpan target")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 20))
        attachRoot(scroll)

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val name = nameField.text
            val amount = amountField.text.toLongOrNull() ?: 0L
            if (name.isBlank()) { k.toast("Isi nama target"); return@setOnClickListener }
            if (amount <= 0) { k.toast("Masukkan nominal target"); return@setOnClickListener }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            val body = JSONObject()
                .put("name", name)
                .put("targetAmountMinor", amount)
                .put("targetDate", targetDate.toString())
                .put("icon", iconKey)
                .put("currency", "IDR")
            apiCall("POST", "/savings-goals", body) { res ->
                saving = false
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
                if (res.ok) {
                    k.toast("Target tabungan berhasil dibuat.")
                    host.notifyDataChanged()
                    host.onBackPressedDispatcher.onBackPressed()
                } else {
                    k.toast("Gagal menyimpan: " + apiError(res))
                }
            }
        }
    }
}

/** Savings goal detail: progress ring, info cards and contribution history. */
class SavingsDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var goalId = ""
    private var lastGoal: JSONObject? = null
    private var accounts: List<Pair<String, String>> = emptyList()
    private var serial = 0

    private data class AccountInfo(val label: String, val short: String)

    override fun reload() {
        if (goalId.isBlank()) goalId = arg("id")
        if (goalId.isBlank()) return
        val s = ++serial
        if (lastGoal == null) {
            val (scroll, col) = bareScroll(150, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        apiGet("/accounts", mapOf("limit" to "100")) { accRes ->
            val map = HashMap<String, AccountInfo>()
            try {
                var arr: JSONArray? = null
                val root = accRes.body.trim()
                if (accRes.ok) arr = if (root.startsWith("[")) JSONArray(root) else accRes.jsonObject().optJSONArray("data")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i) ?: continue
                        val digits = Ui.optString(a, "accountNumber").filter { it.isDigit() }.takeLast(4)
                        val name = Ui.optString(a, "name")
                        val label = if (digits.isNotEmpty()) "$name •• $digits" else name
                        map[Ui.optString(a, "id")] = AccountInfo(label, label)
                    }
                }
            } catch (_: Exception) {
            }
            apiGet("/savings-goals/$goalId") { res ->
                if (s != serial) return@apiGet
                if (res.ok) {
                    lastGoal = res.jsonObject()
                    render(lastGoal!!, map)
                } else if (lastGoal == null) {
                    val (scroll, col) = bareScroll(150, 20)
                    header(col, "TABUNGAN", arg("name").ifBlank { "Detail target" }, null)
                    col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                    attachRoot(scroll)
                } else {
                    k.toast("Gagal memperbarui: " + apiError(res))
                }
            }
        }
    }

    private fun render(goal: JSONObject, accountMap: Map<String, AccountInfo>) {
        val name = Ui.optString(goal, "name").ifBlank { arg("name").ifBlank { "Target tabungan" } }
        val icon = Ui.optString(goal, "icon").ifBlank { arg("icon") }
        val target = goal.optLong("targetAmountMinor", 0L)
        val p = goal.optJSONObject("progress") ?: JSONObject()
        val collected = p.optLong("totalConfirmedMinor", 0L)
        val remaining = p.optLong("remainingMinor", (target - collected).coerceAtLeast(0))
        val pct = p.optDouble("percentage", 0.0).toFloat()
        val estDate = Ui.optString(p, "estimatedCompletionDate").takeIf { it.length >= 10 }
        val targetDate = Ui.optString(goal, "targetDate").takeIf { it.length >= 10 }
        val contributions = goal.optJSONArray("contributions") ?: JSONArray()

        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "TABUNGAN", name, null)
        col.addView(k.spacer(14) as View)

        // hero with ring
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        val heroRow = k.row()
        val ring = RingProgressView(k.ctx)
        ring.ringColor = k.LIME
        ring.trackColor = 0xFF1F4A3E.toInt()
        ring.progress = pct
        heroRow.addView(ring, k.lp(k.dp(84), k.dp(84), mr = 16))
        val heroCol = k.column()
        heroCol.addView(k.text("TERKUMPUL", 10.5f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.08f))
        heroCol.addView(k.autoSize(k.text(Ui.idr(collected), 24f, k.WHITE, "bold", maxLines = 1), 12, 24), k.lp(MATCH, WRAP, mt = 6))
        heroCol.addView(k.text("${pct.toInt()}% dari ${Ui.idr(target)}", 12f, k.LIME, "semi"), k.lp(MATCH, WRAP, mt = 6))
        heroRow.addView(heroCol, k.lp(0, WRAP, 1f))
        hero.addView(heroRow, MATCH, WRAP)
        col.addView(hero, k.lp(MATCH, WRAP, mt = 2))

        // info cards
        col.addView(k.spacer(12) as View)
        val dateForEstimate = estDate ?: targetDate
        if (dateForEstimate != null) {
            val row = k.row(Gravity.TOP)
            val left = k.card(18f, k.WHITE, 14, 12, k.LINE)
            left.addView(k.text("Sisa target", 11.5f, k.MUTED))
            left.addView(k.text(Ui.idr(remaining), 15f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 4))
            val right = k.card(18f, k.WHITE, 14, 12, k.LINE)
            right.addView(k.text("Perkiraan selesai", 11.5f, k.MUTED))
            val estText = if (estDate != null) Ui.formatDate(estDate, "MMM yyyy") else Ui.formatDate(targetDate!!, "MMM yyyy")
            right.addView(k.text(estText, 15f, k.INK, "bold", maxLines = 1), k.lp(MATCH, WRAP, mt = 4))
            if (estDate != null && targetDate != null) {
                right.addView(k.text("Target ${Ui.formatDate(targetDate, "MMM yyyy")}", 10.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
            }
            row.addView(left, k.lp(0, WRAP, 1f, mr = 6))
            row.addView(right, k.lp(0, WRAP, 1f, ml = 6))
            col.addView(row, k.lp(MATCH, WRAP))
        } else {
            val one = k.card(18f, k.WHITE, 14, 12, k.LINE)
            one.addView(k.text("Sisa target", 11.5f, k.MUTED))
            one.addView(k.text(Ui.idr(remaining), 15f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 4))
            col.addView(one, k.lp(MATCH, WRAP))
        }

        col.addView(k.spacer(18) as View)
        col.addView(k.label("RIWAYAT SETORAN", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mb = 8))
        val histCard = k.card(20f, k.WHITE, 16, 4, k.LINE)
        val valid = ArrayList<JSONObject>()
        for (i in 0 until contributions.length()) {
            val c = contributions.optJSONObject(i) ?: continue
            if (c.optString("status", "CONFIRMED").uppercase() == "VOIDED") continue
            valid.add(c)
        }
        if (valid.isEmpty()) {
            val c = k.column()
            c.setPadding(0, k.dp(12), 0, k.dp(12))
            c.addView(k.text("Belum ada setoran", 14f, k.INK, "bold"))
            c.addView(k.text("Setoran pertama kamu akan tercatat di sini.", 12f, k.MUTED), k.lp(MATCH, WRAP, mt = 3))
            histCard.addView(c, MATCH, WRAP)
        } else {
            valid.forEachIndexed { idx, c ->
                val row = k.row(Gravity.TOP)
                row.setPadding(0, k.dp(12), 0, k.dp(12))
                val left = k.column()
                left.addView(k.text(Ui.formatDate(Ui.optString(c, "contributedAt"), "d MMM yyyy"), 13.5f, k.INK, "bold"))
                val srcId = Ui.optString(c, "sourceAccountId")
                val src = if (srcId.isNotBlank()) accountMap[srcId]?.label else null
                val note = Ui.optString(c, "note")
                val sub = when {
                    note.isNotBlank() -> note
                    src != null -> "Dari $src"
                    else -> "Setoran manual"
                }
                left.addView(k.text(sub, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 3))
                row.addView(left, k.lp(0, WRAP, 1f))
                row.addView(k.endAmount("+${Ui.idr(c.optLong("amountMinor", 0L))}", 13f, k.GREEN), k.lp(WRAP, WRAP, ml = 8))
                histCard.addView(row, MATCH, WRAP)
                if (idx != valid.lastIndex) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    histCard.addView(d, k.lp(MATCH, 1))
                }
            }
        }
        col.addView(histCard, k.lp(MATCH, WRAP))

        val addBtn = k.btnPrimary("+ Tambah setoran") {
            host.open(SavingsContributionPage.newInstance(goalId, name, icon, collected, target))
        }
        col.addView(addBtn, k.lp(MATCH, WRAP, mt = 16))

        // subtle danger link to archive goal
        val archive = k.text("Arsipkan target ini", 12f, k.DANGER, "semi", Gravity.CENTER)
        archive.setPadding(k.dp(8), k.dp(12), k.dp(8), k.dp(12))
        archive.isClickable = true
        archive.setOnClickListener {
            k.confirm("Arsipkan target?", "\"$name\" akan diarsipkan dan tidak tampil di daftar tabungan.", "Arsipkan") {
                Ui.background {
                    val res = host.api.request("DELETE", "/savings-goals/$goalId")
                    Ui.post { if (!alive) return@post
                        if (res.ok) {
                            k.toast("Target diarsipkan.")
                            host.notifyDataChanged()
                            host.onBackPressedDispatcher.onBackPressed()
                        } else {
                            k.toast("Gagal mengarsipkan: " + apiError(res))
                        }
                    }
                }
            }
        }
        col.addView(archive, k.lp(MATCH, WRAP, mt = 6))
        attachRoot(scroll)
    }

    companion object {
        fun newInstance(id: String, name: String, icon: String) = SavingsDetailPage().apply {
            arguments = android.os.Bundle().apply {
                putString("id", id)
                putString("name", name)
                putString("icon", icon)
            }
        }
    }
}

/** "Tambah setoran" form (POST /savings-goals/{id}/contributions). */
class SavingsContributionPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var goalId = ""
    private var goalName = ""
    private var collected = 0L
    private var target = 0L
    private var sourceAccountId: String? = null
    private var saving = false

    override fun reload() {
        goalId = arg("id")
        goalName = arg("name").ifBlank { "Tabungan" }
        collected = arg("collected").toLongOrNull() ?: 0L
        target = arg("target").toLongOrNull() ?: 0L

        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, goalName.uppercase(), "Tambah setoran", null)

        val amountField = k.amountField()
        col.addView(k.fieldLabel("Jumlah setoran"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(amountField.root, k.lp(MATCH, WRAP))
        amountField.edit.setOnFocusChangeListener { _, hasFocus ->
            amountField.root.background = if (hasFocus) k.shape(k.WHITE, 14f, k.PRIMARY, 1.5f) else k.shape(k.WHITE, 14f, k.LINE, 1f)
        }

        // quick amount chips
        val quick = listOf(100_000L to "Rp100rb", 250_000L to "Rp250rb", 500_000L to "Rp500rb", 1_000_000L to "Rp1jt")
        val chipRow = k.row()
        val chipViews = ArrayList<Pair<Long, android.widget.TextView>>()
        fun styleQuick(selected: Long?) {
            chipViews.forEach { (value, tv) ->
                val sel = value == selected
                tv.background = k.rect(if (sel) k.PRIMARY else k.WHITE, 16f, if (sel) null else k.LINE, 1f, ripple = true)
                tv.setTextColor(if (sel) k.WHITE else k.INK)
            }
        }
        quick.forEach { (value, label) ->
            val tv = k.text(label, 12f, k.INK, "semi", Gravity.CENTER, maxLines = 1)
            tv.gravity = Gravity.CENTER
            tv.minHeight = k.dp(36)
            tv.setPadding(k.dp(8), k.dp(7), k.dp(8), k.dp(7))
            tv.isClickable = true
            tv.setOnClickListener {
                amountField.setText(value.toString())
                styleQuick(value)
            }
            chipViews.add(value to tv)
            chipRow.addView(tv, k.lp(0, WRAP, 1f, ml = if (quick.first().first == value) 0 else 8))
        }
        styleQuick(null)
        col.addView(chipRow, k.lp(MATCH, WRAP, mt = 12))

        val accPicker = k.picker("Pilih akun", "Dari akun")
        col.addView(k.fieldLabel("Dari akun"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(accPicker.root, k.lp(MATCH, WRAP))

        val noteField = k.field("Contoh: Setoran bulanan")
        col.addView(k.fieldLabel("Catatan (opsional)"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(noteField.root, k.lp(MATCH, WRAP))

        // info card
        col.addView(k.spacer(16) as View)
        val info = k.row(Gravity.TOP)
        info.background = k.shape(k.BLUE_SOFT, 18f)
        info.setPadding(k.dp(14), k.dp(14), k.dp(14), k.dp(14))
        val infoTile = FrameLayout(k.ctx)
        infoTile.background = k.shape(k.WHITE, 12f)
        infoTile.addView(k.icon(R.drawable.ic_info, 20, k.BLUE), FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
        info.addView(infoTile, k.lp(k.dp(40), k.dp(40), mr = 12))
        val infoCol = k.column()
        infoCol.addView(k.text("Setelah setoran", 12.5f, k.BLUE, "bold"))
        val infoText = k.text("", 11.5f, k.BLUE, lineMult = 1.4f)
        infoCol.addView(infoText, k.lp(MATCH, WRAP, mt = 3))
        info.addView(infoCol, k.lp(0, WRAP, 1f))
        col.addView(info, k.lp(MATCH, WRAP))

        fun refreshInfo() {
            val amount = amountField.text.toLongOrNull() ?: 0L
            val newTotal = collected + amount
            val pct = if (target > 0) (newTotal * 100.0 / target) else 0.0
            infoText.text = "Saldo $goalName menjadi ${Ui.idr(newTotal)} (${pct.toInt().coerceAtMost(100)}% dari target)."
        }
        refreshInfo()

        val saveBtn = k.btnPrimary("Setor sekarang")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)

        amountField.edit.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val current = s?.toString()?.toLongOrNull()
                styleQuick(quick.firstOrNull { it.first == current }?.first)
                refreshInfo()
            }
        })

        apiGet("/accounts", mapOf("limit" to "100")) { res ->
            if (!res.ok) return@apiGet
            val opts = ArrayList<Pair<String, String>>()
            try {
                val root = res.body.trim()
                val arr = if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                    val digits = Ui.optString(a, "accountNumber").filter { it.isDigit() }.takeLast(4)
                    val label = if (digits.isNotEmpty()) "${Ui.optString(a, "name")} •• $digits" else Ui.optString(a, "name")
                    opts.add(Ui.optString(a, "id") to label)
                }
            } catch (_: Exception) {
            }
            accPicker.setOptions(opts, selectFirst = true)
            sourceAccountId = accPicker.selectedKey
            if (opts.isEmpty()) accPicker.placeholder = "Belum ada akun (opsional)"
            accPicker.onPick = { id, _ -> sourceAccountId = id }
        }

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val amount = amountField.text.toLongOrNull() ?: 0L
            if (amount <= 0) { k.toast("Masukkan jumlah setoran"); return@setOnClickListener }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            val body = JSONObject()
                .put("amountMinor", amount)
                .put("contributedAt", LocalDate.now().toString())
            sourceAccountId?.let { body.put("sourceAccountId", it) }
            if (noteField.text.isNotBlank()) body.put("note", noteField.text)
            apiCall("POST", "/savings-goals/$goalId/contributions", body) { res ->
                saving = false
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
                if (res.ok) {
                    k.toast("Setoran berhasil disimpan.")
                    host.notifyDataChanged()
                    host.onBackPressedDispatcher.onBackPressed()
                } else {
                    k.toast("Gagal menyimpan: " + apiError(res))
                }
            }
        }
    }

    companion object {
        fun newInstance(id: String, name: String, icon: String, collected: Long, target: Long) =
            SavingsContributionPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("id", id)
                    putString("name", name)
                    putString("icon", icon)
                    putString("collected", collected.toString())
                    putString("target", target.toString())
                }
            }
    }
}
