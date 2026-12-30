package id.habung.app.ui.common

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.fragment.app.Fragment
import id.habung.app.MainActivity
import id.habung.app.R
import id.habung.app.data.ApiClient
import id.habung.app.data.ApiResult
import org.json.JSONObject

/** Chrome modes from the Figma designs. */
enum class Chrome(val topBar: Boolean, val bottomNav: Boolean, val chatFab: Boolean) {
    /** Main tabs: brand top bar + floating bottom nav + Chat AI pill. */
    MAIN(true, true, true),
    /** Sub pages that keep the floating bottom nav + Chat AI pill (with their own back header). */
    SUB_NAV(false, true, true),
    /** Forms / sheets / detail pages with only their own header (or none) and no bottom nav. */
    SUB_BARE(false, false, false),
}

interface ChromeAware {
    fun chrome(): Chrome
    /** Which bottom-nav tab should look active while this page is open. */
    fun navTab(): String? = null
}

/**
 * Base class for the redesigned pages. Subclasses build their views with [k]
 * inside [buildView] and (re)load data in [reload]. Reload runs on first resume
 * and again whenever the host reports a mutation (so any screen that stays on
 * the back stack refreshes automatically).
 */
abstract class BasePageFragment : Fragment(), ChromeAware {
    protected val host: MainActivity get() = requireActivity() as MainActivity
    protected val k: Kit get() = host.kit
    private var loadedVersion = -1L
    private var aliveFlag = false
    private var rootContainer: FrameLayout? = null
    /** Scroll container currently attached by [attachRoot]; drives the Chat AI pill reveal. */
    private var chatFabScroll: android.widget.ScrollView? = null

    /** True once the current view hierarchy has been built by [reload]; reset when the view is recreated. */
    protected var built: Boolean = false

    protected val alive: Boolean get() = aliveFlag && view != null

    /** Subclasses add their content to [root] inside this callback. */
    protected abstract fun buildView(root: FrameLayout)

    final override fun onCreateView(inflater: android.view.LayoutInflater, container: android.view.ViewGroup?, savedInstanceState: Bundle?): View {
        val frame = FrameLayout(requireContext())
        frame.layoutParams = android.view.ViewGroup.LayoutParams(MATCH, MATCH)
        frame.setBackgroundColor(k.BG)
        rootContainer = frame
        built = false
        buildView(frame)
        return frame
    }

    final override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        aliveFlag = true
        host.refreshChrome()
    }

    /** Replaces the whole page content. */
    protected fun setPageContent(v: View) {
        val root = rootContainer ?: return
        root.removeAllViews()
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    protected fun attachRoot(scroll: View) {
        val root = rootContainer ?: return
        root.removeAllViews()
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        bindChatFabScroll(scroll)
    }

    /** Re-evaluates the Chat AI pill after the page scrolls; it only shows once scrolled down. */
    private fun bindChatFabScroll(scroll: View) {
        chatFabScroll = null
        val sv = when (scroll) {
            is android.widget.ScrollView -> scroll
            else -> null
        } ?: return
        chatFabScroll = sv
        host.resetChatFabReveal()
        val threshold = k.dp(CHAT_FAB_REVEAL_DP)
        sv.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            if (alive && chatFabScroll === sv) host.onPageScrollChanged(scrollY > threshold)
        }
        sv.post {
            if (alive && chatFabScroll === sv) host.onPageScrollChanged(sv.scrollY > threshold)
        }
    }

    override fun onResume() {
        super.onResume()
        if (host.dataVersion != loadedVersion) {
            loadedVersion = host.dataVersion
            reload()
        }
        host.refreshChrome()
        // Returning to an already-built page keeps its scroll position, so restore the Chat AI
        // pill if the page is still scrolled down.
        chatFabScroll?.let { sv ->
            sv.post { if (alive && chatFabScroll === sv) host.onPageScrollChanged(sv.scrollY > k.dp(CHAT_FAB_REVEAL_DP)) }
        }
    }

    override fun onDestroyView() {
        aliveFlag = false
        chatFabScroll = null
        // Views are destroyed when another page is pushed on top; force a full reload when we return.
        loadedVersion = -1L
        super.onDestroyView()
    }

    /** Called by the host when data changed while this page is the current one. */
    fun onHostDataChanged() {
        loadedVersion = host.dataVersion
        if (alive) reload()
    }

    protected abstract fun reload()

    protected fun arg(key: String): String = arguments?.getString(key).orEmpty()

    // ---------- async helpers ----------
    protected fun apiGet(
        path: String,
        query: Map<String, String> = emptyMap(),
        useCache: Boolean = true,
        onResult: (ApiResult) -> Unit,
    ) {
        val api = host.api
        val cache = host.cache
        var cached: ApiResult? = null
        if (useCache) {
            cached = cache.get(path, query)
            if (cached != null) onResult(cached)
        }
        Ui.background {
            val result = api.request("GET", path, query = query)
            if (useCache && result.ok) cache.put(path, query, result)
            // Keep showing cached data when the device is offline instead of replacing
            // it with an error card.
            if (cached != null && result.status == 0) return@background
            // Skip re-rendering the same payload that was just served from cache.
            if (cached != null && result.ok && result.body == cached.body) return@background
            // Drop results once the view is gone: the page refetches on return, and callbacks
            // build views via `k`/`host` which require an attached fragment.
            Ui.post { if (alive) onResult(result) }
        }
    }

    protected fun apiCall(
        method: String,
        path: String,
        body: JSONObject? = null,
        query: Map<String, String> = emptyMap(),
        onResult: (ApiResult) -> Unit,
    ) {
        val key = if (method == "POST") ApiClient.newIdempotencyKey() else null
        val api = host.api
        Ui.background {
            val result = api.request(method, path, body, idempotencyKey = key, query = query)
            Ui.post { if (alive) onResult(result) }
        }
    }

    /** Standard error message for a failed API result. */
    protected fun apiError(result: ApiResult): String = result.errorSummary().lineSequence().firstOrNull().orEmpty()

    // ---------- shared page layout helpers ----------
    protected fun bareScroll(bottomPadDp: Int = 32, padHDp: Int = 20): Pair<android.widget.ScrollView, LinearLayout> {
        val (scroll, col) = k.rootScroll(16, bottomPadDp)
        col.setPadding(k.dp(padHDp), 0, k.dp(padHDp), 0)
        return Pair(scroll, col)
    }

    protected fun navScroll(bottomPadDp: Int = 150, padHDp: Int = 18): Pair<android.widget.ScrollView, LinearLayout> {
        val (scroll, col) = k.rootScroll(12, bottomPadDp)
        col.setPadding(k.dp(padHDp), 0, k.dp(padHDp), 0)
        return Pair(scroll, col)
    }

    /** Back circle + uppercase section label + big title (+ optional subtitle). */
    protected fun header(col: LinearLayout, labelText: String, titleText: String, subtitle: String? = null, onBack: (() -> Unit)? = { host.onBackPressedDispatcher.onBackPressed() }) {
        val row = k.row()
        if (onBack != null) {
            row.add(k.circleButton(R.drawable.ic_arrow_left, 40, k.WHITE, k.INK, k.LINE) { onBack() })
            row.add(k.text(labelText, 11f, k.PRIMARY, "bold", spacing = 0.09f), WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL, ml = 12)
        } else {
            row.add(k.text(labelText, 11f, k.PRIMARY, "bold", spacing = 0.09f), WRAP, WRAP, 0f, Gravity.CENTER_VERTICAL)
        }
        col.add(row, MATCH, WRAP)
        col.add(k.text(titleText, 28f, k.INK, "bold", lineMult = 1.1f), MATCH, WRAP, mt = 14)
        if (!subtitle.isNullOrBlank()) {
            col.add(k.text(subtitle, 13f, k.MUTED, "regular", lineMult = 1.35f), MATCH, WRAP, mt = 6)
        }
    }

    /** Skeleton placeholder matching the card-based page layout while data loads. */
    protected fun loadingView(): View = k.skeletonPage()

    protected fun errorCard(message: String, retry: () -> Unit): LinearLayout {
        val card = k.card(18f, k.WHITE, 16, 16, k.LINE)
        card.add(k.text("Gagal memuat data", 14f, k.INK, "bold"))
        card.add(k.text(message, 12f, k.MUTED, lineMult = 1.3f), MATCH, WRAP, mt = 4)
        val b = k.btnSoft("Coba lagi", 40) { retry() }
        card.add(b, MATCH, WRAP, mt = 12)
        return card
    }

    /** Empty-state illustration: layered soft circles with an icon. */
    protected fun emptyIllustration(@DrawableRes icon: Int, sizeDp: Int = 104, tint: Int = k.PRIMARY): FrameLayout {
        val f = FrameLayout(k.ctx)
        val outer = View(k.ctx)
        outer.background = k.circleBg(0xFFE7F1E7.toInt(), sizeDp, rippleColor = null)
        f.addView(outer, FrameLayout.LayoutParams(k.dp(sizeDp), k.dp(sizeDp), Gravity.CENTER))
        val inner = View(k.ctx)
        inner.background = k.circleBg(0xFFCBE6D6.toInt(), (sizeDp * 0.68f).toInt(), rippleColor = null)
        f.addView(inner, FrameLayout.LayoutParams(k.dp((sizeDp * 0.68f).toInt()), k.dp((sizeDp * 0.68f).toInt()), Gravity.CENTER))
        val iv = k.icon(icon, (sizeDp * 0.3f).toInt(), tint)
        f.addView(iv, FrameLayout.LayoutParams(k.dp((sizeDp * 0.3f).toInt()), k.dp((sizeDp * 0.3f).toInt()), Gravity.CENTER))
        f.layoutParams = LinearLayout.LayoutParams(k.dp(sizeDp), k.dp(sizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        return f
    }

    protected fun <T : View> T.centerH(): T {
        layoutParams = LinearLayout.LayoutParams(layoutParams?.width ?: WRAP, layoutParams?.height ?: WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL }
        return this
    }

    protected fun TextView.centerSelf(): TextView {
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { gravity = Gravity.CENTER_HORIZONTAL }
        gravity = Gravity.CENTER
        return this
    }

    companion object {
        /** Scroll distance (dp) after which the Chat AI pill is revealed on a page. */
        const val CHAT_FAB_REVEAL_DP = 48
    }
}
