package id.habung.app.ui.pages.profile

import android.view.View
import android.widget.FrameLayout
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONObject

/** Profile tab from the Figma design: identity hero + account & preference groups. */
class ProfileFragment : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.MAIN
    override fun navTab(): String = "profile"
    override fun buildView(root: android.widget.FrameLayout) {}

    private var lastMe: JSONObject? = null
    private var loadingNow = false

    override fun reload() {
        if (lastMe == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/users/me") { res ->
            loadingNow = false
            if (res.ok) {
                try {
                    val json = res.jsonObject()
                    lastMe = json
                    val fmt = Ui.optString(json.optJSONObject("preferences"), "dateFormat")
                    if (fmt.isNotBlank()) Ui.dateStyle = fmt
                    render(json)
                } catch (_: Exception) {
                    if (lastMe == null) showError("Data profil tidak dapat dibaca")
                }
            } else if (lastMe == null) {
                showError(apiError(res))
            } else {
                k.toast("Gagal memperbarui profil: " + apiError(res))
            }
        }
    }

    private fun showError(message: String) {
        val (scroll, col) = bareScroll(150, 18)
        col.addView(k.text("Profile", 28f, k.INK, "bold"))
        col.addView(errorCard(message) { reload() }, k.lp(MATCH, WRAP, mt = 16))
        attachRoot(scroll)
    }

    private fun render(me: JSONObject) {
        val profile = me.optJSONObject("profile") ?: JSONObject()
        val prefs = me.optJSONObject("preferences") ?: JSONObject()
        val fullName = Ui.optString(profile, "fullName").ifBlank { "Pengguna Habung" }
        val email = Ui.optString(me, "email")

        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        col.addView(k.text("Profile", 28f, k.INK, "bold"))
        col.addView(k.text("Sesuaikan Habung dengan kebutuhanmu.", 13f, k.MUTED), k.lp(MATCH, WRAP, mt = 5))

        // ----- identity hero -----
        col.addView(k.spacer(12) as View)
        val hero = k.gradientCard(intArrayOf(0xFF103A2F.toInt(), 0xFF082E25.toInt()), 22f, 16, 14)
        val heroRow = k.row()
        val avatar = FrameLayout(k.ctx)
        avatar.background = k.shape(k.LIME, 18f)
        avatar.addView(
            k.icon(R.drawable.ic_nav_person, 28, k.DARK),
            FrameLayout.LayoutParams(k.dp(28), k.dp(28), android.view.Gravity.CENTER),
        )
        heroRow.addView(avatar, k.lp(k.dp(52), k.dp(52), mr = 12))
        val heroCol = k.column()
        heroCol.addView(k.text(fullName, 19f, k.WHITE, "bold", maxLines = 1))
        heroCol.addView(k.text(email, 12f, 0xFFC9E7D4.toInt(), maxLines = 1), k.lp(MATCH, WRAP, mt = 3))
        heroRow.addView(heroCol, k.lp(0, WRAP, 1f))
        hero.addView(heroRow, MATCH, WRAP)
        col.addView(hero, k.lp(MATCH, WRAP, mt = 2))

        // ----- Akun -----
        col.addView(k.text("Akun", 19f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        val akunCard = k.card(20f, k.WHITE, 12, 4, k.LINE)
        addRow(akunCard, R.drawable.ic_nav_person, "Informasi pribadi", "Nama dan alamat email", 0, true) {
            host.open(ProfileEditPage())
        }
        addDivider(akunCard)
        addRow(akunCard, R.drawable.ic_lock, "Keamanan akun", "PIN dan akses perangkat", 0, true) {
            host.open(SecurityPage())
        }
        col.addView(akunCard, k.lp(MATCH, WRAP))

        // ----- Preferensi -----
        col.addView(k.text("Preferensi", 19f, k.INK, "bold"), k.lp(MATCH, WRAP, mt = 14, mb = 6))
        val themeText = when (Ui.optString(prefs, "theme").uppercase()) {
            "DARK" -> "Tema gelap"
            "SYSTEM" -> "Tema terang"
            else -> "Tema terang"
        }
        val langText = if (Ui.optString(prefs, "language").lowercase().startsWith("en")) "English" else "Bahasa Indonesia"
        val prefCard = k.card(20f, k.WHITE, 12, 4, k.LINE)
        val rows = listOf(
            PrefRow(R.drawable.ic_bell, "Notifikasi", "Kelola pengingat langganan") { host.open(NotificationPrefsPage()) },
            PrefRow(R.drawable.ic_sparkle, "Preferensi AI", "Asisten dan saran keuangan") { host.open(PersonalizationPage()) },
            PrefRow(R.drawable.ic_filter, "Tampilan", "$themeText · $langText") { host.open(PersonalizationPage()) },
            PrefRow(R.drawable.ic_lock, "Privasi", "Data dan izin aplikasi") { host.open(PrivacyPage()) },
            PrefRow(R.drawable.ic_nav_home, "Pengaturan aplikasi", "Preferensi umum dan tentang") { host.open(AppSettingsPage()) },
        )
        rows.forEachIndexed { idx, r ->
            addRow(prefCard, r.icon, r.title, r.subtitle, 0, true) { r.onClick() }
            if (idx != rows.lastIndex) addDivider(prefCard)
        }
        col.addView(prefCard, k.lp(MATCH, WRAP))
        attachRoot(scroll)
    }

    private data class PrefRow(val icon: Int, val title: String, val subtitle: String, val onClick: () -> Unit)

    private fun addRow(card: android.widget.LinearLayout, iconRes: Int, title: String, subtitle: String, iconBg: Int, chevron: Boolean, onClick: () -> Unit) {
        val row = k.row()
        row.setPadding(k.dp(8), k.dp(7), k.dp(4), k.dp(7))
        row.isClickable = true
        row.setOnClickListener { onClick() }
        row.addView(k.iconTile(iconRes, if (iconBg == 0) k.SOFT else iconBg, k.PRIMARY, 40, 12f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
        val c = k.column()
        c.addView(k.text(title, 14.5f, k.INK, "bold", maxLines = 1))
        c.addView(k.text(subtitle, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        row.addView(c, k.lp(0, WRAP, 1f))
        if (chevron) row.addView(k.icon(R.drawable.ic_chevron_right, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
        card.addView(row, MATCH, WRAP)
    }

    private fun addDivider(card: android.widget.LinearLayout) {
        val d = View(k.ctx)
        d.setBackgroundColor(k.LINE)
        card.addView(d, k.lp(MATCH, 1, ml = 60, mr = 8))
    }
}
