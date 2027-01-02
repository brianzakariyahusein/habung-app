package id.habung.app.ui.pages.finance

import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.Kit
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.RingDecorView
import id.habung.app.ui.common.TransferHistoryUi
import id.habung.app.ui.common.TxFormat
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.pages.activity.TransactionDetailPage
import id.habung.app.ui.sheets.TransactionSheets
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** Wallet card visual used by Tambah kartu, Detail akun and success screens. */
internal fun walletCardView(
    k: Kit,
    provider: String,
    name: String,
    holder: String,
    balance: Long,
    typeLabel: String,
    iconKey: String,
    colors: Pair<Int, Int>,
    digits: String,
    heightDp: Int = 148,
    big: Boolean = true,
): FrameLayout {
    val frame = FrameLayout(k.ctx)
    frame.background = k.gradientCard(intArrayOf(colors.first, colors.second), 22f).background
    frame.clipToOutline = true
    // Card height grows with the system font scale so labels/balances never overlap or clip.
    val fontScale = k.ctx.resources.configuration.fontScale.coerceIn(1f, 2f)
    val cardHeight = k.dp((heightDp * fontScale).toInt())
    val decor = RingDecorView(k.ctx)
    decor.ringColor = 0x1FFFFFFF
    // Explicit height (not MATCH_PARENT): a MATCH_PARENT child would otherwise stretch to the whole
    // AT_MOST parent height inside scrollable/wrap-content pages.
    frame.addView(decor, FrameLayout.LayoutParams(MATCH, cardHeight))
    val c = k.column()
    c.setPadding(k.dp(16), k.dp(14), k.dp(16), k.dp(14))
    val top = k.row()
    val chip = FrameLayout(k.ctx)
    chip.background = k.shape(0x26FFFFFF, 8f)
    val chipIcon = k.icon(Icons.cardIcon(iconKey), 16, 0xE6FFFFFF.toInt())
    chip.addView(chipIcon, FrameLayout.LayoutParams(k.dp(16), k.dp(16), Gravity.CENTER))
    top.addView(chip, k.lp(k.dp(30), k.dp(30), mr = 8))
    top.addView(
        k.text(provider.ifBlank { "BANK / PENYEDIA" }.uppercase(), 10.5f, 0xF2FFFFFF.toInt(), "bold", maxLines = 1, spacing = 0.06f),
        0, WRAP, 1f,
    )
    top.addView(k.text(if (digits.isBlank()) "•• ••••" else "•• $digits", 11f, 0xD9FFFFFF.toInt(), "semi"))
    c.addView(top, MATCH, WRAP)
    c.addView(k.spacer(10) as View)
    c.addView(k.text(name.ifBlank { "Nama kartu" }, 16f, k.WHITE, "bold", maxLines = 1), MATCH, WRAP)
    c.addView(k.text(typeLabel, 11f, 0xBFFFFFFF.toInt()), k.lp(MATCH, WRAP, mt = 2))
    c.addSpace()
    val bottom = k.row()
    bottom.addView(k.text(holder.ifBlank { "Nama pemegang" }, 11.5f, 0xCCFFFFFF.toInt(), maxLines = 1), 0, WRAP, 1f)
    val balanceTv = k.autoSize(
        k.text(Ui.idr(balance), if (big) 24f else 19f, k.WHITE, "bold", maxLines = 1),
        11, if (big) 24 else 19,
    )
    balanceTv.maxWidth = k.dp((k.screenWidthDp() * 0.62f).toInt())
    bottom.addView(balanceTv, k.lp(WRAP, WRAP, ml = 8))
    c.addView(bottom, MATCH, WRAP)
    frame.addView(c, FrameLayout.LayoutParams(MATCH, cardHeight))
    return frame
}

/** "Tambah kartu baru" form (POST /accounts). */
class AccountFormPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private data class ColorOpt(val hex: String, val label: String)
    private val colorsList = listOf(
        ColorOpt("#0B3A30", "Hijau gelap"),
        ColorOpt("#1B3A78", "Biru"),
        ColorOpt("#8C2B45", "Marun"),
        ColorOpt("#0E5E63", "Teal"),
    )
    private val iconKeys = listOf("wallet", "card", "star")
    private val typeOptions = listOf("DEBIT" to "Debit", "CREDIT" to "Kredit", "EWALLET" to "E-wallet")

    private var type = "DEBIT"
    private var colorHex = colorsList.first().hex
    private var iconKey = iconKeys.first()
    private data class Institution(val code: String, val name: String, val type: String, val color: String)
    private var institutions: List<Institution> = emptyList()
    private var institutionsLoaded = false
    private var providerCode: String? = null
    private var providerName: String = ""

    override fun reload() {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        // top bar: back + title
        val top = k.row()
        top.addView(k.circleButton(R.drawable.ic_arrow_left, 42, k.WHITE, k.INK, k.LINE) { host.onBackPressedDispatcher.onBackPressed() })
        top.addView(k.text("Tambah kartu baru", 20f, k.INK, "bold"), k.lp(WRAP, WRAP, ml = 12))
        col.addView(top, MATCH, WRAP)

        col.addView(k.label("PRATINJAU KARTU", k.MUTED, 10.5f), k.lp(MATCH, WRAP, mt = 18, mb = 8))
        val previewHolder = FrameLayout(k.ctx)
        col.addView(previewHolder, k.lp(MATCH, WRAP))

        // fields
        val nameField = k.field("Contoh: Kartu harian")
        val holderField = k.field("Contoh: Sarah Wijaya")
        val balanceField = k.amountField()

        val typeChips = ArrayList<Pair<String, android.widget.TextView>>()

        fun typeLabel(): String = typeOptions.firstOrNull { it.first == type }?.second ?: "Debit"
        fun styleTypeChips() {
            typeChips.forEach { (cid, ctv) ->
                val sel = cid == type
                ctv.background = k.rect(if (sel) k.SOFT_STRONG else k.WHITE, 12f, if (sel) 0xFF9CC7B5.toInt() else k.LINE, 1f, ripple = true)
                ctv.setTextColor(if (sel) k.INK else k.PRIMARY)
            }
        }

        // "Bank atau penyedia" is a searchable dropdown backed by /catalogs/institutions.
        val providerPicker = k.searchPicker("Pilih bank atau penyedia", "Pilih bank atau penyedia")
        providerPicker.allowCustom = true
        providerPicker.searchHint = "Cari bank atau e-wallet…"
        providerPicker.emptyText = "Bank atau penyedia tidak ditemukan."
        providerPicker.customLabel = { "Gunakan \"$it\"" }
        providerPicker.onRequestOptions = { ready -> loadInstitutions { ready(searchOptions()) } }
        if (providerName.isNotBlank()) providerPicker.select(providerCode ?: "", providerName)

        fun renderPreview() {
            val provider = providerName.ifBlank { "BANK / PENYEDIA" }
            val name = nameField.text
            val holder = holderField.text
            val balance = balanceField.text.toLongOrNull() ?: 0L
            val colors = Pair(k.color(colorHex), k.darken(k.color(colorHex), 0.5f))
            previewHolder.removeAllViews()
            previewHolder.addView(
                walletCardView(k, provider, name, holder, balance, typeLabel(), iconKey, colors, ""),
                FrameLayout.LayoutParams(MATCH, WRAP),
            )
        }

        providerPicker.onPick = { key, label ->
            if (key.isBlank()) {
                // Custom provider typed by the user (not in the catalog).
                providerCode = null
                providerName = label
            } else {
                val inst = institutions.firstOrNull { it.code == key }
                providerCode = key
                providerName = inst?.name ?: label
                if (inst != null && inst.type.equals("EWALLET", true)) {
                    type = "EWALLET"
                    styleTypeChips()
                }
            }
            renderPreview()
        }

        // "Detail kartu" heading with sample button
        col.addView(k.spacer(6) as View)
        val detailRow = k.row()
        detailRow.addView(k.text("Detail kartu", 19f, k.INK, "bold"), 0, WRAP, 1f)
        val sampleBtn = k.text("Isi data contoh", 11.5f, k.PRIMARY, "semi")
        sampleBtn.setPadding(k.dp(12), k.dp(7), k.dp(12), k.dp(7))
        sampleBtn.background = k.rect(k.SOFT_STRONG, 12f, ripple = true)
        sampleBtn.isClickable = true
        detailRow.addView(sampleBtn)
        col.addView(detailRow, k.lp(MATCH, WRAP, mt = 16))
        col.addView(k.text("Ketuk kolom untuk mencoba data contoh.", 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 4, mb = 10))

        col.addView(k.fieldLabel("Jenis kartu"), k.lp(MATCH, WRAP, mb = 6))
        val typeRow = k.row()
        typeOptions.forEach { (code, label) ->
            val tv = k.text(label, 13f, k.INK, "semi", Gravity.CENTER)
            tv.gravity = Gravity.CENTER
            tv.minHeight = k.dp(44)
            tv.isClickable = true
            tv.setOnClickListener {
                type = code
                styleTypeChips()
                renderPreview()
            }
            typeChips.add(code to tv)
            typeRow.addView(tv, k.lp(0, k.dp(44), 1f, ml = if (code == typeOptions.first().first) 0 else 8))
        }
        col.addView(typeRow, k.lp(MATCH, WRAP))

        col.addView(k.fieldLabel("Bank atau penyedia"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(providerPicker.root, k.lp(MATCH, WRAP))
        col.addView(k.fieldLabel("Nama kartu"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(nameField.root, k.lp(MATCH, WRAP))

        val holderBalance = k.row(Gravity.TOP)
        val left = k.column()
        left.addView(k.fieldLabel("Nama pemegang"), k.lp(MATCH, WRAP, mb = 6))
        left.addView(holderField.root, k.lp(MATCH, WRAP))
        val right = k.column()
        right.addView(k.fieldLabel("Saldo awal"), k.lp(MATCH, WRAP, mb = 6))
        right.addView(balanceField.root, k.lp(MATCH, WRAP))
        holderBalance.addView(left, k.lp(0, WRAP, 1f, mr = 8))
        holderBalance.addView(right, k.lp(0, WRAP, 1f, ml = 8))
        col.addView(holderBalance, k.lp(MATCH, WRAP, mt = 14))

        col.addView(k.text("Tampilan kartu", 16f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 18, mb = 10))
        val lookRow = k.row(Gravity.TOP)
        val colorCol = k.column()
        colorCol.addView(k.text("Warna", 12f, k.INK, "bold"), k.lp(MATCH, WRAP, mb = 8))
        val swatchRow = k.row()
        val swatches = ArrayList<Pair<String, FrameLayout>>()
        colorsList.forEach { opt ->
            val sw = FrameLayout(k.ctx)
            sw.isClickable = true
            sw.setOnClickListener {
                colorHex = opt.hex
                swatches.forEach { (hex, view) ->
                    val sel = hex == colorHex
                    val c = k.color(hex)
                    view.background = k.circleBg(c, 34, if (sel) k.INK else null, 2f)
                    view.removeAllViews()
                    if (sel) {
                        val check = k.icon(R.drawable.ic_check, 16, k.WHITE)
                        view.addView(check, FrameLayout.LayoutParams(k.dp(16), k.dp(16), Gravity.CENTER))
                    }
                }
                renderPreview()
            }
            swatches.add(opt.hex to sw)
            swatchRow.addView(sw, k.lp(k.dp(34), k.dp(34), mr = 10))
        }
        colorCol.addView(swatchRow, MATCH, WRAP)
        lookRow.addView(colorCol, k.lp(0, WRAP, 1f))

        val iconCol = k.column()
        iconCol.addView(k.text("Ikon", 12f, k.INK, "bold"), k.lp(MATCH, WRAP, mb = 8))
        val iconRow = k.row()
        val iconViews = ArrayList<Pair<String, FrameLayout>>()
        iconKeys.forEach { key ->
            val box = FrameLayout(k.ctx)
            box.isClickable = true
            box.setOnClickListener {
                iconKey = key
                iconViews.forEach { (kk, v) ->
                    val sel = kk == iconKey
                    v.background = k.rect(if (sel) k.SOFT_STRONG else k.WHITE, 12f, if (sel) 0xFF9CC7B5.toInt() else k.LINE, 1f, ripple = true)
                    (v.getChildAt(0) as android.widget.ImageView).imageTintList = android.content.res.ColorStateList.valueOf(if (sel) k.INK else k.PRIMARY)
                }
                renderPreview()
            }
            val iv = k.icon(Icons.cardIcon(key), 20, k.PRIMARY)
            box.addView(iv, FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
            iconViews.add(key to box)
            iconRow.addView(box, k.lp(k.dp(44), k.dp(44), mr = 8))
        }
        iconCol.addView(iconRow, MATCH, WRAP)
        lookRow.addView(iconCol, k.lp(WRAP, WRAP, ml = 14))
        col.addView(lookRow, k.lp(MATCH, WRAP))

        val saveBtn = k.btnPrimary("Simpan kartu")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 22))
        attachRoot(scroll)

        // init visual selections
        styleTypeChips()
        swatches.forEach { (hex, view) ->
            val sel = hex == colorHex
            view.background = k.circleBg(k.color(hex), 34, if (sel) k.INK else null, 2f)
            if (sel) view.addView(k.icon(R.drawable.ic_check, 16, k.WHITE), FrameLayout.LayoutParams(k.dp(16), k.dp(16), Gravity.CENTER))
        }
        iconViews.forEach { (key, view) ->
            val sel = key == iconKey
            view.background = k.rect(if (sel) k.SOFT_STRONG else k.WHITE, 12f, if (sel) 0xFF9CC7B5.toInt() else k.LINE, 1f, ripple = true)
        }
        renderPreview()

        val watcher = object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { renderPreview() }
        }
        nameField.edit.addTextChangedListener(watcher)
        holderField.edit.addTextChangedListener(watcher)
        balanceField.edit.addTextChangedListener(watcher)

        // prefill holder name from profile
        apiGet("/users/me") { res ->
            if (!res.ok) return@apiGet
            try {
                val fullName = Ui.optString(res.jsonObject().optJSONObject("profile"), "fullName").orEmpty()
                if (fullName.isNotBlank() && holderField.text.isBlank()) {
                    holderField.setText(fullName)
                    renderPreview()
                }
            } catch (_: Exception) {
            }
        }
        // institution catalog for the searchable "Bank atau penyedia" dropdown (and provider -> code)
        loadInstitutions {
            providerPicker.updateOptions(searchOptions())
            val inst = providerCode?.let { code -> institutions.firstOrNull { it.code == code } }
            if (inst != null && providerName != inst.name) {
                providerName = inst.name
                providerPicker.select(inst.code, inst.name)
                renderPreview()
            }
        }

        var saving = false
        fun fillSample() {
            val bca = institutions.firstOrNull { it.code == "BCA" }
            providerCode = bca?.code ?: "BCA"
            providerName = bca?.name ?: "BCA"
            providerPicker.select(providerCode, providerName)
            nameField.setText("Kartu harian")
            if (holderField.text.isBlank()) holderField.setText("Sarah Wijaya")
            balanceField.setText("750000")
            type = "DEBIT"
            colorHex = colorsList.first().hex
            iconKey = iconKeys.first()
            styleTypeChips()
            swatches.forEach { (hex, view) ->
                val sel = hex == colorHex
                view.background = k.circleBg(k.color(hex), 34, if (sel) k.INK else null, 2f)
                view.removeAllViews()
                if (sel) view.addView(k.icon(R.drawable.ic_check, 16, k.WHITE), FrameLayout.LayoutParams(k.dp(16), k.dp(16), Gravity.CENTER))
            }
            iconViews.forEach { (kk, v) ->
                val sel = kk == iconKey
                v.background = k.rect(if (sel) k.SOFT_STRONG else k.WHITE, 12f, if (sel) 0xFF9CC7B5.toInt() else k.LINE, 1f, ripple = true)
                (v.getChildAt(0) as android.widget.ImageView).imageTintList = android.content.res.ColorStateList.valueOf(if (sel) k.INK else k.PRIMARY)
            }
            renderPreview()
        }
        sampleBtn.setOnClickListener { fillSample() }

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val provider = providerName.trim()
            val name = nameField.text
            val holder = holderField.text
            val balance = balanceField.text.toLongOrNull() ?: 0L
            if (provider.isBlank()) { k.toast("Pilih bank atau penyedia"); return@setOnClickListener }
            if (name.isBlank()) { k.toast("Isi nama kartu"); return@setOnClickListener }
            if (balance < 0) { k.toast("Saldo awal tidak boleh negatif"); return@setOnClickListener }
            val match = providerCode?.let { code -> institutions.firstOrNull { it.code == code } }
            val code = match?.code ?: provider.uppercase().replace(Regex("[^A-Z0-9]"), "").take(12)
            val instName = match?.name ?: provider
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            val body = JSONObject()
                .put("name", name)
                .put("institutionCode", code)
                .put("institutionName", instName)
                .put("holderName", holder)
                .put("type", type)
                .put("color", colorHex)
                .put("icon", iconKey)
                .put("currency", "IDR")
                .put("initialBalanceMinor", balance)
                .put("initialBalanceDate", Ui.nowIso())
            apiCall("POST", "/accounts", body) { res ->
                saving = false
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
                if (res.ok) {
                    host.notifyDataChanged()
                    val created = try { res.jsonObject() } catch (_: Exception) { JSONObject() }
                    host.open(
                        AccountSuccessPage.newInstance(
                            provider = instName,
                            name = name,
                            holder = holder,
                            balance = balance,
                            typeLabel = typeLabel(),
                            iconKey = iconKey,
                            colorHex = colorHex,
                        ),
                    )
                } else {
                    k.toast("Gagal menyimpan kartu: " + apiError(res))
                }
            }
        }
    }

    /** Catalog rows for the searchable "Bank atau penyedia" dropdown. */
    private fun searchOptions(): List<Kit.SearchOption> = institutions.map { inst ->
        val ewallet = inst.type.equals("EWALLET", true)
        val cash = inst.code == "CASH"
        val typeLabelValue = when {
            ewallet -> "E-wallet"
            cash -> "Tunai"
            else -> "Bank"
        }
        val iconRes = when {
            cash -> R.drawable.ic_coin
            ewallet -> R.drawable.ic_wallet
            else -> R.drawable.ic_bank
        }
        Kit.SearchOption(
            key = inst.code,
            label = inst.name,
            subtitle = "$typeLabelValue · ${inst.code}",
            iconRes = iconRes,
            tint = inst.color.takeIf { it.isNotBlank() }?.let { k.color(it) },
        )
    }

    /** Loads /catalogs/institutions once; [onDone] runs on the main thread with data cached. */
    private fun loadInstitutions(onDone: (() -> Unit)? = null) {
        if (institutionsLoaded) {
            onDone?.invoke()
            return
        }
        apiGet("/catalogs/institutions") { res ->
            if (!res.ok) {
                onDone?.invoke()
                return@apiGet
            }
            val list = ArrayList<Institution>()
            try {
                val arr = res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val code = Ui.optString(o, "code")
                    val name = Ui.optString(o, "name")
                    if (code.isBlank() || name.isBlank()) continue
                    list.add(Institution(code, name, Ui.optString(o, "type"), Ui.optString(o, "color")))
                }
            } catch (_: Exception) {
            }
            if (list.isNotEmpty()) {
                institutions = list
                institutionsLoaded = true
            }
            onDone?.invoke()
        }
    }
}

/** Success screen after creating an account. */
class AccountSuccessPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    override fun reload() {
        val provider = arg("provider")
        val name = arg("name")
        val holder = arg("holder")
        val balance = arg("balance").toLongOrNull() ?: 0L
        val typeLabel = arg("typeLabel")
        val iconKey = arg("iconKey").ifBlank { "wallet" }
        val colorHex = arg("colorHex").ifBlank { "#0B3A30" }

        val root = k.column()
        // Scrollable + fillViewport so the success screen still fits and scrolls on short phones
        // or with large font scales; addSpace keeps the button pinned to the bottom when it fits.
        val scroll = k.scroll(root, bottomPadDp = 24, hPadDp = 20, topPadDp = 14)
        root.addView(k.text("Dompet saya", 18f, k.INK, "bold"))
        root.addSpace()
        val center = k.column()
        center.gravity = Gravity.CENTER_HORIZONTAL
        val doneIcon = FrameLayout(k.ctx)
        doneIcon.background = k.circleBg(k.LIME, 76, rippleColor = null)
        doneIcon.addView(k.icon(R.drawable.ic_check, 34, k.PRIMARY), FrameLayout.LayoutParams(k.dp(34), k.dp(34), Gravity.CENTER))
        center.addView(doneIcon, k.lp(k.dp(76), k.dp(76), gravity = Gravity.CENTER_HORIZONTAL))
        center.addView(k.text("Kartu berhasil disimpan", 23f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
        center.addView(
            k.text("Kartu baru sudah ditambahkan ke Dompet saya.", 13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.35f),
            k.lp(MATCH, WRAP, mt = 6),
        )
        val colors = Pair(k.color(colorHex), k.darken(k.color(colorHex), 0.5f))
        val preview = walletCardView(k, provider, name, holder, balance, typeLabel, iconKey, colors, "", 140, big = false)
        center.addView(preview, k.lp(MATCH, WRAP, mt = 20))
        root.addView(center, MATCH, WRAP)
        root.addSpace()
        val backBtn = k.btnPrimary("Kembali ke Beranda") { host.showTab("home") }
        root.addView(backBtn, MATCH, WRAP)
        attachRoot(scroll)
    }

    companion object {
        fun newInstance(provider: String, name: String, holder: String, balance: Long, typeLabel: String, iconKey: String, colorHex: String) =
            AccountSuccessPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("provider", provider)
                    putString("name", name)
                    putString("holder", holder)
                    putString("balance", balance.toString())
                    putString("typeLabel", typeLabel)
                    putString("iconKey", iconKey)
                    putString("colorHex", colorHex)
                }
            }
    }
}

/** "Detail akun" page: wallet card, account info, edit sheet and import shortcut. */
class AccountDetailPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var accountId: String = ""
    private var lastAccount: JSONObject? = null
    private var lastTransactions: JSONArray = JSONArray()
    private var loadingNow = false
    private var historyVisibleCount = 5

    override fun reload() {
        if (accountId.isBlank()) accountId = arg("id")
        if (accountId.isBlank()) return
        if (lastAccount == null) {
            val (scroll, col) = bareScroll(40, 20)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/accounts/$accountId/overview", mapOf("limit" to "50"), useCache = false) { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    val root = res.jsonObject()
                    val account = root.optJSONObject("account") ?: root
                    val txRaw = root.optJSONObject("transactions")?.optJSONArray("data") ?: JSONArray()
                    lastAccount = account
                    lastTransactions = txRaw
                    render(account)
                } catch (e: Exception) {
                    k.toast("Data akun tidak dapat dibaca")
                }
            } else if (lastAccount == null) {
                val (scroll, col) = bareScroll(40, 20)
                header(col, "DOMPET SAYA", "Detail akun", null)
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
            } else {
                k.toast("Gagal memperbarui: " + apiError(res))
            }
        }
    }

    private fun render(a: JSONObject) {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        // Header row: back + label + 3-dot overflow menu (Hapus akun) on the top right.
        val topRow = k.row()
        topRow.addView(
            k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.INK, k.LINE) { host.onBackPressedDispatcher.onBackPressed() },
            k.lp(k.dp(40), k.dp(40)),
        )
        topRow.addView(k.label("DOMPET SAYA", k.PRIMARY, 11f), k.lp(WRAP, WRAP, 1f, Gravity.CENTER_VERTICAL, ml = 12))
        val moreBtn = FrameLayout(k.ctx)
        moreBtn.background = k.circleBg(k.WHITE, 40, k.LINE, 1.2f, rippleColor = 0x1F005541)
        moreBtn.addView(k.icon(R.drawable.ic_more_vert, 20, k.INK), FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
        moreBtn.isClickable = true
        moreBtn.contentDescription = "Opsi lainnya"
        moreBtn.setOnClickListener { showAccountMenu(a) }
        topRow.addView(moreBtn, k.lp(k.dp(40), k.dp(40)))
        col.addView(topRow, MATCH, WRAP)
        col.addView(k.text("Detail akun", 28f, k.INK, "bold", lineMult = 1.1f), k.lp(MATCH, WRAP, mt = 14))
        col.addView(
            k.text("Informasi rekening dan transaksi historis.", 13f, k.MUTED, "regular", lineMult = 1.35f),
            k.lp(MATCH, WRAP, mt = 6),
        )
        col.addView(k.spacer(16) as View)

        val code = Ui.optString(a, "institutionCode").ifBlank { Ui.optString(a, "institutionName") }
        val colors = Icons.walletGradient(code, Ui.optString(a, "color"))
        val digits = Ui.optString(a, "accountNumber").filter { it.isDigit() }.takeLast(4)
        val brand = Ui.optString(a, "institutionName").ifBlank { Ui.optString(a, "name") }.removePrefix("Bank ").ifBlank { Ui.optString(a, "name") }
        val card = walletCardView(
            k = k,
            provider = brand,
            name = Ui.optString(a, "name"),
            holder = Ui.optString(a, "holderName"),
            balance = a.optLong("currentBalanceMinor", 0L),
            typeLabel = Icons.accountTypeLabel(Ui.optString(a, "type")),
            iconKey = Ui.optString(a, "icon"),
            colors = colors,
            digits = digits,
            heightDp = 150,
            big = true,
        )
        col.addView(card, k.lp(MATCH, WRAP, mt = 2))

        // Shortcut row: catat pemasukan, pengeluaran, atau transfer dari akun ini.
        col.addView(k.spacer(16) as View)
        val quickRow = k.row(Gravity.TOP)
        data class QuickAction(val label: String, val kind: String, val iconRes: Int, val bg: Int, val tint: Int)
        val quickActions = listOf(
            QuickAction("Uang masuk", "INCOME", R.drawable.ic_money_in, k.TILE_TEAL, k.PRIMARY),
            QuickAction("Uang keluar", "EXPENSE", R.drawable.ic_money_out, k.TILE_AMBER, k.WARN_DARK),
            QuickAction("Transfer", "TRANSFER", R.drawable.ic_money_transfer, k.TILE_BLUE, k.BLUE),
        )
        quickActions.forEachIndexed { idx, action ->
            val box = k.column()
            box.background = k.rect(
                action.bg,
                16f,
                k.tintBg(action.tint, 0.55f),
                1f,
                ripple = true,
            )
            box.gravity = Gravity.CENTER_HORIZONTAL
            box.setPadding(k.dp(6), k.dp(12), k.dp(6), k.dp(12))
            box.addView(
                k.iconTile(action.iconRes, k.WHITE, action.tint, 38, 12f, 20),
                k.lp(k.dp(38), k.dp(38), gravity = Gravity.CENTER_HORIZONTAL),
            )
            box.addView(
                k.text(action.label, 11.5f, k.INK, "semi", Gravity.CENTER, maxLines = 1),
                k.lp(MATCH, WRAP, mt = 8),
            )
            box.isClickable = true
            box.isFocusable = true
            box.setOnClickListener {
                TransactionSheets.showForm(host, action.kind, accountId, Ui.optString(a, "name"))
            }
            quickRow.addView(box, k.lp(0, WRAP, 1f, ml = if (idx == 0) 0 else 8))
        }
        col.addView(quickRow, k.lp(MATCH, WRAP))

        // Riwayat transaksi akun: daftar datar tanpa header hari/tanggal, 5 item dulu lalu
        // bisa "Tampilkan lebih banyak" atau ditutup kembali agar halaman tidak terlalu panjang.
        col.addView(k.spacer(20) as View)
        val uniqueHistory = ArrayList<JSONObject>()
        val seenTransferGroups = HashSet<String>()
        for (i in 0 until lastTransactions.length()) {
            val tx = lastTransactions.optJSONObject(i) ?: continue
            if (TransferHistoryUi.isDuplicate(tx, seenTransferGroups)) continue
            uniqueHistory.add(tx)
        }
        if (historyVisibleCount > uniqueHistory.size) historyVisibleCount = uniqueHistory.size
        if (historyVisibleCount < 5) historyVisibleCount = minOf(5, uniqueHistory.size)

        val historyHeader = k.row(Gravity.CENTER_VERTICAL)
        historyHeader.addView(k.text("Riwayat transaksi", 18f, k.INK, "bold"), 0, WRAP, 1f)
        if (uniqueHistory.isNotEmpty()) {
            val badge = k.text("${uniqueHistory.size}", 11f, k.PRIMARY, "bold")
            badge.setPadding(k.dp(9), k.dp(4), k.dp(9), k.dp(4))
            badge.background = k.shape(k.SOFT, 9f)
            historyHeader.addView(badge)
        }
        col.addView(historyHeader, k.lp(MATCH, WRAP, mb = 10))

        if (uniqueHistory.isEmpty()) {
            val empty = k.card(18f, k.WHITE, 16, 18, k.LINE)
            empty.addView(k.text("Belum ada transaksi", 14f, k.INK, "bold"))
            empty.addView(
                k.text("Transaksi yang tercatat di akun ini akan tampil di sini.", 12f, k.MUTED, lineMult = 1.35f),
                k.lp(MATCH, WRAP, mt = 4),
            )
            col.addView(empty, MATCH, WRAP)
        } else {
            val historyHolder = k.column()
            col.addView(historyHolder, MATCH, WRAP)
            fun renderHistory() {
                historyHolder.removeAllViews()
                val visible = uniqueHistory.take(historyVisibleCount.coerceAtLeast(5))
                val body = k.card(18f, k.WHITE, 0, 4, k.LINE)
                visible.forEachIndexed { idx, tx ->
                    if (TransferHistoryUi.isTransfer(tx)) {
                        body.addView(TransferHistoryUi.row(host, tx), MATCH, WRAP)
                    } else {
                        body.addView(accountHistoryRow(tx, Ui.optString(a, "name")), MATCH, WRAP)
                    }
                    if (idx != visible.lastIndex) {
                        val d = View(k.ctx)
                        d.setBackgroundColor(k.LINE)
                        body.addView(d, k.lp(MATCH, 1, ml = 16, mr = 16))
                    }
                }
                historyHolder.addView(body, MATCH, WRAP)

                if (uniqueHistory.size > 5) {
                    val more = visible.size < uniqueHistory.size
                    val canClose = visible.size > 5
                    if (more || canClose) {
                        val actions = k.row(Gravity.CENTER_VERTICAL)
                        var added = 0
                        if (more) {
                            val remaining = uniqueHistory.size - visible.size
                            val moreBtn = k.btnSoft("Tampilkan lebih banyak ($remaining)", 44) {
                                historyVisibleCount = (visible.size + 5).coerceAtMost(uniqueHistory.size)
                                renderHistory()
                            }
                            val lp = if (canClose) k.lp(0, k.dp(44), 1f, mr = 6) else k.lp(MATCH, k.dp(44))
                            actions.addView(moreBtn, lp)
                            added++
                        }
                        if (canClose) {
                            val closeBtn = k.btnOutline("Tutup", 44, k.INK) {
                                historyVisibleCount = 5
                                renderHistory()
                            }
                            val lp = if (added > 0) k.lp(0, k.dp(44), 1f, ml = 6) else k.lp(MATCH, k.dp(44))
                            actions.addView(closeBtn, lp)
                        }
                        historyHolder.addView(actions, k.lp(MATCH, WRAP, mt = 10))
                    }
                }
            }
            renderHistory()
        }

        attachRoot(scroll)
    }

    private fun txDate(iso: String): LocalDate {
        return try {
            Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
        } catch (_: Exception) {
            Ui.parseDate(iso) ?: LocalDate.now()
        }
    }

    private fun accountHistoryRow(tx: JSONObject, accountName: String): LinearLayout {
        val type = Ui.optString(tx, "type").ifBlank { "EXPENSE" }
        val cat = tx.optJSONObject("category")
        val counterpart = tx.optJSONObject("transferCounterpart")
        val row = k.row(Gravity.CENTER_VERTICAL)
        row.setPadding(k.dp(16), k.dp(12), k.dp(16), k.dp(12))
        row.addView(
            k.iconTile(
                TxFormat.icon(type, Ui.optString(cat, "icon")),
                0xFFF2F6EF.toInt(),
                k.PRIMARY,
                40, 12f, 20,
            ),
            k.lp(k.dp(40), k.dp(40), mr = 12),
        )
        val textCol = k.column()
        val title = Ui.optString(tx, "description").ifBlank { Ui.optString(cat, "name").ifBlank { "Transaksi" } }
        textCol.addView(k.text(title, 13.5f, k.INK, "bold", maxLines = 1))
        val catName = Ui.optString(cat, "name").takeIf { it.isNotBlank() }
        val counterpartName = Ui.optString(counterpart, "name")
        val occurredLabel = Ui.formatDateTimeCompact(Ui.optString(tx, "occurredAt"))
        val sub = when {
            occurredLabel.isNotBlank() -> occurredLabel
            counterpartName.isNotBlank() && type.uppercase() == "TRANSFER_OUT" -> "$accountName → $counterpartName"
            counterpartName.isNotBlank() && type.uppercase() == "TRANSFER_IN" -> "$counterpartName → $accountName"
            else -> TxFormat.subtitle(type, accountName, catName)
        }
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

    /** Themed bottom-sheet menu opened from the top-right 3-dot button. */
    private fun showAccountMenu(a: JSONObject) {
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(24))
        content.addView(k.text("Opsi akun", 21f, k.INK, "bold"), k.lp(MATCH, WRAP))
        val accName = Ui.optString(a, "name").ifBlank { "Akun" }
        val typeLabel = Icons.accountTypeLabel(Ui.optString(a, "type"))
        content.addView(
            k.text("$accName · $typeLabel", 12.5f, k.MUTED, maxLines = 1),
            k.lp(MATCH, WRAP, mt = 4, mb = 14),
        )

        val menuCard = k.card(20f, k.WHITE, 0, 4, k.LINE)

        fun addMenuRow(
            iconRes: Int,
            tileBg: Int,
            tint: Int,
            title: String,
            subtitle: String,
            titleColor: Int,
            onClick: () -> Unit,
        ) {
            val row = k.row()
            row.setPadding(k.dp(14), k.dp(12), k.dp(10), k.dp(12))
            row.isClickable = true
            row.addView(
                k.iconTile(iconRes, tileBg, tint, 40, 12f, 20),
                k.lp(k.dp(40), k.dp(40), mr = 12),
            )
            val col = k.column()
            col.addView(k.text(title, 14.5f, titleColor, "bold", maxLines = 1))
            col.addView(k.text(subtitle, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
            row.addView(col, k.lp(0, WRAP, 1f))
            row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
            row.setOnClickListener {
                sheet.dismiss()
                onClick()
            }
            menuCard.addView(row, MATCH, WRAP)
        }

        fun addMenuDivider() {
            val divider = View(k.ctx)
            divider.setBackgroundColor(k.LINE)
            menuCard.addView(divider, k.lp(MATCH, 1, ml = 14, mr = 14))
        }

        addMenuRow(R.drawable.ic_edit, k.SOFT, k.PRIMARY, "Edit akun & saldo", "Perbarui nama, nomor, atau saldo awal", k.INK) {
            showEditSheet(a)
        }
        addMenuDivider()
        addMenuRow(R.drawable.ic_upload, k.TILE_BLUE, k.BLUE, "Impor transaksi historis", "Tambahkan riwayat tanpa mengubah saldo", k.INK) {
            host.open(ImportPage.newInstance(accountId, Ui.optString(a, "name")))
        }
        addMenuDivider()
        addMenuRow(R.drawable.ic_nav_activity, k.TILE_TEAL, k.PRIMARY, "Lihat aktivitas akun", "Riwayat transaksi khusus akun ini", k.INK) {
            host.openActivityForAccount(accountId, Ui.optString(a, "name").ifBlank { accName })
        }
        addMenuDivider()
        addMenuRow(R.drawable.ic_trash, k.TILE_RED, k.DANGER, "Hapus akun", "Keluarkan akun ini dari Dompet saya", k.DANGER) {
            confirmDeleteAccount(a)
        }
        content.addView(menuCard, k.lp(MATCH, WRAP))

        content.addView(
            k.btnOutline("Batal", 46, k.INK) { sheet.dismiss() },
            k.lp(MATCH, WRAP, mt = 12),
        )
        sheet.show()
    }

    /** Delete confirmation styled like the budget warning overlay (amber icon, centered copy, stacked buttons). */
    private fun confirmDeleteAccount(a: JSONObject) {
        val name = Ui.optString(a, "name").ifBlank { "ini" }
        val sheet = k.bottomSheet(k.WHITE)
        val content = sheet.content
        content.setPadding(k.dp(22), 0, k.dp(22), k.dp(26))

        val iconWrap = FrameLayout(k.ctx)
        val circle = View(k.ctx)
        circle.background = k.circleBg(k.WARN_SOFT, 76, rippleColor = null)
        iconWrap.addView(circle, FrameLayout.LayoutParams(k.dp(76), k.dp(76), Gravity.CENTER))
        iconWrap.addView(k.icon(R.drawable.ic_alert, 32, k.WARN_DARK), FrameLayout.LayoutParams(k.dp(32), k.dp(32), Gravity.CENTER))
        content.addView(iconWrap, k.lp(MATCH, k.dp(76), mt = 8))
        content.addView(k.text("Hapus akun ini?", 22f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
        content.addView(
            k.text(
                "\"$name\" akan dihapus dari Dompet saya. Transaksi historis yang sudah tercatat tetap tersimpan dan tidak ikut terhapus.",
                13.5f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f,
            ),
            k.lp(MATCH, WRAP, mt = 8),
        )
        val primary = k.btnPrimary("Ya, hapus akun")
        content.addView(primary, k.lp(MATCH, WRAP, mt = 22))
        val secondary = k.btnOutline("Batal", 50, k.INK) { sheet.dismiss() }
        content.addView(secondary, k.lp(MATCH, WRAP, mt = 10))

        primary.setOnClickListener {
            sheet.dismiss()
            Ui.background {
                val res = host.api.request("DELETE", "/accounts/$accountId")
                Ui.post {
                    if (!alive) return@post
                    if (res.ok) {
                        k.toast("Akun berhasil dihapus.")
                        host.notifyDataChanged()
                        host.onBackPressedDispatcher.onBackPressed()
                    } else {
                        k.toast("Gagal menghapus: " + res.errorSummary().lineSequence().first())
                    }
                }
            }
        }
        sheet.show()
    }

    private fun showEditSheet(a: JSONObject) {
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(24))
        content.addView(k.text("Edit akun & saldo", 21f, k.INK, "bold"), k.lp(MATCH, WRAP))
        content.addView(k.text("Perbarui nama akun atau sesuaikan saldo awal.", 12.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 4, mb = 12))

        val nameField = k.field("Nama akun", Ui.optString(a, "name"))
        val holderField = k.field("Nama pemegang", Ui.optString(a, "holderName"))
        val numberField = k.field("Nomor rekening (opsional)", Ui.optString(a, "accountNumber"))
        content.addView(k.fieldLabel("Nama akun"), k.lp(MATCH, WRAP, mb = 6))
        content.addView(nameField.root, k.lp(MATCH, WRAP))
        content.addView(k.fieldLabel("Nama pemegang"), k.lp(MATCH, WRAP, mt = 10, mb = 6))
        content.addView(holderField.root, k.lp(MATCH, WRAP))
        content.addView(k.fieldLabel("Nomor rekening / kartu"), k.lp(MATCH, WRAP, mt = 10, mb = 6))
        content.addView(numberField.root, k.lp(MATCH, WRAP))

        content.addView(k.label("SALDO AWAL", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 16, mb = 6))
        val initial = a.optLong("initialBalanceMinor", 0L)
        val balanceField = k.amountField(initial = if (initial > 0) initial.toString() else "")
        content.addView(balanceField.root, k.lp(MATCH, WRAP))
        val dateField = k.dateField(Ui.parseDate(Ui.optString(a, "initialBalanceDate")) ?: LocalDate.now())
        content.addView(k.fieldLabel("Tanggal saldo awal"), k.lp(MATCH, WRAP, mt = 10, mb = 6))
        content.addView(dateField.root, k.lp(MATCH, WRAP))

        val save = k.btnPrimary("Simpan perubahan")
        content.addView(save, k.lp(MATCH, WRAP, mt = 16))

        save.setOnClickListener {
            val newName = nameField.text
            if (newName.isBlank()) { k.toast("Nama akun wajib diisi"); return@setOnClickListener }
            save.isEnabled = false
            save.alpha = 0.6f
            val patch = JSONObject().put("name", newName).put("holderName", holderField.text)
                .put("accountNumber", numberField.text)
            val balance = balanceField.text.toLongOrNull() ?: 0L
            val balanceBody = JSONObject()
                .put("initialBalanceMinor", balance)
                .put("initialBalanceDate", dateField.date.toString())
            Ui.background {
                val r1 = host.api.request("PATCH", "/accounts/$accountId", patch)
                val r2 = if (r1.ok) host.api.request("PATCH", "/accounts/$accountId/balance", balanceBody) else r1
                Ui.post { if (!alive) return@post
                    save.isEnabled = true
                    save.alpha = 1f
                    if (r1.ok && r2.ok) {
                        sheet.dismiss()
                        k.toast("Akun berhasil diperbarui.")
                        host.notifyDataChanged()
                        reload()
                    } else {
                        val err = if (!r1.ok) r1.errorSummary() else r2.errorSummary()
                        k.toast("Gagal menyimpan: " + err.lineSequence().first())
                    }
                }
            }
        }
        sheet.show()
    }

    companion object {
        fun newInstance(id: String) = AccountDetailPage().apply {
            arguments = android.os.Bundle().apply { putString("id", id) }
        }
    }
}

/** "Impor transaksi" page: uploads a CSV via multipart POST /imports, then commits it. */
class ImportPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var selectedUri: Uri? = null
    private var fileName: String = ""
    private var accounts: List<Pair<String, String>> = emptyList()
    private var accountId: String? = null
    private var rangeOption: String = "LAST_7_DAYS"
    private var uiBuilt = false
    private var picker: Kit.PickerField? = null
    private var fileTitle: android.widget.TextView? = null
    private var fileSubtitle: android.widget.TextView? = null
    private var periodChips: ArrayList<Pair<String, android.widget.TextView>> = ArrayList()
    private var importBtn: android.widget.TextView? = null
    private var statusText: android.widget.TextView? = null
    private var busy = false

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            val name = queryDisplayName(uri) ?: "mutasi.csv"
            fileName = if (name.lowercase().endsWith(".csv")) name else "$name.csv"
            fileTitle?.text = fileName
            fileSubtitle?.text = "Berkas siap diimpor"
            refreshBtn()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            k.ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun reload() {
        if (accountId == null) accountId = arg("accountId").takeIf { it.isNotBlank() }
        if (!uiBuilt) {
            uiBuilt = true
            buildUi()
            loadAccounts()
        }
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "RIWAYAT AKUN", "Impor transaksi", "Tambahkan histori tanpa mengubah saldo saat ini.")

        val pickerField = k.picker("Pilih akun tujuan", "Akun tujuan")
        val initialName = arg("accountName").takeIf { it.isNotBlank() }
        if (accountId != null && initialName != null) pickerField.select(accountId, initialName)
        picker = pickerField
        col.addView(k.fieldLabel("Akun tujuan"), k.lp(MATCH, WRAP, mt = 16, mb = 6))
        col.addView(pickerField.root, k.lp(MATCH, WRAP))

        col.addView(k.spacer(14) as View)
        val periodCard = k.card(20f, k.WHITE, 16, 14, k.LINE)
        periodCard.addView(k.label("PERIODE HISTORI", k.PRIMARY, 10.5f))
        val rangeTitle = k.text("7 hari terakhir", 13.5f, k.INK, "bold")
        periodCard.addView(rangeTitle, k.lp(MATCH, WRAP, mt = 6))
        val chipsRow = k.row()
        chipsRow.setPadding(0, k.dp(10), 0, 0)
        val ranges = listOf("LAST_7_DAYS" to "7 hari terakhir", "LAST_30_DAYS" to "1 bulan terakhir")
        fun styleRange() {
            periodChips.forEach { (code, tv) ->
                val sel = code == rangeOption
                tv.background = k.rect(if (sel) k.SOFT_STRONG else 0xFFF1F7EF.toInt(), 10f, if (sel) 0xFF9CC7B5.toInt() else null, 1f, ripple = true)
                tv.setTextColor(if (sel) k.INK else k.PRIMARY)
            }
            rangeTitle.text = ranges.firstOrNull { it.first == rangeOption }?.second ?: rangeOption
        }
        ranges.forEach { (code, label) ->
            val tv = k.text(label, 12f, k.PRIMARY, "semi")
            tv.setPadding(k.dp(12), k.dp(8), k.dp(12), k.dp(8))
            tv.isClickable = true
            tv.setOnClickListener {
                rangeOption = code
                styleRange()
            }
            periodChips.add(code to tv)
            chipsRow.addView(tv, k.lp(WRAP, WRAP, mr = 8))
        }
        periodCard.addView(chipsRow, MATCH, WRAP)
        col.addView(periodCard, k.lp(MATCH, WRAP, mt = 10))

        val fileCard = k.card(20f, k.WHITE, 14, 14, k.LINE)
        val fileRow = k.row()
        fileRow.addView(k.iconTile(R.drawable.ic_upload, k.TILE_BLUE, k.BLUE, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val fileCol = k.column()
        val ft = k.text("Pilih berkas mutasi", 14f, k.INK, "bold")
        val fs = k.text("CSV riwayat transaksi", 11.5f, k.MUTED)
        fileCol.addView(ft)
        fileCol.addView(fs, k.lp(MATCH, WRAP, mt = 2))
        fileRow.addView(fileCol, k.lp(0, WRAP, 1f))
        fileRow.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
        fileCard.addView(fileRow, MATCH, WRAP)
        fileCard.isClickable = true
        fileCard.setOnClickListener {
            pickFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        }
        fileTitle = ft
        fileSubtitle = fs
        col.addView(fileCard, k.lp(MATCH, WRAP, mt = 12))

        val tip = k.row(Gravity.TOP)
        tip.background = k.shape(k.SOFT, 18f)
        tip.setPadding(k.dp(14), k.dp(14), k.dp(14), k.dp(14))
        tip.addView(k.iconTile(R.drawable.ic_shield, k.LIME, k.DARK, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val tipCol = k.column()
        tipCol.addView(k.text("Saldo tetap sama", 13.5f, k.INK, "bold"))
        tipCol.addView(
            k.text("Habung AI mengategorikan transaksi historis tanpa menambah atau mengurangi saldo akun.", 11.5f, k.MUTED, lineMult = 1.35f),
            k.lp(MATCH, WRAP, mt = 3),
        )
        tip.addView(tipCol, k.lp(0, WRAP, 1f))
        col.addView(tip, k.lp(MATCH, WRAP, mt = 12))

        val st = k.text("", 12f, k.MUTED, lineMult = 1.3f)
        st.visibility = View.GONE
        col.addView(st, k.lp(MATCH, WRAP, mt = 10))
        statusText = st

        val btn = k.btnPrimary("Impor & kategorikan")
        btn.isEnabled = false
        btn.alpha = 0.5f
        col.addView(btn, k.lp(MATCH, WRAP, mt = 14))
        importBtn = btn
        btn.setOnClickListener { startImport() }
        attachRoot(scroll)
        styleRange()
    }

    private fun loadAccounts() {
        apiGet("/accounts", mapOf("limit" to "100")) { res ->
            if (!res.ok) {
                picker?.setHint("Gagal memuat akun")
                return@apiGet
            }
            val list = ArrayList<Pair<String, String>>()
            try {
                val root = res.body.trim()
                val arr = if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    if (a.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
                    list.add(Ui.optString(a, "id") to Ui.optString(a, "name"))
                }
            } catch (_: Exception) {
            }
            accounts = list
            val p = picker ?: return@apiGet
            p.setOptions(list, selectFirst = accountId == null)
            if (accountId == null) accountId = p.selectedKey
            p.onPick = { id, _ ->
                accountId = id
                refreshBtn()
            }
            if (accountId != null && p.selectedKey != accountId) {
                val match = list.firstOrNull { it.first == accountId }
                if (match != null) p.select(match.first, match.second)
            }
            refreshBtn()
        }
    }

    private fun refreshBtn() {
        val ready = !busy && accountId != null && selectedUri != null
        importBtn?.isEnabled = ready
        importBtn?.alpha = if (ready) 1f else 0.5f
    }

    private fun startImport() {
        val uri = selectedUri ?: return
        val acc = accountId ?: return
        if (busy) return
        busy = true
        refreshBtn()
        val st = statusText
        st?.visibility = View.VISIBLE
        st?.setTextColor(k.MUTED)
        st?.text = "Mengunggah dan menganalisis berkas…"
        val resolver = k.ctx.contentResolver
        Ui.background {
            try {
                val bytes = resolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    input.copyTo(out)
                    out.toByteArray()
                } ?: throw IllegalStateException("Berkas tidak dapat dibaca")
                if (bytes.size > 4 * 1024 * 1024) throw IllegalStateException("Ukuran berkas melebihi 4 MB")
                val upload = multipartUpload(host, "/imports", bytes, fileName.ifBlank { "mutasi.csv" }, acc, rangeOption)
                val json = try { JSONObject(upload.body) } catch (_: Exception) { JSONObject() }
                if (!upload.ok) {
                    val msg = json.optJSONObject("error")?.let { Ui.optString(it, "message") + (it.opt("details")?.let { d -> " ($d)" } ?: "") }
                        ?: upload.body.take(200)
                    Ui.post { if (!alive) return@post
                        busy = false
                        refreshBtn()
                        st?.setTextColor(k.RED)
                        st?.text = "Gagal mengimpor: $msg"
                        k.alert("Impor gagal", msg)
                    }
                    return@background
                }
                val batchId = Ui.optString(json, "id")
                var status = Ui.optString(json, "status")
                var result = json
                if (status == "PREVIEW_READY") {
                    Ui.post { if (!alive) return@post st?.text = "Menyimpan transaksi hasil impor…" }
                    val commit = host.api.request(
                        "POST",
                        "/imports/$batchId/commit",
                        JSONObject(),
                        idempotencyKey = ApiClient.newIdempotencyKey(),
                    )
                    if (commit.ok) {
                        result = commit.jsonObject()
                        status = Ui.optString(result, "status")
                    } else {
                        Ui.post { if (!alive) return@post
                            busy = false
                            refreshBtn()
                            st?.setTextColor(k.RED)
                            st?.text = "Gagal menyimpan hasil impor."
                            k.alert("Impor gagal", commit.errorSummary())
                        }
                        return@background
                    }
                }
                val valid = result.optInt("rowCountValid", 0)
                val invalid = result.optInt("rowCountInvalid", 0)
                val total = result.optInt("rowCountTotal", valid + invalid)
                Ui.post { if (!alive) return@post
                    busy = false
                    refreshBtn()
                    if (status == "FAILED" || valid == 0) {
                        st?.setTextColor(k.RED)
                        st?.text = "Tidak ada transaksi valid yang bisa diimpor."
                        val report = result.opt("errorReport")?.toString().orEmpty()
                        k.alert(
                            "Impor tidak berhasil",
                            "Total baris: $total\nValid: $valid\nTidak valid: $invalid" + if (report.isNotBlank() && report != "null") "\n\n$report" else "",
                        )
                    } else {
                        st?.setTextColor(k.GREEN)
                        st?.text = "$valid transaksi berhasil diimpor" + if (invalid > 0) ", $invalid baris dilewati." else "."
                        host.notifyDataChanged()
                        k.alert(
                            "Impor selesai",
                            "Total baris: $total\nBerhasil diimpor: $valid\nTidak valid: $invalid",
                        ) {
                            host.onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            } catch (e: Exception) {
                Ui.post { if (!alive) return@post
                    busy = false
                    refreshBtn()
                    st?.setTextColor(k.RED)
                    st?.text = "Gagal mengimpor: ${e.message}"
                }
            }
        }
    }

    private data class UploadResult(val ok: Boolean, val body: String)

    /** Multipart/form-data upload (ApiClient only supports JSON bodies). */
    private fun multipartUpload(
        host: MainActivity,
        path: String,
        fileBytes: ByteArray,
        fileName: String,
        accountId: String,
        rangeOption: String,
    ): UploadResult {
        val boundary = "----Habung" + UUID.randomUUID().toString().replace("-", "")
        val url = URL(host.session.baseUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Authorization", "Bearer " + host.session.accessToken())
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            conn.outputStream.use { out ->
                fun part(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
                part("--$boundary\r\nContent-Disposition: form-data; name=\"accountId\"\r\n\r\n$accountId\r\n")
                part("--$boundary\r\nContent-Disposition: form-data; name=\"rangeOption\"\r\n\r\n$rangeOption\r\n")
                part(
                    "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"${fileName.replace("\"", "")}\"\r\n" +
                        "Content-Type: text/csv\r\n\r\n",
                )
                out.write(fileBytes)
                part("\r\n--$boundary--\r\n")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return UploadResult(code in 200..299, body)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun newInstance(accountId: String, accountName: String) = ImportPage().apply {
            arguments = android.os.Bundle().apply {
                putString("accountId", accountId)
                putString("accountName", accountName)
            }
        }
    }
}
