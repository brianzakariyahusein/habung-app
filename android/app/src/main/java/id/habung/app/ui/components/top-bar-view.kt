package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import id.habung.app.R

/** Reusable top bar component backed by res/layout/view_top_bar.xml. */
class TopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val titleView: TextView
    private val urlButton: Button

    init {
        orientation = HORIZONTAL
        LayoutInflater.from(context).inflate(R.layout.view_top_bar, this, true)
        titleView = findViewById(R.id.top_bar_title)
        urlButton = findViewById(R.id.top_bar_url)
    }

    fun setTitle(text: CharSequence) {
        titleView.text = text
    }

    fun setOnUrlClickListener(listener: () -> Unit) {
        urlButton.setOnClickListener { listener() }
    }
}
