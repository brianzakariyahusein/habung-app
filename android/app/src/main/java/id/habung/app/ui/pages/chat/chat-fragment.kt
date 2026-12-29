package id.habung.app.ui.pages.chat

import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Habung AI assistant page (Chrome.SUB_BARE, hides bottom nav and FAB).
 * Wires POST /chat/messages and the draft confirmation endpoints.
 */
class ChatFragment : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE

    private var sessionId: String? = null
    private var sending = false

    private var scroll: ScrollView? = null
    private var thread: LinearLayout? = null
    private var exampleCard: View? = null
    private var quickCol: View? = null
    private var greeting: TextView? = null
    private var exampleQuestion: TextView? = null
    private var exampleAnswer: TextView? = null
    private var input: EditText? = null
    private var sendButton: View? = null

    override fun buildView(root: FrameLayout) {}

    override fun reload() {
        if (built) return
        built = true
        buildUi()
        loadProfile()
        loadDashboardSummary()
        val prompt = arg(ARG_PROMPT).trim()
        if (prompt.isNotBlank()) {
            scroll?.post { send(prompt) }
        }
    }

    private fun buildUi() {
        val rootCol = k.column()
        val scrollView = ScrollView(k.ctx)
        scrollView.isFillViewport = true
        scrollView.isVerticalScrollBarEnabled = false
        scrollView.overScrollMode = View.OVER_SCROLL_NEVER
        scrollView.clipToPadding = false
        val col = k.column()
        col.setPadding(k.dp(18), k.dp(10), k.dp(18), k.dp(20))
        scrollView.addView(col, android.view.ViewGroup.LayoutParams(MATCH, WRAP))
        rootCol.addView(scrollView, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // ----- header -----
        val top = k.row()
        top.addView(k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.PRIMARY, k.PRIMARY) { host.onBackPressedDispatcher.onBackPressed() })
        top.addView(k.label("ASISTEN KEUANGAN", k.PRIMARY, 11f), WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL, ml = 12)
        col.addView(top, MATCH, WRAP)
        col.addView(k.text("Habung AI", 28f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14))
        col.addView(k.text("Pahami pengeluaran dan rencanakan langkah berikutnya.", 13f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 6))

        // ----- hero -----
        col.addView(k.spacer(14) as View)
        val hero = k.gradientCard(intArrayOf(0xFF103A2F.toInt(), 0xFF082E25.toInt()), 22f, 18, 18)
        val tile = k.iconTile(R.drawable.ic_sparkle, k.LIME, k.DARK, 48, 15f, 24)
        hero.addView(tile, k.lp(k.dp(48), k.dp(48)))
        val greet = k.text("Halo!", 22f, k.WHITE, "bold", maxLines = 1)
        hero.addView(greet, k.lp(MATCH, WRAP, mt = 14))
        greeting = greet
        hero.addView(
            k.text("Aku bisa membantumu membaca pola pengeluaran dan mengecek anggaran bulan ini.", 13f, 0xFFC9E7D4.toInt(), lineMult = 1.4f),
            k.lp(MATCH, WRAP, mt = 8),
        )
        col.addView(hero, k.lp(MATCH, WRAP))

        // ----- example summary card (hidden after first message) -----
        col.addView(k.spacer(14) as View)
        val example = k.card(18f, k.WHITE, 16, 14, k.LINE)
        example.addView(k.label("RINGKASAN CONTOH", k.PRIMARY, 10.5f))
        val q = k.text("Berapa sisa anggaran bulan ini?", 15f, k.INK, "bold", lineMult = 1.3f)
        example.addView(q, k.lp(MATCH, WRAP, mt = 8))
        val a = k.text("Belum ada anggaran aktif. Yuk buat anggaran pertamamu di menu Kelola.", 13f, k.MUTED, lineMult = 1.4f)
        example.addView(a, k.lp(MATCH, WRAP, mt = 6))
        exampleQuestion = q
        exampleAnswer = a
        col.addView(example, k.lp(MATCH, WRAP))
        exampleCard = example

        // ----- quick prompts -----
        val quick = k.column()
        val b1 = k.btnAi("Lihat anggaran bulan ini ›") { send("Lihat anggaran bulan ini") }
        val b2 = k.btnAi("Cek transaksi terbaru ›") { send("Cek transaksi terbaru") }
        quick.addView(b1, k.lp(MATCH, WRAP, mt = 12))
        quick.addView(b2, k.lp(MATCH, WRAP, mt = 10))
        col.addView(quick, k.lp(MATCH, WRAP))
        quickCol = quick

        // ----- thread (messages + drafts) -----
        val t = k.column()
        t.visibility = View.GONE
        col.addView(t, k.lp(MATCH, WRAP, mt = 4))
        thread = t

        scroll = scrollView
        scrollView.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, oldBottom ->
            if (oldBottom != 0 && bottom < oldBottom) scrollToBottom()
        }

        // ----- pinned input bar -----
        val barOuter = k.row(Gravity.CENTER_VERTICAL, k.BG, 18, 8, 10f)
        barOuter.setPadding(k.dp(18), k.dp(8), k.dp(18), k.dp(14))
        val box = k.row(Gravity.CENTER_VERTICAL, k.WHITE, 8, 6, 20f)
        box.background = k.shape(k.WHITE, 20f, k.LINE, 1f)
        box.elevation = k.dpf(1f)
        val edit = EditText(k.ctx)
        edit.hint = "Tulis pesan..."
        edit.textSize = 14f
        edit.setTextColor(k.INK)
        edit.setHintTextColor(k.MUTED)
        edit.typeface = k.font("regular")
        edit.includeFontPadding = false
        edit.background = null
        edit.setPadding(k.dp(6), 0, k.dp(6), 0)
        edit.minHeight = k.dp(44)
        edit.gravity = Gravity.CENTER_VERTICAL
        edit.isSingleLine = true
        edit.maxLines = 1
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        edit.imeOptions = EditorInfo.IME_ACTION_SEND
        box.addView(edit, LinearLayout.LayoutParams(0, WRAP, 1f))
        val sendBox = FrameLayout(k.ctx)
        sendBox.background = k.rect(k.PRIMARY, 14f, ripple = true)
        sendBox.isClickable = true
        sendBox.isFocusable = true
        val sendIcon = k.icon(R.drawable.ic_arrow_up, 20, k.WHITE)
        sendBox.addView(sendIcon, FrameLayout.LayoutParams(k.dp(20), k.dp(20), Gravity.CENTER))
        box.addView(sendBox, k.lp(k.dp(44), k.dp(44), ml = 6))
        barOuter.addView(box, MATCH, WRAP)
        rootCol.addView(barOuter, MATCH, WRAP)

        input = edit
        sendButton = sendBox
        sendBox.setOnClickListener { submitInput() }
        edit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitInput()
                true
            } else false
        }
        setPageContent(rootCol)
    }

    private fun submitInput() {
        val edit = input ?: return
        val text = edit.text.toString().trim()
        if (text.isBlank()) return
        edit.setText("")
        send(text)
    }

    private fun scrollToBottom() {
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showThread() {
        if (thread?.visibility != View.VISIBLE) thread?.visibility = View.VISIBLE
        exampleCard?.visibility = View.GONE
        quickCol?.visibility = View.GONE
    }

    private fun addUserBubble(text: String) {
        val t = thread ?: return
        showThread()
        val row = k.row()
        row.gravity = Gravity.END
        val bubble = k.text(text, 13.5f, k.WHITE, "regular", lineMult = 1.35f)
        bubble.setPadding(k.dp(14), k.dp(10), k.dp(14), k.dp(10))
        bubble.background = k.shape(k.PRIMARY, 16f)
        bubble.maxWidth = k.dp(290)
        row.addView(bubble)
        t.addView(row, MATCH, WRAP, mt = 12)
        scrollToBottom()
    }

    private fun addAssistantBubble(text: String, muted: Boolean = false): TextView {
        val t = thread ?: return TextView(k.ctx)
        showThread()
        val row = k.row()
        row.gravity = Gravity.START
        val bubble = k.text(text, 13.5f, if (muted) k.MUTED else k.INK, "regular", lineMult = 1.4f)
        bubble.setPadding(k.dp(14), k.dp(10), k.dp(14), k.dp(10))
        bubble.background = k.shape(k.WHITE, 16f, k.LINE, 1f)
        bubble.maxWidth = k.dp(300)
        row.addView(bubble)
        t.addView(row, MATCH, WRAP, mt = 10)
        scrollToBottom()
        return bubble
    }

    private fun addErrorBubble(message: String) {
        val t = thread ?: return
        showThread()
        val row = k.row()
        row.gravity = Gravity.START
        val bubble = k.text(message, 12.5f, k.RED, "regular", lineMult = 1.35f)
        bubble.setPadding(k.dp(14), k.dp(10), k.dp(14), k.dp(10))
        bubble.background = k.shape(k.TILE_RED, 16f)
        bubble.maxWidth = k.dp(300)
        row.addView(bubble)
        t.addView(row, MATCH, WRAP, mt = 10)
        scrollToBottom()
    }

    private fun send(content: String) {
        if (sending) return
        if (content.isBlank()) return
        sending = true
        addUserBubble(content)
        val pending = addAssistantBubble("Sedang berpikir…", muted = true)
        val body = JSONObject()
            .put("content", content)
            .put("inputMode", "TEXT")
        sessionId?.takeIf { it.isNotBlank() }?.let { body.put("sessionId", it) }
        apiCall("POST", "/chat/messages", body) { res ->
            sending = false
            if (!res.ok) {
                pending.text = "Maaf, aku belum bisa menjawab sekarang."
                pending.setTextColor(k.RED)
                addErrorBubble(apiError(res))
                return@apiCall
            }
            val json = try { res.jsonObject() } catch (_: Exception) { JSONObject() }
            Ui.optString(json, "sessionId").takeIf { it.isNotBlank() }?.let { sessionId = it }
            val reply = Ui.optString(json, "reply").ifBlank { "Aku sudah mencatat pesanmu." }
            pending.text = reply
            pending.setTextColor(k.INK)
            val draft = json.optJSONObject("draft")
            if (draft != null && !json.isNull("draft")) {
                addDraftCard(draft, Ui.optString(json, "messageId"))
            }
            scrollToBottom()
        }
    }

    private fun addDraftCard(draft: JSONObject, messageId: String) {
        val t = thread ?: return
        val card = k.card(18f, k.WHITE, 14, 14, k.LINE)
        card.addView(k.label("DRAF TRANSAKSI", k.PRIMARY, 10.5f))
        val type = Ui.optString(draft, "type").uppercase()
        val typeLabel = when (type) {
            "EXPENSE" -> "Pengeluaran"
            "INCOME" -> "Pemasukan"
            "TRANSFER" -> "Transfer"
            else -> type.ifBlank { "Transaksi" }
        }
        val title = k.text(typeLabel, 15f, k.INK, "bold")
        card.addView(title, k.lp(MATCH, WRAP, mt = 8))
        val amount = draft.optLong("amountMinor", 0L)
        card.addView(k.autoSize(k.text(Ui.idr(amount), 22f, k.INK, "bold", maxLines = 1), 13, 22), MATCH, WRAP, mt = 6)
        val details = ArrayList<String>()
        detailLine(draft, "accountName")?.let { details.add("Akun: $it") }
        detailLine(draft, "description")?.let { details.add("Catatan: $it") }
        detailLine(draft, "categoryName")?.let { details.add("Kategori: $it") }
        val occurred = Ui.optString(draft, "occurredAt").takeIf { it.length >= 10 }
        if (occurred != null) details.add("Tanggal: " + Ui.formatDate(occurred, "dd MMM yyyy"))
        if (details.isNotEmpty()) {
            card.addView(
                k.text(details.joinToString("\n"), 12f, k.MUTED, lineMult = 1.45f),
                k.lp(MATCH, WRAP, mt = 8),
            )
        }
        val actionRow = k.row()
        actionRow.setPadding(0, k.dp(12), 0, 0)
        val cancelBtn = k.btnOutline("Batalkan", 42, k.INK)
        val confirmBtn = k.btn("Simpan transaksi", k.PRIMARY, k.WHITE, radiusDp = 14f, heightDp = 42)
        actionRow.addView(cancelBtn, k.lp(0, k.dp(42), 1f, mr = 6))
        actionRow.addView(confirmBtn, k.lp(0, k.dp(42), 1f, ml = 6))
        card.addView(actionRow, MATCH, WRAP)
        val status = k.text("", 12f, k.MUTED, "semi")
        status.visibility = View.GONE
        card.addView(status, k.lp(MATCH, WRAP, mt = 10))

        t.addView(card, MATCH, WRAP, mt = 10)
        scrollToBottom()

        fun settle(message: String, ok: Boolean) {
            actionRow.visibility = View.GONE
            status.visibility = View.VISIBLE
            status.text = message
            status.setTextColor(if (ok) k.GREEN else k.MUTED)
            scrollToBottom()
        }

        if (messageId.isBlank()) {
            actionRow.visibility = View.GONE
            return
        }
        var busy = false
        confirmBtn.setOnClickListener {
            if (busy) return@setOnClickListener
            busy = true
            confirmBtn.isEnabled = false
            cancelBtn.isEnabled = false
            confirmBtn.alpha = 0.6f
            apiCall("POST", "/chat/messages/$messageId/confirm", JSONObject()) { res ->
                if (res.ok) {
                    settle("Transaksi tersimpan.", true)
                    host.notifyDataChanged()
                    // Chat page keeps its thread; notifyDataChanged triggers reload, so restore thread below.
                } else {
                    busy = false
                    confirmBtn.isEnabled = true
                    cancelBtn.isEnabled = true
                    confirmBtn.alpha = 1f
                    addErrorBubble("Gagal menyimpan transaksi: " + apiError(res))
                }
            }
        }
        cancelBtn.setOnClickListener {
            if (busy) return@setOnClickListener
            busy = true
            confirmBtn.isEnabled = false
            cancelBtn.isEnabled = false
            cancelBtn.alpha = 0.6f
            apiCall("POST", "/chat/messages/$messageId/discard", JSONObject()) { res ->
                if (res.ok) {
                    settle("Draf dibatalkan.", false)
                } else {
                    busy = false
                    confirmBtn.isEnabled = true
                    cancelBtn.isEnabled = true
                    cancelBtn.alpha = 1f
                    addErrorBubble("Gagal membatalkan draf: " + apiError(res))
                }
            }
        }
    }

    private fun detailLine(draft: JSONObject, key: String): String? {
        val v = draft.opt(key)
        if (v == null || v == JSONObject.NULL) return null
        val s = v.toString().trim()
        return s.takeIf { it.isNotBlank() }
    }

    private fun loadProfile() {
        apiGet("/users/me") { res ->
            if (!res.ok) return@apiGet
            try {
                val me = res.jsonObject()
                val fullName = Ui.optString(me.optJSONObject("profile"), "fullName").orEmpty().trim()
                val first = fullName.substringBefore(' ').takeIf { it.isNotBlank() } ?: "Sobat"
                greeting?.text = "Halo, $first!"
            } catch (_: Exception) {
            }
        }
    }

    private fun loadDashboardSummary() {
        apiGet("/dashboard/home") { res ->
            if (!res.ok) return@apiGet
            try {
                val json = res.jsonObject()
                val bars = json.optJSONArray("budgetBars") ?: JSONArray()
                val first = bars.optJSONObject(0)
                if (first != null) {
                    val name = Ui.optString(first, "categoryName").ifBlank { "utama" }
                    val lower = name.lowercase()
                    val remaining = first.optLong("remainingMinor", 0L)
                    val limit = first.optLong("amountMinor", 0L)
                    exampleQuestion?.text = "Berapa sisa anggaran $lower?"
                    exampleAnswer?.text = if (remaining >= 0) {
                        "Sisa anggaran ${lower}mu ${Ui.idr(remaining)} dari batas ${Ui.idr(limit)} bulan ini."
                    } else {
                        "Anggaran $lower sudah melewati batas ${Ui.idr(limit)} bulan ini."
                    }
                } else {
                    val summary = json.optJSONObject("budgetSummary") ?: JSONObject()
                    if (summary.optInt("budgetCount", 0) > 0) {
                        exampleQuestion?.text = "Berapa sisa anggaran bulan ini?"
                        exampleAnswer?.text = "Sisa anggaranmu ${Ui.idr(summary.optLong("remainingMinor", 0L))} dari batas ${Ui.idr(summary.optLong("totalLimitMinor", 0L))} bulan ini."
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val ARG_PROMPT = "prompt"
    }
}
