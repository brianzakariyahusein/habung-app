package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.databinding.ComponentBottomNavBinding

/**
 * Floating pill bottom navigation (layout: res/layout/component_bottom_nav.xml).
 * Tabs: Beranda, Aktivitas, +, Kelola, Profile. The host handles navigation and
 * tells this component which tab is active.
 */
class BottomNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    var onTabSelected: ((String) -> Unit)? = null

    private val binding: ComponentBottomNavBinding
    private val items: Map<String, View>

    init {
        clipChildren = false
        clipToPadding = false
        binding = ComponentBottomNavBinding.inflate(LayoutInflater.from(context), this)
        items = mapOf(
            "home" to binding.navHome,
            "activity" to binding.navActivity,
            "manage" to binding.navManage,
            "profile" to binding.navProfile,
        )
        items.forEach { (key, view) ->
            view.setOnClickListener { onTabSelected?.invoke(key) }
        }
        binding.navAddButton.setOnClickListener { onTabSelected?.invoke("add") }
    }

    fun setActiveTab(tab: String) {
        items.forEach { (key, view) -> view.isSelected = key == tab }
    }

    /**
     * Extends the nav background behind the system navigation bar / home indicator while
     * keeping the 66dp touch targets above it. The inset height automatically follows the
     * user's navigation mode (gesture indicator vs 3-button navigation).
     */
    fun setBottomInset(insetBottomPx: Int) {
        val inset = insetBottomPx.coerceAtLeast(0)
        val baseHeight = Math.round(66f * resources.displayMetrics.density)
        val lp = layoutParams
        if (lp != null && lp.height != baseHeight + inset) {
            lp.height = baseHeight + inset
            layoutParams = lp
        }
        if (paddingBottom != inset) {
            setPadding(paddingLeft, paddingTop, paddingRight, inset)
        }
    }

    fun setAddOnClickListener(listener: () -> Unit) {
        binding.navAddButton.setOnClickListener { listener() }
    }

    /** Kept for the host's hide/show convenience. */
    fun pill(): LinearLayout = binding.navPill
}
