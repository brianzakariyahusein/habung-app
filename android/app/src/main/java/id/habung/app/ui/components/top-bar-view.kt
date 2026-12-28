package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import id.habung.app.R

/**
 * Reusable top bar component (layout: res/layout/component_top_bar.xml).
 * Pages/host only bind the URL action; the visual style lives in styles.xml.
 */
class TopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val urlButton: Button

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val horizontal = (12 * resources.displayMetrics.density).toInt()
        val vertical = (8 * resources.displayMetrics.density).toInt()
        setPadding(horizontal, vertical, horizontal, vertical / 2)
        LayoutInflater.from(context).inflate(R.layout.component_top_bar, this, true)
        urlButton = findViewById(R.id.urlButton)
    }

    fun setOnUrlClickListener(listener: () -> Unit) {
        urlButton.setOnClickListener { listener() }
    }
}
