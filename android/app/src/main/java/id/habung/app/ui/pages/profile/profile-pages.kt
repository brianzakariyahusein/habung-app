package id.habung.app.ui.pages.profile

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import id.habung.app.R
import id.habung.app.capture.CaptureApiException
import id.habung.app.capture.CaptureRuntime
import id.habung.app.capture.GmailSyncScheduler
import id.habung.app.capture.NotificationSourceAllowlist
import id.habung.app.capture.NotificationSourceSyncScheduler
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.ToggleView
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONArray
import org.json.JSONObject

// ---------- shared builders for profile sub pages ----------

private fun profileCardRow(
    k: id.habung.app.ui.common.Kit,
    card: LinearLayout,
    iconRes: Int,
    title: String,
    subtitle: String,
    trailing: View? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
): Pair<android.widget.TextView, View> {
    val row = k.row()
    row.setPadding(k.dp(8), k.dp(10), k.dp(4), k.dp(10))
    if (onClick != null) {
        row.isClickable = true
        row.setOnClickListener { onClick() }
    }
    row.addView(k.iconTile(iconRes, k.SOFT, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
    val c = k.column()
    c.addView(k.text(title, 14.5f, k.INK, "bold", maxLines = 1))
    val sub = k.text(subtitle, 11.5f, k.MUTED, lineMult = 1.3f, maxLines = 2)
    c.addView(sub, k.lp(MATCH, WRAP, mt = 2))
    row.addView(c, k.lp(0, WRAP, 1f, mr = 8))
    if (trailing != null) row.addView(trailing)
    if (chevron) row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
    card.addView(row, MATCH, WRAP)
    return Pair(sub, row)
}

private fun profileDivider(k: id.habung.app.ui.common.Kit, card: LinearLayout) {
    val d = View(k.ctx)
    d.setBackgroundColor(k.LINE)
    card.addView(d, k.lp(MATCH, 1, ml = 60, mr = 8))
}

private fun profileToggle(k: id.habung.app.ui.common.Kit, checked: Boolean, onChange: (Boolean) -> Unit): ToggleView {
    val t = ToggleView(k.ctx)
    t.isChecked = checked
    t.onChanged = onChange
    t.layoutParams = LinearLayout.LayoutParams(k.dp(48), k.dp(28))
    return t
}

private fun profileSubHeader(fragment: BasePageFragment, k: id.habung.app.ui.common.Kit, col: LinearLayout, title: String, subtitle: String, onBack: () -> Unit) {
    val top = k.row()
    top.addView(k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.INK, k.LINE) { onBack() })
    top.addView(k.label("PROFILE", k.PRIMARY, 11f), WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL, ml = 12)
    col.addView(top, MATCH, WRAP)
    col.addView(k.text(title, 28f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14))
    col.addView(k.text(subtitle, 13f, k.MUTED, lineMult = 1.4f), k.lp(MATCH, WRAP, mt = 6))
}

private fun sectionLabel(k: id.habung.app.ui.common.Kit, col: LinearLayout, text: String, topMargin: Int = 18): android.widget.TextView {
    return k.label(text, k.PRIMARY, 11f).also { col.addView(it, k.lp(MATCH, WRAP, mt = topMargin, mb = 8)) }
}

// ---------- Edit profil ----------

class ProfileEditPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var nameField: id.habung.app.ui.common.Kit.InputBox? = null
    private var emailField: id.habung.app.ui.common.Kit.InputBox? = null
    private var phoneField: id.habung.app.ui.common.Kit.InputBox? = null
    private var saveBtn: android.widget.TextView? = null
    private var errorText: android.widget.TextView? = null
    private var saving = false

    override fun reload() {
        if (!built) {
            built = true
            buildUi()
        }
        loadMe()
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Edit profil", "Perbarui foto dan data dirimu.") { host.onBackPressedDispatcher.onBackPressed() }

        val avatar = FrameLayout(k.ctx)
        avatar.background = k.circleBg(0xFFD6E9DB.toInt(), 96, rippleColor = null)
        avatar.addView(k.icon(R.drawable.ic_nav_person, 36, k.PRIMARY), FrameLayout.LayoutParams(k.dp(36), k.dp(36), Gravity.CENTER))
        col.addView(avatar, k.lp(k.dp(96), k.dp(96), gravity = Gravity.CENTER_HORIZONTAL, mt = 18))
        val photoChip = k.text("Ubah foto", 13f, k.PRIMARY, "bold", Gravity.CENTER)
        photoChip.gravity = Gravity.CENTER
        photoChip.background = k.rect(k.SOFT, 14f, ripple = true)
        photoChip.setPadding(k.dp(24), k.dp(9), k.dp(24), k.dp(9))
        photoChip.isClickable = true
        photoChip.setOnClickListener { k.toast("Unggah foto belum tersedia di aplikasi ini") }
        col.addView(photoChip, k.lp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, mt = 12))

        val name = k.field("Nama lengkap")
        col.addView(k.fieldLabel("Nama lengkap"), k.lp(MATCH, WRAP, mt = 16, mb = 6))
        col.addView(name.root, k.lp(MATCH, WRAP))
        nameField = name

        val email = k.field("Email")
        email.edit.isEnabled = false
        email.edit.setTextColor(k.INK)
        col.addView(k.fieldLabel("Email"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(email.root, k.lp(MATCH, WRAP))
        emailField = email

        val phone = k.field("Nomor telepon")
        phone.edit.isEnabled = false
        phone.edit.setTextColor(k.INK)
        col.addView(k.fieldLabel("Nomor telepon"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        col.addView(phone.root, k.lp(MATCH, WRAP))
        phoneField = phone

        val err = k.text("", 12f, k.RED, lineMult = 1.3f)
        err.visibility = View.GONE
        col.addView(err, k.lp(MATCH, WRAP, mt = 10))
        errorText = err

        val save = k.btnPrimary("Simpan profil")
        col.addView(save, k.lp(MATCH, WRAP, mt = 16))
        saveBtn = save
        attachRoot(scroll)

        save.setOnClickListener { submit() }
    }

    private fun loadMe() {
        apiGet("/users/me") { res ->
            if (!res.ok) {
                errorText?.visibility = View.VISIBLE
                errorText?.text = "Gagal memuat profil: " + apiError(res)
                return@apiGet
            }
            try {
                val me = res.jsonObject()
                val profile = me.optJSONObject("profile") ?: JSONObject()
                nameField?.setText(Ui.optString(profile, "fullName"))
                emailField?.setText(Ui.optString(me, "email"))
                phoneField?.setText(Ui.optString(me, "phoneNumber"))
            } catch (_: Exception) {
            }
        }
    }

    private fun submit() {
        if (saving) return
        val name = nameField?.text.orEmpty()
        if (name.length < 2) {
            errorText?.visibility = View.VISIBLE
            errorText?.text = "Nama lengkap minimal 2 karakter."
            return
        }
        errorText?.visibility = View.GONE
        saving = true
        saveBtn?.isEnabled = false
        saveBtn?.alpha = 0.6f
        apiCall("PATCH", "/users/me", JSONObject().put("fullName", name)) { res ->
            saving = false
            saveBtn?.isEnabled = true
            saveBtn?.alpha = 1f
            if (res.ok) {
                k.toast("Profil berhasil diperbarui.")
                host.notifyDataChanged()
                host.onBackPressedDispatcher.onBackPressed()
            } else {
                errorText?.visibility = View.VISIBLE
                errorText?.text = apiError(res)
            }
        }
    }
}

// ---------- Preferensi AI ----------

class PersonalizationPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var loadingNow = false
    private var aiSuggestions = true
    private var weeklySummary = true
    private var saving = false
    private var toggleAi: ToggleView? = null
    private var toggleWeekly: ToggleView? = null
    private var saveBtn: android.widget.TextView? = null

    override fun reload() {
        if (!built) {
            built = true
            buildUi()
        }
        loadPrefs()
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Preferensi AI", "Asisten dan saran keuangan.") { host.onBackPressedDispatcher.onBackPressed() }

        sectionLabel(k, col, "ASISTEN AI")
        val homeCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        val toggleAiV = profileToggle(k, aiSuggestions) { checked -> aiSuggestions = checked }
        toggleAi = toggleAiV
        profileCardRow(k, homeCard, R.drawable.ic_sparkle, "Tampilkan saran AI", "Rekomendasi di beranda", trailing = toggleAiV, chevron = false) {
            val next = !toggleAiV.isChecked
            toggleAiV.isChecked = next
            aiSuggestions = next
        }
        profileDivider(k, homeCard)
        val toggleWeeklyV = profileToggle(k, weeklySummary) { checked -> weeklySummary = checked }
        toggleWeekly = toggleWeeklyV
        profileCardRow(k, homeCard, R.drawable.ic_tv, "Ringkasan mingguan", "Tampil di beranda", trailing = toggleWeeklyV, chevron = false) {
            val next = !toggleWeeklyV.isChecked
            toggleWeeklyV.isChecked = next
            weeklySummary = next
        }
        col.addView(homeCard, k.lp(MATCH, WRAP))

        val save = k.btnPrimary("Simpan perubahan")
        col.addView(save, k.lp(MATCH, WRAP, mt = 16))
        saveBtn = save
        attachRoot(scroll)

        save.setOnClickListener { submit() }
    }

    private fun loadPrefs() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/users/me/preferences") { res ->
            loadingNow = false
            if (!res.ok) {
                k.toast("Gagal memuat preferensi: " + apiError(res))
                return@apiGet
            }
            try {
                val p = res.jsonObject()
                aiSuggestions = p.optBoolean("aiHomeSuggestionsEnabled", true)
                weeklySummary = p.optBoolean("weeklyAiSummaryEnabled", true)
                toggleAi?.isChecked = aiSuggestions
                toggleWeekly?.isChecked = weeklySummary
            } catch (_: Exception) {
            }
        }
    }

    private fun submit() {
        if (saving) return
        saving = true
        saveBtn?.isEnabled = false
        saveBtn?.alpha = 0.6f
        val body = JSONObject()
            .put("aiHomeSuggestionsEnabled", aiSuggestions)
            .put("weeklyAiSummaryEnabled", weeklySummary)
        apiCall("PATCH", "/users/me/preferences", body) { res ->
            saving = false
            saveBtn?.isEnabled = true
            saveBtn?.alpha = 1f
            if (res.ok) {
                k.toast("Preferensi AI berhasil disimpan.")
                host.notifyDataChanged()
            } else {
                k.toast("Gagal menyimpan: " + apiError(res))
            }
        }
    }
}

// ---------- Notifikasi ----------

class NotificationPrefsPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var loadingNow = false

    override fun reload() {
        if (!built) {
            built = true
            buildShell()
        }
        loadPrefs()
    }

    private fun buildShell() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Notifikasi", "Pilih pengingat yang ingin kamu terima.") { host.onBackPressedDispatcher.onBackPressed() }
        col.addView(k.spacer(12) as View)
        attachRoot(scroll)
    }

    private fun loadPrefs() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/reminders/preferences") { res ->
            loadingNow = false
            if (!res.ok) {
                val (scroll, col) = bareScroll(150, 20)
                profileSubHeader(this, k, col, "Notifikasi", "Pilih pengingat yang ingin kamu terima.") { host.onBackPressedDispatcher.onBackPressed() }
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
                return@apiGet
            }
            val enabled = HashMap<String, Boolean>()
            try {
                val arr: JSONArray = if (res.body.trim().startsWith("[")) res.jsonArray() else res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    enabled[Ui.optString(o, "type")] = o.optBoolean("enabled", true)
                }
            } catch (_: Exception) {
            }
            render(enabled)
        }
    }

    private fun render(enabled: Map<String, Boolean>) {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Notifikasi", "Pilih pengingat yang ingin kamu terima.") { host.onBackPressedDispatcher.onBackPressed() }

        fun combinedState(types: List<String>): Boolean = types.any { enabled[it] ?: true }

        fun apply(types: List<String>, value: Boolean, revert: () -> Unit) {
            Ui.background {
                var ok = true
                var err = ""
                for (type in types) {
                    val r = host.api.request("PATCH", "/reminders/preferences", JSONObject().put("type", type).put("enabled", value))
                    if (!r.ok) {
                        ok = false
                        err = r.errorSummary().lineSequence().firstOrNull().orEmpty()
                        break
                    }
                }
                Ui.post { if (!alive) return@post
                    if (ok) {
                        host.notifyDataChanged()
                    } else {
                        revert()
                        k.toast("Gagal menyimpan: $err")
                    }
                }
            }
        }

        sectionLabel(k, col, "PENINGAT", 16)
        val remCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        val recurringTypes = listOf("PAYMENT_ROUTINE_7D", "PAYMENT_ROUTINE_1D")
        fun addToggleRow(card: LinearLayout, icon: Int, title: String, subtitle: String, types: List<String>) {
            var tv: ToggleView? = null
            var current = combinedState(types)
            val toggle = profileToggle(k, current) { checked ->
                current = checked
                apply(types, checked) {
                    current = !checked
                    tv?.isChecked = current
                }
            }
            tv = toggle
            val (_, row) = profileCardRow(k, card, icon, title, subtitle, trailing = toggle, chevron = false) {
                current = !current
                toggle.isChecked = current
                apply(types, current) {
                    current = !current
                    toggle.isChecked = current
                }
            }
        }
        addToggleRow(remCard, R.drawable.ic_bell, "Tagihan langganan", "7 hari dan 1 hari sebelumnya", recurringTypes)
        profileDivider(k, remCard)
        addToggleRow(remCard, R.drawable.ic_bag, "Batas anggaran", "Saat hampir habis atau melebihi", listOf("BUDGET_ALERT"))
        profileDivider(k, remCard)
        addToggleRow(remCard, R.drawable.ic_nav_home, "Target tabungan", "Pengingat setoran bulanan", listOf("SAVINGS_GOAL"))
        col.addView(remCard, k.lp(MATCH, WRAP))

        sectionLabel(k, col, "LAINNYA")
        val otherCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        addToggleRow(otherCard, R.drawable.ic_zap, "Harga investasi", "Perubahan besar harga live", listOf("INVESTMENT_PRICE_CHANGE"))
        profileDivider(k, otherCard)
        addToggleRow(otherCard, R.drawable.ic_gift, "Tips keuangan", "Ringkasan mingguan", listOf("FINANCE_TIPS", "WEEKLY_SUMMARY"))
        col.addView(otherCard, k.lp(MATCH, WRAP))
        attachRoot(scroll)
    }
}

// ---------- Keamanan ----------

class SecurityPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var loadingNow = false
    private var devices: JSONArray = JSONArray()
    private var deviceSub: android.widget.TextView? = null
    private var autoLockSub: android.widget.TextView? = null
    private var biometricToggle: ToggleView? = null

    private val localPrefs get() = k.ctx.getSharedPreferences("habung_local", 0)
    private val lockOptions = listOf("Setelah 1 menit", "Setelah 5 menit", "Setelah 15 menit")

    override fun reload() {
        if (!built) {
            built = true
            buildUi()
        }
        loadDevices()
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Keamanan", "Lindungi akun dan data keuanganmu.") { host.onBackPressedDispatcher.onBackPressed() }

        sectionLabel(k, col, "AKSES", 16)
        val aksesCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        profileCardRow(k, aksesCard, R.drawable.ic_lock, "Ubah PIN", "Terakhir diubah 2 bulan lalu", chevron = true) {
            k.alert("Ubah PIN", "Pengaturan PIN belum tersedia di aplikasi ini. Akunmu tetap terlindungi dengan kata sandi dan sesi perangkat.")
        }
        profileDivider(k, aksesCard)
        val bio = localPrefs.getBoolean("biometric_enabled", false)
        val bioToggle = profileToggle(k, bio) { checked ->
            localPrefs.edit().putBoolean("biometric_enabled", checked).apply()
            k.toast(if (checked) "Biometrik diaktifkan untuk perangkat ini." else "Biometrik dinonaktifkan.")
        }
        biometricToggle = bioToggle
        val (_, bioRow) = profileCardRow(k, aksesCard, R.drawable.ic_nav_person, "Biometrik", "Sidik jari atau wajah", trailing = bioToggle, chevron = false) {
            bioToggle.isChecked = !bioToggle.isChecked
            bioToggle.onChanged?.invoke(bioToggle.isChecked)
        }
        profileDivider(k, aksesCard)
        val lockIdx = localPrefs.getInt("auto_lock_index", 0).coerceIn(0, lockOptions.lastIndex)
        val (lockSub, _) = profileCardRow(k, aksesCard, R.drawable.ic_lock, "Kunci otomatis", lockOptions[lockIdx], chevron = true) {
            android.app.AlertDialog.Builder(k.ctx)
                .setTitle("Kunci otomatis")
                .setSingleChoiceItems(lockOptions.toTypedArray(), localPrefs.getInt("auto_lock_index", 0).coerceIn(0, lockOptions.lastIndex)) { dialog, which ->
                    localPrefs.edit().putInt("auto_lock_index", which).apply()
                    autoLockSub?.text = lockOptions[which]
                    dialog.dismiss()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        autoLockSub = lockSub
        col.addView(aksesCard, k.lp(MATCH, WRAP))

        sectionLabel(k, col, "PERANGKAT")
        val perangkatCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        val (devSub, _) = profileCardRow(k, perangkatCard, R.drawable.ic_tv, "Perangkat terhubung", "Memuat perangkat…", chevron = true) {
            showDevicesDialog()
        }
        deviceSub = devSub
        col.addView(perangkatCard, k.lp(MATCH, WRAP))

        val logoutAllBtn = k.btnDanger("Keluar dari semua perangkat") {
            k.confirm("Keluar dari semua perangkat?", "Semua sesi aktif di seluruh perangkat akan diakhiri dan kamu perlu masuk kembali.", "Keluar semua") {
                host.logoutAll()
            }
        }
        col.addView(logoutAllBtn, k.lp(MATCH, WRAP, mt = 16))

        val logoutBtn = k.btnOutline("Keluar dari akun ini", fg = k.DANGER) {
            k.confirm("Keluar dari akun?", "Kamu perlu masuk kembali untuk mengakses Habung.", "Keluar") {
                host.logout()
            }
        }
        col.addView(logoutBtn, k.lp(MATCH, WRAP, mt = 10))
        attachRoot(scroll)
    }

    private fun loadDevices() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/devices") { res ->
            loadingNow = false
            if (!res.ok) {
                deviceSub?.text = "Gagal memuat perangkat"
                return@apiGet
            }
            try {
                val arr: JSONArray = if (res.body.trim().startsWith("[")) res.jsonArray() else res.jsonObject().optJSONArray("data") ?: JSONArray()
                devices = arr
                val n = arr.length()
                deviceSub?.text = when (n) {
                    0 -> "Tidak ada perangkat aktif"
                    1 -> "1 perangkat aktif"
                    else -> "$n perangkat aktif"
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun showDevicesDialog() {
        if (devices.length() == 0) {
            k.alert("Perangkat terhubung", "Tidak ada perangkat aktif yang terdaftar.")
            return
        }
        val labels = ArrayList<String>()
        val ids = ArrayList<String>()
        for (i in 0 until devices.length()) {
            val d = devices.optJSONObject(i) ?: continue
            val name = Ui.optString(d, "deviceName").ifBlank { "Perangkat" }
            val platform = Ui.optString(d, "platform").ifBlank { "ANDROID" }
            labels.add("$name · $platform")
            ids.add(Ui.optString(d, "id"))
        }
        android.app.AlertDialog.Builder(k.ctx)
            .setTitle("Perangkat terhubung")
            .setItems(labels.toTypedArray()) { _, which ->
                val name = labels[which].substringBefore(" · ")
                val id = ids[which]
                k.confirm("Keluarkan perangkat?", "\"$name\" tidak akan bisa mengakses akunmu lagi.", "Keluarkan") {
                    Ui.background {
                        val r = host.api.request("DELETE", "/devices/$id")
                        Ui.post { if (!alive) return@post
                            if (r.ok) {
                                k.toast("Perangkat dikeluarkan.")
                                loadDevices()
                            } else {
                                k.toast("Gagal mengeluarkan: " + r.errorSummary().lineSequence().firstOrNull().orEmpty())
                            }
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }
}

// ---------- Privasi ----------

class PrivacyPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var loadingNow = false

    override fun reload() {
        if (!built) {
            built = true
            buildShell()
        }
        loadPrefs()
    }

    private fun buildShell() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Privasi", "Kendalikan data yang kamu bagikan.") { host.onBackPressedDispatcher.onBackPressed() }
        col.addView(k.spacer(12) as View)
        attachRoot(scroll)
    }

    private fun loadPrefs() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/users/me/preferences") { res ->
            loadingNow = false
            if (!res.ok) {
                val (scroll, col) = bareScroll(150, 20)
                profileSubHeader(this, k, col, "Privasi", "Kendalikan data yang kamu bagikan.") { host.onBackPressedDispatcher.onBackPressed() }
                col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                attachRoot(scroll)
                return@apiGet
            }
            val p = try { res.jsonObject() } catch (_: Exception) { JSONObject() }
            render(p)
        }
    }

    private fun render(prefs: JSONObject) {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Privasi", "Kendalikan data yang kamu bagikan.") { host.onBackPressedDispatcher.onBackPressed() }

        fun patchField(field: String, value: Boolean, onRevert: () -> Unit) {
            Ui.background {
                val r = host.api.request("PATCH", "/users/me/preferences", JSONObject().put(field, value))
                Ui.post { if (!alive) return@post
                    if (r.ok) {
                        host.notifyDataChanged()
                    } else {
                        onRevert()
                        k.toast("Gagal menyimpan: " + r.errorSummary().lineSequence().firstOrNull().orEmpty())
                    }
                }
            }
        }

        sectionLabel(k, col, "DATA", 16)
        val dataCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        fun addToggle(icon: Int, title: String, subtitle: String, field: String, initial: Boolean) {
            var tv: ToggleView? = null
            val toggle = profileToggle(k, initial) { checked ->
                patchField(field, checked) { tv?.isChecked = !checked }
            }
            tv = toggle
            val (_, row) = profileCardRow(k, dataCard, icon, title, subtitle, trailing = toggle, chevron = false) {
                val next = !toggle.isChecked
                toggle.isChecked = next
                patchField(field, next) { toggle.isChecked = !next }
            }
        }
        addToggle(R.drawable.ic_phone, "Analitik penggunaan", "Bantu kami meningkatkan Habung", "usageAnalyticsEnabled", prefs.optBoolean("usageAnalyticsEnabled", false))
        profileDivider(k, dataCard)
        addToggle(R.drawable.ic_heart, "Saran personal", "Gunakan pola belanjamu", "personalizationEnabled", prefs.optBoolean("personalizationEnabled", true))
        col.addView(dataCard, k.lp(MATCH, WRAP))

        sectionLabel(k, col, "KELOLA")
        val kelolaCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        profileCardRow(k, kelolaCard, R.drawable.ic_gift, "Unduh data saya", "Ekspor transaksi dalam CSV", chevron = true) {
            k.toast("Menyiapkan ekspor transaksi…")
            host.exportCsvAndOpen { msg -> k.toast(msg) }
        }
        profileDivider(k, kelolaCard)
        profileCardRow(k, kelolaCard, R.drawable.ic_close, "Hapus akun", "Hapus semua data permanen", chevron = true) {
            k.confirm(
                "Hapus akun secara permanen?",
                "Seluruh akun, transaksi, tabungan, dan data lainnya akan dihapus dan tidak bisa dikembalikan.",
                "Hapus permanen",
            ) {
                host.deleteAccount { k.toast("Akun berhasil dihapus.") }
            }
        }
        col.addView(kelolaCard, k.lp(MATCH, WRAP))
        attachRoot(scroll)
    }
}

// ---------- Pengaturan aplikasi ----------

class AppSettingsPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "profile"
    override fun buildView(root: FrameLayout) {}

    private var loadingNow = false
    private var homeSub: android.widget.TextView? = null
    private var dateSub: android.widget.TextView? = null
    private var monthStartSub: android.widget.TextView? = null
    private var currentHome = "BERANDA"
    private var currentDateFormat = "dd MMM yyyy"
    private var currentMonthStart = 1
    private var themeSub: android.widget.TextView? = null
    private var langSub: android.widget.TextView? = null
    private var currentTheme = "SYSTEM"
    private var currentLanguage = "id-ID"
    private var adminSlot: LinearLayout? = null
    private var gmailSub: android.widget.TextView? = null
    private var adminLoaded = false

    private val homeCodes = listOf("BERANDA", "AKTIVITAS", "KELOLA", "PROFILE")
    private val homeLabels = listOf("Beranda", "Aktivitas", "Kelola", "Profile")
    private val dateCodes = listOf("dd MMM yyyy", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy-MM-dd")
    private val dateLabels = listOf("DD MMM YYYY", "DD/MM/YYYY", "DD-MM-YYYY", "YYYY-MM-DD")

    override fun reload() {
        if (!built) {
            built = true
            buildUi()
        }
        loadPrefs()
        loadAdminStatus()
        loadIntegrationStatus()
    }

    private fun homeLabel(code: String): String {
        val up = code.uppercase()
        return when {
            up == "AKTIVITAS" || up == "ACTIVITY" -> "Aktivitas"
            up == "KELOLA" || up == "MANAGE" -> "Kelola"
            up == "PROFILE" || up == "PROFIL" -> "Profile"
            else -> "Beranda"
        }
    }

    private fun dateLabel(code: String): String = dateLabels.getOrElse(dateCodes.indexOf(code)) { code.uppercase() }

    private fun themeLabel(code: String): String = when (code.uppercase()) {
        "LIGHT" -> "Terang"
        "DARK" -> "Gelap"
        else -> "Sistem"
    }

    private fun languageLabel(code: String): String =
        if (code.lowercase().startsWith("en")) "English" else "Bahasa Indonesia"

    private fun pickTheme() {
        val codes = listOf("LIGHT", "DARK", "SYSTEM")
        val labels = codes.map { themeLabel(it) }.toTypedArray()
        val checked = codes.indexOf(currentTheme.uppercase()).coerceAtLeast(0)
        android.app.AlertDialog.Builder(k.ctx)
            .setTitle("Tema")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val code = codes[which]
                patchPrefs(JSONObject().put("theme", code)) {
                    currentTheme = code
                    themeSub?.text = themeLabel(code)
                }
                dialog.dismiss()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun buildUi() {
        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        profileSubHeader(this, k, col, "Pengaturan aplikasi", "Preferensi umum dan informasi aplikasi.") { host.onBackPressedDispatcher.onBackPressed() }

        sectionLabel(k, col, "UMUM", 16)
        val umumCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        val (hSub, _) = profileCardRow(k, umumCard, R.drawable.ic_nav_home, "Halaman awal", homeLabel(currentHome), chevron = true) {
            android.app.AlertDialog.Builder(k.ctx)
                .setTitle("Halaman awal")
                .setSingleChoiceItems(homeLabels.toTypedArray(), homeCodes.indexOf(currentHome.uppercase()).coerceAtLeast(0)) { dialog, which ->
                    val code = homeCodes[which]
                    patchPrefs(JSONObject().put("homePage", code)) {
                        currentHome = code
                        homeSub?.text = homeLabel(code)
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        homeSub = hSub
        profileDivider(k, umumCard)
        val (dSub, _) = profileCardRow(k, umumCard, R.drawable.ic_bag, "Format tanggal", dateLabel(currentDateFormat), chevron = true) {
            android.app.AlertDialog.Builder(k.ctx)
                .setTitle("Format tanggal")
                .setSingleChoiceItems(dateLabels.toTypedArray(), dateCodes.indexOf(currentDateFormat).coerceAtLeast(0)) { dialog, which ->
                    val code = dateCodes[which]
                    patchPrefs(JSONObject().put("dateFormat", code)) {
                        currentDateFormat = code
                        Ui.dateStyle = code
                        dateSub?.text = dateLabel(code)
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        dateSub = dSub
        profileDivider(k, umumCard)
        val (mSub, _) = profileCardRow(k, umumCard, R.drawable.ic_phone, "Awal bulan anggaran", "Tanggal $currentMonthStart", chevron = true) {
            val days = (1..28).map { "Tanggal $it" }.toTypedArray()
            android.app.AlertDialog.Builder(k.ctx)
                .setTitle("Awal bulan anggaran")
                .setSingleChoiceItems(days, (currentMonthStart - 1).coerceIn(0, 27)) { dialog, which ->
                    val day = which + 1
                    patchPrefs(JSONObject().put("budgetMonthStartDay", day)) {
                        currentMonthStart = day
                        monthStartSub?.text = "Tanggal $day"
                    }
                    dialog.dismiss()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        monthStartSub = mSub
        profileDivider(k, umumCard)
        val (tSub, _) = profileCardRow(k, umumCard, R.drawable.ic_zap, "Tema", themeLabel(currentTheme), chevron = true) {
            pickTheme()
        }
        themeSub = tSub
        profileDivider(k, umumCard)
        val (lSub, _) = profileCardRow(k, umumCard, R.drawable.ic_phone, "Bahasa", languageLabel(currentLanguage), chevron = true) {
            k.alert("Bahasa", "Saat ini Habung hanya tersedia dalam Bahasa Indonesia.")
        }
        langSub = lSub
        profileDivider(k, umumCard)
        profileCardRow(k, umumCard, R.drawable.ic_bag, "Mata uang", "Rupiah (Rp)", chevron = true) {
            k.alert("Mata uang", "Semua transaksi dicatat dalam Rupiah (IDR).")
        }
        col.addView(umumCard, k.lp(MATCH, WRAP))

        sectionLabel(k, col, "TENTANG")
        val aboutCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        profileCardRow(k, aboutCard, R.drawable.ic_heart, "Beri nilai Habung", "Bagikan pendapatmu", chevron = true) {
            k.alert("Beri nilai Habung", "Terima kasih! Penilaian aplikasi belum tersedia di perangkat ini.")
        }
        profileDivider(k, aboutCard)
        profileCardRow(k, aboutCard, R.drawable.ic_phone, "Syarat & ketentuan", "Versi 1.0.0", chevron = true) {
            k.alert(
                "Habung · Versi 1.0.0",
                "Habung membantumu mencatat pengeluaran, mengatur anggaran, dan menabung dalam satu tempat.\n\nDengan menggunakan aplikasi ini kamu menyetujui pengelolaan data keuangan sesuai kebijakan privasi Habung. Data hanya digunakan untuk menampilkan ringkasan dan saran keuanganmu.",
            )
        }
        col.addView(aboutCard, k.lp(MATCH, WRAP))

        sectionLabel(k, col, "INTEGRASI & NOTIFIKASI")
        val integCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
        val (gSub, _) = profileCardRow(k, integCard, R.drawable.ic_bell, "Email Gmail", "Memuat status…", chevron = true) {
            connectGmail()
        }
        gmailSub = gSub
        profileDivider(k, integCard)
        profileCardRow(k, integCard, R.drawable.ic_zap, "Sinkronkan email sekarang", "Ambil transaksi terbaru dari Gmail", chevron = true) {
            syncGmailNow()
        }
        profileDivider(k, integCard)
        profileCardRow(k, integCard, R.drawable.ic_filter, "Sinkronkan sumber notifikasi", "Perbarui daftar paket & domain email", chevron = true) {
            syncSources()
        }
        profileDivider(k, integCard)
        profileCardRow(k, integCard, R.drawable.ic_lock, "Izin akses notifikasi", "Izinkan Habung menangkap notifikasi transaksi", chevron = true) {
            openNotificationAccess()
        }
        col.addView(integCard, k.lp(MATCH, WRAP))

        val adminHolder = k.column()
        adminSlot = adminHolder
        col.addView(adminHolder, k.lp(MATCH, WRAP))
        attachRoot(scroll)
    }

    private fun loadAdminStatus() {
        if (adminLoaded) return
        apiGet("/users/me") { res ->
            if (!res.ok) return@apiGet
            val isAdmin = try { res.jsonObject().optBoolean("isAdmin", false) } catch (_: Exception) { false }
            adminLoaded = true
            val holder = adminSlot ?: return@apiGet
            holder.removeAllViews()
            if (!isAdmin) return@apiGet
            sectionLabel(k, holder, "ADMIN")
            val adminCard = k.card(20f, k.WHITE, 12, 6, k.LINE)
            profileCardRow(k, adminCard, R.drawable.ic_zap, "Log aktivitas", "Pantau API, ingestion, dan error aplikasi", chevron = true) {
                host.open(AdminLogsPage())
            }
            holder.addView(adminCard, k.lp(MATCH, WRAP))
        }
    }

    private fun loadIntegrationStatus() {
        apiGet("/integrations") { res ->
            if (!res.ok) {
                gmailSub?.text = "Gagal memuat status integrasi"
                return@apiGet
            }
            var gmailEmail: String? = null
            var connected = false
            try {
                val arr = res.jsonObject().optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (Ui.optString(item, "provider").uppercase() != "GMAIL") continue
                    gmailEmail = Ui.optString(item, "externalAccountRef").takeIf { it.isNotBlank() && it != "me" }
                    connected = Ui.optString(item, "status").uppercase() == "CONNECTED"
                    if (connected) break
                }
            } catch (_: Exception) {
            }
            gmailSub?.text = when {
                connected -> "Terhubung" + (gmailEmail?.let { " · $it" } ?: "") + " · ketuk untuk hubungkan ulang"
                gmailEmail != null -> "Tidak terhubung · terakhir: $gmailEmail"
                else -> "Belum terhubung · ketuk untuk menghubungkan"
            }
        }
    }

    private fun connectGmail() {
        Ui.background {
            try {
                val info = GmailSyncScheduler.requestAuthorizationUrl()
                Ui.post {
                    android.app.AlertDialog.Builder(k.ctx)
                        .setTitle("Hubungkan Gmail")
                        .setMessage((info.note?.let { "$it\n\n" } ?: "") + info.authorizationUrl)
                        .setPositiveButton("Buka Browser") { _, _ ->
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.authorizationUrl)))
                            } catch (_: Exception) {
                                k.toast("Tidak bisa membuka browser. Salin URL dari pesan ini.")
                            }
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
            } catch (e: Exception) {
                val code = (e as? CaptureApiException)?.errorCode
                Ui.post { k.alert("Gagal menghubungkan Gmail", "${code ?: "ERROR"}: ${e.message ?: "unknown"}") }
            }
        }
    }

    private fun syncGmailNow() {
        Ui.background {
            try {
                val summary = CaptureRuntime.api()?.triggerGmailSync()
                Ui.post {
                    k.toast("Gmail: ${summary?.ingested ?: 0} transaksi baru dari ${summary?.scannedMessages ?: 0} email.")
                    host.notifyDataChanged()
                    loadIntegrationStatus()
                }
            } catch (e: Exception) {
                val code = (e as? CaptureApiException)?.errorCode
                Ui.post {
                    val message = if (code == "NOT_FOUND") "Hubungkan Gmail terlebih dahulu." else "${code ?: "ERROR"}: ${e.message ?: "unknown"}"
                    k.alert("Sinkronisasi Gmail gagal", message)
                }
            }
        }
    }

    private fun syncSources() {
        Ui.background {
            try {
                val config = CaptureRuntime.api()?.fetchNotificationSources()
                if (config == null) {
                    Ui.post { k.alert("Gagal sinkronisasi", "Sesi belum siap. Coba masuk ulang.") }
                    return@background
                }
                NotificationSourceAllowlist(k.ctx).save(config)
                NotificationSourceSyncScheduler.enqueue(k.ctx)
                Ui.post {
                    k.toast("Sumber diperbarui: ${config.packageNames.size} paket, ${config.emailDomains.size} domain email.")
                }
            } catch (e: Exception) {
                val code = (e as? CaptureApiException)?.errorCode
                Ui.post { k.alert("Gagal sinkronisasi sumber", "${code ?: "ERROR"}: ${e.message ?: "unknown"}") }
            }
        }
    }

    private fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            k.alert("Pengaturan notifikasi", "Buka Pengaturan Android > Notification access > aktifkan Habung.")
        }
    }

    private fun loadPrefs() {
        if (loadingNow) return
        loadingNow = true
        apiGet("/users/me/preferences") { res ->
            loadingNow = false
            if (!res.ok) return@apiGet
            try {
                val p = res.jsonObject()
                currentHome = Ui.optString(p, "homePage").ifBlank { "BERANDA" }
                val fmt = Ui.optString(p, "dateFormat").ifBlank { "dd MMM yyyy" }
                currentDateFormat = if (dateCodes.contains(fmt)) fmt else "dd MMM yyyy"
                // keep the app default matching the stored format
                Ui.dateStyle = currentDateFormat
                currentMonthStart = p.optInt("budgetMonthStartDay", 1).coerceIn(1, 28)
                currentTheme = Ui.optString(p, "theme").ifBlank { "SYSTEM" }
                currentLanguage = Ui.optString(p, "language").ifBlank { "id-ID" }
                homeSub?.text = homeLabel(currentHome)
                dateSub?.text = dateLabel(currentDateFormat)
                monthStartSub?.text = "Tanggal $currentMonthStart"
                themeSub?.text = themeLabel(currentTheme)
                langSub?.text = languageLabel(currentLanguage)
            } catch (_: Exception) {
            }
        }
    }

    private fun patchPrefs(body: JSONObject, onSuccess: () -> Unit) {
        Ui.background {
            val r = host.api.request("PATCH", "/users/me/preferences", body)
            Ui.post { if (!alive) return@post
                if (r.ok) {
                    onSuccess()
                    host.notifyDataChanged()
                    k.toast("Pengaturan disimpan.")
                } else {
                    k.toast("Gagal menyimpan: " + r.errorSummary().lineSequence().firstOrNull().orEmpty())
                }
            }
        }
    }
}
