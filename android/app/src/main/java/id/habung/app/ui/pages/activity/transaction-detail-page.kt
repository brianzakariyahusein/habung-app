package id.habung.app.ui.pages.activity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import id.habung.app.R
import id.habung.app.data.ApiClient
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
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Detail Transaksi" page with three purpose-built layouts:
 *  - Pemasukan (IN-YYYYMMDDXXXX): Akun Tujuan, Kategori, Sumber, Catatan, Lampiran.
 *  - Pengeluaran (EXP-YYYYMMDDXXXX): Akun, Kategori, Sumber, Catatan, Lampiran.
 *  - Transfer antar akun (TRF-YYYYMMDDXXXX): Akun Asal, Akun Tujuan, Biaya Admin, Nominal Transfer.
 *
 * Opened from Beranda, Aktivitas, Detail akun, Detail anggaran, Detail langganan and from the
 * expandable transfer history rows (either the combined transfer or one specific account side).
 */
class TransactionDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    private var txId: String = ""
    private var side: String = ""
    private var lastTx: JSONObject? = null
    private var loadingNow = false
    private var uploadingAttachment = false
    private var renderedCode: String = ""

    private val pickAttachment = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) uploadAttachment(uri)
    }

    override fun reload() {
        if (txId.isBlank()) txId = arg("id")
        if (side.isBlank()) side = arg("side").uppercase()
        val cached = lastTx ?: try {
            val raw = arg("json")
            if (raw.isNotBlank()) JSONObject(raw) else null
        } catch (_: Exception) {
            null
        }
        if (cached != null) {
            if (txId.isBlank()) txId = Ui.optString(cached, "id")
            render(cached)
        } else {
            val (scroll, col) = bareScroll(40, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (txId.isBlank() || loadingNow) return
        loadingNow = true
        apiGet("/transactions/$txId", useCache = false) { res ->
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
        if (txId.isBlank()) txId = Ui.optString(tx, "id")
        val cat = tx.optJSONObject("category")
        val acc = tx.optJSONObject("account")
        val rawType = Ui.optString(tx, "type").ifBlank { "EXPENSE" }.uppercase()
        val transfer = tx.optJSONObject("transfer")
        val isTransfer = rawType.startsWith("TRANSFER") || transfer != null
        val kind = when {
            isTransfer -> "TRANSFER"
            rawType == "INCOME" -> "INCOME"
            else -> "EXPENSE"
        }
        val status = Ui.optString(tx, "status").ifBlank { "POSTED" }.uppercase()
        val amount = resolveAmount(tx, transfer, rawType, isTransfer)
        val fee = resolveFee(tx, transfer, rawType)
        val catName = Ui.optString(cat, "name")
        val description = Ui.optString(tx, "description").ifBlank {
            when (kind) {
                "TRANSFER" -> "Transfer Antar Akun"
                "INCOME" -> catName.ifBlank { "Pemasukan" }
                else -> catName.ifBlank { "Pengeluaran" }
            }
        }
        val accountName = Ui.optString(acc, "name").ifBlank { "-" }
        val transferParties = resolveTransferParties(tx, rawType, acc)
        val fromName = transferParties.first
        val toName = transferParties.second
        val code = displayCode(tx, kind, rawType)
        renderedCode = code
        val occurredAt = Ui.optString(tx, "occurredAt")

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

        // ----- hero card (green brand wave for every type) -----
        val hero = FrameLayout(k.ctx)
        val wave = WaveHeroView(k.ctx)
        wave.cornerRadiusDp = 22f
        when (kind) {
            "TRANSFER" -> {
                wave.startColor = 0xFF0B3A4A.toInt()
                wave.midColor = 0xFF0B5C6B.toInt()
                wave.bandColor = 0xFF0D6B7A.toInt()
                wave.rightStartColor = 0xFF128196.toInt()
                wave.rightEndColor = 0xFF128196.toInt()
            }
            "INCOME" -> {
                wave.startColor = 0xFF003E30.toInt()
                wave.midColor = 0xFF047458.toInt()
                wave.bandColor = 0xFF008064.toInt()
                wave.rightStartColor = 0xFF159B79.toInt()
                wave.rightEndColor = 0xFF159B79.toInt()
            }
            else -> {
                wave.startColor = 0xFF003E30.toInt()
                wave.midColor = 0xFF075941.toInt()
                wave.bandColor = 0xFF0A6B4F.toInt()
                wave.rightStartColor = 0xFF13875F.toInt()
                wave.rightEndColor = 0xFF13875F.toInt()
            }
        }
        wave.leftTop = 0.71f
        wave.leftBottom = 0.55f
        wave.rightTop = 0.83f
        wave.rightBottom = 0.70f
        wave.baseEnd = 0.74f
        hero.addView(wave, FrameLayout.LayoutParams(MATCH, MATCH))
        hero.clipToOutline = true
        hero.setBackgroundColor(wave.startColor)

        val compactHero = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        val heroSubtitle = when (kind) {
            "TRANSFER" -> when (side) {
                "OUT" -> "Uang keluar · $fromName"
                "IN" -> "Uang masuk · $toName"
                else -> "$fromName → $toName"
            }
            "INCOME" -> catName.takeIf { it.isNotBlank() }?.let { "Pemasukan · $it" } ?: "Pemasukan"
            else -> catName.takeIf { it.isNotBlank() }?.let { "Pengeluaran · $it" } ?: "Pengeluaran"
        }
        val heroIcon = when (kind) {
            "TRANSFER" -> R.drawable.ic_swap
            "INCOME" -> R.drawable.ic_arrow_dn
            else -> R.drawable.ic_arrow_up
        }
        val heroTint = when (kind) {
            "TRANSFER" -> k.BLUE
            "INCOME" -> k.PRIMARY
            else -> k.WARN_DARK
        }
        val amountText = when {
            kind == "TRANSFER" && side == "OUT" -> "-" + Ui.idr(amount + fee)
            kind == "TRANSFER" && side == "IN" -> "+" + Ui.idr(amount)
            kind == "TRANSFER" -> Ui.idr(amount)
            kind == "INCOME" -> "+" + Ui.idr(amount)
            else -> "-" + Ui.idr(amount)
        }
        val heroInner = k.column()
        heroInner.setPadding(k.dp(14), k.dp(14), k.dp(16), k.dp(14))
        val topRow = k.row(if (compactHero) Gravity.TOP else Gravity.CENTER_VERTICAL)
        topRow.addView(
            k.iconTile(heroIcon, 0xFFF3F6EC.toInt(), heroTint, 52, 16f, 24),
            k.lp(k.dp(52), k.dp(52), mr = 12),
        )
        val heroCol = k.column()
        heroCol.addView(k.autoSize(k.text(description, 18f, k.WHITE, "bold", maxLines = 1), 13, 18), MATCH, WRAP)
        heroCol.addView(
            k.text(heroSubtitle, 12f, 0xCCFFFFFF.toInt(), "regular", maxLines = 1),
            k.lp(MATCH, WRAP, mt = 3),
        )
        val pillRow = k.row(Gravity.CENTER_VERTICAL)
        pillRow.addView(statusPill(status, onHero = true))
        if (kind == "TRANSFER" && side.isNotBlank()) {
            val sideLabel = if (side == "OUT") "Sisi akun asal" else "Sisi akun tujuan"
            val chip = k.text(sideLabel, 10.5f, k.WHITE, "semi", maxLines = 1)
            chip.setPadding(k.dp(8), k.dp(4), k.dp(8), k.dp(4))
            chip.background = k.shape(0x33FFFFFF, 12f)
            pillRow.addView(chip, k.lp(WRAP, WRAP, ml = 6))
        }
        heroCol.addView(pillRow, k.lp(WRAP, WRAP, mt = 8))
        topRow.addView(heroCol, k.lp(0, WRAP, 1f))
        if (!compactHero) {
            val amountTv = k.autoSize(
                k.text(amountText, 21f, k.WHITE, "bold", Gravity.END, maxLines = 1),
                12, 21,
            )
            amountTv.maxWidth = k.dp((k.screenWidthDp() * 0.40f).toInt())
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

        // ----- Informasi Transaksi card (type-specific fields) -----
        val info = k.card(20f, k.WHITE, 16, 16, k.LINE)
        info.addView(k.text("Informasi Transaksi", 15f, k.INK, "bold"))
        val rows = k.column()
        rows.setPadding(0, k.dp(10), 0, 0)

        // ID transaksi (formatted code, forced to a single ellipsized line) + copy icon
        val idValueFull = code
        val idRow = k.row(Gravity.CENTER_VERTICAL)
        idRow.setPadding(0, k.dp(8), 0, k.dp(8))
        idRow.addView(k.text("ID Transaksi", 12.5f, k.MUTED), WRAP, WRAP)
        val idValue = k.text(idValueFull.ifBlank { "-" }, 12f, k.INK, "semi", Gravity.END, maxLines = 1)
        idValue.setSingleLine(true)
        idValue.ellipsize = TextUtils.TruncateAt.MIDDLE
        idRow.addView(idValue, k.lp(0, WRAP, 1f, Gravity.CENTER_VERTICAL, ml = 10))
        idRow.addView(k.icon(R.drawable.ic_copy, 15, k.MUTED), k.lp(k.dp(15), k.dp(15), ml = 6))
        if (idValueFull.isNotBlank()) {
            idRow.isClickable = true
            idRow.setOnClickListener { copyToClipboard("ID Transaksi", idValueFull) }
        }
        rows.addView(idRow, MATCH, WRAP)

        rows.addView(infoRow("Jenis Transaksi", jenisLabel(kind)), MATCH, WRAP)
        rows.addView(infoRow("Tanggal", dateTimeLabel(occurredAt)), MATCH, WRAP)

        when (kind) {
            "INCOME" -> {
                rows.addView(infoRow("Akun Tujuan", accountName), MATCH, WRAP)
                rows.addView(infoRow("Kategori", catName.ifBlank { "Tanpa kategori" }), MATCH, WRAP)
                rows.addView(infoRow("Sumber", sourceLabel(Ui.optString(tx, "source"))), MATCH, WRAP)
                rows.addView(infoRow("Catatan", Ui.optString(tx, "notes").ifBlank { "-" }), MATCH, WRAP)
            }
            "EXPENSE" -> {
                rows.addView(infoRow("Akun", accountName), MATCH, WRAP)
                rows.addView(infoRow("Kategori", catName.ifBlank { "Tanpa kategori" }), MATCH, WRAP)
                rows.addView(infoRow("Sumber", sourceLabel(Ui.optString(tx, "source"))), MATCH, WRAP)
                rows.addView(infoRow("Catatan", Ui.optString(tx, "notes").ifBlank { "-" }), MATCH, WRAP)
            }
            else -> {
                rows.addView(infoRow("Akun Asal", fromName.ifBlank { "-" }), MATCH, WRAP)
                rows.addView(infoRow("Akun Tujuan", toName.ifBlank { "-" }), MATCH, WRAP)
                rows.addView(infoRow("Biaya Admin", Ui.idr(fee)), MATCH, WRAP)
                rows.addView(infoRow("Nominal Transfer", Ui.idr(amount)), MATCH, WRAP)
                val transferNotes = resolveTransferString(tx, transfer, "notes").ifBlank { Ui.optString(tx, "notes") }
                if (transferNotes.isNotBlank()) {
                    rows.addView(infoRow("Catatan", transferNotes), MATCH, WRAP)
                }
            }
        }

        val statusRow = k.row(Gravity.CENTER_VERTICAL)
        statusRow.setPadding(0, k.dp(8), 0, k.dp(8))
        statusRow.addView(k.text("Status", 12.5f, k.MUTED), 0, WRAP, 1f)
        statusRow.addView(statusPill(status, onHero = false), k.lp(WRAP, WRAP, ml = 8))
        rows.addView(statusRow, MATCH, WRAP)

        info.addView(rows, MATCH, WRAP)
        col.addView(info, k.lp(MATCH, WRAP, mt = 14))

        // ----- Lampiran (invoice / related photos) for pemasukan & pengeluaran -----
        if (kind != "TRANSFER") {
            col.addView(buildAttachmentsCard(tx), k.lp(MATCH, WRAP, mt = 14))
        }

        // ----- Edit / Hapus transaksi -----
        if (status != "VOIDED") {
            val actions = k.row()
            val editBtn = k.btnOutline("Edit transaksi", 46, k.PRIMARY) { openEdit(tx) }
            val deleteBtn = k.btnOutline("Hapus", 46, k.DANGER) { confirmDelete(tx) }
            actions.addView(editBtn, k.lp(0, WRAP, 1f, mr = 6))
            actions.addView(deleteBtn, k.lp(0, WRAP, 1f, ml = 6))
            col.addView(actions, k.lp(MATCH, WRAP, mt = 14))
        }

        // ----- Kembali button -----
        val back = k.btnPrimary("Kembali", 46) { host.onBackPressedDispatcher.onBackPressed() }
        back.textSize = 13.5f
        col.addView(back, k.lp(MATCH, WRAP, mt = 12))

        attachRoot(scroll)
    }

    // ---------------- attachments ----------------

    private fun buildAttachmentsCard(tx: JSONObject): LinearLayout {
        val card = k.card(20f, k.WHITE, 16, 16, k.LINE)
        val attachments = tx.optJSONArray("attachments") ?: JSONArray()
        val header = k.row(Gravity.CENTER_VERTICAL)
        header.addView(k.text("Lampiran", 15f, k.INK, "bold"), 0, WRAP, 1f)
        if (attachments.length() > 0) {
            val badge = k.text("${attachments.length()}", 11f, k.PRIMARY, "bold")
            badge.setPadding(k.dp(8), k.dp(3), k.dp(8), k.dp(3))
            badge.background = k.shape(k.SOFT, 9f)
            header.addView(badge)
        }
        card.addView(header, MATCH, WRAP)
        card.addView(
            k.text("Unggah foto struk, invoice, atau dokumen terkait transaksi ini.", 12f, k.MUTED, lineMult = 1.3f),
            k.lp(MATCH, WRAP, mt = 4),
        )

        if (attachments.length() == 0) {
            val empty = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 12, 10, 12f)
            empty.addView(k.iconTile(R.drawable.ic_upload, k.WHITE, k.PRIMARY, 34, 10f, 17), k.lp(k.dp(34), k.dp(34), mr = 10))
            empty.addView(k.text("Belum ada lampiran.", 12f, k.MUTED), 0, WRAP, 1f)
            card.addView(empty, k.lp(MATCH, WRAP, mt = 12))
        } else {
            val list = k.column()
            list.setPadding(0, k.dp(6), 0, 0)
            for (i in 0 until attachments.length()) {
                val att = attachments.optJSONObject(i) ?: continue
                val attId = Ui.optString(att, "id")
                val mime = Ui.optString(att, "mimeType")
                val size = att.optLong("fileSizeBytes", 0L)
                val url = Ui.optString(att, "url")
                val row = k.row(Gravity.CENTER_VERTICAL)
                row.background = k.rect(k.SOFT, 12f, ripple = true)
                row.setPadding(k.dp(10), k.dp(9), k.dp(8), k.dp(9))
                val isPdf = mime.contains("pdf", ignoreCase = true)
                val badgeBox = FrameLayout(k.ctx)
                badgeBox.background = k.shape(if (isPdf) k.TILE_RED else k.TILE_BLUE, 10f)
                val badgeLabel = if (isPdf) "PDF" else "IMG"
                val badgeTv = k.text(badgeLabel, 9.5f, if (isPdf) k.RED else k.BLUE, "bold", Gravity.CENTER, maxLines = 1)
                badgeBox.addView(badgeTv, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
                row.addView(badgeBox, k.lp(k.dp(38), k.dp(38), mr = 10))
                val textCol = k.column()
                textCol.addView(k.text("Lampiran ${i + 1}", 12.5f, k.INK, "semi", maxLines = 1), MATCH, WRAP)
                val metaParts = ArrayList<String>()
                when {
                    isPdf -> metaParts.add("Dokumen PDF")
                    mime.isNotBlank() -> metaParts.add(mime.substringAfter('/').uppercase())
                    else -> metaParts.add("Berkas")
                }
                if (size > 0L) metaParts.add(formatFileSize(size))
                if (url.isBlank()) metaParts.add("belum dapat dibuka")
                textCol.addView(
                    k.text(metaParts.joinToString(" · "), 10.5f, k.MUTED, maxLines = 1),
                    k.lp(MATCH, WRAP, mt = 2),
                )
                row.addView(textCol, k.lp(0, WRAP, 1f, mr = 4))
                val viewBtn = FrameLayout(k.ctx)
                viewBtn.background = k.circleBg(k.WHITE, 34, rippleColor = 0x1F005541)
                viewBtn.addView(k.icon(R.drawable.ic_eye, 16, if (url.isBlank()) k.MUTED else k.PRIMARY), FrameLayout.LayoutParams(k.dp(16), k.dp(16), Gravity.CENTER))
                viewBtn.contentDescription = "Lihat lampiran"
                viewBtn.isClickable = true
                viewBtn.isFocusable = true
                viewBtn.setOnClickListener { openAttachment(url) }
                row.addView(viewBtn, k.lp(k.dp(34), k.dp(34), ml = 4))
                val removeBtn = FrameLayout(k.ctx)
                removeBtn.background = k.circleBg(k.WHITE, 34, rippleColor = 0x1F005541)
                removeBtn.addView(k.icon(R.drawable.ic_trash, 15, k.DANGER), FrameLayout.LayoutParams(k.dp(15), k.dp(15), Gravity.CENTER))
                removeBtn.contentDescription = "Hapus lampiran"
                removeBtn.isClickable = true
                removeBtn.isFocusable = true
                removeBtn.setOnClickListener { confirmRemoveAttachment(attId) }
                row.addView(removeBtn, k.lp(k.dp(34), k.dp(34), ml = 4))
                if (url.isNotBlank()) {
                    row.setOnClickListener { openAttachment(url) }
                }
                list.addView(row, k.lp(MATCH, WRAP, mt = 8))
            }
            card.addView(list, MATCH, WRAP)
        }

        val addBtn = k.btnSoft(if (uploadingAttachment) "Mengunggah…" else "+ Tambah lampiran", 44) {
            if (uploadingAttachment) {
                k.toast("Tunggu unggahan selesai.")
                return@btnSoft
            }
            try {
                pickAttachment.launch(arrayOf("image/*", "application/pdf"))
            } catch (_: Exception) {
                k.toast("Tidak ada aplikasi pemilih berkas.")
            }
        }
        addBtn.isEnabled = !uploadingAttachment
        addBtn.alpha = if (uploadingAttachment) 0.55f else 1f
        card.addView(addBtn, k.lp(MATCH, WRAP, mt = 12))
        return card
    }

    private fun uploadAttachment(uri: Uri) {
        val targetId = txId.ifBlank { Ui.optString(lastTx, "id") }
        if (targetId.isBlank()) {
            k.toast("Transaksi belum siap.")
            return
        }
        if (uploadingAttachment) return
        uploadingAttachment = true
        lastTx?.let { render(it) }
        val appCtx = requireContext().applicationContext
        Ui.background {
            val bytes = try {
                appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
            if (bytes == null || bytes.isEmpty()) {
                Ui.post {
                    uploadingAttachment = false
                    if (!alive) return@post
                    k.toast("Gagal membaca berkas.")
                    lastTx?.let { render(it) }
                }
                return@background
            }
            val name = displayName(appCtx, uri)
            val mime = appCtx.contentResolver.getType(uri) ?: guessMime(name)
            val upload = host.api.uploadFile("/attachments", bytes, name, mime)
            if (!upload.ok) {
                Ui.post {
                    uploadingAttachment = false
                    if (!alive) return@post
                    k.toast("Gagal mengunggah: " + upload.errorSummary().lineSequence().first())
                    lastTx?.let { render(it) }
                }
                return@background
            }
            val attachmentId = try {
                val root = upload.jsonObject()
                root.optString("id").ifBlank {
                    root.optJSONObject("data")?.optString("id").orEmpty()
                }.ifBlank {
                    root.optJSONObject("attachment")?.optString("id").orEmpty()
                }
            } catch (_: Exception) {
                ""
            }
            if (attachmentId.isBlank()) {
                Ui.post {
                    uploadingAttachment = false
                    if (!alive) return@post
                    k.toast("Respons unggahan tidak valid.")
                    lastTx?.let { render(it) }
                }
                return@background
            }
            val link = host.api.request(
                "POST",
                "/transactions/$targetId/attachments",
                JSONObject().put("attachmentId", attachmentId),
                idempotencyKey = ApiClient.newIdempotencyKey(),
            )
            Ui.post {
                uploadingAttachment = false
                if (!alive) return@post
                if (link.ok) {
                    k.toast("Lampiran berhasil ditambahkan.")
                    txId = targetId
                    reload()
                } else {
                    k.toast("Gagal menautkan lampiran: " + link.errorSummary().lineSequence().first())
                    lastTx?.let { render(it) }
                }
            }
        }
    }

    private fun confirmRemoveAttachment(attId: String) {
        if (attId.isBlank()) return
        k.confirm(
            "Hapus lampiran?",
            "Lampiran ini akan dihapus dari transaksi dan tidak dapat dikembalikan.",
            "Hapus",
        ) {
            Ui.background {
                val res = host.api.request("DELETE", "/attachments/$attId")
                Ui.post {
                    if (!alive) return@post
                    if (res.ok) {
                        k.toast("Lampiran dihapus.")
                        reload()
                    } else {
                        k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
    }

    private fun openAttachment(url: String) {
        if (url.isBlank()) {
            k.toast("Tautan lampiran belum tersedia.")
            return
        }
        try {
            val ctx: Context = requireContext()
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (_: Exception) {
            try {
                val ctx: Context = requireContext()
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Buka lampiran").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                k.toast("Tidak dapat membuka lampiran.")
            }
        }
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        var name = ""
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = cursor.getString(idx).orEmpty()
                }
            }
        } catch (_: Exception) {
        }
        if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        return name.ifBlank { "lampiran" }
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    private fun formatFileSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "${(bytes / 1024L)} KB"
        else -> "$bytes B"
    }

    // ---------------- edit / delete ----------------

    private fun openEdit(tx: JSONObject) {
        Ui.background {
            val accRes = host.api.request("GET", "/accounts", query = mapOf("limit" to "100"))
            val catRes = host.api.request("GET", "/categories")
            val accounts = ArrayList<Pair<String, String>>()
            if (accRes.ok) {
                try {
                    val root = accRes.body.trim()
                    val arr = if (root.startsWith("[")) JSONArray(root) else accRes.jsonObject().optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val a = arr.optJSONObject(i) ?: continue
                        if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                        val id = Ui.optString(a, "id")
                        if (id.isNotBlank()) accounts.add(id to Ui.optString(a, "name").ifBlank { "Akun" })
                    }
                } catch (_: Exception) {
                }
            }
            val categories = ArrayList<Triple<String, String, String>>()
            if (catRes.ok) {
                try {
                    val root = catRes.body.trim()
                    val arr = if (root.startsWith("[")) JSONArray(root) else catRes.jsonObject().optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val c = arr.optJSONObject(i) ?: continue
                        if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                        val id = Ui.optString(c, "id")
                        if (id.isBlank()) continue
                        val tType = if (c.optString("type").uppercase() == "INCOME") "INCOME" else "EXPENSE"
                        categories.add(Triple(id, Ui.optString(c, "name").ifBlank { "Kategori" }, tType))
                    }
                } catch (_: Exception) {
                }
            }
            Ui.post {
                if (!alive) return@post
                showEditSheet(tx, accounts, categories)
            }
        }
    }

    private fun showEditSheet(
        tx: JSONObject,
        accounts: List<Pair<String, String>>,
        categories: List<Triple<String, String, String>>,
    ) {
        val transfer = tx.optJSONObject("transfer")
        // Combined synthetic transfer rows may lack an id; fall back to a side row so PATCH updates the group.
        val editId = Ui.optString(tx, "id").ifBlank { txId }.ifBlank {
            Ui.optString(transfer, "outTransactionId").ifBlank { Ui.optString(transfer, "inTransactionId") }
        }
        if (editId.isBlank()) return
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(26))

        val originalType = Ui.optString(tx, "type").uppercase().ifBlank { "EXPENSE" }
        val isTransfer = originalType.startsWith("TRANSFER") || transfer != null
        var type = if (originalType == "INCOME") "INCOME" else "EXPENSE"
        var amountValue = resolveAmount(tx, transfer, originalType, isTransfer)
        var adminFeeValue = resolveFee(tx, transfer, originalType)
        val originalOccurred = Ui.optString(tx, "occurredAt").ifBlank { Ui.optString(transfer, "occurredAt").ifBlank { Ui.nowIso() } }
        val originalZoned = try {
            Instant.parse(originalOccurred).atZone(ZoneId.systemDefault())
        } catch (_: Exception) {
            null
        }
        val originalDate = originalZoned?.toLocalDate() ?: Ui.parseDate(originalOccurred) ?: LocalDate.now()
        val originalTime = originalZoned?.toLocalTime()?.withNano(0) ?: LocalTime.now().withNano(0)
        val originalAccountId = Ui.optString(tx, "accountId").ifBlank { Ui.optString(tx.optJSONObject("account"), "id") }
        var accountId: String? = originalAccountId.takeIf { a -> accounts.any { it.first == a } } ?: accounts.firstOrNull()?.first
        var categoryId: String? = Ui.optString(tx, "categoryId").takeIf { it.isNotBlank() }

        content.addView(k.text("Edit transaksi", 21f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(
            k.text(
                if (isTransfer) "Perbarui nominal, biaya admin, tanggal, nama, atau catatan transfer."
                else "Perbarui detail transaksi lalu simpan perubahan.",
                12.5f, k.MUTED, lineMult = 1.3f,
            ),
            k.lp(MATCH, WRAP, mt = 4, mb = 14),
        )

        content.addView(k.fieldLabel("Nominal"), k.lp(MATCH, WRAP, mb = 6))
        val amountBox = k.groupedAmountField(amountValue, onText = { amountValue = it })
        content.addView(amountBox.root, k.lp(MATCH, WRAP, mb = 12))

        if (isTransfer) {
            content.addView(k.fieldLabel("Biaya admin", trailing = "Opsional"), k.lp(MATCH, WRAP, mb = 6))
            val feeBox = k.groupedAmountField(adminFeeValue, onText = { adminFeeValue = it })
            content.addView(feeBox.root, k.lp(MATCH, WRAP, mb = 6))
            content.addView(
                k.text("Biaya admin mengurangi saldo akun asal dan tidak menambah saldo tujuan.", 11.5f, k.MUTED, lineMult = 1.3f),
                k.lp(MATCH, WRAP, mb = 12),
            )
        }

        val categoryHolder = k.column()
        val accountHolder = k.column()

        fun validCategory(dir: String): String? {
            val current = categoryId ?: return null
            return current.takeIf { cid -> categories.any { it.first == cid && it.third == dir } }
        }

        fun renderCategory() {
            categoryHolder.removeAllViews()
            if (isTransfer || type == "TRANSFER") {
                categoryHolder.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mb = 6))
                val info = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 14, 0, 14f)
                info.background = k.shape(k.WHITE, 14f, k.LINE, 1f)
                info.minimumHeight = k.dp(50)
                info.addView(k.text("Transfer antar akun", 13.5f, k.INK, "regular", maxLines = 1), 0, WRAP, 1f)
                info.addView(k.icon(R.drawable.ic_swap, 18, k.PRIMARY))
                categoryHolder.addView(info, MATCH, WRAP)
                return
            }
            categoryHolder.addView(k.fieldLabel("Kategori"), k.lp(MATCH, WRAP, mb = 6))
            val opts = categories.filter { it.third == type }.map { it.first to it.second }
            val picker = k.picker("Pilih kategori", "Kategori")
            picker.valueView.textSize = 13.5f
            picker.setOptions(opts, selectFirst = false)
            val valid = validCategory(type)
            categoryId = valid
            if (valid != null) opts.firstOrNull { it.first == valid }?.let { picker.select(valid, it.second) }
            else picker.select(null, null)
            picker.onPick = { key, _ -> categoryId = key }
            categoryHolder.addView(picker.root, MATCH, WRAP)
        }

        fun renderAccounts() {
            accountHolder.removeAllViews()
            if (isTransfer) return
            accountHolder.addView(k.fieldLabel("Akun"), k.lp(MATCH, WRAP, mb = 6))
            val accOpts = accounts.map { it.first to it.second }
            if (accOpts.isEmpty()) {
                accountHolder.addView(k.text("Belum ada akun tersedia.", 12.5f, k.MUTED), MATCH, WRAP)
                return
            }
            val picker = k.picker("Pilih akun", "Akun")
            picker.valueView.textSize = 13.5f
            picker.setOptions(accOpts, selectFirst = false)
            accountId = accountId?.takeIf { a -> accOpts.any { it.first == a } } ?: accOpts.first().first
            accountId?.let { selected -> accOpts.firstOrNull { it.first == selected }?.let { picker.select(it.first, it.second) } }
            picker.onPick = { key, _ -> accountId = key }
            accountHolder.addView(picker.root, MATCH, WRAP)
        }

        if (!isTransfer) {
            content.addView(k.fieldLabel("Jenis transaksi"), k.lp(MATCH, WRAP, mb = 6))
            val segWrap = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
            val segViews = ArrayList<Pair<String, TextView>>()
            fun styleSegments() {
                segViews.forEach { (code, tv) ->
                    val selected = code == type
                    tv.background = k.rect(if (selected) k.PRIMARY else android.graphics.Color.TRANSPARENT, 10f, ripple = true)
                    tv.setTextColor(if (selected) k.WHITE else k.INK)
                    tv.typeface = k.font(if (selected) "bold" else "semi")
                }
            }
            listOf("EXPENSE" to "Pengeluaran", "INCOME" to "Pemasukan").forEach { (code, label) ->
                val tv = k.autoSize(k.text(label, 12.5f, k.INK, "semi", Gravity.CENTER, maxLines = 1), 9, 12)
                tv.gravity = Gravity.CENTER
                segWrap.addView(tv, k.lp(0, k.dp(40), 1f))
                segViews.add(code to tv)
                tv.setOnClickListener {
                    if (type != code) {
                        type = code
                        if (validCategory(type) == null) categoryId = null
                        styleSegments()
                        renderCategory()
                    }
                }
            }
            content.addView(segWrap, k.lp(MATCH, WRAP, mb = 12))
            styleSegments()
        }

        content.addView(categoryHolder, k.lp(MATCH, WRAP, mb = 12))
        content.addView(accountHolder, k.lp(MATCH, WRAP, mb = 12))

        val dateTimeRow = k.row(Gravity.TOP)
        val dateCol = k.column()
        dateCol.addView(k.fieldLabel("Tanggal"), k.lp(MATCH, WRAP, mb = 6))
        val dateField = k.dateField(originalDate)
        dateCol.addView(dateField.root, MATCH, WRAP)
        val timeCol = k.column()
        timeCol.addView(k.fieldLabel("Waktu"), k.lp(MATCH, WRAP, mb = 6))
        val timeField = k.timeField(originalTime)
        timeCol.addView(timeField.root, MATCH, WRAP)
        dateTimeRow.addView(dateCol, k.lp(0, WRAP, 1f, mr = 6))
        dateTimeRow.addView(timeCol, k.lp(0, WRAP, 1f, ml = 6))
        content.addView(dateTimeRow, k.lp(MATCH, WRAP, mb = 12))

        content.addView(k.fieldLabel("Nama transaksi"), k.lp(MATCH, WRAP, mb = 6))
        val nameField = k.field("Nama transaksi", Ui.optString(tx, "description").ifBlank { resolveTransferString(tx, transfer, "description") })
        content.addView(nameField.root, k.lp(MATCH, WRAP, mb = 10))
        content.addView(k.fieldLabel("Catatan (opsional)"), k.lp(MATCH, WRAP, mb = 6))
        val notesField = k.field("Tambahkan catatan", Ui.optString(tx, "notes").ifBlank { resolveTransferString(tx, transfer, "notes") })
        content.addView(notesField.root, k.lp(MATCH, WRAP, mb = 14))

        val saveBtn = k.btnPrimary("Simpan perubahan")
        content.addView(saveBtn, k.lp(MATCH, WRAP))

        renderCategory()
        renderAccounts()

        var saving = false
        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            if (amountValue <= 0L) {
                k.toast("Masukkan nominal terlebih dahulu.")
                return@setOnClickListener
            }
            val occurredAt = if (dateField.date == originalDate && timeField.time == originalTime) {
                originalOccurred
            } else {
                Ui.isoForDateTime(dateField.date, timeField.time)
            }
            val body = JSONObject()
                .put("amountMinor", amountValue)
                .put("occurredAt", occurredAt)
                .put("description", nameField.text)
                .put("notes", notesField.text)
            if (isTransfer) {
                body.put("adminFeeMinor", adminFeeValue)
            } else {
                val acc = accountId
                if (acc.isNullOrBlank()) {
                    k.toast("Pilih akun terlebih dahulu.")
                    return@setOnClickListener
                }
                val cat = validCategory(type)
                if (cat.isNullOrBlank()) {
                    k.toast("Pilih kategori terlebih dahulu.")
                    return@setOnClickListener
                }
                body.put("type", type)
                body.put("accountId", acc)
                body.put("categoryId", cat)
            }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            Ui.background {
                val res = host.api.request(
                    "PATCH",
                    "/transactions/$editId",
                    body,
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    if (sheet.dialog.isShowing) {
                        saving = false
                        saveBtn.isEnabled = true
                        saveBtn.alpha = 1f
                    }
                    if (res.ok) {
                        if (sheet.dialog.isShowing) sheet.dismiss()
                        lastTx = try { res.jsonObject() } catch (_: Exception) { null }
                        k.toast("Transaksi berhasil diperbarui.")
                        lastTx?.let { render(it) }
                        host.notifyDataChanged()
                    } else if (sheet.dialog.isShowing) {
                        k.toast("Gagal menyimpan: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
        sheet.show()
    }

    private fun confirmDelete(tx: JSONObject) {
        val transfer = tx.optJSONObject("transfer")
        val id = Ui.optString(tx, "id").ifBlank { txId }.ifBlank {
            Ui.optString(transfer, "outTransactionId").ifBlank { Ui.optString(transfer, "inTransactionId") }
        }
        if (id.isBlank()) return
        val isTransfer = Ui.optString(tx, "type").uppercase().startsWith("TRANSFER") || transfer != null
        k.confirm(
            "Hapus transaksi?",
            if (isTransfer) "Kedua sisi transaksi transfer ini akan dihapus dan saldo akun disesuaikan kembali."
            else "Transaksi ini akan dihapus dari riwayat dan saldo akun disesuaikan kembali.",
            "Hapus",
        ) {
            Ui.background {
                val res = host.api.request("DELETE", "/transactions/$id")
                Ui.post {
                    if (!alive) return@post
                    if (res.ok) {
                        k.toast("Transaksi dihapus.")
                        host.notifyDataChanged()
                        host.onBackPressedDispatcher.onBackPressed()
                    } else {
                        k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
    }

    // ---------------- field resolution helpers ----------------

    private fun resolveAmount(tx: JSONObject, transfer: JSONObject?, rawType: String, isTransfer: Boolean): Long {
        if (isTransfer && transfer != null) {
            val summary = transfer.optLong("amountMinor", -1L)
            if (summary >= 0L) return summary
        }
        return tx.optLong("amountMinor", 0L)
    }

    private fun resolveFee(tx: JSONObject, transfer: JSONObject?, rawType: String): Long {
        if (transfer != null) {
            val summary = transfer.optLong("adminFeeMinor", -1L)
            if (summary >= 0L) return summary
        }
        return tx.optLong("adminFeeMinor", 0L)
    }

    private fun resolveTransferString(tx: JSONObject, transfer: JSONObject?, key: String): String {
        val fromSummary = Ui.optString(transfer, key)
        if (fromSummary.isNotBlank()) return fromSummary
        return Ui.optString(tx, key)
    }

    /** Returns (fromName, toName) for a transfer, working for both combined and side payloads. */
    private fun resolveTransferParties(tx: JSONObject, rawType: String, acc: JSONObject?): Pair<String, String> {
        val transfer = tx.optJSONObject("transfer")
        val summaryFrom = transfer?.optJSONObject("fromAccount")
        val summaryTo = transfer?.optJSONObject("toAccount")
        val counterpart = tx.optJSONObject("transferCounterpart")
        if (summaryFrom != null || summaryTo != null) {
            val from = Ui.optString(summaryFrom, "name").ifBlank { Ui.optString(acc, "name") }
            val to = Ui.optString(summaryTo, "name").ifBlank { Ui.optString(counterpart, "name") }
            return from to to
        }
        val own = Ui.optString(acc, "name")
        val other = Ui.optString(counterpart, "name")
        return if (rawType == "TRANSFER_IN") other to own else own to other
    }

    private fun kindPrefix(kind: String): String = when (kind) {
        "INCOME" -> "IN"
        "TRANSFER" -> "TRF"
        else -> "EXP"
    }

    /** Prefers the server-issued code; falls back to IN-/EXP-/TRF-YYYYMMDDXXXX built from the WIB date. */
    private fun displayCode(tx: JSONObject, kind: String, rawType: String): String {
        val transfer = tx.optJSONObject("transfer")
        val fromApi = Ui.optString(tx, "code").ifBlank { Ui.optString(transfer, "code") }
        if (fromApi.isNotBlank()) return fromApi
        val iso = Ui.optString(tx, "occurredAt").ifBlank { resolveTransferString(tx, transfer, "occurredAt") }
        val day = try {
            Instant.parse(iso).atZone(ZoneId.of("Asia/Jakarta")).format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        } catch (_: Exception) {
            val d = Ui.parseDate(iso) ?: LocalDate.now()
            d.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        }
        val rawId = Ui.optString(tx, "id").filter { it.isLetterOrDigit() }.takeLast(4).uppercase()
        val suffix = rawId.ifBlank { "0000" }
        return "${kindPrefix(kind)}-$day$suffix"
    }

    private fun jenisLabel(kind: String): String = when (kind) {
        "INCOME" -> "Pemasukan"
        "EXPENSE" -> "Pengeluaran"
        else -> "Transfer Antar Akun"
    }

    private fun sourceLabel(source: String): String = when (source.uppercase()) {
        "MANUAL" -> "Manual"
        "NOTIFICATION" -> "Otomatis Notifikasi"
        "EMAIL" -> "Otomatis Gmail"
        "RECEIPT" -> "Otomatis Struk"
        "CHAT" -> "Otomatis Chat AI"
        "VOICE" -> "Otomatis Suara"
        "TRANSFER" -> "Transfer"
        else -> source.ifBlank { "Manual" }
    }

    private fun infoRow(label: String, value: String): LinearLayout {
        val compact = k.screenWidthDp() < 340 || k.ctx.resources.configuration.fontScale > 1.18f
        if (compact) {
            val col = k.column()
            col.setPadding(0, k.dp(8), 0, k.dp(8))
            col.addView(k.text(label, 12f, k.MUTED), MATCH, WRAP)
            col.addView(k.text(value, 13f, k.INK, "semi", lineMult = 1.25f), k.lp(MATCH, WRAP, mt = 3))
            return col
        }
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.setPadding(0, k.dp(8), 0, k.dp(8))
        val labelTv = k.text(label, 12.5f, k.MUTED)
        labelTv.setMinWidth(k.dp(120))
        row.addView(labelTv, k.lp(WRAP, WRAP, 1f))
        val valueTv = k.text(value, 12.5f, k.INK, "semi", Gravity.END, maxLines = 5, lineMult = 1.25f)
        valueTv.maxWidth = k.dp((k.screenWidthDp() * 0.55f).toInt())
        row.addView(valueTv, k.lp(WRAP, WRAP, ml = 10))
        return row
    }

    /** "DD/MM/YYYY, HH:mm:ss" in the device time zone. */
    private fun dateTimeLabel(iso: String): String {
        if (iso.isBlank()) return "-"
        return try {
            val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
            zoned.format(DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm:ss", Locale.US))
        } catch (_: Exception) {
            Ui.parseDate(iso)?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)) ?: iso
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
                iconTint = k.WHITE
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
        fun newInstance(tx: JSONObject, side: String? = null): TransactionDetailPage {
            val id = Ui.optString(tx, "id")
            return TransactionDetailPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("id", id)
                    putString("json", tx.toString())
                    if (!side.isNullOrBlank()) putString("side", side)
                }
            }
        }
    }
}
