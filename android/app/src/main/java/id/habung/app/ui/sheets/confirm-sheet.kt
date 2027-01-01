package id.habung.app.ui.sheets

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView

/**
 * Themed confirmation bottom sheet (same visual language as the budget warning overlay):
 * amber/soft icon circle, centred title and message, primary action + outline "Batal".
 * Used for account/session actions such as logout and logout-all.
 */
object ConfirmSheet {
    fun show(
        host: MainActivity,
        iconRes: Int,
        title: String,
        message: String,
        primaryLabel: String,
        secondaryLabel: String? = "Batal",
        iconBg: Int? = null,
        iconTint: Int? = null,
        danger: Boolean = false,
        onConfirm: () -> Unit,
    ) {
        val k = host.kit
        val sheet = k.bottomSheet(k.WHITE)
        val content = sheet.content
        content.setPadding(k.dp(22), 0, k.dp(22), k.dp(26))

        val iconWrap = FrameLayout(k.ctx)
        val circle = View(k.ctx)
        circle.background = k.circleBg(iconBg ?: k.WARN_SOFT, 76, rippleColor = null)
        iconWrap.addView(circle, FrameLayout.LayoutParams(k.dp(76), k.dp(76), Gravity.CENTER))
        iconWrap.addView(
            k.icon(iconRes, 32, iconTint ?: k.WARN_DARK),
            FrameLayout.LayoutParams(k.dp(32), k.dp(32), Gravity.CENTER),
        )
        content.addView(iconWrap, k.lp(MATCH, k.dp(76), mt = 8))
        content.addView(k.text(title, 22f, k.INK, "bold", Gravity.CENTER), k.lp(MATCH, WRAP, mt = 16))
        content.addView(
            k.text(message, 13.5f, k.MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
            k.lp(MATCH, WRAP, mt = 8),
        )
        val primary = if (danger) k.btnDanger(primaryLabel) else k.btnPrimary(primaryLabel)
        content.addView(primary, k.lp(MATCH, WRAP, mt = 22))
        if (secondaryLabel != null) {
            val secondary = k.btnOutline(secondaryLabel, 50, k.INK) { sheet.dismiss() }
            content.addView(secondary, k.lp(MATCH, WRAP, mt = 10))
        }
        primary.setOnClickListener {
            sheet.dismiss()
            onConfirm()
        }
        sheet.show()
    }

    /** Themed information sheet with a soft green icon circle and a single dismiss button. */
    fun info(
        host: MainActivity,
        iconRes: Int,
        title: String,
        message: String,
        buttonLabel: String = "Mengerti",
        iconBg: Int? = null,
        iconTint: Int? = null,
        onDismiss: (() -> Unit)? = null,
    ) {
        show(
            host = host,
            iconRes = iconRes,
            title = title,
            message = message,
            primaryLabel = buttonLabel,
            secondaryLabel = null,
            iconBg = iconBg,
            iconTint = iconTint,
            onConfirm = { onDismiss?.invoke() },
        )
    }
}
