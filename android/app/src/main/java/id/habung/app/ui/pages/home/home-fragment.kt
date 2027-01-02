package id.habung.app.ui.pages.home

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.data.ApiResult
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.CarouselIndicatorView
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.PendingReviewUi
import id.habung.app.ui.common.ReviewBundle
import id.habung.app.ui.common.RingDecorView
import id.habung.app.ui.common.TransferHistoryUi
import id.habung.app.ui.common.TxFormat
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.pages.activity.TransactionDetailPage
import id.habung.app.ui.pages.finance.AccountDetailPage
import id.habung.app.ui.pages.finance.AccountFormPage
import id.habung.app.ui.pages.finance.BudgetAddPage
import id.habung.app.ui.pages.finance.BudgetPage
import id.habung.app.ui.pages.finance.SavingsDetailPage
import id.habung.app.ui.pages.finance.SavingsPage
import id.habung.app.ui.pages.finance.SavingsTargetFormPage
import id.habung.app.ui.sheets.WarningSheet
import org.json.JSONArray
import org.json.JSONObject

/** Beranda: balance hero, wallets, budgets, savings and latest transactions. */
class HomeFragment : BasePageFragment() {
    private var lastJson: JSONObject? = null
    private var loadingNow = false
    private var pendingBundle: ReviewBundle? = null
    private var pendingSlot: LinearLayout? = null
    private var pendingSerial = 0

    override fun chrome(): Chrome = Chrome.MAIN
    override fun navTab(): String = "home"
    override fun buildView(root: android.widget.FrameLayout) {}

    override fun reload() {
        loadPendingReview()
        val cached = lastJson
        if (cached == null) {
            attachRoot(k.scroll(loadingView(), 150, 16, 12))
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/dashboard/home") { result ->
            loadingNow = false
            if (result.ok) {
                try {
                    lastJson = result.jsonObject()
                    render(lastJson!!)
                } catch (e: Exception) {
                    showError("Data tidak dapat dibaca: ${e.message}")
                }
            } else if (lastJson == null) {
                showError(apiError(result))
            } else {
                k.toast("Gagal memperbarui: " + apiError(result))
            }
        }
    }

    private fun loadPendingReview() {
        val serial = ++pendingSerial
        apiGet("/transactions/review", emptyMap(), useCache = false) { res ->
            if (serial != pendingSerial) return@apiGet
            pendingBundle = if (res.ok) PendingReviewUi.parseBundle(res) else pendingBundle
            renderPendingIntoSlot()
        }
    }

    private fun renderPendingIntoSlot() {
        val slot = pendingSlot ?: return
        slot.removeAllViews()
        val bundle = pendingBundle ?: return
        if (bundle.items.isEmpty()) return
        slot.addView(k.spacer(18) as View)
        val header = k.row(Gravity.CENTER_VERTICAL)
        header.addView(k.text("Perlu ditinjau", 19f, k.INK, "bold"), 0, WRAP, 1f)
        val countBadge = k.text("${bundle.items.size}", 11f, k.PRIMARY, "bold")
        countBadge.setPadding(k.dp(8), k.dp(3), k.dp(8), k.dp(3))
        countBadge.background = k.shape(k.SOFT_STRONG, 8f)
        header.addView(countBadge, k.lp(WRAP, WRAP, mr = 8))
        val seeAll = k.text("Lihat semua ›", 13f, k.PRIMARY, "semi")
        seeAll.setPadding(k.dp(6), k.dp(4), 0, k.dp(4))
        seeAll.isClickable = true
        seeAll.setOnClickListener {
            host.activityInitialTab = "review"
            host.showTab("activity")
        }
        header.addView(seeAll)
        slot.addView(header, MATCH, WRAP)
        slot.addView(
            k.text("Konfirmasi pembayaran & transaksi baru dari notifikasi atau email.", 12f, k.MUTED, lineMult = 1.3f),
            k.lp(MATCH, WRAP, mt = 4),
        )

        bundle.items.take(3).forEachIndexed { idx, tx ->
            slot.addView(
                PendingReviewUi.compactCard(host, tx, bundle.accounts, bundle.categories),
                k.lp(MATCH, WRAP, mt = 10),
            )
        }
    }

    private fun showError(message: String) {
        val (scroll, col) = bareScroll(120, 18)
        col.addView(k.spacer(40) as View)
        col.addView(errorCard(message) { reload() }, MATCH, WRAP)
        attachRoot(scroll)
    }

    private fun render(json: JSONObject) {
        val hide = json.optBoolean("hideBalance", false)
        val balances = json.optJSONObject("balances") ?: JSONObject()
        val wallets = json.optJSONArray("wallets") ?: JSONArray()
        val budgetSummary = json.optJSONObject("budgetSummary") ?: JSONObject()
        val budgetBars = json.optJSONArray("budgetBars") ?: JSONArray()
        val savings = json.optJSONObject("savings") ?: JSONObject()
        val latest = json.optJSONArray("latestTransactions") ?: JSONArray()

        val (scroll, col) = bareScroll(150, 16)
        scroll.setPadding(0, k.dp(6), 0, k.dp(150))
        col.setPadding(k.dp(16), 0, k.dp(16), 0)

        // ----- hero card -----
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt(), 0xFF06241D.toInt()), 24f, 18, 18)
        val heroTop = k.row()
        heroTop.addView(
            k.text("TOTAL SALDO", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.1f),
            k.lp(0, WRAP, 1f),
        )
        val count = balances.optInt("accountCount", wallets.length())
        val badge = k.text("$count akun", 11f, k.LIME, "semi")
        badge.setPadding(k.dp(10), k.dp(4), k.dp(10), k.dp(4))
        badge.background = k.shape(0xFF1F4A3E.toInt(), 12f)
        heroTop.addView(badge)
        hero.addView(heroTop, MATCH, WRAP)

        val total = balances.optLong("totalBalanceMinor", 0L)
        hero.addView(
            k.autoSize(k.text(if (hide) "Rp••••••••" else Ui.idr(total), 29f, k.WHITE, "bold", maxLines = 1), 18, 29),
            MATCH, WRAP, mt = 8,
        )

        val budgetCount = budgetSummary.optInt("budgetCount", 0)
        if (budgetCount > 0) {
            val used = budgetSummary.optLong("totalUsedMinor", 0L)
            val limit = budgetSummary.optLong("totalLimitMinor", 0L)
            val pct = budgetSummary.optDouble("utilizationPercent", 0.0).toFloat().coerceIn(0f, 100f)
            val usedLine = k.text(
                k.styled("Anggaran terpakai bulan ini ", Ui.idr(used), 12.5f, k.LIME, k.LIME),
                12.5f, k.LIME, "semi",
            )
            hero.addView(usedLine, MATCH, WRAP, mt = 10)
            val infoRow = k.row()
            infoRow.addView(k.text("Dari anggaran ${Ui.idr(limit)}", 11.5f, 0xFFA9C6BA.toInt(), "regular"), 0, WRAP, 1f)
            infoRow.addView(k.text("${pct.toInt()}%", 11.5f, k.LIME, "bold"), k.lp(WRAP, WRAP, ml = 8))
            hero.addView(infoRow, MATCH, WRAP, mt = 6)
            val trackColor = 0x33FFFFFF
            val fillColor = if (Ui.optString(budgetSummary, "status").uppercase() == "EXCEEDED" || pct > 100f) k.RED else k.LIME
            val bar = k.progress(pct, fillColor, trackColor)
            hero.addView(bar, k.lp(MATCH, k.dp(6), mt = 8))
        } else {
            hero.addView(
                k.text("Belum ada anggaran bulan ini. Yuk atur batas pengeluaranmu.", 12f, 0xFFA9C6BA.toInt(), lineMult = 1.35f),
                MATCH, WRAP, mt = 12,
            )
        }
        col.addView(hero, MATCH, WRAP)

        // ----- Dompet saya -----
        col.addView(k.spacer(18) as View)
        col.addView(k.sectionTitle("Dompet saya", "Lihat semua") { host.showTab("manage") }, MATCH, WRAP)
        if (wallets.length() == 0) {
            val emptyWallet = k.card(20f, k.WHITE, 16, 16, k.LINE)
            emptyWallet.addView(k.text("Belum ada akun tersambung", 14f, k.INK, "bold"))
            emptyWallet.addView(
                k.text("Tambahkan bank, e-wallet, atau uang tunai di menu Kelola.", 12f, k.MUTED, lineMult = 1.35f),
                MATCH, WRAP, mt = 4,
            )
            val addBtn = k.btnSoft("+ Tambah akun", 42) { host.open(AccountFormPage()) }
            emptyWallet.addView(addBtn, MATCH, WRAP, mt = 12)
            col.addView(emptyWallet, k.lp(MATCH, WRAP, mt = 10))
        } else {
            val walletItems = ArrayList<JSONObject>()
            for (i in 0 until wallets.length()) {
                wallets.optJSONObject(i)?.let { walletItems.add(it) }
            }
            val hScroll = HorizontalScrollView(k.ctx)
            hScroll.isHorizontalScrollBarEnabled = false
            hScroll.overScrollMode = View.OVER_SCROLL_NEVER
            hScroll.clipToPadding = false
            val gap = 10
            val metrics = k.ctx.resources.displayMetrics
            val containerPx = (metrics.widthPixels - k.dp(32)).coerceAtLeast(k.dp(220))
            val gapPx = k.dp(gap)
            val baseCardWidth = if (walletItems.size <= 1) containerPx else (containerPx - gapPx) / 2
            val cardsRow = LinearLayout(k.ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, k.dp(2), 0, k.dp(6))
            }
            walletItems.forEachIndexed { index, w ->
                val isLast = index == walletItems.lastIndex
                val cardWidth = if (walletItems.size == 2 && index == 1) {
                    containerPx - gapPx - baseCardWidth
                } else {
                    baseCardWidth
                }
                val cardLp = LinearLayout.LayoutParams(cardWidth, WRAP)
                if (!isLast) cardLp.rightMargin = gapPx
                cardsRow.addView(walletCard(w, hide), cardLp)
            }
            hScroll.addView(cardsRow)
            col.addView(hScroll, k.lp(MATCH, WRAP, mt = 8))

            // Scroll indicator only appears when the wallets overflow the viewport. The thumb
            // stretches with the visible fraction and slides with the horizontal scroll offset.
            val indicator = CarouselIndicatorView(k.ctx).apply {
                trackColor = 0xFFDCE7DE.toInt()
                thumbColor = k.DARK
                visibility = View.GONE
            }
            col.addView(indicator, k.lp(k.dp(64), k.dp(5), mt = 7, ml = 2))
            var appliedContainerPx = -1
            fun alignCardsToContainer(availablePx: Int) {
                if (availablePx <= 0 || availablePx == appliedContainerPx) return
                appliedContainerPx = availablePx
                val base = if (walletItems.size <= 1) availablePx else (availablePx - gapPx) / 2
                for (i in 0 until cardsRow.childCount) {
                    val child = cardsRow.getChildAt(i)
                    val w = if (walletItems.size == 2 && i == 1) availablePx - gapPx - base else base
                    val childLp = child.layoutParams as LinearLayout.LayoutParams
                    if (childLp.width != w) {
                        childLp.width = w
                        child.layoutParams = childLp
                    }
                }
            }
            fun updateCarouselIndicator() {
                val viewport = hScroll.width.toFloat()
                val content = cardsRow.width.toFloat()
                if (viewport <= 0f || content <= viewport + 1f) {
                    indicator.visibility = View.GONE
                    return
                }
                indicator.visibility = View.VISIBLE
                val maxScroll = (content - viewport).coerceAtLeast(1f)
                indicator.visibleFraction = viewport / content
                indicator.scrollFraction = hScroll.scrollX / maxScroll
            }
            hScroll.setOnScrollChangeListener { _, _, _, _, _ -> updateCarouselIndicator() }
            hScroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                alignCardsToContainer(hScroll.width)
                updateCarouselIndicator()
            }
            cardsRow.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateCarouselIndicator() }
            hScroll.post { updateCarouselIndicator() }
        }

        // ----- Perlu ditinjau (di bawah Dompet saya) -----
        val pendingHolder = k.column()
        pendingSlot = pendingHolder
        col.addView(pendingHolder, MATCH, WRAP)
        renderPendingIntoSlot()

        // ----- Anggaran bulan ini -----
        col.addView(k.spacer(18) as View)
        col.addView(k.sectionTitle("Anggaran bulan ini", "Detail") { host.open(BudgetPage()) }, MATCH, WRAP)
        val budgetCard = k.card(20f, k.WHITE, 16, 15, k.LINE)
        if (budgetBars.length() == 0) {
            budgetCard.addView(k.text("Belum ada anggaran", 14f, k.INK, "bold"))
            budgetCard.addView(
                k.text("Tentukan batas pengeluaran per kategori agar keuanganmu lebih terkendali.", 12f, k.MUTED, lineMult = 1.35f),
                MATCH, WRAP, mt = 4,
            )
            budgetCard.addView(k.btnSoft("+ Tambah anggaran", 42) { host.open(BudgetAddPage()) }, k.lp(MATCH, WRAP, mt = 12))
        } else {
            val countBars = minOf(budgetBars.length(), 3)
            for (i in 0 until countBars) {
                val b = budgetBars.optJSONObject(i) ?: continue
                if (i > 0) budgetCard.addView(k.spacer(14) as View)
                val name = Ui.optString(b, "categoryName").ifBlank { "Anggaran" }
                val amount = b.optLong("amountMinor", 0L)
                val used = b.optLong("usedMinor", 0L)
                val remaining = b.optLong("remainingMinor", amount - used)
                val pct = b.optDouble("utilizationPercent", 0.0).toFloat()
                val top = k.row()
                top.addView(k.text(name, 14f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
                val sisaLabel = if (remaining >= 0) "Sisa " + Ui.idr(remaining) else "Lewat " + Ui.idr(-remaining)
                top.addView(k.text(sisaLabel, 12.5f, if (remaining >= 0) k.PRIMARY else k.RED, "semi"))
                budgetCard.addView(top, MATCH, WRAP)
                val fill = when {
                    pct > 100f -> k.RED
                    pct >= 80f -> k.WARN
                    else -> k.PRIMARY
                }
                budgetCard.addView(k.progress(pct, fill), k.lp(MATCH, k.dp(6), mt = 8))
                budgetCard.addView(
                    k.text("${Ui.idr(used)} terpakai dari ${Ui.idr(amount)}", 11.5f, k.MUTED),
                    MATCH, WRAP, mt = 7,
                )
            }
            budgetCard.isClickable = true
            budgetCard.setOnClickListener { host.open(BudgetPage()) }
        }
        col.addView(budgetCard, k.lp(MATCH, WRAP, mt = 10))

        // ----- Kantong tabungan -----
        col.addView(k.spacer(18) as View)
        col.addView(k.sectionTitle("Kantong tabungan", "Lihat tujuan") { host.open(SavingsPage()) }, MATCH, WRAP)
        val savingCard = k.card(20f, k.WHITE, 14, 14, k.LINE)
        val savingItems = savings.optJSONArray("items") ?: JSONArray()
        if (savings.optBoolean("empty", savingItems.length() == 0) || savingItems.length() == 0) {
            savingCard.addView(k.text("Belum ada target tabungan", 14f, k.INK, "bold"))
            savingCard.addView(
                k.text("Mulai sisihkan uang untuk tujuanmu, sekecil apa pun itu.", 12f, k.MUTED, lineMult = 1.35f),
                MATCH, WRAP, mt = 4,
            )
            savingCard.addView(k.btnSoft("+ Buat target tabungan", 42) { host.open(SavingsTargetFormPage()) }, k.lp(MATCH, WRAP, mt = 12))
        } else {
            val countS = minOf(savingItems.length(), 2)
            for (i in 0 until countS) {
                val item = savingItems.optJSONObject(i) ?: continue
                if (i > 0) savingCard.addView(k.spacer(12) as View)
                val row = k.row()
                row.addView(k.iconTile(Icons.category(Ui.optString(item, "icon")), k.LIME, k.DARK, 48, 16f, 24), k.lp(k.dp(48), k.dp(48), mr = 12))
                val c = k.column()
                val top = k.row()
                top.addView(k.text(Ui.optString(item, "name"), 14f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
                top.addView(k.text("${item.optDouble("percentage", 0.0).toInt()}%", 12.5f, k.PRIMARY, "bold"))
                c.addView(top, MATCH, WRAP)
                val pct = item.optDouble("percentage", 0.0).toFloat()
                c.addView(k.progress(pct, if (item.optBoolean("reached")) k.GREEN_ACCENT else k.PRIMARY), k.lp(MATCH, k.dp(6), mt = 6))
                c.addView(
                    k.text("${Ui.idr(item.optLong("collectedMinor", 0L))} / ${Ui.idr(item.optLong("targetAmountMinor", 0L))}", 11.5f, k.MUTED),
                    MATCH, WRAP, mt = 6,
                )
                row.addView(c, k.lp(0, WRAP, 1f))
                val id = Ui.optString(item, "id")
                row.isClickable = true
                row.setOnClickListener { host.open(SavingsDetailPage.newInstance(id, Ui.optString(item, "name"), Ui.optString(item, "icon"))) }
                savingCard.addView(row, MATCH, WRAP)
            }
        }
        col.addView(savingCard, k.lp(MATCH, WRAP, mt = 10))

        // ----- Transaksi terbaru -----
        col.addView(k.spacer(18) as View)
        col.addView(k.sectionTitle("Transaksi terbaru", "Lihat semua") { host.showTab("activity") }, MATCH, WRAP)
        val txCard = k.card(20f, k.WHITE, 0, 4, k.LINE)
        if (latest.length() == 0) {
            val empty = k.column()
            empty.setPadding(k.dp(16), k.dp(16), k.dp(16), k.dp(16))
            empty.addView(k.text("Belum ada transaksi", 14f, k.INK, "bold"))
            empty.addView(k.text("Transaksi yang kamu catat akan tampil di sini.", 12f, k.MUTED), k.lp(MATCH, WRAP, mt = 4))
            txCard.addView(empty, MATCH, WRAP)
        } else {
            val shown = ArrayList<JSONObject>()
            val seenGroups = HashSet<String>()
            for (i in 0 until latest.length()) {
                val tx = latest.optJSONObject(i) ?: continue
                if (TransferHistoryUi.isDuplicate(tx, seenGroups)) continue
                shown.add(tx)
                if (shown.size >= 5) break
            }
            shown.forEachIndexed { idx, tx ->
                if (TransferHistoryUi.isTransfer(tx)) {
                    txCard.addView(
                        TransferHistoryUi.row(
                            host,
                            tx,
                            hide,
                            forceExpanded = true,
                            hideToggle = true,
                            flatChildren = true,
                            showDateTime = true,
                        ),
                        MATCH,
                        WRAP,
                    )
                } else {
                    txCard.addView(txRow(tx, hide), MATCH, WRAP)
                }
                if (idx != shown.lastIndex) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    txCard.addView(d, k.lp(MATCH, 1, ml = 16, mr = 16))
                }
            }
        }
        col.addView(txCard, k.lp(MATCH, WRAP, mt = 10))

        attachRoot(scroll)

        maybeWarnBudget(budgetBars)
    }

    private fun walletCard(w: JSONObject, hide: Boolean): FrameLayout {
        val code = Ui.optString(w, "institutionCode").ifBlank { Ui.optString(w, "institutionName") }
        val (start, end) = Icons.walletGradient(code, Ui.optString(w, "color"))
        val frame = FrameLayout(k.ctx)
        frame.background = k.gradientCard(intArrayOf(start, end), 18f).background
        frame.clipToOutline = true
        val decor = RingDecorView(k.ctx)
        decor.ringColor = 0x14FFFFFF
        frame.addView(decor, FrameLayout.LayoutParams(MATCH, MATCH))
        val c = k.column()
        c.setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12))
        val top = k.row()
        val brand = Ui.optString(w, "institutionName").ifBlank { Ui.optString(w, "name") }
            .removePrefix("Bank ").replace("Bank ", "").ifBlank { Ui.optString(w, "name") }
        top.addView(k.text(brand, 14f, k.WHITE, "bold", maxLines = 1), 0, WRAP, 1f)
        val digits = Ui.optString(w, "accountNumber").filter { it.isDigit() }.takeLast(4)
        if (digits.isNotEmpty()) top.addView(k.text("•• $digits", 11f, 0xCCFFFFFF.toInt(), "semi"))
        c.addView(top, MATCH, WRAP)
        val mid = k.row()
        mid.setPadding(0, k.dp(8), 0, 0)
        val chip = FrameLayout(k.ctx)
        chip.background = k.shape(0x33FFFFFF, 6f)
        val chipIcon = k.icon(
            when (Ui.optString(w, "type").uppercase()) {
                "EWALLET" -> R.drawable.ic_wallet
                "CASH" -> R.drawable.ic_coin
                else -> R.drawable.ic_contactless
            },
            14, 0xFFF4EBD8.toInt(),
        )
        chip.addView(chipIcon, FrameLayout.LayoutParams(k.dp(14), k.dp(14), Gravity.CENTER))
        mid.addView(chip, k.lp(k.dp(26), k.dp(18), mr = 8))
        mid.addView(k.text(Ui.optString(w, "name"), 12f, k.WHITE, "semi", maxLines = 1), 0, WRAP, 1f)
        c.addView(mid, MATCH, WRAP)
        c.addView(k.spacer(8) as View)
        val holder = Ui.optString(w, "holderName")
        if (holder.isNotBlank()) {
            c.addView(k.text(holder, 10.5f, 0xB3FFFFFF.toInt(), maxLines = 1), MATCH, WRAP)
        }
        val balanceText = if (hide) "Rp••••••" else Ui.idr(w.optLong("currentBalanceMinor", 0L))
        val balanceSize = when {
            balanceText.length >= 13 -> 13
            balanceText.length >= 11 -> 15
            else -> 17
        }
        c.addView(
            k.autoSize(k.text(balanceText, balanceSize.toFloat(), k.WHITE, "bold", maxLines = 1), 9, balanceSize),
            MATCH, WRAP, mt = 6,
        )
        frame.addView(c, FrameLayout.LayoutParams(MATCH, WRAP))
        val id = Ui.optString(w, "id")
        frame.isClickable = true
        frame.setOnClickListener { host.open(AccountDetailPage.newInstance(id)) }
        return frame
    }

    private fun txRow(tx: JSONObject, hide: Boolean): LinearLayout {
        val type = tx.optString("type", "EXPENSE")
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val catColor = try {
            Color.parseColor(Ui.optString(cat, "color").orEmpty())
        } catch (_: Exception) {
            k.PRIMARY
        }
        val tint = if (catColor == k.WHITE || catColor == k.BG) k.PRIMARY else catColor
        val tileBg = k.tintBg(tint, 0.85f)
        val row = k.row()
        row.setPadding(k.dp(16), k.dp(12), k.dp(16), k.dp(12))
        row.addView(k.iconTile(TxFormat.icon(type, Ui.optString(cat, "icon")), tileBg, tint, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val col = k.column()
        val title = Ui.optString(tx, "description").ifBlank { Ui.optString(cat, "name").orEmpty().ifBlank { "Transaksi" } }
        col.addView(k.text(title, 13.5f, k.INK, "bold", maxLines = 1), MATCH, WRAP)
        val catName = Ui.optString(cat, "name").orEmpty().ifBlank { null }
        val counterpartName = Ui.optString(tx.optJSONObject("transferCounterpart"), "name")
        val occurredLabel = Ui.formatDateTimeCompact(Ui.optString(tx, "occurredAt"))
        val sub = when {
            occurredLabel.isNotBlank() -> occurredLabel
            counterpartName.isNotBlank() && type.uppercase().startsWith("TRANSFER") -> {
                val own = Ui.optString(acc, "name")
                if (type.uppercase() == "TRANSFER_OUT") "$own → $counterpartName" else "$counterpartName → $own"
            }
            else -> TxFormat.subtitle(type, Ui.optString(acc, "name"), catName)
        }
        col.addView(k.text(sub, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(col, k.lp(0, WRAP, 1f))
        val amount = tx.optLong("amountMinor", 0L)
        val amountText = if (hide) {
            if (type.uppercase() == "EXPENSE") "-Rp••••" else "+Rp••••"
        } else {
            TxFormat.amount(type, amount)
        }
        row.addView(k.endAmount(amountText, 13f, TxFormat.color(type, k)), k.lp(WRAP, WRAP, ml = 8))
        if (Ui.optString(tx, "id").isNotBlank()) {
            row.isClickable = true
            row.setOnClickListener { host.open(TransactionDetailPage.newInstance(tx)) }
        }
        return row
    }

    private fun maybeWarnBudget(budgetBars: JSONArray) {
        if (host.warnedBudgetThisSession) return
        var worst: JSONObject? = null
        for (i in 0 until budgetBars.length()) {
            val b = budgetBars.optJSONObject(i) ?: continue
            val pct = b.optDouble("utilizationPercent", 0.0)
            val status = Ui.optString(b, "status").uppercase()
            if (pct >= 80.0 || status == "WARNING" || status == "EXCEEDED") {
                if (worst == null || pct > worst!!.optDouble("utilizationPercent", 0.0)) worst = b
            }
        }
        val bar = worst ?: return
        host.warnedBudgetThisSession = true
        val pct = bar.optDouble("utilizationPercent", 0.0)
        val name = Ui.optString(bar, "categoryName").ifBlank { "kategori" }
        val over = pct > 100.0 || Ui.optString(bar, "status").uppercase() == "EXCEEDED"
        val remaining = bar.optLong("remainingMinor", 0L)
        val title = if (over) "Anggaran $name terlampaui" else "Anggaran $name hampir habis"
        val message = if (over) {
            "Kamu sudah memakai ${pct.toInt()}% anggaran $name. Pengeluaran melebihi batas sebesar ${Ui.idr(-remaining)}."
        } else {
            "Kamu sudah memakai ${pct.toInt()}% anggaran $name. Sisa ${Ui.idr(remaining)} sampai akhir periode."
        }
        val endDate = Ui.formatDate(Ui.optString(bar, "periodEnd").take(10))
        val suffix = if (endDate != "-") " Periode berakhir $endDate." else ""
        WarningSheet.show(
            host = host,
            title = title,
            message = message + suffix,
            percent = pct.toFloat(),
            primaryLabel = "Kelola anggaran",
            onPrimary = { host.open(BudgetPage()) },
            secondaryLabel = "Mengerti",
        )
    }
}
