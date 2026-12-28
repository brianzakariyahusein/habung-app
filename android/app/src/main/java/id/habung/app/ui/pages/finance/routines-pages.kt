package id.habung.app.ui.pages.finance

import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.ToggleView
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONObject
import java.time.LocalDate

/** "Tambah pembayaran" form (POST /payment-routines). */
class RoutineFormPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    override fun reload() {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(12), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        // top row: back circle + label
        val top = k.row()
        top.addView(k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.PRIMARY, k.PRIMARY) { host.onBackPressedDispatcher.onBackPressed() })
        top.addView(k.label("PEMBAYARAN RUTIN", k.PRIMARY, 11f), WRAP, WRAP, 0f, android.view.Gravity.CENTER_VERTICAL, ml = 12)
        col.addView(top, MATCH, WRAP)
        col.addView(k.text("Tambah pembayaran", 28f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14))

        val nameField = k.field("Isi nama pembayaran rutin")
        col.addView(k.fieldLabel("Nama"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(nameField.root, k.lp(MATCH, WRAP))

        val periodPicker = k.picker("Pilih periode", "Periode")
        periodPicker.setOptions(
            listOf("MONTHLY" to "Bulanan", "WEEKLY" to "Mingguan", "DAILY" to "Harian", "YEARLY" to "Tahunan"),
            selectFirst = false,
        )
        col.addView(k.fieldLabel("Periode"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(periodPicker.root, k.lp(MATCH, WRAP))

        val dateField = k.dateField(LocalDate.now())
        col.addView(k.fieldLabel("Tanggal Mulai"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(dateField.root, k.lp(MATCH, WRAP))

        val amountField = k.amountField()
        col.addView(k.fieldLabel("Nominal pembayaran"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(amountField.root, k.lp(MATCH, WRAP))

        val saveBtn = k.btnPrimary("Simpan pembayaran")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 18))
        attachRoot(scroll)

        var saving = false
        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val name = nameField.text
            val period = periodPicker.selectedKey
            val amount = amountField.text.toLongOrNull() ?: 0L
            if (name.isBlank()) { k.toast("Isi nama pembayaran"); return@setOnClickListener }
            if (period == null) { k.toast("Pilih periode pembayaran"); return@setOnClickListener }
            if (amount <= 0) { k.toast("Masukkan nominal pembayaran"); return@setOnClickListener }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            val body = JSONObject()
                .put("name", name)
                .put("amountMinor", amount)
                .put("currency", "IDR")
                .put("periodType", period)
                .put("startDate", dateField.date.toString())
                .put("reminder7dEnabled", true)
                .put("reminder1dEnabled", true)
            apiCall("POST", "/payment-routines", body) { res ->
                saving = false
                saveBtn.isEnabled = true
                saveBtn.alpha = 1f
                if (res.ok) {
                    k.toast("Pembayaran rutin berhasil disimpan.")
                    host.activityInitialTab = "routines"
                    host.notifyDataChanged()
                    host.onBackPressedDispatcher.onBackPressed()
                } else {
                    k.toast("Gagal menyimpan: " + apiError(res))
                }
            }
        }
    }
}

/** "Pengingat pembayaran" preferences (GET/PATCH /payment-routines/preferences). */
class RoutineReminderPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_BARE
    override fun navTab(): String = "activity"
    override fun buildView(root: FrameLayout) {}

    private var toggle7d: ToggleView? = null
    private var toggle1d: ToggleView? = null
    private var enabled7d = true
    private var enabled1d = true
    private var loadingNow = false

    override fun reload() {
        if (!built) {
            built = true
            buildUi()
            loadPrefs()
        } else if (!loadingNow) {
            loadPrefs()
        }
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(40, 20)
        scroll.setPadding(0, k.dp(12), 0, k.dp(40))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)

        val top = k.row()
        top.addView(k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.PRIMARY, k.PRIMARY) { host.onBackPressedDispatcher.onBackPressed() })
        top.addView(k.label("PEMBAYARAN RUTIN", k.PRIMARY, 11f), WRAP, WRAP, 0f, android.view.Gravity.CENTER_VERTICAL, ml = 12)
        col.addView(top, MATCH, WRAP)
        col.addView(k.text("Pengingat pembayaran", 28f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14))
        col.addView(
            k.text("Atur kapan Habung mengingatkanmu sebelum tagihan berulang jatuh tempo.", 13f, k.MUTED, lineMult = 1.4f),
            k.lp(MATCH, WRAP, mt = 6),
        )

        col.addView(k.spacer(16) as View)
        val card = k.card(20f, k.WHITE, 16, 6, k.LINE)
        fun row(title: String, subtitle: String, initial: Boolean, onChange: (Boolean) -> Unit): ToggleView {
            val r = k.row()
            r.setPadding(0, k.dp(12), 0, k.dp(12))
            val c = k.column()
            c.addView(k.text(title, 14.5f, k.INK, "bold"))
            c.addView(k.text(subtitle, 11.5f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 3))
            r.addView(c, k.lp(0, WRAP, 1f, mr = 10))
            val t = ToggleView(k.ctx)
            t.isChecked = initial
            t.onChanged = onChange
            r.addView(t, LinearLayout.LayoutParams(k.dp(48), k.dp(28)))
            card.addView(r, MATCH, WRAP)
            return t
        }
        toggle7d = row("7 hari sebelumnya", "Beri waktu untuk menyiapkan saldo.", enabled7d) { checked ->
            enabled7d = checked
            patch("reminder7dEnabled", checked)
        }
        val div = View(k.ctx)
        div.setBackgroundColor(k.LINE)
        card.addView(div, k.lp(MATCH, 1))
        toggle1d = row("1 hari sebelumnya", "Pengingat terakhir sebelum tagihan.", enabled1d) { checked ->
            enabled1d = checked
            patch("reminder1dEnabled", checked)
        }
        col.addView(card, k.lp(MATCH, WRAP))

        val doneBtn = k.btnPrimary("Selesai") { host.onBackPressedDispatcher.onBackPressed() }
        col.addView(doneBtn, k.lp(MATCH, WRAP, mt = 14))
        attachRoot(scroll)
    }

    private fun loadPrefs() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/payment-routines/preferences") { res ->
            loadingNow = false
            if (!res.ok) {
                k.toast("Gagal memuat pengingat: " + apiError(res))
                return@apiGet
            }
            try {
                val json = res.jsonObject()
                enabled7d = json.optBoolean("reminder7dEnabled", true)
                enabled1d = json.optBoolean("reminder1dEnabled", true)
                toggle7d?.isChecked = enabled7d
                toggle1d?.isChecked = enabled1d
            } catch (_: Exception) {
            }
        }
    }

    private fun patch(field: String, value: Boolean) {
        val body = JSONObject().put(field, value)
        apiCall("PATCH", "/payment-routines/preferences", body) { res ->
            if (!res.ok) {
                k.toast("Gagal menyimpan pengingat: " + apiError(res))
                loadPrefs()
            } else {
                host.notifyDataChanged()
            }
        }
    }
}
