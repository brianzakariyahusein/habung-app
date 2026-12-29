package id.habung.app.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * Decorative hero background from the "Pembayaran rutin" and "Detail Transaksi" designs:
 * a green gradient crossed by a lighter ribbon that sweeps from the top-right to the bottom-left,
 * with a slightly different green region to its right.
 */
class WaveHeroView(context: Context) : View(context) {
    var startColor: Int = Color.parseColor("#003F30")
    var midColor: Int = Color.parseColor("#047458")
    var bandColor: Int = Color.parseColor("#008064")
    var rightStartColor: Int = Color.parseColor("#047A5E")
    var rightEndColor: Int = Color.parseColor("#078568")
    var edgeColor: Int = 0x40FFFFFF
    var cornerRadiusDp: Float = 22f

    /** Normalized x (0..1 of the view width) of the ribbon's left/right edges at top and bottom. */
    var leftTop: Float = 0.70f
    var leftBottom: Float = 0.42f
    var rightTop: Float = 0.81f
    var rightBottom: Float = 0.58f

    /** Where the base (left) gradient ends, as a fraction of the width. */
    var baseEnd: Float = 0.62f

    /** How far the curves bow left/right; smaller values give a straighter sweep. */
    var lean: Float = 0.03f
    var bend: Float = 0.12f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.1f * resources.displayMetrics.density
    }
    private val clip = Path()
    private val leftCurve = Path()
    private val rightCurve = Path()
    private val band = Path()
    private val rightRegion = Path()
    private val rect = RectF()

    /**
     * Behaves like a background layer: when the parent only offers AT_MOST height (e.g. a
     * wrap-content FrameLayout inside a fillViewport ScrollView) it reports 0 so it never inflates
     * the card; FrameLayout then re-measures MATCH_PARENT children with the final card height.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val h = if (hMode == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val r = cornerRadiusDp * resources.displayMetrics.density
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)

        // 1. Base gradient (left side).
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, 0f, w * baseEnd, 0f, startColor, midColor, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)

        // Ribbon boundaries: cubic curves from top to bottom.
        leftCurve.reset()
        leftCurve.moveTo(w * leftTop, 0f)
        leftCurve.cubicTo(w * (leftTop - lean), h * 0.35f, w * (leftBottom + bend), h * 0.75f, w * leftBottom, h)
        rightCurve.reset()
        rightCurve.moveTo(w * rightTop, 0f)
        rightCurve.cubicTo(w * (rightTop - lean), h * 0.35f, w * (rightBottom + bend), h * 0.75f, w * rightBottom, h)

        // 2. Region to the right of the ribbon.
        paint.shader = LinearGradient(w * rightBottom, 0f, w, 0f, rightStartColor, rightEndColor, Shader.TileMode.CLAMP)
        rightRegion.reset()
        rightRegion.addPath(rightCurve)
        rightRegion.lineTo(w, h)
        rightRegion.lineTo(w, 0f)
        rightRegion.close()
        canvas.drawPath(rightRegion, paint)

        // 3. Ribbon band between the two curves.
        paint.shader = null
        paint.color = bandColor
        band.reset()
        band.addPath(leftCurve)
        band.lineTo(w * rightBottom, h)
        band.cubicTo(w * (rightBottom + bend), h * 0.75f, w * (rightTop - lean), h * 0.35f, w * rightTop, 0f)
        band.close()
        canvas.drawPath(band, paint)

        // 4. Soft highlight along both curves.
        edgePaint.color = edgeColor
        canvas.drawPath(leftCurve, edgePaint)
        canvas.drawPath(rightCurve, edgePaint)

        canvas.restore()
        rect.setEmpty()
    }
}
