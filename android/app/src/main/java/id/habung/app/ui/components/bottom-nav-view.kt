package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import id.habung.app.R

/**
 * Reusable bottom navigation component (layout: res/layout/component_bottom_nav.xml).
 * Tabs: Beranda, Aktivitas, +, Kelola, Profil. The host handles navigation and
 * tells this component which tab is active.
 */
class BottomNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    var onTabSelected: ((String) -> Unit)? = null

    private val tabButtons: Map<String, Button>

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        val vertical = (4 * resources.displayMetrics.density).toInt()
        setPadding(0, vertical, 0, vertical)
        LayoutInflater.from(context).inflate(R.layout.component_bottom_nav, this, true)
        tabButtons = mapOf(
            "home" to findViewById<Button>(R.id.navHome),
            "activity" to findViewById<Button>(R.id.navActivity),
            "add" to findViewById<Button>(R.id.navAdd),
            "manage" to findViewById<Button>(R.id.navManage),
            "profile" to findViewById<Button>(R.id.navProfile),
        )
        tabButtons.forEach { (tab, button) ->
            button.setOnClickListener { onTabSelected?.invoke(tab) }
        }
    }

    fun setActiveTab(tab: String) {
        tabButtons.forEach { (key, button) ->
            button.isSelected = key == tab
        }
    }
}
