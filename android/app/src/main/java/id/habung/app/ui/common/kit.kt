package id.habung.app.ui.common

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import id.habung.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SHEET_SLIDE_IN_MS = 260L
private const val SHEET_SLIDE_OUT_MS = 210L
private const val SHEET_DIM_AMOUNT = 0.45f

const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val FILL = MATCH

/** Adds [v] to a vertical/horizontal LinearLayout with dp margins. */
fun LinearLayout.add(v: View, w: Int = WRAP, h: Int = WRAP, weight: Float = 0f, gravity: Int = -1, ml: Int = 0, mt: Int = 0, mr: Int = 0, mb: Int = 0) {
    val p = LinearLayout.LayoutParams(w, h, weight)
    if (gravity != -1) p.gravity = gravity
    val d = resources.displayMetrics.density
    p.setMargins((ml * d).toInt(), (mt * d).toInt(), (mr * d).toInt(), (mb * d).toInt())
    addView(v, p)
}

/** Flexible 1px spacer that pushes following siblings (linear weight). */
fun LinearLayout.addSpace(weight: Float = 1f) {
    addView(View(context), LinearLayout.LayoutParams(0, 1, weight))
}

/**
 * Convenience overload mirroring [add] under the familiar `addView` name:
 * `col.addView(child, MATCH, WRAP, mt = 8)` or `row.addView(child, 0, WRAP, 1f)`.
 * Calls with (View, width, height) still resolve to the platform member first.
 */
fun LinearLayout.addView(v: View, w: Int, h: Int, weight: Float = 0f, gravity: Int = -1, ml: Int = 0, mt: Int = 0, mr: Int = 0, mb: Int = 0) {
    add(v, w, h, weight, gravity, ml, mt, mr, mb)
}

/**
 * Programmatic UI kit for the redesigned Habung screens. Every view is built
 * from plain Android widgets (no Material/Compose) using the design tokens in
 * res/values/colors.xml so the pages stay independent from XML boilerplate.
 */
class Kit(val ctx: Context) {
    val density: Float get() = ctx.resources.displayMetrics.density
    fun dp(v: Number): Int = Math.round(v.toFloat() * density)
    fun dpf(v: Number): Float = v.toFloat() * density
    fun sp(v: Number): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v.toFloat(), ctx.resources.displayMetrics)

    // Palette (mirrors res/values/colors.xml)
    val BG = Color.parseColor("#F7F9F2")
    val WHITE = Color.parseColor("#FFFFFF")
    val INK = Color.parseColor("#132C24")
    val MUTED = Color.parseColor("#53675D")
    val LINE = Color.parseColor("#E1E9DE")
    val PRIMARY = Color.parseColor("#005541")
    val DARK = Color.parseColor("#082E25")
    val DARK_LINE = Color.parseColor("#1F4A3E")
    val LIME = Color.parseColor("#D9F7A0")
    val SOFT = Color.parseColor("#EAF2E6")
    val SOFT_STRONG = Color.parseColor("#C9E7D4")
    val GREEN = Color.parseColor("#1F8A4C")
    val GREEN_ACCENT = Color.parseColor("#00875F")
    val RED = Color.parseColor("#DD4725")
    val DANGER = Color.parseColor("#C0392B")
    val BLUE = Color.parseColor("#2F5FA8")
    val BLUE_SOFT = Color.parseColor("#E4EBF7")
    val WARN = Color.parseColor("#E0A526")
    val WARN_DARK = Color.parseColor("#A8610A")
    val WARN_SOFT = Color.parseColor("#FDF1D6")
    val TILE_NEUTRAL = Color.parseColor("#F1F4ED")
    val TILE_TEAL = Color.parseColor("#DEF3ED")
    val TILE_AMBER = Color.parseColor("#F4EBD8")
    val TILE_BLUE = Color.parseColor("#E7EEFA")
    val TILE_RED = Color.parseColor("#FBE5E0")
    val TOGGLE_OFF = Color.parseColor("#C9D5CD")
    val NAV_INACTIVE = Color.parseColor("#7C8C85")
    val PROGRESS_TRACK = Color.parseColor("#E3EDE4")
    val AI_BTN = Color.parseColor("#E1EFE1")
    val AI_BTN_BORDER = Color.parseColor("#6F9F90")

    fun color(hex: String?): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        PRIMARY
    }

    private val fonts = HashMap<String, Typeface?>()
    fun font(weight: String): Typeface? = fonts.getOrPut(weight) {
        val id = when (weight) {
            "bold" -> R.font.plus_jakarta_sans_bold
            "semi" -> R.font.plus_jakarta_sans_semibold
            else -> R.font.plus_jakarta_sans_regular
        }
        ResourcesCompat.getFont(ctx, id)
    }

    // ---------- drawables ----------
    fun shape(bg: Int, radiusDp: Float = 0f, stroke: Int? = null, strokeDp: Float = 1f): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(bg)
        d.cornerRadius = dpf(radiusDp)
        if (stroke != null) d.setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
        return d
    }

    fun topRounded(bg: Int, radiusDp: Float = 28f, stroke: Int? = null, strokeDp: Float = 1f): GradientDrawable {
        val r = dpf(radiusDp)
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(bg)
        d.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        if (stroke != null) d.setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
        return d
    }

    fun bottomRounded(bg: Int, radiusDp: Float = 28f, stroke: Int? = null, strokeDp: Float = 1f): GradientDrawable {
        val r = dpf(radiusDp)
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(bg)
        d.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        if (stroke != null) d.setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
        return d
    }

    fun pressable(content: Drawable, rippleColor: Int = 0x1F005541): Drawable =
        RippleDrawable(ColorStateList.valueOf(rippleColor), content, null)

    fun rect(bg: Int, radiusDp: Float = 0f, stroke: Int? = null, strokeDp: Float = 1f, ripple: Boolean = false): Drawable {
        val d = shape(bg, radiusDp, stroke, strokeDp)
        return if (ripple) pressable(d) else d
    }

    fun circleBg(bg: Int, sizeDp: Int, stroke: Int? = null, strokeDp: Float = 1f, rippleColor: Int? = 0x1F005541): Drawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(bg)
        if (stroke != null) d.setStroke(dp(strokeDp).coerceAtLeast(1), stroke)
        return if (rippleColor != null) pressable(d, rippleColor) else d
    }

    private fun inputBg(radiusDp: Float): Drawable {
        val focused = shape(WHITE, radiusDp, PRIMARY, 1.5f)
        val normal = shape(WHITE, radiusDp, LINE, 1f)
        val states = StateListDrawable()
        states.addState(intArrayOf(android.R.attr.state_focused), focused)
        states.addState(intArrayOf(), normal)
        return states
    }

    // ---------- layout params ----------
    fun lp(w: Int, h: Int, weight: Float = 0f, gravity: Int = -1, ml: Int = 0, mt: Int = 0, mr: Int = 0, mb: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        if (gravity != -1) p.gravity = gravity
        p.setMargins(dp(ml), dp(mt), dp(mr), dp(mb))
        return p
    }

    fun flp(w: Int, h: Int, gravity: Int = -1, ml: Int = 0, mt: Int = 0, mr: Int = 0, mb: Int = 0): FrameLayout.LayoutParams {
        val p = FrameLayout.LayoutParams(w, h)
        if (gravity != -1) p.gravity = gravity
        p.setMargins(dp(ml), dp(mt), dp(mr), dp(mb))
        return p
    }

    fun spacer(hDp: Int): View = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(hDp)) }

    // ---------- containers ----------
    fun column(bg: Int? = null, padH: Int = 0, padV: Int = 0, radiusDp: Float = 0f): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        if (bg != null) l.background = shape(bg, radiusDp)
        val h = dp(padH)
        val v = dp(padV)
        l.setPadding(h, v, h, v)
        return l
    }

    fun row(gravity: Int = Gravity.CENTER_VERTICAL, bg: Int? = null, padH: Int = 0, padV: Int = 0, radiusDp: Float = 0f): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = gravity
        if (bg != null) l.background = shape(bg, radiusDp)
        val h = dp(padH)
        val v = dp(padV)
        l.setPadding(h, v, h, v)
        return l
    }

    /** Vertical card filled with a two/three stop gradient. */
    fun gradientCard(
        colors: IntArray,
        radiusDp: Float = 22f,
        padH: Int = 18,
        padV: Int = 18,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR,
        ripple: Boolean = false,
    ): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        val d = GradientDrawable(orientation, colors)
        d.cornerRadius = dpf(radiusDp)
        l.background = if (ripple) pressable(d) else d
        l.setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
        l.clipToOutline = true
        return l
    }

    /** Mixes a colour toward white (amount = share of white, 0..1). */
    fun tintBg(color: Int, amount: Float = 0.86f): Int {
        val a = amount.coerceIn(0f, 1f)
        val r = (Color.red(color) * (1 - a) + 255 * a).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1 - a) + 255 * a).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1 - a) + 255 * a).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    /** Mixes a colour toward black by [factor] (0..1). */
    fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    /** Spannable helper: appends [boldText] in bold (optionally different colour) to [prefix]. */
    fun styled(prefix: String, boldText: String, sizeSp: Float, baseColor: Int, boldColor: Int = baseColor): android.text.SpannableString {
        val span = android.text.SpannableString(prefix + boldText)
        span.setSpan(android.text.style.StyleSpan(Typeface.BOLD), prefix.length, span.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(android.text.style.ForegroundColorSpan(boldColor), prefix.length, span.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(android.text.style.AbsoluteSizeSpan(dp(sizeSp), false), 0, span.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    fun card(radiusDp: Float = 20f, bg: Int = WHITE, padH: Int = 16, padV: Int = 16, stroke: Int? = null, elevationDp: Float = 0f): LinearLayout {
        val l = column(bg, padH, padV, radiusDp)
        if (stroke != null) l.background = shape(bg, radiusDp, stroke, 1f)
        if (elevationDp > 0f) l.elevation = dpf(elevationDp)
        return l
    }

    fun scroll(content: View, bottomPadDp: Int = 150, hPadDp: Int = 0, topPadDp: Int = 0): ScrollView {
        val s = ScrollView(ctx)
        s.isFillViewport = true
        s.clipToPadding = false
        s.overScrollMode = View.OVER_SCROLL_NEVER
        s.isVerticalScrollBarEnabled = false
        content.layoutParams = ViewGroup.LayoutParams(MATCH, WRAP)
        s.addView(content)
        s.setPadding(dp(hPadDp), dp(topPadDp), dp(hPadDp), dp(bottomPadDp))
        return s
    }

    fun rootScroll(minTopPadDp: Int = 20, bottomPadDp: Int = 150): Pair<ScrollView, LinearLayout> {
        val col = column()
        val scroll = ScrollView(ctx)
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col, ViewGroup.LayoutParams(MATCH, WRAP))
        scroll.setPadding(0, dp(minTopPadDp), 0, dp(bottomPadDp))
        return Pair(scroll, col)
    }

    // ---------- text ----------
    fun text(
        t: CharSequence,
        size: Float = 14f,
        color: Int = INK,
        weight: String = "regular",
        gravity: Int = Gravity.START,
        lineMult: Float = 1.15f,
        spacing: Float = 0f,
        maxLines: Int = Int.MAX_VALUE,
    ): TextView {
        val tv = TextView(ctx)
        tv.text = t
        tv.textSize = size
        tv.setTextColor(color)
        tv.typeface = font(weight)
        tv.includeFontPadding = false
        tv.gravity = gravity
        tv.setLineSpacing(0f, lineMult)
        if (spacing != 0f) tv.letterSpacing = spacing
        if (maxLines != Int.MAX_VALUE) {
            tv.maxLines = maxLines
            tv.ellipsize = android.text.TextUtils.TruncateAt.END
        }
        return tv
    }

    fun label(t: String, color: Int = PRIMARY, size: Float = 11f): TextView =
        text(t, size, color, "bold", spacing = 0.09f)

    /**
     * Lets a single-line TextView shrink (down to [minSp]) so long balances/amounts never clip on
     * narrow phones or with large system font scales. Width must be bounded (MATCH_PARENT, weight or
     * maxWidth) for auto-size to take effect.
     */
    fun autoSize(tv: TextView, minSp: Int, maxSp: Int): TextView {
        tv.setAutoSizeTextTypeUniformWithConfiguration(
            minSp.coerceAtLeast(6), maxSp.coerceAtLeast(minSp), 1, TypedValue.COMPLEX_UNIT_SP,
        )
        return tv
    }

    /**
     * Single-line trailing amount (right aligned in a row) that shrinks instead of clipping or
     * squeezing the title column out on narrow phones / large system font scales.
     */
    fun endAmount(t: String, size: Float, color: Int, minSp: Int = 9): TextView {
        val tv = autoSize(text(t, size, color, "bold", Gravity.END, maxLines = 1), minSp, size.toInt().coerceAtLeast(minSp))
        tv.maxWidth = dp((screenWidthDp() * 0.42f).toInt())
        return tv
    }

    /** Current window width in dp (density-independent pixels). */
    fun screenWidthDp(): Int = (ctx.resources.displayMetrics.widthPixels / density).toInt()

    fun sectionTitle(t: String, action: String? = null, onAction: (() -> Unit)? = null): LinearLayout {
        val r = row()
        r.add(text(t, 19f, INK, "bold"), 0, WRAP, 1f)
        if (action != null) {
            val a = text("$action ›", 13f, PRIMARY, "semi")
            a.setPadding(dp(8), dp(4), 0, dp(4))
            if (onAction != null) {
                a.isClickable = true
                a.setOnClickListener { onAction() }
            }
            r.add(a)
        }
        return r
    }

    // ---------- buttons ----------
    fun btn(
        t: String,
        bg: Int = PRIMARY,
        fg: Int = WHITE,
        radiusDp: Float = 14f,
        heightDp: Int = 50,
        size: Float = 14f,
        weight: String = "bold",
        border: Int? = null,
        padH: Int = 16,
        align: Int = Gravity.CENTER,
        rippleColor: Int? = null,
    ): TextView {
        val tv = text(t, size, fg, weight, align, maxLines = 2)
        tv.gravity = align or Gravity.CENTER_VERTICAL
        tv.minHeight = dp(heightDp)
        tv.setPadding(dp(padH), dp(10), dp(padH), dp(10))
        tv.isClickable = true
        tv.isFocusable = true
        tv.background = rect(bg, radiusDp, border, 1.2f, ripple = true).also {
            if (rippleColor != null && it is RippleDrawable) it.setColor(ColorStateList.valueOf(rippleColor))
        }
        return tv
    }

    fun btnPrimary(t: String, heightDp: Int = 50, onClick: () -> Unit = {}): TextView = btn(t, heightDp = heightDp).apply {
        setOnClickListener { onClick() }
    }

    fun btnSoft(t: String, heightDp: Int = 50, onClick: () -> Unit = {}): TextView = btn(t, SOFT, PRIMARY, heightDp = heightDp).apply {
        setOnClickListener { onClick() }
    }

    fun btnOutline(t: String, heightDp: Int = 50, fg: Int = INK, onClick: () -> Unit = {}): TextView =
        btn(t, WHITE, fg, heightDp = heightDp, border = LINE).apply { setOnClickListener { onClick() } }

    fun btnDanger(t: String, heightDp: Int = 50, onClick: () -> Unit = {}): TextView = btn(t, DANGER, WHITE, heightDp = heightDp).apply {
        setOnClickListener { onClick() }
    }

    fun btnAi(t: String, onClick: () -> Unit = {}): TextView =
        btn(t, AI_BTN, PRIMARY, heightDp = 46, size = 13f, weight = "semi", border = AI_BTN_BORDER).apply {
            setOnClickListener { onClick() }
            letterSpacing = 0f
        }

    // ---------- icons ----------
    fun icon(resId: Int, sizeDp: Int, tint: Int? = null): ImageView {
        val iv = ImageView(ctx)
        iv.setImageResource(resId)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        if (tint != null) iv.imageTintList = ColorStateList.valueOf(tint)
        iv.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        return iv
    }

    fun iconTile(resId: Int, bg: Int, tint: Int = PRIMARY, sizeDp: Int = 40, radiusDp: Float = 12f, iconDp: Int = 20): FrameLayout {
        val f = FrameLayout(ctx)
        f.background = shape(bg, radiusDp)
        val iv = icon(resId, iconDp, tint)
        f.addView(iv, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER))
        f.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        return f
    }

    fun circleButton(resId: Int, sizeDp: Int = 40, bg: Int = WHITE, tint: Int = INK, stroke: Int? = null, onClick: (() -> Unit)? = null): FrameLayout {
        val f = FrameLayout(ctx)
        f.background = circleBg(bg, sizeDp, stroke, 1.2f)
        if (stroke == null) f.elevation = dpf(1.5f)
        val iv = icon(resId, 20, tint)
        f.addView(iv, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        f.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        if (onClick != null) {
            f.isClickable = true
            f.setOnClickListener { onClick() }
        }
        return f
    }

    // ---------- inputs ----------
    inner class InputBox(val root: View, val edit: EditText) {
        val text: String get() = edit.text.toString().trim()
        fun setText(v: String) {
            edit.setText(v)
            edit.setSelection(edit.text.length)
        }
        fun setError(on: Boolean) {
            if (root === edit) edit.background = if (on) shape(WHITE, 14f, DANGER, 1.5f) else inputBg(14f)
        }
    }

    fun plainEdit(hint: String, value: String = "", numeric: Boolean = false, singleLine: Boolean = true, minHeightDp: Int = 50, onText: ((String) -> Unit)? = null): EditText {
        val e = EditText(ctx)
        e.hint = hint
        e.setText(value)
        e.textSize = 14f
        e.setTextColor(INK)
        e.setHintTextColor(MUTED)
        e.typeface = font("regular")
        e.includeFontPadding = false
        e.background = inputBg(14f)
        e.setPadding(dp(16), 0, dp(16), 0)
        e.gravity = Gravity.CENTER_VERTICAL
        e.isSingleLine = singleLine
        e.inputType = when {
            numeric -> InputType.TYPE_CLASS_NUMBER
            singleLine -> InputType.TYPE_CLASS_TEXT
            else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        if (singleLine) e.maxLines = 1
        // Must come after setSingleLine/inputType: those reset TextView's min-height mode to lines.
        e.minHeight = dp(minHeightDp)
        if (numeric) e.filters = arrayOf(InputFilter.LengthFilter(15))
        if (onText != null) {
            e.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { onText(s?.toString().orEmpty()) }
            })
        }
        return e
    }

    fun field(hint: String, value: String = "", numeric: Boolean = false, onText: ((String) -> Unit)? = null): InputBox {
        val e = plainEdit(hint, value, numeric, onText = onText)
        return InputBox(e, e)
    }

    /** White rounded amount box with a "Rp" prefix and a numeric EditText. */
    fun amountField(initial: String = "", big: Boolean = false, onText: ((String) -> Unit)? = null): InputBox {
        val row = row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f)
        row.background = inputBg(14f)
        row.minimumHeight = dp(if (big) 64 else 50)
        val prefix = text("Rp", if (big) 24f else 14f, if (big) INK else MUTED, if (big) "bold" else "regular")
        row.add(prefix, WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL, mr = if (big) 4 else 6)
        val e = EditText(ctx)
        e.hint = if (big) "0" else "0"
        if (initial.isNotEmpty()) e.setText(initial)
        e.textSize = if (big) 24f else 14f
        e.setTextColor(INK)
        e.setHintTextColor(if (big) MUTED else MUTED)
        e.typeface = font(if (big) "bold" else "regular")
        e.includeFontPadding = false
        e.background = null
        e.setPadding(0, 0, 0, 0)
        e.gravity = Gravity.CENTER_VERTICAL
        e.isSingleLine = true
        e.maxLines = 1
        e.inputType = InputType.TYPE_CLASS_NUMBER
        e.filters = arrayOf(InputFilter.LengthFilter(15))
        if (big) e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        if (onText != null) {
            e.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { onText(s?.toString().orEmpty()) }
            })
        }
        row.add(e, 0, WRAP, 1f, Gravity.CENTER_VERTICAL)
        return InputBox(row, e)
    }

    /**
     * Amount input whose digits are shown with Indonesian thousand separators ("Rp100.000").
     * Use [rawAmount] to read the numeric value.
     */
    fun groupedAmountField(initial: Long = 0L, onText: ((Long) -> Unit)? = null): InputBox {
        val row = row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f)
        row.background = inputBg(14f)
        row.minimumHeight = dp(50)
        val prefix = text("Rp", 14f, MUTED, "regular")
        row.add(prefix, WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL, mr = 4)
        val e = EditText(ctx)
        e.hint = "0"
        e.textSize = 14f
        e.setTextColor(INK)
        e.setHintTextColor(MUTED)
        e.typeface = font("regular")
        e.includeFontPadding = false
        e.background = null
        e.setPadding(0, 0, 0, 0)
        e.gravity = Gravity.CENTER_VERTICAL
        e.isSingleLine = true
        e.maxLines = 1
        e.inputType = InputType.TYPE_CLASS_NUMBER
        e.filters = arrayOf(InputFilter.LengthFilter(18))
        if (initial > 0L) e.setText(groupedDigits(initial))
        row.add(e, 0, WRAP, 1f, Gravity.CENTER_VERTICAL)
        var updating = false
        e.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                if (updating) return
                val digits = s?.toString().orEmpty().filter { it.isDigit() }.take(15)
                val value = digits.toLongOrNull() ?: 0L
                val formatted = if (value > 0L) groupedDigits(value) else ""
                if (formatted != s?.toString().orEmpty()) {
                    updating = true
                    e.setText(formatted)
                    e.setSelection(e.text.length)
                    updating = false
                }
                onText?.invoke(value)
            }
        })
        return InputBox(row, e)
    }

    fun rawAmount(box: InputBox): Long = box.text.filter { it.isDigit() }.toLongOrNull() ?: 0L

    private fun groupedDigits(value: Long): String =
        "%,d".format(value).replace(',', '.')

    fun fieldLabel(t: String, trailing: String? = null): LinearLayout {
        val r = row()
        r.add(text(t, 12f, INK, "semi"), 0, WRAP, 1f)
        if (trailing != null) r.add(text(trailing, 12f, MUTED, "regular"))
        return r
    }

    inner class PickerField(val root: LinearLayout) {
        val valueView: TextView = text("", 14f, MUTED, "regular", maxLines = 1)
        var options: List<Pair<String, String>> = emptyList()
        var selectedKey: String? = null
        var selectedLabel: String? = null
        var placeholder: String = ""
        var title: String = ""
        var onPick: ((String, String) -> Unit)? = null

        fun setOptions(opts: List<Pair<String, String>>, selectFirst: Boolean = true) {
            options = opts
            if (selectFirst && opts.isNotEmpty() && opts.none { it.first == selectedKey }) {
                selectedKey = opts.first().first
                selectedLabel = opts.first().second
                render()
            } else if (selectedKey != null) {
                val match = opts.firstOrNull { it.first == selectedKey }
                if (match != null) {
                    selectedLabel = match.second
                    render()
                }
            }
        }

        fun select(key: String?, label: String?) {
            selectedKey = key
            selectedLabel = label
            render()
        }

        fun setHint(text: String) {
            placeholder = text
            if (selectedKey == null) render()
        }

        private fun render() {
            val lbl = selectedLabel
            valueView.text = lbl ?: placeholder
            valueView.setTextColor(if (lbl != null) INK else MUTED)
        }

        fun showPicker() {
            if (options.isEmpty()) {
                toast("Belum ada pilihan tersedia")
                return
            }
            val sheet = bottomSheet(WHITE)
            val content = sheet.content
            content.setPadding(dp(20), 0, dp(20), dp(24))
            content.addView(text(title.ifBlank { placeholder }, 20f, INK, "bold"), LinearLayout.LayoutParams(MATCH, WRAP))
            content.addView(
                text("Pilih salah satu opsi.", 12.5f, MUTED),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(3); bottomMargin = dp(12) },
            )
            val listCol = column()
            val listScroll = ScrollView(ctx)
            listScroll.isVerticalScrollBarEnabled = false
            listScroll.overScrollMode = View.OVER_SCROLL_NEVER
            listScroll.addView(listCol, ViewGroup.LayoutParams(MATCH, WRAP))
            val rows = minOf(options.size, 5)
            content.addView(
                listScroll,
                LinearLayout.LayoutParams(MATCH, dp(54 * rows.coerceAtLeast(1) + 4)),
            )
            options.forEachIndexed { idx, option ->
                val selected = option.first == selectedKey
                val r = row(Gravity.CENTER_VERTICAL)
                r.minimumHeight = dp(50)
                r.setPadding(dp(14), dp(8), dp(12), dp(8))
                r.background = rect(if (selected) SOFT else WHITE, 13f, if (selected) SOFT_STRONG else null, 1f, ripple = true)
                r.addView(
                    text(option.second, 14f, if (selected) PRIMARY else INK, if (selected) "bold" else "semi", maxLines = 1),
                    lp(0, WRAP, 1f),
                )
                if (selected) {
                    r.addView(icon(R.drawable.ic_check, 18, PRIMARY), lp(dp(18), dp(18), ml = 8))
                }
                r.isClickable = true
                r.setOnClickListener {
                    select(option.first, option.second)
                    onPick?.invoke(option.first, option.second)
                    sheet.dismiss()
                }
                listCol.addView(r, LinearLayout.LayoutParams(MATCH, WRAP).apply {
                    bottomMargin = if (idx == options.lastIndex) 0 else dp(4)
                })
            }
            content.addView(
                btnOutline("Batal", 48, INK) { sheet.dismiss() },
                LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) },
            )
            sheet.show()
        }
    }

    fun picker(placeholder: String, title: String = "", onPick: ((String, String) -> Unit)? = null, initialKey: String? = null, initialLabel: String? = null): PickerField {
        val root = row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f)
        root.background = inputBg(14f)
        root.minimumHeight = dp(50)
        root.isClickable = true
        root.isFocusable = true
        val p = PickerField(root)
        p.placeholder = placeholder
        p.title = title
        p.onPick = onPick
        p.valueView.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        p.valueView.ellipsize = android.text.TextUtils.TruncateAt.END
        root.addView(p.valueView)
        val chev = icon(R.drawable.ic_chevron_down, 18, PRIMARY)
        root.addView(chev, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
        if (initialKey != null) {
            p.selectedKey = initialKey
            p.selectedLabel = initialLabel
        }
        p.setHint(placeholder)
        root.setOnClickListener { p.showPicker() }
        return p
    }

    /** One row of a [searchPicker] dropdown: [key] is the stored value, [label] is what the user sees. */
    data class SearchOption(
        val key: String,
        val label: String,
        val subtitle: String = "",
        val iconRes: Int? = null,
        val tint: Int? = null,
    )

    /**
     * Dropdown field with a searchable bottom sheet: tapping the field opens a list that the user
     * can filter by typing. Built for long catalogs such as banks and e-wallets.
     */
    inner class SearchPickerField(val root: LinearLayout) {
        val valueView: TextView = text("", 14f, MUTED, "regular", maxLines = 1)
        var options: List<SearchOption> = emptyList()
        var selectedKey: String? = null
        var selectedLabel: String? = null
        var placeholder: String = ""
        var title: String = ""
        var searchHint: String = "Cari…"
        var emptyText: String = "Tidak ada pilihan yang cocok."
        /** When true, a typed query with no exact match can still be picked as a custom value. */
        var allowCustom: Boolean = false
        var customLabel: (String) -> String = { "Gunakan \"$it\"" }
        var onPick: ((String, String) -> Unit)? = null
        /** Lets the host load [options] lazily when the sheet is opened before data arrives. */
        var onRequestOptions: (((List<SearchOption>) -> Unit) -> Unit)? = null

        fun updateOptions(opts: List<SearchOption>) {
            options = opts
            if (selectedKey != null) {
                val match = opts.firstOrNull { it.key == selectedKey }
                if (match != null) {
                    selectedLabel = match.label
                    render()
                }
            }
        }

        fun select(key: String?, label: String?) {
            selectedKey = key
            selectedLabel = label
            render()
        }

        fun setHint(text: String) {
            placeholder = text
            if (selectedLabel == null) render()
        }

        private fun render() {
            val lbl = selectedLabel
            valueView.text = lbl ?: placeholder
            valueView.setTextColor(if (lbl != null) INK else MUTED)
        }

        fun showPicker() {
            val sheet = bottomSheet()
            val content = sheet.content
            content.setPadding(dp(20), 0, dp(20), dp(18))
            content.addView(text(title.ifBlank { placeholder }, 20f, INK, "bold"), LinearLayout.LayoutParams(MATCH, WRAP))
            content.addView(text("Ketik untuk mencari, lalu pilih dari daftar.", 12.5f, MUTED), lp(MATCH, WRAP, mt = 3, mb = 12))

            // Search box (pinned above the results)
            val searchRow = row(Gravity.CENTER_VERTICAL, WHITE, 14, 0, 14f)
            searchRow.background = shape(WHITE, 14f, LINE, 1f)
            searchRow.minimumHeight = dp(50)
            searchRow.setPadding(dp(14), 0, dp(12), 0)
            searchRow.addView(icon(R.drawable.ic_search, 18, MUTED), lp(dp(18), dp(18), mr = 8))
            val search = EditText(ctx)
            search.hint = searchHint
            search.textSize = 14f
            search.setTextColor(INK)
            search.setHintTextColor(MUTED)
            search.typeface = font("regular")
            search.includeFontPadding = false
            search.background = null
            search.setPadding(0, 0, 0, 0)
            search.isSingleLine = true
            search.inputType = InputType.TYPE_CLASS_TEXT
            searchRow.addView(search, LinearLayout.LayoutParams(0, WRAP, 1f))
            content.addView(searchRow, LinearLayout.LayoutParams(MATCH, WRAP))

            // Results list (its own scroll area so the search box stays pinned)
            val listCol = column()
            val listScroll = ScrollView(ctx)
            listScroll.isVerticalScrollBarEnabled = false
            listScroll.overScrollMode = View.OVER_SCROLL_NEVER
            listScroll.addView(listCol, ViewGroup.LayoutParams(MATCH, WRAP))
            content.addView(listScroll, LinearLayout.LayoutParams(MATCH, dp(58)).apply { topMargin = dp(8) })

            fun choose(key: String, label: String) {
                select(key, label)
                onPick?.invoke(key, label)
                sheet.dismiss()
            }

            fun optionRow(
                label: String,
                subtitle: String,
                iconRes: Int?,
                tint: Int?,
                selected: Boolean,
                showCheck: Boolean,
                onClick: () -> Unit,
            ): LinearLayout {
                val r = row(Gravity.CENTER_VERTICAL)
                r.minimumHeight = dp(58)
                r.setPadding(dp(2), dp(8), dp(2), dp(8))
                r.isClickable = true
                val tintColor = tint ?: PRIMARY
                val tileBg = if (tint != null) tintBg(tintColor, 0.85f) else SOFT
                r.addView(iconTile(iconRes ?: R.drawable.ic_bank, tileBg, tintColor, 40, 12f, 20), lp(dp(40), dp(40), mr = 12))
                val c = column()
                c.addView(text(label, 14.5f, INK, "bold", maxLines = 1))
                if (subtitle.isNotBlank()) {
                    c.addView(text(subtitle, 11.5f, MUTED, maxLines = 1), lp(MATCH, WRAP, mt = 2))
                }
                r.addView(c, lp(0, WRAP, 1f))
                if (showCheck && selected) r.addView(icon(R.drawable.ic_check, 18, PRIMARY), lp(dp(18), dp(18), ml = 8))
                r.setOnClickListener { onClick() }
                return r
            }

            var loadingOptions = false
            fun renderList() {
                val q = search.text?.toString()?.trim().orEmpty()
                val tokens = q.lowercase().split(' ').filter { it.isNotBlank() }
                fun matches(o: SearchOption): Boolean {
                    if (tokens.isEmpty()) return true
                    val hay = (o.label + " " + o.key + " " + o.subtitle).lowercase()
                    return tokens.all { hay.contains(it) }
                }
                listCol.removeAllViews()
                var rows = 0
                val filtered = options.filter(::matches)
                filtered.forEach { o ->
                    listCol.addView(
                        optionRow(o.label, o.subtitle, o.iconRes, o.tint, selected = o.key == selectedKey, showCheck = true) {
                            choose(o.key, o.label)
                        },
                        LinearLayout.LayoutParams(MATCH, WRAP),
                    )
                    rows++
                }
                if (allowCustom && q.isNotEmpty() && filtered.none { it.label.equals(q, true) || it.key.equals(q, true) }) {
                    listCol.addView(
                        optionRow(
                            customLabel(q),
                            "Pakai \"$q\" sebagai nama penyedia",
                            R.drawable.ic_plus,
                            null,
                            selected = selectedKey.isNullOrBlank() && selectedLabel.equals(q, true),
                            showCheck = false,
                        ) { choose("", q) },
                        LinearLayout.LayoutParams(MATCH, WRAP),
                    )
                    rows++
                }
                if (rows == 0) {
                    val message = when {
                        loadingOptions -> "Memuat daftar…"
                        options.isEmpty() -> "Daftar belum tersedia. Ketik untuk memakai nama sendiri."
                        else -> emptyText
                    }
                    val tv = text(message, 13f, MUTED, gravity = Gravity.CENTER, lineMult = 1.3f)
                    tv.setPadding(dp(8), dp(26), dp(8), dp(26))
                    listCol.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
                    rows = 2
                }
                val wanted = dp(58 * minOf(rows, 5) + 4)
                val params = listScroll.layoutParams
                if (params.height != wanted) {
                    params.height = wanted
                    listScroll.layoutParams = params
                }
            }

            search.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    renderList()
                    sheet.scroll.scrollTo(0, 0)
                }
            })

            renderList()
            if (options.isEmpty() && onRequestOptions != null) {
                loadingOptions = true
                renderList()
                onRequestOptions?.invoke { loaded ->
                    loadingOptions = false
                    if (loaded.isNotEmpty()) options = loaded
                    if (selectedKey != null) {
                        options.firstOrNull { it.key == selectedKey }?.let {
                            selectedLabel = it.label
                            render()
                        }
                    }
                    renderList()
                }
            }

            sheet.dialog.window?.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE,
            )
            sheet.show()
            search.requestFocus()
        }
    }

    fun searchPicker(placeholder: String, title: String = "", onPick: ((String, String) -> Unit)? = null): SearchPickerField {
        val root = row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f)
        root.background = shape(WHITE, 14f, LINE, 1f)
        root.minimumHeight = dp(50)
        root.isClickable = true
        root.isFocusable = true
        val p = SearchPickerField(root)
        p.placeholder = placeholder
        p.title = title.ifBlank { placeholder }
        p.onPick = onPick
        p.valueView.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        p.valueView.ellipsize = android.text.TextUtils.TruncateAt.END
        root.addView(p.valueView)
        root.addView(icon(R.drawable.ic_chevron_down, 18, PRIMARY), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
        p.setHint(placeholder)
        root.setOnClickListener { p.showPicker() }
        return p
    }

    /** Date picker field showing the formatted date and opening a native date picker. */
    inner class DateField(val root: LinearLayout, private val title: String, initial: LocalDate = LocalDate.now(), private val onChange: ((LocalDate) -> Unit)? = null) {
        var date: LocalDate = initial
        val valueView: TextView = text("", 14f, INK, "regular")

        init {
            root.background = inputBg(14f)
            root.minimumHeight = dp(50)
            root.isClickable = true
            valueView.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            root.addView(valueView)
            root.addView(icon(R.drawable.ic_calendar, 18, PRIMARY), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
            render()
            root.setOnClickListener { showDatePicker(date) { picked -> date = picked; render(); onChange?.invoke(picked) } }
        }

        private fun render() {
            valueView.text = Ui.formatDate(date, "dd MMMM yyyy")
        }
    }

    /** Themed date picker bottom sheet: calendar grid + manual day/month/year inputs. */
    fun showDatePicker(initial: LocalDate = LocalDate.now(), onPicked: (LocalDate) -> Unit) {
        val sheet = bottomSheet()
        val content = sheet.content
        content.setPadding(dp(20), 0, dp(20), dp(20))
        content.addView(text("Pilih tanggal", 20f, INK, "bold"), LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(
            text("Ketuk kalender atau ketik tanggal secara manual.", 12.5f, MUTED),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(3); bottomMargin = dp(12) },
        )

        var selected = initial
        var shownMonth = YearMonth.from(initial)
        var syncingInputs = false
        val inputs = ArrayList<EditText>()
        val monthLabel = text("", 14f, INK, "bold", Gravity.CENTER)
        val gridHolder = column()
        val monthRow = row(Gravity.CENTER_VERTICAL)
        val prevBtn = circleButton(R.drawable.ic_arrow_left, 34, SOFT, INK)
        val nextBtn = FrameLayout(ctx).apply {
            background = circleBg(SOFT, 34)
            addView(icon(R.drawable.ic_arrow_left, 18, INK), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            rotation = 180f
        }
        monthRow.addView(prevBtn, lp(dp(34), dp(34)))
        monthRow.addView(monthLabel, lp(0, WRAP, 1f, mr = 4, ml = 4))
        monthRow.addView(nextBtn, lp(dp(34), dp(34)))
        content.addView(monthRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val weekRow = row(Gravity.CENTER)
        weekRow.setPadding(0, dp(8), 0, dp(4))
        listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").forEach { name ->
            val tv = text(name, 10.5f, MUTED, "semi", Gravity.CENTER)
            weekRow.addView(tv, lp(0, WRAP, 1f))
        }
        content.addView(weekRow, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(gridHolder, LinearLayout.LayoutParams(MATCH, WRAP))

        fun updateInputs() {
            syncingInputs = true
            inputs[0].setText("%02d".format(selected.dayOfMonth))
            inputs[1].setText("%02d".format(selected.monthValue))
            inputs[2].setText("%04d".format(selected.year))
            syncingInputs = false
        }

        fun renderCalendar() {
            monthLabel.text = "${Ui.MONTHS_FULL[shownMonth.monthValue - 1]} ${shownMonth.year}"
            gridHolder.removeAllViews()
            val first = shownMonth.atDay(1)
            val leading = first.dayOfWeek.value - 1 // Monday first
            val days = shownMonth.lengthOfMonth()
            val today = LocalDate.now()
            var day = 1 - leading
            while (day <= days) {
                val week = row(Gravity.CENTER)
                repeat(7) {
                    val cellDate = try {
                        if (day >= 1 && day <= days) shownMonth.atDay(day) else null
                    } catch (_: Exception) {
                        null
                    }
                    val cell = FrameLayout(ctx)
                    val label = text(
                        if (cellDate != null) cellDate.dayOfMonth.toString() else "",
                        13f,
                        if (cellDate == selected) WHITE else INK,
                        if (cellDate == selected || cellDate == today) "bold" else "regular",
                        Gravity.CENTER,
                    )
                    label.gravity = Gravity.CENTER
                    val bg = when {
                        cellDate == selected -> shape(PRIMARY, 12f)
                        cellDate == today -> shape(SOFT, 12f, PRIMARY, 1f)
                        else -> null
                    }
                    val circle = TextView(ctx).apply {
                        text = label.text
                        textSize = 13f
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        typeface = label.typeface
                        setTextColor(label.currentTextColor)
                        if (bg != null) background = bg
                    }
                    cell.addView(circle, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
                    if (cellDate != null) {
                        cell.isClickable = true
                        cell.setOnClickListener {
                            selected = cellDate
                            shownMonth = YearMonth.from(cellDate)
                            updateInputs()
                            renderCalendar()
                        }
                    }
                    week.addView(cell, lp(0, dp(38), 1f))
                    day++
                }
                gridHolder.addView(week, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        }

        // Manual entry stays available alongside the calendar.
        val inputRow = row(Gravity.TOP)
        inputRow.setPadding(0, dp(8), 0, 0)
        listOf(
            Triple("Hari", "%02d".format(initial.dayOfMonth), 2),
            Triple("Bulan", "%02d".format(initial.monthValue), 2),
            Triple("Tahun", "%04d".format(initial.year), 4),
        ).forEachIndexed { idx, (label, value, maxLen) ->
            val col = column()
            col.addView(text(label, 11.5f, INK, "semi"), LinearLayout.LayoutParams(MATCH, WRAP))
            val e = plainEdit("00", value, numeric = true, minHeightDp = 46)
            e.filters = arrayOf(InputFilter.LengthFilter(maxLen))
            e.gravity = Gravity.CENTER
            e.setPadding(dp(4), 0, dp(4), 0)
            e.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    if (syncingInputs) return
                    val d = inputs.getOrNull(0)?.text?.toString()?.trim()?.toIntOrNull()
                    val m = inputs.getOrNull(1)?.text?.toString()?.trim()?.toIntOrNull()
                    val y = inputs.getOrNull(2)?.text?.toString()?.trim()?.toIntOrNull()
                    if (d != null && m != null && y != null && y in 1900..2100 && m in 1..12) {
                        val parsed = try {
                            LocalDate.of(y, m, d)
                        } catch (_: Exception) {
                            null
                        }
                        if (parsed != null) {
                            selected = parsed
                            shownMonth = YearMonth.from(parsed)
                            renderCalendar()
                        }
                    }
                }
            })
            col.addView(e, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(5) })
            inputs.add(e)
            inputRow.addView(col, lp(0, WRAP, if (idx == 2) 1.35f else 1f, ml = if (idx == 0) 0 else 8))
        }
        content.addView(inputRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val quickRow = row(Gravity.CENTER_VERTICAL)
        quickRow.setPadding(0, dp(10), 0, 0)
        fun setDate(d: LocalDate) {
            selected = d
            shownMonth = YearMonth.from(d)
            updateInputs()
            renderCalendar()
        }
        listOf("Hari ini" to LocalDate.now(), "Besok" to LocalDate.now().plusDays(1)).forEach { (label, value) ->
            val quick = chip(label, false) { setDate(value) }
            quickRow.addView(quick, lp(WRAP, WRAP, mr = 8))
        }
        content.addView(quickRow, LinearLayout.LayoutParams(MATCH, WRAP))

        val hint = text("", 12f, RED, lineMult = 1.3f)
        content.addView(hint, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val save = btnPrimary("Simpan tanggal")
        val footer = column()
        footer.setPadding(dp(20), dp(8), dp(20), dp(16))
        footer.addView(save, LinearLayout.LayoutParams(MATCH, WRAP))
        sheet.setFooter(footer)

        prevBtn.setOnClickListener {
            shownMonth = shownMonth.minusMonths(1)
            renderCalendar()
        }
        nextBtn.setOnClickListener {
            shownMonth = shownMonth.plusMonths(1)
            renderCalendar()
        }
        save.setOnClickListener {
            val day = inputs[0].text.toString().trim().toIntOrNull()
            val month = inputs[1].text.toString().trim().toIntOrNull()
            val year = inputs[2].text.toString().trim().toIntOrNull()
            if (day == null || month == null || year == null || year !in 1900..2100 || month !in 1..12) {
                hint.text = "Isi hari, bulan (01–12), dan tahun (1900–2100) dengan benar."
                return@setOnClickListener
            }
            val picked = try {
                LocalDate.of(year, month, day)
            } catch (_: Exception) {
                null
            }
            if (picked == null) {
                hint.text = "Tanggal tersebut tidak ada di kalender."
                return@setOnClickListener
            }
            onPicked(picked)
            sheet.dismiss()
        }
        renderCalendar()
        sheet.show()
    }

    fun dateField(initial: LocalDate = LocalDate.now(), onChange: ((LocalDate) -> Unit)? = null): DateField =
        DateField(row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f), "", initial, onChange)

    /** Time picker field showing HH:mm:ss and opening a themed jam / menit / detik sheet. */
    inner class TimeField(val root: LinearLayout, initial: LocalTime = LocalTime.now(), private val onChange: ((LocalTime) -> Unit)? = null) {
        var time: LocalTime = initial.withNano(0)
        val valueView: TextView = text("", 14f, INK, "regular")
        private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

        init {
            root.background = inputBg(14f)
            root.minimumHeight = dp(50)
            root.isClickable = true
            root.isFocusable = true
            valueView.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            root.addView(valueView)
            root.addView(icon(R.drawable.ic_chevron_down, 18, PRIMARY), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
            render()
            root.setOnClickListener { openSheet() }
        }

        private fun render() {
            valueView.text = fmt.format(time)
        }

        private fun openSheet() {
            val sheet = bottomSheet()
            val content = sheet.content
            content.setPadding(dp(20), 0, dp(20), dp(16))
            content.addView(text("Pilih waktu", 20f, INK, "bold"), LinearLayout.LayoutParams(MATCH, WRAP))
            content.addView(
                text("Putar jam atau ketik jam, menit, dan detik.", 12.5f, MUTED),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(3); bottomMargin = dp(10) },
            )

            var hour = time.hour
            var minute = time.minute
            var second = time.second
            var modeHour = true
            var syncing = false

            val dial = ClockDialView(ctx)
            val hourTab = text("", 13f, INK, "bold", Gravity.CENTER)
            val minuteTab = text("", 13f, INK, "bold", Gravity.CENTER)
            val tabRow = row(Gravity.CENTER_VERTICAL)
            tabRow.addView(hourTab, lp(0, dp(40), 1f, mr = 5))
            tabRow.addView(minuteTab, lp(0, dp(40), 1f, ml = 5))
            content.addView(tabRow, LinearLayout.LayoutParams(MATCH, WRAP))

            val dialHolder = FrameLayout(ctx)
            dialHolder.addView(dial, FrameLayout.LayoutParams(dp(196), dp(196), Gravity.CENTER))
            content.addView(dialHolder, LinearLayout.LayoutParams(MATCH, WRAP).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            })

            val inputRow = row(Gravity.TOP)
            val inputs = ArrayList<EditText>()
            listOf("Jam" to hour, "Menit" to minute, "Detik" to second).forEachIndexed { idx, (label, value) ->
                val col = column()
                col.addView(text(label, 11.5f, INK, "semi"), LinearLayout.LayoutParams(MATCH, WRAP))
                val e = plainEdit("00", "%02d".format(value), numeric = true, minHeightDp = 46)
                e.filters = arrayOf(InputFilter.LengthFilter(2))
                e.gravity = Gravity.CENTER
                e.setPadding(dp(4), 0, dp(4), 0)
                col.addView(e, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(5) })
                inputs.add(e)
                inputRow.addView(col, lp(0, WRAP, 1f, ml = if (idx == 0) 0 else 8))
            }
            content.addView(inputRow, LinearLayout.LayoutParams(MATCH, WRAP))

            fun syncInputs() {
                syncing = true
                inputs[0].setText("%02d".format(hour))
                inputs[1].setText("%02d".format(minute))
                inputs[2].setText("%02d".format(second))
                syncing = false
            }

            fun renderDial() {
                hourTab.text = "Jam %02d".format(hour)
                minuteTab.text = "Menit %02d".format(minute)
                val hourSel = modeHour
                hourTab.background = rect(if (hourSel) PRIMARY else SOFT, 12f, if (hourSel) null else LINE, 1f, ripple = true)
                hourTab.setTextColor(if (hourSel) WHITE else INK)
                minuteTab.background = rect(if (!hourSel) PRIMARY else SOFT, 12f, if (!hourSel) null else LINE, 1f, ripple = true)
                minuteTab.setTextColor(if (!hourSel) WHITE else INK)
                dial.modeHour = modeHour
                dial.hour = hour
                dial.minute = minute
                dial.invalidate()
            }

            inputs.forEachIndexed { idx, e ->
                e.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        if (syncing) return
                        val v = s?.toString()?.trim()?.toIntOrNull() ?: return
                        when (idx) {
                            0 -> if (v in 0..23) { hour = v; renderDial() }
                            1 -> if (v in 0..59) { minute = v; renderDial() }
                            2 -> if (v in 0..59) { second = v }
                        }
                    }
                })
            }

            hourTab.setOnClickListener {
                modeHour = true
                renderDial()
            }
            minuteTab.setOnClickListener {
                modeHour = false
                renderDial()
            }
            dial.onPickHour = { picked ->
                hour = picked
                syncInputs()
                modeHour = false
                renderDial()
            }
            dial.onPickMinute = { picked ->
                minute = picked
                syncInputs()
                renderDial()
            }

            val hint = text("", 12f, RED, lineMult = 1.3f)
            content.addView(hint, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })

            val save = btnPrimary("Simpan waktu")
            val footer = column()
            footer.setPadding(dp(20), dp(8), dp(20), dp(16))
            footer.addView(save, LinearLayout.LayoutParams(MATCH, WRAP))
            sheet.setFooter(footer)
            save.setOnClickListener {
                val h = inputs[0].text.toString().trim().toIntOrNull()
                val m = inputs[1].text.toString().trim().toIntOrNull()
                val sec = inputs[2].text.toString().trim().toIntOrNull()
                if (h == null || h !in 0..23 || m == null || m !in 0..59 || sec == null || sec !in 0..59) {
                    hint.text = "Jam 00–23, menit 00–59, detik 00–59."
                    return@setOnClickListener
                }
                time = LocalTime.of(h, m, sec)
                render()
                onChange?.invoke(time)
                sheet.dismiss()
            }
            renderDial()
            sheet.show()
        }
    }

    fun timeField(initial: LocalTime = LocalTime.now(), onChange: ((LocalTime) -> Unit)? = null): TimeField =
        TimeField(row(Gravity.CENTER_VERTICAL, WHITE, 16, 0, 14f), initial, onChange)

    // ---------- chips / toggles ----------
    fun chip(t: String, selected: Boolean, dark: Boolean = true, onClick: (() -> Unit)? = null): TextView {
        val bg: Int
        val fg: Int
        val stroke: Int?
        if (selected) {
            if (dark) {
                bg = PRIMARY; fg = WHITE; stroke = null
            } else {
                bg = SOFT_STRONG; fg = INK; stroke = null
            }
        } else {
            bg = WHITE; fg = INK; stroke = LINE
        }
        val tv = text(t, 12.5f, fg, "semi", Gravity.CENTER, maxLines = 1)
        tv.gravity = Gravity.CENTER
        tv.minHeight = dp(36)
        tv.setPadding(dp(14), dp(7), dp(14), dp(7))
        tv.background = rect(bg, 12f, stroke, 1f, ripple = true)
        if (onClick != null) {
            tv.isClickable = true
            tv.setOnClickListener { onClick() }
        }
        return tv
    }

    fun progress(value: Float, color: Int = PRIMARY, track: Int = PROGRESS_TRACK): ProgressView =
        ProgressView(ctx).apply {
            progress = value
            fillColor = color
            trackColor = track
        }

    fun toggle(checked: Boolean, onChange: (Boolean) -> Unit): ToggleView =
        ToggleView(ctx).apply {
            isChecked = checked
            onChanged = onChange
        }

    fun segmentChip(t: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tv = autoSize(text(t, 13f, if (selected) INK else MUTED, "semi", Gravity.CENTER, maxLines = 1), 7, 13)
        tv.gravity = Gravity.CENTER
        tv.minHeight = dp(44)
        tv.background = rect(if (selected) SOFT_STRONG else WHITE, 13f, if (selected) null else LINE, 1f, ripple = true)
        tv.isClickable = true
        tv.setOnClickListener { onClick() }
        return tv
    }

    // ---------- dialogs ----------
    /** Themed information sheet matching ConfirmSheet's visual language. */
    fun alert(title: String, message: String, positive: String = "Tutup", onPositive: (() -> Unit)? = null) {
        val sheet = bottomSheet(WHITE)
        val content = sheet.content
        content.setPadding(dp(22), 0, dp(22), dp(26))
        val iconWrap = FrameLayout(ctx)
        val circle = View(ctx)
        circle.background = circleBg(SOFT, 68, rippleColor = null)
        iconWrap.addView(circle, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        iconWrap.addView(icon(R.drawable.ic_info, 28, PRIMARY), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        content.addView(iconWrap, lp(MATCH, dp(68), mt = 8))
        content.addView(text(title, 21f, INK, "bold", Gravity.CENTER), lp(MATCH, WRAP, mt = 16))
        content.addView(
            text(message, 13.5f, MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
            lp(MATCH, WRAP, mt = 8),
        )
        val primary = btnPrimary(positive, 50) {
            sheet.dismiss()
            onPositive?.invoke()
        }
        content.addView(primary, lp(MATCH, WRAP, mt = 20))
        sheet.show()
    }

    /** Themed confirmation sheet with a clear primary action and outline "Batal". */
    fun confirm(title: String, message: String, positive: String, negative: String = "Batal", onYes: () -> Unit) {
        val sheet = bottomSheet(WHITE)
        val content = sheet.content
        content.setPadding(dp(22), 0, dp(22), dp(26))
        val danger = positive.contains("hapus", ignoreCase = true) ||
            positive.contains("abaikan", ignoreCase = true) ||
            positive.contains("keluar", ignoreCase = true) ||
            positive.contains("putus", ignoreCase = true) ||
            positive.contains("nonaktif", ignoreCase = true)
        val iconWrap = FrameLayout(ctx)
        val circle = View(ctx)
        circle.background = circleBg(if (danger) TILE_RED else WARN_SOFT, 68, rippleColor = null)
        iconWrap.addView(circle, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        iconWrap.addView(
            icon(if (danger) R.drawable.ic_alert else R.drawable.ic_info, 28, if (danger) RED else WARN_DARK),
            FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER),
        )
        content.addView(iconWrap, lp(MATCH, dp(68), mt = 8))
        content.addView(text(title, 21f, INK, "bold", Gravity.CENTER), lp(MATCH, WRAP, mt = 16))
        content.addView(
            text(message, 13.5f, MUTED, gravity = Gravity.CENTER, lineMult = 1.4f),
            lp(MATCH, WRAP, mt = 8),
        )
        val primary = if (danger) btnDanger(positive, 50) else btnPrimary(positive, 50)
        primary.setOnClickListener {
            sheet.dismiss()
            onYes()
        }
        content.addView(primary, lp(MATCH, WRAP, mt = 20))
        val cancel = btnOutline(negative, 48, INK) { sheet.dismiss() }
        content.addView(cancel, lp(MATCH, WRAP, mt = 10))
        sheet.show()
    }

    fun toast(message: String) {
        Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
    }

    inner class Sheet(
        val dialog: SheetDialog,
        val content: LinearLayout,
        val scroll: ScrollView,
        internal val panel: LinearLayout,
        internal val handleRow: LinearLayout,
        internal val footer: LinearLayout,
    ) {
        private var closing = false
        private var openAnim: ValueAnimator? = null
        private var closeAnim: ValueAnimator? = null
        private var dimAnim: ValueAnimator? = null
        private var maxPanelFraction: Float = 0.5f
        private var footerHeightPx: Int = 0

        init {
            setupHandleDrag()
            handleRow.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateScrollReserve() }
        }

        internal fun configureMaxHeight(fraction: Float) {
            maxPanelFraction = fraction.coerceIn(0.25f, 0.95f)
            (scroll as? BoundedScrollView)?.maxHeightFraction = maxPanelFraction
            updateScrollReserve()
        }

        private fun updateScrollReserve() {
            val bounded = scroll as? BoundedScrollView ?: return
            val screenH = ctx.resources.displayMetrics.heightPixels
            val panelCap = (screenH * maxPanelFraction).toInt()
            val handleContentH = if (handleRow.height > 0) handleRow.height else dp(24)
            val handleH = dp(8) + handleContentH
            val footerH = if (footer.visibility == View.VISIBLE) footerHeightPx else 0
            bounded.heightCapPx = panelCap
            bounded.reservedHeightPx = (handleH + footerH).coerceAtLeast(0)
            scroll.requestLayout()
        }

        /**
         * Pins [view] below the scrolling content so primary actions such as "Simpan" stay
         * visible even when the sheet is capped to half of the screen and the form scrolls.
         */
        fun setFooter(view: View) {
            footer.removeAllViews()
            footer.addView(view, LinearLayout.LayoutParams(MATCH, WRAP))
            footer.visibility = View.VISIBLE
            val widthSpec = View.MeasureSpec.makeMeasureSpec(
                ctx.resources.displayMetrics.widthPixels,
                View.MeasureSpec.AT_MOST,
            )
            view.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            footerHeightPx = view.measuredHeight
            footer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val h = footer.height
                if (h > 0 && h != footerHeightPx) {
                    footerHeightPx = h
                    updateScrollReserve()
                }
            }
            updateScrollReserve()
        }

        /** Shows the dialog and slides the sheet up from the bottom with a fading dim. */
        fun show() {
            if (dialog.isShowing) return
            closing = false
            panel.translationY = 0f
            dialog.onCancelRequested = { animateClose() }
            val window = dialog.window
            window?.setDimAmount(0f)
            dialog.show()
            window?.setLayout(MATCH, WRAP)
            panel.requestApplyInsets()
            panel.post {
                if (!dialog.isShowing || closing) return@post
                val h = panel.height.coerceAtLeast(1).toFloat()
                panel.translationY = h
                openAnim?.cancel()
                openAnim = ValueAnimator.ofFloat(h, 0f).apply {
                    duration = SHEET_SLIDE_IN_MS
                    interpolator = DecelerateInterpolator(1.6f)
                    addUpdateListener { panel.translationY = it.animatedValue as Float }
                    start()
                }
                animateDim(window, 0f, SHEET_DIM_AMOUNT, SHEET_SLIDE_IN_MS)
            }
        }

        /** Slides the sheet down, then dismisses the dialog (outside tap and Back use this too). */
        fun dismiss() {
            animateClose()
        }

        private fun animateClose() {
            if (closing || !dialog.isShowing) return
            closing = true
            openAnim?.cancel()
            closeAnim?.cancel()
            val window = dialog.window
            val target = panel.height.toFloat().takeIf { it > 0f } ?: (window?.decorView?.height?.toFloat() ?: 0f)
            if (target <= 0f) {
                finishClose()
                return
            }
            val start = panel.translationY.coerceIn(0f, target)
            closeAnim = ValueAnimator.ofFloat(start, target).apply {
                duration = if (start > target * 0.35f) 130L else SHEET_SLIDE_OUT_MS
                interpolator = AccelerateInterpolator(1.4f)
                addUpdateListener { panel.translationY = it.animatedValue as Float }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (closing) finishClose()
                    }
                })
                start()
            }
            animateDim(window, currentDim(), 0f, 170L)
        }

        private fun finishClose() {
            closing = false
            closeAnim?.cancel()
            dimAnim?.cancel()
            panel.translationY = 0f
            dialog.onCancelRequested = null
            if (dialog.isShowing) dialog.dismiss()
        }

        private fun currentDim(): Float = dialog.window?.attributes?.dimAmount ?: SHEET_DIM_AMOUNT

        private fun setDim(value: Float) {
            val window = dialog.window ?: return
            val lp = window.attributes
            lp.dimAmount = value
            window.attributes = lp
        }

        private fun animateDim(window: Window?, from: Float, to: Float, duration: Long) {
            if (window == null) return
            dimAnim?.cancel()
            dimAnim = ValueAnimator.ofFloat(from, to).apply {
                this.duration = duration
                addUpdateListener { va ->
                    val lp = window.attributes
                    lp.dimAmount = va.animatedValue as Float
                    window.attributes = lp
                }
                start()
            }
        }

        /** Dragging the top handle down moves the sheet; releasing past the threshold closes it. */
        private fun setupHandleDrag() {
            val slop = ViewConfiguration.get(ctx).scaledTouchSlop
            var startY = 0f
            var dragging = false
            val listener = View.OnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (closing) return@OnTouchListener true
                        startY = ev.rawY
                        dragging = true
                        openAnim?.cancel()
                        closeAnim?.cancel()
                        dimAnim?.cancel()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragging) return@OnTouchListener false
                        val dy = ev.rawY - startY
                        val offset = dy.coerceAtLeast(0f)
                        panel.translationY = offset
                        val h = panel.height.coerceAtLeast(1).toFloat()
                        val frac = 1f - (offset / h).coerceIn(0f, 1f)
                        setDim(SHEET_DIM_AMOUNT * (0.35f + 0.65f * frac))
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!dragging) return@OnTouchListener false
                        dragging = false
                        val h = panel.height.coerceAtLeast(1).toFloat()
                        if (panel.translationY > h * 0.22f || panel.translationY > dp(96)) {
                            animateClose()
                        } else {
                            val from = panel.translationY
                            openAnim?.cancel()
                            openAnim = ValueAnimator.ofFloat(from, 0f).apply {
                                duration = 170L
                                interpolator = DecelerateInterpolator(1.6f)
                                addUpdateListener { panel.translationY = it.animatedValue as Float }
                                start()
                            }
                            animateDim(dialog.window, currentDim(), SHEET_DIM_AMOUNT, 170L)
                        }
                        true
                    }
                    else -> false
                }
            }
            handleRow.setOnTouchListener(listener)
            handleRow.isClickable = true
        }

    }

    fun bottomSheet(
        bg: Int = BG,
        onDismiss: (() -> Unit)? = null,
        maxHeightFraction: Float = 0.5f,
    ): Sheet {
        val dialog = SheetDialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(ctx)
        val col = column(bg, 0, 0, 0f)
        col.background = topRounded(bg, 28f)
        col.setPadding(0, dp(8), 0, 0)
        val handleRow = row(Gravity.CENTER)
        handleRow.minimumHeight = dp(24)
        val handle = View(ctx)
        handle.background = shape(0xFFCBD8D0.toInt(), 3f)
        handleRow.addView(handle, LinearLayout.LayoutParams(dp(40), dp(4)))
        col.addView(handleRow, LinearLayout.LayoutParams(MATCH, WRAP))
        val content = column()
        val scroll = BoundedScrollView(ctx)
        scroll.isFillViewport = false
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.maxHeightFraction = maxHeightFraction
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        col.addView(scroll, LinearLayout.LayoutParams(MATCH, WRAP))
        val footer = column()
        footer.visibility = View.GONE
        col.addView(footer, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            // Keep the gesture bar area transparent behind bottom sheets too.
            navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
            }
            WindowCompat.setDecorFitsSystemWindows(this, false)
        }
        // Sit above the keyboard / gesture bar while keeping the sheet background extended behind
        // the transparent system bar (the inset becomes scroll padding, not a transparent gap).
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(bars.bottom, ime.bottom)
            if (footer.visibility == View.VISIBLE) {
                scroll.setPadding(bars.left, 0, bars.right, 0)
                footer.setPadding(bars.left, 0, bars.right, bottomInset)
            } else {
                scroll.setPadding(bars.left, 0, bars.right, bottomInset)
            }
            insets
        }
        if (onDismiss != null) dialog.setOnDismissListener { onDismiss() }
        return Sheet(dialog, content, scroll, col, handleRow, footer).also {
            it.configureMaxHeight(maxHeightFraction)
        }
    }

    // ---------- skeleton loaders ----------
    fun skeletonBlock(widthDp: Int? = null, heightDp: Int = 12, radiusDp: Float = 8f, alpha: Float = 1f): View {
        val v = View(ctx)
        v.background = shape(0xFFE6EDE7.toInt(), radiusDp)
        v.alpha = alpha
        val w = if (widthDp == null) MATCH else dp(widthDp)
        v.layoutParams = LinearLayout.LayoutParams(w, dp(heightDp))
        v.startSkeletonPulse()
        return v
    }

    private fun View.startSkeletonPulse() {
        animate().alpha(0.45f).setDuration(750L).setStartDelay((Math.random() * 250).toLong())
            .withEndAction {
                animate().alpha(1f).setDuration(750L).withEndAction { startSkeletonPulse() }.start()
            }.start()
    }

    fun skeletonCard(lines: Int = 2): LinearLayout {
        val card = card(20f, WHITE, 14, 14, LINE)
        val row = row()
        row.addView(skeletonBlock(44, 44, 14f), lp(dp(44), dp(44), mr = 12))
        val c = column()
        c.addView(skeletonBlock(null, 13, 6f))
        repeat(lines) { idx ->
            c.addView(skeletonBlock(if (idx % 2 == 0) 110 else 70, 10, 5f), lp(WRAP, WRAP, mt = 8))
        }
        row.addView(c, lp(0, WRAP, 1f))
        card.addView(row, MATCH, WRAP)
        return card
    }

    /** Skeleton page with a title strip, a hero card and a few list rows. */
    fun skeletonPage(): LinearLayout {
        val col = column()
        col.setPadding(dp(2), dp(8), dp(2), dp(8))
        col.addView(skeletonBlock(150, 22, 9f))
        col.addView(skeletonBlock(210, 12, 6f), lp(MATCH, WRAP, mt = 10))
        val hero = card(22f, SOFT, 16, 16)
        hero.addView(skeletonBlock(120, 12, 6f))
        hero.addView(skeletonBlock(190, 30, 10f), lp(MATCH, WRAP, mt = 14))
        hero.addView(skeletonBlock(null, 8, 4f), lp(MATCH, WRAP, mt = 16))
        col.addView(hero, lp(MATCH, WRAP, mt = 18))
        col.addView(skeletonBlock(110, 12, 6f), lp(WRAP, WRAP, mt = 20, mb = 8))
        repeat(3) {
            col.addView(skeletonCard(if (it == 0) 2 else 1), lp(MATCH, WRAP, mt = 10))
        }
        return col
    }

}

/**
 * ScrollView that never grows taller than [maxHeightFraction] of the screen even when its parent
 * hands it an unbounded height spec (e.g. a WRAP_CONTENT bottom-sheet dialog). Without this, tall
 * sheet content on short phones or large font scales overflows the window and the bottom actions
 * become unreachable.
 */
class BoundedScrollView(context: Context) : ScrollView(context) {
    var maxHeightFraction: Float = 0.5f
    /** Hard cap for the whole sheet panel, when set; [reservedHeightPx] is subtracted from it. */
    var heightCapPx: Int? = null
    var reservedHeightPx: Int = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val baseCap = heightCapPx ?: (resources.displayMetrics.heightPixels * maxHeightFraction).toInt()
        val cap = (baseCap - reservedHeightPx).coerceAtLeast((140 * resources.displayMetrics.density).toInt())
        val spec = if (mode == MeasureSpec.UNSPECIFIED || size > cap) {
            MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST)
        } else {
            heightMeasureSpec
        }
        super.onMeasure(widthMeasureSpec, spec)
    }
}

/** 24-hour clock dial used by [Kit.TimeField] (outer 00–11, inner 12–23; minute ring 00–55). */
class ClockDialView(context: Context) : View(context) {
    var modeHour: Boolean = true
    var hour: Int = 0
    var minute: Int = 0
    var onPickHour: ((Int) -> Unit)? = null
    var onPickMinute: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val primary = Color.parseColor("#005541")
    private val ink = Color.parseColor("#132C24")
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F7F9F2")
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#E1E9DE")
        strokeWidth = 1.5f * density
    }
    private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = primary
        alpha = 140
        strokeWidth = 2f * density
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = primary
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = ink
        textSize = 13f * sp
    }
    private val selectedNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        textSize = 13f * sp
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = primary
    }

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val size = when {
            w > 0 && h > 0 -> minOf(w, h)
            w > 0 -> w
            h > 0 -> h
            else -> (196 * density).toInt()
        }
        setMeasuredDimension(size, size)
    }

    private fun drawNumber(canvas: Canvas, label: String, x: Float, y: Float, selected: Boolean, highlightR: Float) {
        if (selected) canvas.drawCircle(x, y, highlightR, selectedPaint)
        val paint = if (selected) selectedNumberPaint else numberPaint
        val baseline = y - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(label, x, baseline, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) / 2f - 2f * density
        canvas.drawCircle(cx, cy, radius, facePaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        val outerR = radius * 0.78f
        val innerR = radius * 0.49f
        val highlightR = radius * 0.125f

        if (modeHour) {
            val selectedHour = hour.coerceIn(0, 23)
            val innerSelected = selectedHour >= 12
            val idx = selectedHour % 12
            val targetR = if (innerSelected) innerR else outerR
            val rad = Math.toRadians((idx * 30).toDouble())
            val tx = cx + targetR * kotlin.math.sin(rad).toFloat()
            val ty = cy - targetR * kotlin.math.cos(rad).toFloat()
            canvas.drawLine(cx, cy, tx, ty, handPaint)

            for (i in 0 until 12) {
                val a = Math.toRadians((i * 30).toDouble())
                val ox = cx + outerR * kotlin.math.sin(a).toFloat()
                val oy = cy - outerR * kotlin.math.cos(a).toFloat()
                drawNumber(canvas, i.toString().padStart(2, '0'), ox, oy, selectedHour == i, highlightR)
                val ix = cx + innerR * kotlin.math.sin(a).toFloat()
                val iy = cy - innerR * kotlin.math.cos(a).toFloat()
                drawNumber(canvas, (12 + i).toString(), ix, iy, selectedHour == 12 + i, highlightR)
            }
        } else {
            val idx = ((minute.coerceIn(0, 59) + 2) / 5) % 12
            val nearest = idx * 5
            val rad = Math.toRadians((idx * 30).toDouble())
            val tx = cx + outerR * kotlin.math.sin(rad).toFloat()
            val ty = cy - outerR * kotlin.math.cos(rad).toFloat()
            canvas.drawLine(cx, cy, tx, ty, handPaint)
            for (i in 0 until 12) {
                val a = Math.toRadians((i * 30).toDouble())
                val x = cx + outerR * kotlin.math.sin(a).toFloat()
                val y = cy - outerR * kotlin.math.cos(a).toFloat()
                val value = i * 5
                drawNumber(canvas, value.toString().padStart(2, '0'), x, y, nearest == value, highlightR)
            }
        }
        canvas.drawCircle(cx, cy, 4f * density, centerPaint)
    }

    private var touching = false
    private var touchHourMode = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                touchHourMode = modeHour
                handleTouch(event.x, event.y, touchHourMode)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (touching) handleTouch(event.x, event.y, touchHourMode)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                return true
            }
            else -> return super.onTouchEvent(event)
        }
    }

    private fun handleTouch(x: Float, y: Float, hourMode: Boolean) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) / 2f
        val dx = x - cx
        val dy = y - cy
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        if (dist > radius * 1.05f || dist < radius * 0.08f) return
        var angle = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dy.toDouble()))
        if (angle < 0) angle += 360.0
        val idx = (Math.round(angle / 30.0).toInt()) % 12
        if (hourMode) {
            val inner = dist < radius * 0.64f
            val picked = if (inner) 12 + idx else idx
            onPickHour?.invoke(picked)
        } else {
            onPickMinute?.invoke(idx * 5)
        }
    }
}

/** iOS-style switch drawn by hand (track pill + white thumb). */
class ToggleView(context: Context) : View(context) {
    var isChecked: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    var onChanged: ((Boolean) -> Unit)? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val onColor = Color.parseColor("#005541")
    private val offColor = Color.parseColor("#C9D5CD")
    private val density = resources.displayMetrics.density

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            isChecked = !isChecked
            onChanged?.invoke(isChecked)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((48 * density).toInt(), (28 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        trackPaint.color = if (isChecked) onColor else offColor
        canvas.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, trackPaint)
        val r = h / 2 - 3 * density
        val cx = if (isChecked) w - h / 2 else h / 2
        canvas.drawCircle(cx, h / 2, r, thumbPaint)
    }
}

/** Rounded linear progress bar. */
class ProgressView(context: Context) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 100f)
            invalidate()
        }
    var fillColor: Int = Color.parseColor("#005541")
    var trackColor: Int = Color.parseColor("#E3EDE4")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (6 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val r = h / 2
        paint.color = trackColor
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), h), r, r, paint)
        val fw = width * (progress / 100f)
        if (fw > 0f) {
            paint.color = fillColor
            val drawW = fw.coerceAtLeast(h)
            canvas.drawRoundRect(RectF(0f, 0f, drawW.coerceAtMost(width.toFloat()), h), r, r, paint)
        }
    }
}

/** Circular progress ring used on the savings goal detail hero. */
class RingProgressView(context: Context) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 100f)
            invalidate()
        }
    var ringColor: Int = Color.parseColor("#D9F7A0")
    var trackColor: Int = Color.parseColor("#1F4A3E")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val density = resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((84 * density).toInt(), (84 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val stroke = 9 * density
        paint.strokeWidth = stroke
        val inset = stroke / 2 + 2 * density
        val oval = RectF(inset, inset, width - inset, height - inset)
        paint.color = trackColor
        canvas.drawArc(oval, -90f, 360f, false, paint)
        paint.color = ringColor
        canvas.drawArc(oval, -90f, 360f * (progress / 100f), false, paint)
    }
}

/** Simple line/area sparkline chart; points are values in any numeric range. */
class SparklineView(context: Context) : View(context) {
    var values: List<Float> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    var lineColor: Int = Color.parseColor("#D9F7A0")
    var fillArea: Boolean = false
    var showDots: Boolean = false
    var strokeDp: Float = 2f
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val density = resources.displayMetrics.density
    private val path = Path()
    private val fillPath = Path()

    override fun onDraw(canvas: Canvas) {
        val vals = values
        if (vals.size < 2) return
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = strokeDp * density
        val minV = vals.minOrNull() ?: 0f
        val maxV = vals.maxOrNull() ?: 1f
        val range = (maxV - minV).takeIf { it > 0f } ?: 1f
        val stepX = w / (vals.size - 1)
        path.reset()
        fillPath.reset()
        for ((i, v) in vals.withIndex()) {
            val x = i * stepX
            val y = h - pad - ((v - minV) / range) * (h - pad * 2)
            if (i == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        if (fillArea) {
            fillPath.lineTo(w, h)
            fillPath.close()
            fillPaint.shader = LinearGradient(0f, 0f, 0f, h, (lineColor and 0x00FFFFFF) or 0x66000000, (lineColor and 0x00FFFFFF) or 0x05000000, Shader.TileMode.CLAMP)
            canvas.drawPath(fillPath, fillPaint)
        }
        linePaint.color = lineColor
        linePaint.strokeWidth = strokeDp * density
        canvas.drawPath(path, linePaint)
        if (showDots) {
            dotPaint.color = lineColor
            for ((i, v) in vals.withIndex()) {
                val x = i * stepX
                val y = h - pad - ((v - minV) / range) * (h - pad * 2)
                canvas.drawCircle(x, y, 2.5f * density, dotPaint)
            }
        }
    }
}

/** Draws rounded cards with faint concentric rings (wallet / hero card decoration). */
class RingDecorView(context: Context) : View(context) {
    var ringColor: Int = 0x1FFFFFFF
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * resources.displayMetrics.density }
    override fun onDraw(canvas: Canvas) {
        paint.color = ringColor
        val cx = width * 0.92f
        val cy = height * 0.05f
        for (i in 1..4) {
            val r = width * 0.26f * i
            canvas.drawCircle(cx, cy, r, paint)
        }
    }
}

/**
 * Dialog used by [Kit.bottomSheet]: outside taps and Back request a cancel, which the sheet
 * intercepts so it can slide down before the dialog is actually dismissed.
 */
class SheetDialog(context: Context) : Dialog(context) {
    var onCancelRequested: (() -> Unit)? = null

    override fun cancel() {
        val cb = onCancelRequested
        if (cb != null && isShowing) cb() else super.cancel()
    }
}
