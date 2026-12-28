package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import id.habung.app.databinding.ComponentTopBarBinding

/**
 * Brand top bar for the main tabs: leaf logo + "HaBung" wordmark + bell button.
 * Layout: res/layout/component_top_bar.xml.
 */
class TopBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    var onBellClick: (() -> Unit)? = null

    private val binding: ComponentTopBarBinding

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val density = resources.displayMetrics.density
        setPadding((18 * density).toInt(), (6 * density).toInt(), (16 * density).toInt(), (6 * density).toInt())
        binding = ComponentTopBarBinding.inflate(LayoutInflater.from(context), this)
        binding.topBarBell.setOnClickListener { onBellClick?.invoke() }
    }

    fun setUnreadCount(count: Int) {
        binding.topBarDot.visibility = if (count > 0) View.VISIBLE else View.GONE
    }
}
