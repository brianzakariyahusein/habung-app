package id.habung.app.ui.sheets

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add

/**
 * Themed single-choice picker bottom sheet: soft icon circle, centred title/subtitle,
 * selectable option cards with a check mark on the active item, and an outline "Batal".
 */
object OptionSheet {
    fun show(
        host: MainActivity,
        iconRes: Int,
        title: String,
        subtitle: String,
        options: List<String>,
        selectedIndex: Int,
        iconBg: Int? = null,
        iconTint: Int? = null,
        onSelect: (Int) -> Unit,
    ) {
        val k = host.kit
        val sheet = k.bottomSheet(k.WHITE)
        val content = sheet.content
        content.setPadding(k.dp(22), 0, k.dp(22), k.dp(26))

        val iconWrap = FrameLayout(k.ctx)
        val circle = View(k.ctx)
        circle.background = k.circleBg(iconBg ?: k.SOFT, 76, rippleColor = null)
        iconWrap.addView(circle, FrameLayout.LayoutParams(k.dp(76), k.dp(76), Gravity.CENTER))
        iconWrap.addView(
            k.icon(iconRes, 32, iconTint ?: k.PRIMARY),
            FrameLayout.LayoutParams(k.dp(32), k.dp(32), Gravity.CENTER),
        )
        content.addView(iconWrap, k.lp(MATCH, k.dp(76), mt = 8))
        content.addView(k.text(title, 22f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
        content.addView(
            k.text(subtitle, 13.5f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
            k.lp(MATCH, WRAP, mt = 8, mb = 18),
        )

        val optionRows = ArrayList<LinearLayout>()
        var selected = selectedIndex

        fun renderOptions() {
            optionRows.forEachIndexed { idx, row ->
                val isSel = idx == selected
                row.background = k.rect(if (isSel) k.SOFT_STRONG else k.WHITE, 15f, if (isSel) k.PRIMARY else k.LINE, 1.5f, ripple = true)
                row.removeAllViews()
                row.addView(
                    k.text(options[idx], 14.5f, if (isSel) k.PRIMARY else k.INK, if (isSel) "bold" else "semi"),
                    k.lp(0, WRAP, 1f),
                )
                if (isSel) {
                    row.addView(k.icon(R.drawable.ic_check, 20, k.PRIMARY), k.lp(k.dp(20), k.dp(20), ml = 8))
                }
            }
        }

        options.forEachIndexed { idx, _ ->
            val row = k.row(Gravity.CENTER_VERTICAL)
            row.minimumHeight = k.dp(52)
            row.setPadding(k.dp(16), k.dp(8), k.dp(14), k.dp(8))
            row.isClickable = true
            row.setOnClickListener {
                selected = idx
                renderOptions()
                sheet.dismiss()
                onSelect(idx)
            }
            optionRows.add(row)
            content.addView(row, k.lp(MATCH, WRAP, mb = 8))
        }
        renderOptions()

        content.addView(
            k.btnOutline("Batal", 50, k.INK) { sheet.dismiss() },
            k.lp(MATCH, WRAP, mt = 8),
        )
        sheet.show()
    }
}
