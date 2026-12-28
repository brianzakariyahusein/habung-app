package id.habung.app.ui.pages.finance

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.SparklineView
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun formatPrice(value: Double): String {
    if (value >= 1_000_000_000.0) return Ui.idrCompact(value.toLong())
    return if (value == Math.floor(value)) Ui.idr(value.toLong()) else String.format(Locale("id", "ID"), "Rp%,.2f", value)
}

internal fun formatChangePercent(value: Double?): String {
    if (value == null) return "-"
    return String.format(Locale("id", "ID"), "%+.2f%%", value).replace('.', ',')
}

/** Investments: portfolio summary, asset allocation and shortcut to record/market. */
class InvestmentsPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var lastPortfolio: JSONObject? = null
    private var historyValues: List<Float> = emptyList()
    private var historyLoaded = false
    private var loadingNow = false
    private var chartView: SparklineView? = null
    private var monthViews: Pair<android.widget.TextView, android.widget.TextView>? = null

    override fun reload() {
        if (lastPortfolio == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/investments/portfolio") { res ->
            loadingNow = false
            if (res.ok) {
                lastPortfolio = res.jsonObject()
                historyLoaded = false
                render(lastPortfolio!!)
                loadSparkline(lastPortfolio!!)
            } else if (lastPortfolio == null) {
                val (scroll, col) = bareScroll(150, 18)
                header(col, "RENCANA KEUANGAN", "Investasi", null)
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui portofolio: " + apiError(res))
            }
        }
    }

    private fun loadSparkline(portfolio: JSONObject) {
        val holdings = portfolio.optJSONArray("holdings") ?: JSONArray()
        val firstId = Ui.optString(holdings.optJSONObject(0), "instrumentId").orEmpty()
        if (firstId.isBlank()) return
        apiGet("/instruments/$firstId/history", mapOf("period" to "1M")) { res ->
            if (!res.ok) return@apiGet
            try {
                val pts = res.jsonObject().optJSONArray("points") ?: JSONArray()
                val vals = ArrayList<Float>()
                var firstAt = ""
                var lastAt = ""
                for (i in 0 until pts.length()) {
                    val pt = pts.optJSONObject(i) ?: continue
                    vals.add(pt.optDouble("price", 0.0).toFloat())
                    if (i == 0) firstAt = Ui.optString(pt, "quotedAt")
                    lastAt = Ui.optString(pt, "quotedAt")
                }
                if (vals.size >= 2 && chartView != null) {
                    historyValues = vals
                    historyLoaded = true
                    chartView?.values = vals
                    monthViews?.let { (l, r) ->
                        l.text = monthAbbr(firstAt)
                        r.text = monthAbbr(lastAt)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun monthAbbr(iso: String): String {
        return try {
            val date = Instant.parse(iso).atZone(ZoneId.of("Asia/Jakarta")).toLocalDate()
            Ui.formatDate(date, "MMM").uppercase()
        } catch (_: Exception) {
            ""
        }
    }

    private fun render(p: JSONObject) {
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        header(col, "RENCANA KEUANGAN", "Investasi", "Pantau alokasi dan nilai portofolio.")
        val holdings = p.optJSONArray("holdings") ?: JSONArray()

        if (p.optBoolean("empty", holdings.length() == 0) || holdings.length() == 0) {
            col.addView(emptyIllustration(R.drawable.ic_wallet, 110), k.lp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, mt = 30))
            col.addView(k.text("Belum ada investasi", 18f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
            col.addView(
                k.text("Catat reksa dana, saham, emas, atau kripto untuk melihat modal, nilai, dan untung-ruginya.", 13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
                k.lp(MATCH, WRAP, mt = 8, mb = 18),
            )
            col.addView(k.btnPrimary("+ Catat investasi pertama") { host.open(InvestmentRecordPage()) }, k.lp(MATCH, WRAP))
            col.addView(k.btnSoft("Lihat pasar") { host.open(MarketPage()) }, k.lp(MATCH, WRAP, mt = 10))
            attachRoot(scroll)
            return
        }

        col.addView(k.spacer(14) as View)
        val total = p.optLong("totalMarketValueMinor", 0L)
        val pnl = p.optLong("totalUnrealizedPnlMinor", 0L)
        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        hero.addView(k.text("NILAI PORTOFOLIO", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f))
        hero.addView(k.text(Ui.idr(total), 27f, k.WHITE, "bold"), k.lp(WRAP, WRAP, mt = 8))
        val pnlLine = k.row()
        pnlLine.setPadding(0, k.dp(8), 0, 0)
        val pnlColor = if (pnl >= 0) k.LIME else 0xFFFFB4A3.toInt()
        pnlLine.addView(k.icon(if (pnl >= 0) R.drawable.ic_arrow_up else R.drawable.ic_arrow_dn, 14, pnlColor), k.lp(k.dp(14), k.dp(14), mr = 4))
        val pnlSuffix = if (pnl >= 0) " sejak pembelian" else " sejak pembelian"
        val pnlSign = if (pnl >= 0) "+" else "-"
        pnlLine.addView(k.text("$pnlSign${Ui.idr(Math.abs(pnl))}$pnlSuffix", 12f, pnlColor, "semi"))
        hero.addView(pnlLine, MATCH, WRAP)

        val chart = SparklineView(k.ctx)
        chart.lineColor = k.LIME
        chart.fillArea = true
        chart.strokeDp = 2.2f
        chart.values = if (historyLoaded && historyValues.size >= 2) historyValues else listOf(total.toFloat() * 0.92f, total.toFloat() * 0.95f, total.toFloat() * 0.93f, total.toFloat() * 0.98f, total.toFloat() * 1.0f)
        chartView = chart
        hero.addView(chart, k.lp(MATCH, k.dp(64), mt = 14))
        val months = k.row()
        val mLeft = k.text(if (historyLoaded) "" else "1 BLN", 10f, 0xFFA9C6BA.toInt(), "semi", spacing = 0.06f)
        val mRight = k.text(if (historyLoaded) "" else "KINI", 10f, 0xFFA9C6BA.toInt(), "semi", spacing = 0.06f)
        months.addView(mLeft, 0, WRAP, 1f)
        months.addView(mRight)
        monthViews = Pair(mLeft, mRight)
        hero.addView(months, k.lp(MATCH, WRAP, mt = 6))
        col.addView(hero, k.lp(MATCH, WRAP))

        // allocation
        col.addView(k.spacer(14) as View)
        val allocCard = k.card(22f, k.WHITE, 16, 16, k.LINE)
        allocCard.addView(k.text("Alokasi aset", 16f, k.INK, "bold"))
        val alloc = p.optJSONObject("allocationByAsset") ?: JSONObject()
        data class Bucket(val type: String, val value: Long, val percent: Double)
        val buckets = ArrayList<Bucket>()
        val keys = alloc.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val o = alloc.optJSONObject(key) ?: continue
            buckets.add(Bucket(key, o.optLong("valueMinor", 0L), o.optDouble("percent", 0.0)))
        }
        buckets.sortByDescending { it.value }
        // stacked bar
        val barRow = k.row(Gravity.CENTER_VERTICAL)
        barRow.setPadding(0, k.dp(12), 0, k.dp(10))
        val segColors = listOf(k.PRIMARY, 0xFF3E8E79.toInt(), 0xFF7DB7A4.toInt(), 0xFFB4D8C8.toInt(), 0xFFD5E7DB.toInt())
        buckets.forEachIndexed { idx, b ->
            val seg = View(k.ctx)
            seg.setBackgroundColor(segColors[idx % segColors.size])
            val weight = (b.percent.toFloat() / 100f).coerceAtLeast(0.02f)
            barRow.addView(seg, k.lp(0, k.dp(8), weight, mr = if (idx == buckets.lastIndex) 0 else 3))
        }
        allocCard.addView(barRow, MATCH, WRAP)

        buckets.forEachIndexed { idx, b ->
            val row = k.row()
            row.setPadding(0, k.dp(9), 0, k.dp(9))
            row.isClickable = true
            row.addView(k.iconTile(Icons.assetIcon(b.type), Icons.assetTileBg(b.type), Icons.assetTint(b.type), 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
            val c = k.column()
            c.addView(k.text(bucketLabel(alloc.optJSONObject(b.type), b.type, holdings), 13.5f, k.INK, "bold", maxLines = 1))
            c.addView(k.text("${Ui.trimZeros(b.percent)}% dari portofolio", 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 2))
            row.addView(c, k.lp(0, WRAP, 1f))
            row.addView(k.text(Ui.idr(b.value), 13f, k.INK, "bold"), k.lp(WRAP, WRAP, ml = 8))
            // jump to first holding of this asset type
            var target: JSONObject? = null
            for (i in 0 until holdings.length()) {
                val h = holdings.optJSONObject(i) ?: continue
                if (Ui.optString(h, "assetType").uppercase() == b.type.uppercase()) { target = h; break }
            }
            val t = target
            if (t != null) {
                row.setOnClickListener { host.open(InstrumentDetailPage.newInstance(Ui.optString(t, "instrumentId"), Ui.optString(t, "symbol"))) }
            }
            allocCard.addView(row, MATCH, WRAP)
            if (idx != buckets.lastIndex) {
                val d = View(k.ctx)
                d.setBackgroundColor(k.LINE)
                allocCard.addView(d, k.lp(MATCH, 1))
            }
        }
        col.addView(allocCard, k.lp(MATCH, WRAP, mt = 2))

        val recordBtn = k.btnPrimary("+ Catat investasi") { host.open(InvestmentRecordPage()) }
        col.addView(recordBtn, k.lp(MATCH, WRAP, mt = 16))
        val marketLink = k.text("Lihat pasar ›", 12.5f, k.PRIMARY, "semi", Gravity.CENTER)
        marketLink.setPadding(k.dp(8), k.dp(12), k.dp(8), k.dp(12))
        marketLink.isClickable = true
        marketLink.setOnClickListener { host.open(MarketPage()) }
        col.addView(marketLink, k.lp(MATCH, WRAP, mt = 4))

        val disclaimer = Ui.optString(p, "disclaimer")
        if (disclaimer.isNotBlank()) {
            col.addView(k.text(disclaimer, 11f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 4))
        }
        attachRoot(scroll)
    }

    private fun bucketLabel(bucket: JSONObject?, type: String, holdings: JSONArray): String {
        val base = Icons.assetTypeLabel(type)
        if (type.uppercase() != "STOCK") return base
        // "Saham BBCA" when only one stock is held.
        var count = 0
        var symbol = ""
        for (i in 0 until holdings.length()) {
            val h = holdings.optJSONObject(i) ?: continue
            if (Ui.optString(h, "assetType").uppercase() == "STOCK") {
                count++
                symbol = Ui.optString(h, "symbol")
            }
        }
        return if (count == 1 && symbol.isNotBlank()) "$base $symbol" else base
    }
}

/** "Pasar" page: latest instrument prices with asset-type filters. */
class MarketPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var filterType: String? = null
    private var serial = 0

    override fun reload() {
        load()
    }

    private fun load() {
        val s = ++serial
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        header(col, "INVESTASI", "Pasar", "Harga terbaru instrumenmu.")
        val body = k.column()
        body.addView(loadingView(), MATCH, WRAP)
        col.addView(body, k.lp(MATCH, WRAP, mt = 14))
        attachRoot(scroll)

        val q = if (filterType != null) mapOf("assetType" to filterType!!) else emptyMap()
        apiGet("/instruments", q) { res ->
            if (s != serial) return@apiGet
            body.removeAllViews()
            if (!res.ok) {
                body.addView(errorCard(apiError(res)) { load() }, k.lp(MATCH, WRAP, mt = 8))
                return@apiGet
            }
            val list = try {
                res.jsonObject().optJSONArray("data") ?: JSONArray()
            } catch (_: Exception) {
                JSONArray()
            }
            renderInto(body, list)
        }
    }

    private fun renderInto(body: LinearLayout, all: JSONArray) {
        // freshness strip based on newest LIVE quote
        var newest: Instant? = null
        var anyLive = false
        for (i in 0 until all.length()) {
            val it = all.optJSONObject(i) ?: continue
            if (Ui.optString(it, "freshness").uppercase() == "LIVE") {
                anyLive = true
                Ui.optString(it, "quotedAt").takeIf { q -> q.isNotBlank() }?.let { q ->
                    try {
                        val inst = Instant.parse(q)
                        if (newest == null || inst.isAfter(newest)) newest = inst
                    } catch (_: Exception) {
                    }
                }
            }
        }
        if (newest == null) {
            for (i in 0 until all.length()) {
                val it = all.optJSONObject(i) ?: continue
                Ui.optString(it, "quotedAt").takeIf { q -> q.isNotBlank() }?.let { q ->
                    try {
                        val inst = Instant.parse(q)
                        if (newest == null || inst.isAfter(newest)) newest = inst
                    } catch (_: Exception) {
                    }
                }
            }
        }
        val timeText = newest?.let {
            DateTimeFormatter.ofPattern("HH.mm").withZone(ZoneId.of("Asia/Jakarta")).format(it)
        }
        val strip = k.row()
        strip.background = k.shape(0xFFE3F4EA.toInt(), 16f)
        strip.setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12))
        val dot = View(k.ctx)
        dot.background = k.circleBg(if (anyLive) k.GREEN else k.WARN, 8, rippleColor = null)
        strip.addView(dot, k.lp(k.dp(8), k.dp(8), mr = 8))
        val statusLabel = when {
            anyLive && timeText != null -> "Data langsung · diperbarui $timeText WIB"
            timeText != null -> "Data terakhir · diperbarui $timeText WIB"
            else -> "Harga terbaru instrumen"
        }
        strip.addView(k.text(statusLabel, 12f, k.GREEN, "semi"))
        body.addView(strip, k.lp(MATCH, WRAP, mt = 14))

        // filter chips
        val chipRow = k.row()
        chipRow.setPadding(0, k.dp(12), 0, k.dp(12))
        val filters = listOf<Pair<String?, String>>(null to "Semua", "STOCK" to "Saham", "CRYPTO" to "Kripto", "GOLD" to "Emas")
        filters.forEach { (code, label) ->
            val sel = filterType == code
            val tv = k.text(label, 12f, if (sel) k.WHITE else k.INK, "semi", Gravity.CENTER, maxLines = 1)
            tv.gravity = Gravity.CENTER
            tv.minHeight = k.dp(36)
            tv.setPadding(k.dp(14), k.dp(8), k.dp(14), k.dp(8))
            tv.background = k.rect(if (sel) k.PRIMARY else k.WHITE, 16f, if (sel) null else k.LINE, 1f, ripple = true)
            tv.isClickable = true
            tv.setOnClickListener {
                if (filterType != code) {
                    filterType = code
                    load()
                }
            }
            chipRow.addView(tv, k.lp(WRAP, WRAP, mr = 8))
        }
        body.addView(chipRow, k.lp(MATCH, WRAP))

        // list card
        val card = k.card(22f, k.WHITE, 0, 4, k.LINE)
        if (all.length() == 0) {
            val empty = k.column()
            empty.setPadding(k.dp(16), k.dp(18), k.dp(16), k.dp(18))
            empty.addView(k.text("Belum ada instrumen untuk kategori ini", 14f, k.INK, "bold"))
            body.addView(k.card(22f, k.WHITE, 16, 16, k.LINE).apply { addView(empty) }, k.lp(MATCH, WRAP))
        } else {
            for (i in 0 until all.length()) {
                val it = all.optJSONObject(i) ?: continue
                val price = it.optDouble("price", 0.0)
                val prev = it.optDouble("previousClose", price)
                val chg = if (it.isNull("changePercent")) null else it.optDouble("changePercent", 0.0)
                val pos = chg != null && chg >= 0.0
                val row = k.row()
                row.setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12))
                row.isClickable = true
                val left = k.column()
                left.addView(k.text(Ui.optString(it, "symbol"), 14.5f, k.INK, "bold", maxLines = 1))
                left.addView(k.text(Ui.optString(it, "name"), 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
                row.addView(left, k.lp(0, WRAP, 1f))
                // tiny trend sparkline
                val spark = SparklineView(k.ctx)
                spark.strokeDp = 1.8f
                spark.lineColor = if (pos) k.GREEN_ACCENT else k.RED
                spark.values = if (prev > 0 && price > 0) listOf(prev.toFloat(), price.toFloat()) else emptyList()
                row.addView(spark, k.lp(k.dp(52), k.dp(26), mr = 10))
                val right = k.column()
                right.gravity = Gravity.END
                val priceText = formatPrice(price)
                right.addView(k.text(priceText, 14f, k.INK, "bold", Gravity.END, maxLines = 1))
                val badge = k.text(formatChangePercent(chg), 10.5f, if (pos) k.GREEN else k.RED, "bold", Gravity.CENTER)
                badge.setPadding(k.dp(7), k.dp(3), k.dp(7), k.dp(3))
                badge.background = k.shape(if (pos) 0xFFDDF1E5.toInt() else 0xFFFBE5E0.toInt(), 8f)
                right.addView(badge, k.lp(WRAP, WRAP, mt = 4, gravity = Gravity.END))
                row.addView(right, k.lp(WRAP, WRAP, ml = 4))
                val instId = Ui.optString(it, "id")
                val sym = Ui.optString(it, "symbol")
                row.setOnClickListener { host.open(InstrumentDetailPage.newInstance(instId, sym)) }
                card.addView(row, k.lp(MATCH, WRAP))
                if (i != all.length() - 1) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    card.addView(d, k.lp(MATCH, 1, ml = 14, mr = 14))
                }
            }
            body.addView(card, k.lp(MATCH, WRAP))
        }

        // info card
        val info = k.row(Gravity.TOP)
        info.background = k.shape(k.BLUE_SOFT, 18f)
        info.setPadding(k.dp(14), k.dp(14), k.dp(14), k.dp(14))
        val infoTile = FrameLayout(k.ctx)
        infoTile.background = k.shape(k.WHITE, 12f)
        infoTile.addView(k.icon(R.drawable.ic_info, 20, k.BLUE), FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
        info.addView(infoTile, k.lp(k.dp(40), k.dp(40), mr = 12))
        val infoCol = k.column()
        infoCol.addView(k.text("Reksa dana & obligasi", 12.5f, k.BLUE, "bold"))
        infoCol.addView(k.text("Nilainya diperbarui sekali sehari setelah NAB resmi terbit.", 11.5f, k.BLUE, lineMult = 1.4f), k.lp(MATCH, WRAP, mt = 3))
        info.addView(infoCol, k.lp(0, WRAP, 1f))
        body.addView(info, k.lp(MATCH, WRAP, mt = 14))
    }
}

/** Instrument detail: price hero, history chart, holdings position and record action. */
class InstrumentDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var instrumentId = ""
    private var instrument: JSONObject? = null
    private var historyValues: List<Float> = emptyList()
    private var period = "1M"
    private var historyNote: String = ""
    private var serial = 0
    private var chartView: SparklineView? = null
    private var rendered = false
    private var loadingNow = false

    override fun reload() {
        if (instrumentId.isBlank()) instrumentId = arg("instrumentId")
        if (instrumentId.isBlank()) return
        if (!rendered) {
            val (scroll, col) = bareScroll(150, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        val s = ++serial
        apiGet("/instruments/$instrumentId") { res ->
            if (s != serial) return@apiGet
            loadingNow = false
            if (res.ok) {
                instrument = res.jsonObject()
                rendered = true
                loadHistory(false)
            } else if (!rendered) {
                val (scroll, col) = bareScroll(150, 20)
                header(col, "INVESTASI", arg("symbol").ifBlank { "Instrumen" }, null)
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui: " + apiError(res))
            }
        }
    }

    private fun loadHistory(refetchInstrument: Boolean) {
        val s = serial
        apiGet("/instruments/$instrumentId/history", mapOf("period" to period)) { res ->
            if (s != serial) return@apiGet
            val vals = ArrayList<Float>()
            historyNote = ""
            if (res.ok) {
                try {
                    val json = res.jsonObject()
                    val pts = json.optJSONArray("points") ?: JSONArray()
                    for (i in 0 until pts.length()) {
                        val pt = pts.optJSONObject(i) ?: continue
                        vals.add(pt.optDouble("price", 0.0).toFloat())
                    }
                    if (vals.isEmpty()) historyNote = Ui.optString(json, "message")
                } catch (_: Exception) {
                }
            }
            historyValues = vals
            render()
        }
    }

    private fun render() {
        val it = instrument ?: return
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        val symbol = Ui.optString(it, "symbol").ifBlank { arg("symbol") }
        val assetType = Ui.optString(it, "assetType")
        header(col, Icons.assetTypeLabel(assetType).uppercase(), symbol, Ui.optString(it, "name"))
        col.addView(k.spacer(14) as View)

        val price = it.optDouble("price", 0.0)
        val prev = it.optDouble("previousClose", price)
        val chg = if (it.isNull("changePercent")) null else it.optDouble("changePercent", 0.0)
        val positive = chg == null || chg >= 0.0
        val live = Ui.optString(it, "freshness").uppercase() == "LIVE"
        val priceAvailable = it.optBoolean("priceAvailable", true)

        val hero = k.gradientCard(intArrayOf(0xFF0D3B30.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        val top = k.row()
        top.addView(k.text("HARGA TERKINI", 11f, 0xFFC9E7D4.toInt(), "bold", spacing = 0.09f), 0, WRAP, 1f)
        val pill = k.row(Gravity.CENTER)
        pill.background = k.shape(if (live) 0xFF1F4A3E.toInt() else 0xFF4A3D22.toInt(), 12f)
        pill.setPadding(k.dp(9), k.dp(5), k.dp(9), k.dp(5))
        val pDot = View(k.ctx)
        pDot.background = k.circleBg(if (live) k.LIME else 0xFFF2C14E.toInt(), 6, rippleColor = null)
        pill.addView(pDot, k.lp(k.dp(6), k.dp(6), mr = 5))
        pill.addView(k.text(if (live) "LANGSUNG" else "TERAKHIR", 9.5f, if (live) k.LIME else 0xFFF2C14E.toInt(), "bold", spacing = 0.06f))
        top.addView(pill)
        hero.addView(top, MATCH, WRAP)

        hero.addView(k.text(if (priceAvailable) formatPrice(price) else "-", 28f, k.WHITE, "bold"), k.lp(WRAP, WRAP, mt = 10))
        val changeRow = k.row()
        changeRow.setPadding(0, k.dp(8), 0, 0)
        val changeColor = if (positive) k.LIME else 0xFFFFB4A3.toInt()
        changeRow.addView(k.icon(if (positive) R.drawable.ic_triangular else R.drawable.ic_triangular, 12, changeColor), k.lp(k.dp(12), k.dp(12), mr = 5))
        val absChange = price - prev
        val changeText = if (chg == null) "Harga belum berubah" else {
            val sign = if (absChange >= 0) "+" else "-"
            "$sign${formatPrice(Math.abs(absChange))} (${formatChangePercent(chg)}) hari ini"
        }
        changeRow.addView(k.text(changeText, 12f, changeColor, "semi"))
        hero.addView(changeRow, MATCH, WRAP)

        val chart = SparklineView(k.ctx)
        chart.lineColor = k.LIME
        chart.fillArea = true
        chart.strokeDp = 2.2f
        val chartVals = when {
            historyValues.size >= 2 -> historyValues
            prev > 0 && price > 0 -> listOf(prev.toFloat(), price.toFloat())
            price > 0 -> listOf(price.toFloat() * 0.98f, price.toFloat(), price.toFloat() * 1.01f)
            else -> emptyList()
        }
        chart.values = chartVals
        chartView = chart
        hero.addView(chart, k.lp(MATCH, k.dp(92), mt = 14))
        if (historyNote.isNotBlank()) {
            hero.addView(k.text(historyNote, 10.5f, 0xFFA9C6BA.toInt(), lineMult = 1.3f), k.lp(MATCH, WRAP, mt = 2))
        }
        col.addView(hero, k.lp(MATCH, WRAP))

        // period chips
        col.addView(k.spacer(12) as View)
        val chipRow = k.row()
        val periods = listOf("1H" to "1H", "1M" to "1M", "3M" to "3M", "1T" to "1T", "ALL" to "Semua")
        periods.forEach { (code, label) ->
            val sel = period == code
            val tv = k.text(label, 12f, if (sel) k.WHITE else k.INK, "semi", Gravity.CENTER, maxLines = 1)
            tv.gravity = Gravity.CENTER
            tv.minHeight = k.dp(36)
            tv.background = k.rect(if (sel) k.PRIMARY else k.WHITE, 16f, if (sel) null else k.LINE, 1f, ripple = true)
            tv.isClickable = true
            tv.setOnClickListener {
                if (period != code) {
                    period = code
                    loadHistory(true)
                }
            }
            chipRow.addView(tv, k.lp(WRAP, WRAP, mr = 8))
        }
        col.addView(chipRow, k.lp(WRAP, WRAP))

        // position
        col.addView(k.label("POSISI KAMU", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 8))
        val pos = it.optJSONObject("position")
        val posCard = k.card(22f, k.WHITE, 16, 6, k.LINE)
        if (pos == null) {
            val c = k.column()
            c.setPadding(0, k.dp(12), 0, k.dp(12))
            c.addView(k.text("Belum ada kepemilikan", 14f, k.INK, "bold"))
            c.addView(k.text("Catat pembelian pertama untuk instrumen ini agar posisi dan untung-ruginya terpantau.", 12f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 4))
            posCard.addView(c, MATCH, WRAP)
        } else {
            val cost = pos.optLong("costBasisMinor", 0L)
            val mv = pos.optLong("marketValueMinor", 0L)
            val pnl = pos.optLong("unrealizedPnlMinor", mv - cost)
            val pnlPct = if (pos.isNull("unrealizedPnlPercent")) null else pos.optDouble("unrealizedPnlPercent", 0.0)
            val qty = pos.optDouble("quantity", 0.0)
            val avg = pos.optDouble("averageCostMinor", 0.0)
            val unitLabel = Ui.optString(it, "unitLabel").ifBlank { "unit" }
            val rows = listOf(
                Triple("Modal diinvestasikan", Ui.idr(cost), k.INK),
                Triple("Nilai saat ini", Ui.idr(mv), k.INK),
                Triple(if (pnl >= 0) "Untung" else "Rugi", (if (pnl >= 0) "+" else "-") + Ui.idr(Math.abs(pnl)) + if (pnlPct != null) " (${String.format(Locale("id", "ID"), "%+.2f%%", pnlPct).replace('.', ',')})" else "", if (pnl >= 0) k.GREEN else k.RED),
                Triple("Jumlah · harga rata-rata", "${Ui.trimZeros(qty)} $unitLabel · ${formatPrice(avg)}", k.INK),
            )
            rows.forEachIndexed { idx, (label, value, color) ->
                val row = k.row()
                row.setPadding(0, k.dp(12), 0, k.dp(12))
                row.addView(k.text(label, 12.5f, k.MUTED), 0, WRAP, 1f)
                row.addView(k.text(value, 13f, color, "bold", Gravity.END), k.lp(WRAP, WRAP, ml = 8))
                posCard.addView(row, MATCH, WRAP)
                if (idx != rows.lastIndex) {
                    val d = View(k.ctx)
                    d.setBackgroundColor(k.LINE)
                    posCard.addView(d, k.lp(MATCH, 1))
                }
            }
        }
        col.addView(posCard, k.lp(MATCH, WRAP))

        val recordBtn = k.btnPrimary("Catat transaksi")
        col.addView(recordBtn, k.lp(MATCH, WRAP, mt = 16))
        recordBtn.setOnClickListener {
            val hasPos = pos != null
            if (hasPos) {
                android.app.AlertDialog.Builder(k.ctx)
                    .setTitle("Catat transaksi")
                    .setItems(arrayOf("Beli / tambah kepemilikan", "Jual kepemilikan")) { _, which ->
                        host.open(InvestmentRecordPage.newInstance(instrumentId, symbol, assetType, side = if (which == 1) "SELL" else "BUY"))
                    }
                    .show()
            } else {
                host.open(InvestmentRecordPage.newInstance(instrumentId, symbol, assetType, side = "BUY"))
            }
        }
        attachRoot(scroll)
    }

    companion object {
        fun newInstance(instrumentId: String, symbol: String) = InstrumentDetailPage().apply {
            arguments = android.os.Bundle().apply {
                putString("instrumentId", instrumentId)
                putString("symbol", symbol)
            }
        }
    }
}

/** "Catat investasi": buy (amountMinor) or sell (quantity) an instrument. */
class InvestmentRecordPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var side = "BUY"
    private var instrumentId: String? = null
    private var saving = false

    override fun reload() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "PORTOFOLIO", "Catat investasi", "Tambahkan pembelian ke portofolio.")

        val instrumentPicker = k.picker("Pilih instrumen", "Jenis aset")
        col.addView(k.fieldLabel("Jenis aset"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(instrumentPicker.root, k.lp(MATCH, WRAP))

        val amountField = k.amountField()
        col.addView(k.fieldLabel("Nominal pembelian"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(amountField.root, k.lp(MATCH, WRAP))

        val dateField = k.dateField(LocalDate.now())
        col.addView(k.fieldLabel("Tanggal pembelian"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(dateField.root, k.lp(MATCH, WRAP))

        val qtyField = k.field("Contoh: 100")
        qtyField.edit.inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        val qtyLabel = k.fieldLabel("Jumlah unit (lembar/unit)")
        col.addView(qtyLabel, k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(qtyField.root, k.lp(MATCH, WRAP))

        val hint = k.text("", 11.5f, k.MUTED, lineMult = 1.35f)
        col.addView(hint, k.lp(MATCH, WRAP, mt = 10))

        val saveBtn = k.btnPrimary("Simpan investasi")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)

        // preselect passed instrument + prefill side
        val preId = arg("instrumentId").takeIf { it.isNotBlank() }
        val preSymbol = arg("symbol")
        val preType = arg("assetType")
        side = if (arg("side") == "SELL") "SELL" else "BUY"
        instrumentId = preId
        if (preId != null) {
            val label = (if (preSymbol.isNotBlank()) preSymbol else "Instrumen") + (if (preType.isNotBlank()) " · ${Icons.assetTypeLabel(preType)}" else "")
            instrumentPicker.select(preId, label)
        }

        if (side == "SELL") {
            amountField.root.visibility = View.GONE
            (amountField.root.layoutParams as? LinearLayout.LayoutParams)?.let { /* keep label hidden below */ }
        }

        // Rebuild labels visibility for sell mode: hide the amount label by setting its view gone.
        if (side == "SELL") {
            // amount label is the sibling right before amountField.root
            val idx = col.indexOfChild(amountField.root)
            if (idx > 0) col.getChildAt(idx - 1).visibility = View.GONE
            amountField.root.visibility = View.GONE
            hint.text = "Jual dicatat berdasarkan jumlah unit (lembar/unit) yang kamu miliki."
        } else {
            hint.text = "Jumlah unit dihitung otomatis dari nominal dan harga terkini."
        }

        instructionFocus(amountField.root, qtyField.root)
        instrumentPicker.onPick = { id, _ ->
            instrumentId = id
        }

        instrumentPicker.setHint("Memuat instrumen…")
        apiGet("/instruments") { res ->
            if (!res.ok) {
                instrumentPicker.setHint("Gagal memuat instrumen")
                return@apiGet
            }
            val opts = ArrayList<Pair<String, String>>()
            try {
                val arr = res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (!o.optBoolean("isTradable", true)) continue
                    if (o.optString("status", "ACTIVE").uppercase() != "ACTIVE") continue
                    val label = "${Ui.optString(o, "symbol")} · ${Icons.assetTypeLabel(Ui.optString(o, "assetType"))}"
                    opts.add(Ui.optString(o, "id") to label)
                }
            } catch (_: Exception) {
            }
            instrumentPicker.placeholder = if (opts.isEmpty()) "Belum ada instrumen" else "Pilih instrumen"
            instrumentPicker.setOptions(opts, selectFirst = instrumentId == null)
            if (instrumentId == null) instrumentId = instrumentPicker.selectedKey
            if (instrumentId != null && instrumentPicker.selectedKey != instrumentId) {
                val m = opts.firstOrNull { it.first == instrumentId }
                if (m != null) instrumentPicker.select(m.first, m.second)
            }
        }

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val id = instrumentId
            if (id == null) { k.toast("Pilih instrumen terlebih dahulu"); return@setOnClickListener }
            val body = JSONObject()
                .put("instrumentId", id)
                .put("side", side)
                .put("occurredAt", Ui.isoForDate(dateField.date))
            if (side == "SELL") {
                val qty = qtyField.text.toDoubleOrNull()
                if (qty == null || qty <= 0.0) { k.toast("Masukkan jumlah unit yang valid"); return@setOnClickListener }
                body.put("quantity", qty)
            } else {
                val amt = amountField.text.toLongOrNull() ?: 0L
                if (amt <= 0) { k.toast("Masukkan nominal pembelian"); return@setOnClickListener }
                body.put("amountMinor", amt)
            }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            apiCall("POST", "/investments/transactions", body) { res ->
                saving = false
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
                if (res.ok) {
                    k.toast(if (side == "SELL") "Penjualan berhasil dicatat." else "Investasi berhasil dicatat.")
                    host.notifyDataChanged()
                    // return to Investments page instead of the form
                    host.open(InvestmentsPage())
                } else {
                    k.toast("Gagal menyimpan: " + apiError(res))
                }
            }
        }
    }

    private fun instructionFocus(box: View, edit: View) {
        // no-op placeholder to keep structure simple
    }

    companion object {
        fun newInstance(instrumentId: String? = null, symbol: String = "", assetType: String = "", side: String = "BUY") =
            InvestmentRecordPage().apply {
                arguments = android.os.Bundle().apply {
                    if (instrumentId != null) putString("instrumentId", instrumentId)
                    putString("symbol", symbol)
                    putString("assetType", assetType)
                    putString("side", side)
                }
            }
    }
}
