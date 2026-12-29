package id.habung.app.ui.pages.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.TxFormat
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.WaveHeroView
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * "Detail Transaksi" page from the Aktivitas design: a green hero card (category icon, title,
 * category, status pill and nominal) followed by an "Informasi Transaksi" card and a Kembali button.
 * Opened from Beranda (Transaksi terbaru) and Aktivitas (transaction rows).
 */
class TransactionDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    private var txId: String = ""
    private var lastTx: JSONObject? = null
    private var loadingNow = false

    override fun reload() {
        if (txId.isBlank()) txId = arg("id")
        val cached = lastTx ?: try {
            val raw = arg("json")
            if (raw.isNotBlank()) JSONObject(raw) else null
        } catch (_: Exception) {
            null
        }
        if (cached != null) {
            render(cached)
        } else {
            val (scroll, col) = bareScroll(40, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (txId.isBlank() || loadingNow) return
        loadingNow = true
        apiGet("/transactions/$txId") { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    val obj = res.jsonObject()
                    lastTx = obj
                    render(obj)
                } catch (_: Exception) {
                    if (cached == null) showError("Data transaksi tidak dapat dibaca.")
                }
            } else if (cached == null) {
                showError(apiError(res))
            }
        }
    }

    private fun showError(message: String) {
        val (scroll, col) = bareScroll(40, 20)
        col.addView(k.spacer(12) as View)
        header(col, "AKTIVITAS", "Detail Transaksi", null)
        col.addView(errorCard(message) { reload() }, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)
    }

    private fun render(tx: JSONObject) {
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val type = Ui.optString(tx, "type").ifBlank { "EXPENSE" }
        val status = Ui.optString(tx, "status").ifBlank { "POSTED" }.uppercase()
        val amount = tx.optLong("amountMinor", 0L)
        val catName = Ui.optString(cat, "name")
        val catIcon = Ui.optString(cat, "icon")
        val description = Ui.optString(tx, "description").ifBlank { catName.ifBlank { "Transaksi" } }
        val accountName = Ui.optString(acc, "name").ifBlank { "-" }

        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(12), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        // ----- header: back circle + title -----
        val top = k.row()
        top.addView(
            k.circleButton(R.drawable.ic_arrow_left, 38, k.WHITE, k.INK, k.LINE) { host.onBackPressedDispatcher.onBackPressed() },
            k.lp(k.dp(38), k.dp(38)),
        )
        top.addView(k.text("Detail Transaksi", 22f, k.INK, "bold", maxLines = 1), k.lp(0, WRAP, 1f, Gravity.CENTER_VERTICAL, ml = 12))
        col.addView(top, MATCH, WRAP)

        // ----- hero card -----
        val hero = FrameLayout(k.ctx)
        val wave = WaveHeroView(k.ctx)
        wave.cornerRadiusDp = 20f
        wave.startColor = 0xFF003E30.toInt()
        wave.midColor = 0xFF047458.toInt()
        wave.bandColor = 0xFF008064.toInt()
        wave.rightStartColor = 0xFF159B79.toInt()
        wave.rightEndColor = 0xFF159B79.toInt()
        wave.leftTop = 0.71f
        wave.leftBottom = 0.55f
        wave.rightTop = 0.83f
        wave.rightBottom = 0.70f
        wave.baseEnd = 0.74f
        hero.addView(wave, FrameLayout.LayoutParams(MATCH, MATCH))
        hero.clipToOutline = true
        hero.setBackgroundColor(0xFF003E30.toInt())

        // On narrow screens or large font scales the amount moves under the title block so the
        // category name and status pill never get squeezed into ellipsis.
        val compactHero = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        val subtitle = catName.ifBlank { typeLabel(type) }
        val amountText = TxFormat.amount(type, amount)
        val heroInner = k.column()
        heroInner.setPadding(k.dp(14), k.dp(14), k.dp(16), k.dp(14))
        val topRow = k.row(if (compactHero) Gravity.TOP else Gravity.CENTER_VERTICAL)
        topRow.addView(
            k.iconTile(TxFormat.icon(type, catIcon), 0xFFE9F2E6.toInt(), k.PRIMARY, 52, 16f, 24),
            k.lp(k.dp(52), k.dp(52), mr = 12),
        )
        val heroCol = k.column()
        heroCol.addView(k.autoSize(k.text(description, 18f, k.WHITE, "bold", maxLines = 1), 13, 18), MATCH, WRAP)
        heroCol.addView(
            k.text(subtitle, 12f, 0xCCFFFFFF.toInt(), "regular", maxLines = 1),
            k.lp(MATCH, WRAP, mt = 3),
        )
        heroCol.addView(statusPill(status, onHero = true), k.lp(WRAP, WRAP, mt = 8))
        topRow.addView(heroCol, k.lp(0, WRAP, 1f))
        if (!compactHero) {
            val amountTv = k.autoSize(
                k.text(amountText, 21f, k.WHITE, "bold", Gravity.END, maxLines = 1),
                12, 21,
            )
            amountTv.maxWidth = k.dp((k.screenWidthDp() * 0.38f).toInt())
            topRow.addView(amountTv, k.lp(WRAP, WRAP, ml = 8))
        }
        heroInner.addView(topRow, MATCH, WRAP)
        if (compactHero) {
            heroInner.addView(
                k.autoSize(k.text(amountText, 21f, k.WHITE, "bold", maxLines = 1), 13, 21),
                MATCH, WRAP, mt = 10,
            )
        }
        hero.addView(heroInner, FrameLayout.LayoutParams(MATCH, WRAP))
        col.addView(hero, k.lp(MATCH, WRAP, mt = 14))

        // ----- Informasi Transaksi card -----
        val info = k.card(20f, k.WHITE, 16, 16, k.LINE)
        info.addView(k.text("Informasi Transaksi", 15f, k.INK, "bold"))
        val rows = k.column()
        rows.setPadding(0, k.dp(12), 0, 0)

        // Layanan + copy icon
        val layananRow = k.row(Gravity.CENTER_VERTICAL)
        layananRow.setPadding(0, k.dp(7), 0, k.dp(7))
        layananRow.addView(k.text("Layanan", 12.5f, k.MUTED), 0, WRAP, 1f)
        layananRow.addView(
            k.autoSize(k.text(accountName, 12.5f, k.INK, "semi", Gravity.END, maxLines = 1), 9, 12),
            k.lp(WRAP, WRAP, ml = 8),
        )
        val copyIcon = k.icon(R.drawable.ic_copy, 15, k.MUTED)
        layananRow.addView(copyIcon, k.lp(k.dp(15), k.dp(15), ml = 6))
        layananRow.isClickable = true
        layananRow.setOnClickListener { copyToClipboard("Layanan", accountName) }
        rows.addView(layananRow, MATCH, WRAP)

        rows.addView(infoRow("Jenis Pembayaran", typeLabel(type)), MATCH, WRAP)
        rows.addView(infoRow("Tanggal Transaksi", dateTimeLabel(Ui.optString(tx, "occurredAt"))), MATCH, WRAP)
        rows.addView(infoRow("Metode Pembayaran", Icons.accountTypeLabel(Ui.optString(acc, "type"))), MATCH, WRAP)
        val notes = Ui.optString(tx, "notes")
        if (notes.isNotBlank()) rows.addView(infoRow("Catatan", notes), MATCH, WRAP)

        val divider = View(k.ctx)
        divider.setBackgroundColor(k.LINE)
        rows.addView(divider, k.lp(MATCH, 1, mt = 10, mb = 4))

        val nominalRow = k.row(Gravity.CENTER_VERTICAL)
        nominalRow.setPadding(0, k.dp(8), 0, k.dp(8))
        nominalRow.addView(k.text("Nominal", 12.5f, k.MUTED), 0, WRAP, 1f)
        nominalRow.addView(
            k.autoSize(k.text(TxFormat.amount(type, amount), 13f, k.INK, "semi", Gravity.END, maxLines = 1), 9, 13),
            k.lp(WRAP, WRAP, ml = 8),
        )
        rows.addView(nominalRow, MATCH, WRAP)

        val statusRow = k.row(Gravity.CENTER_VERTICAL)
        statusRow.setPadding(0, k.dp(7), 0, k.dp(7))
        statusRow.addView(k.text("Status", 12.5f, k.MUTED), 0, WRAP, 1f)
        statusRow.addView(statusPill(status, onHero = false), k.lp(WRAP, WRAP, ml = 8))
        rows.addView(statusRow, MATCH, WRAP)

        info.addView(rows, MATCH, WRAP)
        col.addView(info, k.lp(MATCH, WRAP, mt = 14))

        // ----- Kembali button -----
        val back = k.btnPrimary("Kembali", 46) { host.onBackPressedDispatcher.onBackPressed() }
        back.textSize = 13.5f
        col.addView(back, k.lp(MATCH, WRAP, mt = 16))

        attachRoot(scroll)
    }

    private fun infoRow(label: String, value: String): LinearLayout {
        // Stack label above value on narrow phones / large fonts so neither column gets crushed.
        val compact = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        if (compact) {
            val col = k.column()
            col.setPadding(0, k.dp(7), 0, k.dp(7))
            col.addView(k.text(label, 12f, k.MUTED), MATCH, WRAP)
            col.addView(k.text(value, 13f, k.INK, "semi"), k.lp(MATCH, WRAP, mt = 2))
            return col
        }
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.setPadding(0, k.dp(7), 0, k.dp(7))
        val labelTv = k.text(label, 12.5f, k.MUTED)
        labelTv.setMinWidth(k.dp(120))
        row.addView(labelTv, k.lp(WRAP, WRAP, 1f))
        val valueTv = k.text(value, 12.5f, k.INK, "semi", Gravity.END, maxLines = 2)
        valueTv.maxWidth = k.dp((k.screenWidthDp() * 0.55f).toInt())
        row.addView(valueTv, k.lp(WRAP, WRAP, ml = 10))
        return row
    }

    private fun typeLabel(type: String): String = when (type.uppercase()) {
        "INCOME" -> "Pemasukan"
        "EXPENSE" -> "Pengeluaran"
        "TRANSFER_IN" -> "Transfer masuk"
        "TRANSFER_OUT" -> "Transfer keluar"
        else -> type
    }

    /** "20 Des 2018 • 07:30 WIB" in the device time zone. */
    private fun dateTimeLabel(iso: String): String {
        if (iso.isBlank()) return "-"
        return try {
            val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
            val date = zoned.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID")))
            val time = zoned.format(DateTimeFormatter.ofPattern("HH:mm", Locale("id", "ID")))
            val zone = TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT, Locale("id", "ID"))
            "$date • $time $zone"
        } catch (_: Exception) {
            Ui.parseDate(iso)?.let { Ui.formatDateFull(it) } ?: iso
        }
    }

    /** Status pill: green "Berhasil" for POSTED, amber "Menunggu" for PENDING_REVIEW, muted for VOIDED. */
    private fun statusPill(status: String, onHero: Boolean): LinearLayout {
        val bg: Int
        val fg: Int
        val iconRes: Int
        val iconCircleBg: Int
        val iconTint: Int
        val label: String
        when (status) {
            "PENDING_REVIEW" -> {
                bg = k.WARN_SOFT
                fg = k.WARN_DARK
                iconRes = R.drawable.ic_clock
                iconCircleBg = k.WARN
                iconTint = k.WHITE
                label = "Menunggu"
            }
            "VOIDED" -> {
                bg = if (onHero) 0x33FFFFFF else k.TILE_RED
                fg = if (onHero) k.WHITE else k.RED
                iconRes = R.drawable.ic_close
                iconCircleBg = if (onHero) 0x33FFFFFF else k.RED
                iconTint = if (onHero) k.WHITE else k.WHITE
                label = "Dibatalkan"
            }
            else -> {
                bg = 0xFF008064.toInt()
                fg = k.WHITE
                iconRes = R.drawable.ic_check
                iconCircleBg = 0xFF003E30.toInt()
                iconTint = k.LIME
                label = "Berhasil"
            }
        }
        val pill = k.row(Gravity.CENTER_VERTICAL)
        pill.background = k.shape(bg, 20f)
        pill.setPadding(k.dp(8), k.dp(4), k.dp(11), k.dp(4))
        val circle = FrameLayout(k.ctx)
        circle.background = k.circleBg(iconCircleBg, 14, rippleColor = null)
        circle.addView(k.icon(iconRes, 9, iconTint), FrameLayout.LayoutParams(k.dp(9), k.dp(9), Gravity.CENTER))
        pill.addView(circle, k.lp(k.dp(14), k.dp(14), mr = 5))
        pill.addView(k.text(label, 10.5f, fg, "semi", maxLines = 1))
        return pill
    }

    private fun copyToClipboard(label: String, value: String) {
        try {
            val cm = k.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            k.toast("$label disalin: $value")
        } catch (_: Exception) {
            k.toast("Gagal menyalin")
        }
    }

    companion object {
        fun newInstance(tx: JSONObject): TransactionDetailPage {
            val id = Ui.optString(tx, "id")
            return TransactionDetailPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("id", id)
                    putString("json", tx.toString())
                }
            }
        }
    }
}
