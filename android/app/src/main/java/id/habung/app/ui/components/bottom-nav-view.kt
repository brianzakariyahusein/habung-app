package id.habung.app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import id.habung.app.R

/** Reusable bottom navigation component backed by res/layout/view_bottom_nav.xml. */
class BottomNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private var listener: ((String) -> Unit)? = null

    init {
        orientation = VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_bottom_nav, this, true)
        findViewById<android.widget.Button>(R.id.nav_home).setOnClickListener { listener?.invoke("home") }
        findViewById<android.widget.Button>(R.id.nav_activity).setOnClickListener { listener?.invoke("activity") }
        findViewById<android.widget.Button>(R.id.nav_add).setOnClickListener { listener?.invoke("add") }
        findViewById<android.widget.Button>(R.id.nav_manage).setOnClickListener { listener?.invoke("manage") }
        findViewById<android.widget.Button>(R.id.nav_profile).setOnClickListener { listener?.invoke("profile") }
    }

    fun setOnTabSelectedListener(listener: (String) -> Unit) {
        this.listener = listener
    }
}
