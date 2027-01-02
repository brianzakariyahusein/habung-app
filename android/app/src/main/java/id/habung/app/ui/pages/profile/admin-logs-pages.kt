package id.habung.app.ui.pages.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Admin-only in-app activity log viewer (GET /admin/logs). */
class AdminLogsPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var level = "ALL"
    private var category = "ALL"
    private var loadingNow = false
    private var lastData: JSONArray? = null
    private var lastCounts: JSONObject? = null

    private val levels = listOf("ALL" to "Semua", "SUCCESS" to "Sukses", "WARNING" to "Peringatan", "ERROR" to "Gagal")
    private val categories = listOf("ALL", "API", "INGESTION", "AUTH", "INTEGRATION", "USER", "ADMIN")

    override fun reload() {
        if (lastData == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet(
            "/admin/logs",
            mapOf("limit" to "100", "level" to level, "category" to category),
            useCache = false,
        ) { res ->
            loadingNow = false
            if (!res.ok) {
                if (res.status == 403 || res.status == 401) {
                    renderForbidden(if (res.status == 403) "Halaman ini hanya untuk akun admin." else "Sesi berakhir. Silakan masuk kembali.")
                } else if (lastData == null) {
                    val (scroll, col) = bareScroll(150, 18)
                    header(col, "ADMIN", "Log Aktivitas", null)
                    col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                    attachRoot(scroll)
                } else {
                    k.toast("Gagal memuat log: " + apiError(res))
                }
                return@apiGet
            }
            try {
                val json = res.jsonObject()
                val data = json.optJSONArray("data") ?: JSONArray()
                lastData = data
                lastCounts = json.optJSONObject("counts") ?: JSONObject()
                render(data, lastCounts ?: JSONObject())
            } catch (_: Exception) {
                if (lastData == null) {
                    val (scroll, col) = bareScroll(150, 18)
                    header(col, "ADMIN", "Log Aktivitas", null)
                    col.addView(errorCard("Respons log tidak dapat dibaca") { reload() }, k.lp(MATCH, WRAP, mt = 16))
                    attachRoot(scroll)
                }
            }
        }
    }

    private fun renderForbidden(message: String) {
        val (scroll, col) = bareScroll(150, 18)
        header(col, "ADMIN", "Log Aktivitas", null)
        val card = k.card(20f, k.WHITE, 16, 16, k.LINE)
        card.addView(k.text("Akses ditolak", 15f, k.INK, "bold"))
        card.addView(k.text(message, 12.5f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 6))
        col.addView(card, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)
    }

    private fun render(data: JSONArray, counts: JSONObject) {
        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        header(col, "ADMIN", "Log Aktivitas", "Pantau aktivitas API, ingestion, auth, dan sistem untuk debugging. Log lama (>14 hari) dibersihkan otomatis.")

        // Summary counters
        val summary = k.row(Gravity.CENTER_VERTICAL)
        listOf(
            Triple("SUCCESS", "Sukses", k.GREEN),
            Triple("WARNING", "Peringatan", k.WARN_DARK),
            Triple("ERROR", "Gagal", k.DANGER),
        ).forEachIndexed { idx, (code, label, color) ->
            val card = k.card(16f, k.WHITE, 8, 10, k.LINE)
            card.addView(k.text(counts.optInt(code, 0).toString(), 20f, color, "bold"))
            card.addView(k.text(label, 10.5f, k.MUTED, "semi"), k.lp(MATCH, WRAP, mt = 2))
            summary.addView(card, k.lp(0, WRAP, 1f, ml = if (idx == 0) 0 else 6, mr = if (idx == 2) 0 else 6))
        }
        col.addView(summary, k.lp(MATCH, WRAP, mt = 16))

        // Level filter chips
        col.addView(k.label("STATUS", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 8))
        col.addView(chipRow(levels.map { it.first to it.second }, level) { code ->
            level = code
            reload()
        }, k.lp(MATCH, WRAP))

        // Category filter chips
        col.addView(k.label("KATEGORI", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 14, mb = 8))
        col.addView(chipRow(categories.map { it to it }, category) { code ->
            category = code
            reload()
        }, k.lp(MATCH, WRAP))

        val refreshRow = k.row(Gravity.CENTER_VERTICAL)
        refreshRow.setPadding(0, k.dp(16), 0, 0)
        val refreshBtn = k.btnSoft("Muat ulang", 42) { reload() }
        refreshRow.addView(refreshBtn, k.lp(0, k.dp(42), 1f, mr = 8))
        val pingBtn = k.btnPrimary("Tes API", 42) { pingApi() }
        refreshRow.addView(pingBtn, k.lp(0, k.dp(42), 1f, ml = 8))
        col.addView(refreshRow, k.lp(MATCH, WRAP))

        col.addView(k.label("AKTIVITAS TERBARU", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 8))
        if (data.length() == 0) {
            val empty = k.card(20f, k.WHITE, 16, 16, k.LINE)
            empty.addView(k.text("Belum ada log untuk filter ini.", 12.5f, k.MUTED))
            empty.addView(k.text("Coba jalankan Tes API atau ubah filter.", 11.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 4))
            col.addView(empty, k.lp(MATCH, WRAP))
            attachRoot(scroll)
            return
        }
        val listCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val lvl = Ui.optString(item, "level").uppercase()
            val color = when (lvl) {
                "ERROR" -> k.DANGER
                "WARNING" -> k.WARN_DARK
                else -> k.GREEN
            }
            val row = k.row(Gravity.TOP)
            row.setPadding(0, k.dp(10), 0, k.dp(10))
            val dot = View(k.ctx)
            dot.background = k.circleBg(color, 5, rippleColor = null)
            row.addView(dot, k.lp(k.dp(10), k.dp(10), mt = 5, mr = 10))
            val body = k.column()
            val topRow = k.row(Gravity.CENTER_VERTICAL)
            val cat = Ui.optString(item, "category").ifBlank { "API" }
            val badge = k.text(cat, 9.5f, k.PRIMARY, "bold", Gravity.CENTER)
            badge.background = k.rect(k.SOFT, 7f)
            badge.setPadding(k.dp(6), k.dp(3), k.dp(6), k.dp(3))
            topRow.addView(badge)
            topRow.addView(k.text(levelLabel(lvl), 10.5f, color, "bold"), k.lp(WRAP, WRAP, ml = 8))
            topRow.addView(k.text(formatTime(Ui.optString(item, "createdAt")), 10f, k.MUTED), k.lp(0, WRAP, 1f, Gravity.CENTER_VERTICAL, ml = 8))
            val messageText = Ui.optString(item, "message").ifBlank { "-" }
            val copyBtn = FrameLayout(k.ctx)
            copyBtn.background = k.circleBg(k.SOFT, 28, rippleColor = 0x1F005541)
            copyBtn.addView(k.icon(R.drawable.ic_copy, 14, k.PRIMARY), FrameLayout.LayoutParams(k.dp(14), k.dp(14), Gravity.CENTER))
            copyBtn.isClickable = true
            copyBtn.isFocusable = true
            copyBtn.contentDescription = "Salin pesan log"
            copyBtn.setOnClickListener {
                val clipboard = k.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Habung log", messageText))
                k.toast("Pesan log disalin.")
            }
            topRow.addView(copyBtn, k.lp(k.dp(28), k.dp(28), ml = 6))
            body.addView(topRow, MATCH, WRAP)
            body.addView(k.text(messageText, 12.5f, k.INK, "semi", lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 5))
            val action = Ui.optString(item, "action")
            val duration = if (item.has("durationMs") && !item.isNull("durationMs")) " · ${item.optInt("durationMs")} ms" else ""
            if (action.isNotBlank()) {
                body.addView(k.text(action + duration, 10.5f, k.MUTED), k.lp(MATCH, WRAP, mt = 3))
            }
            row.addView(body, k.lp(0, WRAP, 1f))
            listCard.addView(row, MATCH, WRAP)
            if (i != data.length() - 1) {
                val divider = View(k.ctx)
                divider.setBackgroundColor(k.LINE)
                listCard.addView(divider, k.lp(MATCH, 1, ml = 20))
            }
        }
        col.addView(listCard, k.lp(MATCH, WRAP))
        attachRoot(scroll)
    }

    private fun chipRow(items: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit): View {
        val scroll = HorizontalScrollView(k.ctx)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        val row = LinearLayout(k.ctx)
        row.orientation = LinearLayout.HORIZONTAL
        items.forEachIndexed { idx, (code, label) ->
            val sel = code == selected
            val chip = k.text(label, 11.5f, if (sel) k.WHITE else k.MUTED, if (sel) "bold" else "semi", Gravity.CENTER, maxLines = 1)
            chip.gravity = Gravity.CENTER
            chip.background = k.rect(if (sel) k.PRIMARY else k.SOFT, 14f, ripple = true)
            chip.setPadding(k.dp(12), k.dp(7), k.dp(12), k.dp(7))
            chip.isClickable = true
            chip.setOnClickListener {
                if (selected != code) onPick(code)
            }
            row.addView(chip, k.lp(WRAP, WRAP, mr = if (idx == items.lastIndex) 0 else 8))
        }
        scroll.addView(row)
        return scroll
    }

    private fun pingApi() {
        if (loadingNow) return
        loadingNow = true
        apiCall("POST", "/admin/logs/ping", JSONObject()) { res ->
            loadingNow = false
            if (res.ok) {
                k.toast("Koneksi API admin berhasil.")
                reload()
            } else {
                k.toast("Tes API gagal: " + apiError(res))
            }
        }
    }

    private fun levelLabel(level: String): String = when (level) {
        "ERROR" -> "GAGAL"
        "WARNING" -> "PERINGATAN"
        else -> "SUKSES"
    }

    private fun formatTime(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val instant = Instant.parse(raw)
            DateTimeFormatter.ofPattern("dd MMM HH:mm:ss", Locale("id", "ID"))
                .withZone(ZoneId.systemDefault())
                .format(instant)
        } catch (_: Exception) {
            raw.take(19).replace('T', ' ')
        }
    }
}
