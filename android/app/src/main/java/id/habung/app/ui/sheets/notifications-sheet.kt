package id.habung.app.ui.sheets

import id.habung.app.ui.common.Kit
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import id.habung.app.ui.common.addSpace

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.ui.common.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant

/** Bottom sheet listing real notifications with mark-read / read-all actions. */
object NotificationsSheet {
    fun show(host: MainActivity) {
        val k = host.kit
        val sheet = k.bottomSheet()
        val content = sheet.content
        content.setPadding(k.dp(20), 0, k.dp(20), k.dp(28))

        val header = k.row()
        header.add(k.text("Notifikasi", 22f, k.INK, "bold"), 0, WRAP, 1f)
        val markAll = k.text("Tandai semua dibaca", 12.5f, k.PRIMARY, "semi")
        markAll.setPadding(k.dp(8), k.dp(6), 0, k.dp(6))
        markAll.isClickable = true
        header.add(markAll)
        content.addView(header, k.lp(MATCH, WRAP, mb = 4))
        content.addView(
            k.text("Pengingat, peringatan anggaran, dan kabar terbaru.", 13f, k.MUTED),
            k.lp(MATCH, WRAP, mb = 14),
        )

        val listBox = k.column()
        content.addView(listBox, k.lp(MATCH, WRAP))

        lateinit var loadInto: () -> Unit

        fun render(items: List<JSONObject>) {
            listBox.removeAllViews()
            if (items.isEmpty()) {
                val empty = k.column()
                empty.gravity = Gravity.CENTER_HORIZONTAL
                val tile = k.iconTile(R.drawable.ic_bell, k.SOFT, k.PRIMARY, 72, 24f, 30)
                empty.addView(tile, k.lp(k.dp(72), k.dp(72), gravity = Gravity.CENTER_HORIZONTAL, mt = 18))
                empty.addView(k.text("Belum ada notifikasi", 16f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 14))
                empty.addView(
                    k.text("Pengingat tagihan dan info penting akan muncul di sini.", 13f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.35f),
                    k.lp(MATCH, WRAP, mt = 6, mb = 22),
                )
                listBox.addView(empty)
                return
            }
            val card = k.card(20f, k.WHITE, 0, 4)
            items.forEachIndexed { index, item ->
                val read = item.optBoolean("read", false)
                val row = k.row(Gravity.TOP)
                row.setPadding(k.dp(14), k.dp(12), k.dp(10), k.dp(12))
                row.isClickable = true
                val iconRes = when (Ui.optString(item, "type").uppercase()) {
                    "BUDGET_ALERT" -> R.drawable.ic_bars
                    "PAYMENT_REMINDER", "PAYMENT_ROUTINE" -> R.drawable.ic_calendar
                    "SAVINGS_GOAL" -> R.drawable.ic_savings
                    "INVESTMENT_PRICE_CHANGE" -> R.drawable.ic_trending
                    "WEEKLY_SUMMARY" -> R.drawable.ic_sparkle
                    else -> R.drawable.ic_bell
                }
                val bg = if (read) k.TILE_NEUTRAL else k.SOFT
                row.addView(k.iconTile(iconRes, bg, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
                val col = k.column()
                val titleRow = k.row()
                titleRow.add(k.text(Ui.optString(item, "title"), 13.5f, k.INK, if (read) "semi" else "bold", maxLines = 1), 0, WRAP, 1f)
                if (!read) {
                    val dot = View(k.ctx)
                    dot.background = k.circleBg(k.PRIMARY, 8, rippleColor = null)
                    titleRow.addView(dot, k.lp(k.dp(8), k.dp(8), ml = 8))
                }
                col.addView(titleRow, k.lp(MATCH, WRAP))
                val body = Ui.optString(item, "body")
                if (body.isNotBlank()) {
                    col.addView(k.text(body, 12.5f, k.MUTED, lineMult = 1.35f, maxLines = 3), k.lp(MATCH, WRAP, mt = 3))
                }
                col.addView(k.text(relativeTime(Ui.optString(item, "createdAt")), 11f, k.MUTED), k.lp(MATCH, WRAP, mt = 4))
                row.addView(col, k.lp(0, WRAP, 1f))
                row.setOnClickListener {
                    if (read) return@setOnClickListener
                    Ui.background {
                        val res = host.api.request(
                            "POST",
                            "/notifications/${Ui.optString(item, "id")}/read",
                            JSONObject(),
                            idempotencyKey = ApiClient.newIdempotencyKey(),
                        )
                        Ui.post {
                            if (res.ok) {
                                host.notifyDataChanged()
                                loadInto()
                            } else {
                                k.toast("Gagal menandai notifikasi")
                            }
                        }
                    }
                }
                card.addView(row, k.lp(MATCH, WRAP))
                if (index != items.lastIndex) {
                    val divider = View(k.ctx)
                    divider.setBackgroundColor(k.LINE)
                    card.addView(divider, k.lp(MATCH, 1, ml = 14, mr = 14))
                }
            }
            listBox.addView(card, k.lp(MATCH, WRAP))
        }

        markAll.setOnClickListener {
            Ui.background {
                val res = host.api.request(
                    "POST",
                    "/notifications/read-all",
                    JSONObject(),
                    idempotencyKey = ApiClient.newIdempotencyKey(),
                )
                Ui.post {
                    if (res.ok) {
                        host.notifyDataChanged()
                        loadInto()
                    } else {
                        k.toast("Gagal menandai semua notifikasi")
                    }
                }
            }
        }

        val loading = k.text("Memuat notifikasi…", 13f, k.MUTED, gravity = Gravity.CENTER)
        loading.setPadding(0, k.dp(32), 0, k.dp(32))
        listBox.addView(loading, k.lp(MATCH, WRAP))
        loadInto = {
            Ui.background {
                val res = host.api.request("GET", "/notifications", query = mapOf("limit" to "30"))
                val items = ArrayList<JSONObject>()
                var unread = 0
                if (res.ok) {
                    try {
                        val data: JSONArray = res.jsonObject().optJSONArray("data") ?: JSONArray()
                        for (i in 0 until data.length()) {
                            val item = data.optJSONObject(i) ?: continue
                            items.add(item)
                            if (!item.optBoolean("read", false)) unread++
                        }
                    } catch (_: Exception) {
                    }
                }
                Ui.post {
                    if (!sheet.dialog.isShowing) return@post
                    if (!res.ok) {
                        listBox.removeAllViews()
                        val col = k.column()
                        col.gravity = Gravity.CENTER_HORIZONTAL
                        col.addView(k.text("Gagal memuat notifikasi", 14f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 24))
                        col.addView(k.text(res.errorSummary().lineSequence().first(), 12f, k.MUTED, gravity = Gravity.CENTER), k.lp(MATCH, WRAP, mt = 6, mb = 16))
                        val retry = k.btnSoft("Coba lagi", 42) {
                            listBox.removeAllViews()
                            val loading = k.text("Memuat notifikasi…", 13f, k.MUTED, gravity = Gravity.CENTER)
                            loading.setPadding(0, k.dp(32), 0, k.dp(32))
                            listBox.addView(loading, k.lp(MATCH, WRAP))
                            loadInto()
                        }
                        col.addView(retry, k.lp(MATCH, WRAP))
                        listBox.addView(col)
                    } else {
                        render(items)
                        markAll.visibility = if (unread > 0) View.VISIBLE else View.GONE
                    }
                }
            }
        }
        loadInto()
        sheet.show()
    }

    private fun relativeTime(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return try {
            val then = Instant.parse(iso)
            val diff = Duration.between(then, Instant.now())
            val mins = diff.toMinutes()
            when {
                mins < 1 -> "Baru saja"
                mins < 60 -> "$mins menit lalu"
                mins < 60 * 24 -> "${mins / 60} jam lalu"
                mins < 60 * 24 * 7 -> "${mins / (60 * 24)} hari lalu"
                else -> Ui.formatDate(iso.take(10))
            }
        } catch (_: Exception) {
            ""
        }
    }
}
