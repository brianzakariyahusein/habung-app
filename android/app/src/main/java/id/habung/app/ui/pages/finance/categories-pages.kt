package id.habung.app.ui.pages.finance

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import id.habung.app.R
import id.habung.app.ui.common.BasePageFragment
import id.habung.app.ui.common.Chrome
import id.habung.app.ui.common.Icons
import id.habung.app.ui.common.MATCH
import id.habung.app.ui.common.Ui
import id.habung.app.ui.common.WRAP
import id.habung.app.ui.common.add
import id.habung.app.ui.common.addView
import org.json.JSONArray
import org.json.JSONObject

/** Kategori: default and custom categories, separated by EXPENSE / INCOME type. */
class CategoriesPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private var lastCategories: JSONArray? = null
    private var loadingNow = false
    private var expanded: String? = null
    private var selectedType = "EXPENSE"

    override fun reload() {
        if (lastCategories == null) {
            val (scroll, col) = bareScroll(150, 18)
            col.addView(k.spacer(16) as View)
            col.addView(loadingView(), MATCH, WRAP)
            attachRoot(scroll)
        }
        if (loadingNow) return
        loadingNow = true
        apiGet("/categories") { res ->
            loadingNow = false
            if (!res.ok) {
                if (lastCategories == null) {
                    val (scroll, col) = bareScroll(150, 18)
                    header(col, "KATEGORI", "Kategori", null)
                    col.addView(errorCard(apiError(res)) { reload() }, k.lp(MATCH, WRAP, mt = 16))
                    attachRoot(scroll)
                } else {
                    k.toast("Gagal memperbarui kategori: " + apiError(res))
                }
                return@apiGet
            }
            val arr = try {
                val root = res.body.trim()
                if (root.startsWith("[")) JSONArray(root) else res.jsonObject().optJSONArray("data") ?: JSONArray()
            } catch (_: Exception) {
                JSONArray()
            }
            lastCategories = arr
            render(arr)
        }
    }

    private fun render(arr: JSONArray) {
        val defaults = ArrayList<JSONObject>()
        val custom = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            if (c.optString("status", "ACTIVE").uppercase() == "ARCHIVED") continue
            val categoryType = Ui.optString(c, "type").uppercase().ifBlank { "EXPENSE" }
            if (categoryType != selectedType) continue
            if (c.optBoolean("isCustom", false)) custom.add(c) else defaults.add(c)
        }

        val (scroll, col) = bareScroll(150, 18)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(18), 0, k.dp(18), 0)
        header(col, "KATEGORI", "Kategori", "Atur kategori pemasukan dan pengeluaran secara terpisah.")
        col.addView(k.spacer(14) as View)

        // Segmented type switch: expense vs income lists never mix.
        val seg = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
        listOf("EXPENSE" to "Pengeluaran", "INCOME" to "Pemasukan").forEach { (code, text) ->
            val sel = code == selectedType
            val tab = k.text(text, 12.5f, if (sel) k.WHITE else k.INK, if (sel) "bold" else "semi", Gravity.CENTER, maxLines = 1)
            tab.gravity = Gravity.CENTER
            tab.background = k.rect(if (sel) k.PRIMARY else Color.TRANSPARENT, 10f, ripple = true)
            tab.setPadding(k.dp(8), k.dp(11), k.dp(8), k.dp(11))
            tab.isClickable = true
            tab.setOnClickListener {
                if (selectedType != code) {
                    selectedType = code
                    expanded = null
                    lastCategories?.let { render(it) }
                }
            }
            seg.addView(tab, k.lp(0, k.dp(42), 1f))
        }
        col.addView(seg, k.lp(MATCH, WRAP))
        col.addView(k.spacer(16) as View)

        val isIncome = selectedType == "INCOME"

        fun section(title: String, items: List<JSONObject>, emptyText: String) {
            col.addView(k.label(title, k.PRIMARY, 11f), k.lp(MATCH, WRAP, mb = 8))
            val card = k.card(20f, k.WHITE, 14, 8, k.LINE)
            if (items.isEmpty()) {
                val c = k.column()
                c.setPadding(k.dp(4), k.dp(10), k.dp(4), k.dp(10))
                c.addView(k.text(emptyText, 12.5f, k.MUTED, lineMult = 1.35f))
                card.addView(c, MATCH, WRAP)
            } else {
                items.forEachIndexed { idx, item ->
                    val name = Ui.optString(item, "name").ifBlank { "Kategori" }
                    val iconKey = Ui.optString(item, "icon")
                    val isCustom = item.optBoolean("isCustom", false)
                    val color = k.color(Ui.optString(item, "color").takeIf { it.isNotBlank() } ?: if (isIncome) "#2F5FA8" else "#005541")
                    val row = k.row()
                    row.setPadding(0, k.dp(6), 0, k.dp(6))
                    row.addView(k.iconTile(Icons.category(iconKey), if (isIncome) k.BLUE_SOFT else k.SOFT, color, 40, 13f, 20), k.lp(k.dp(40), k.dp(40), mr = 12))
                    row.addView(k.text(name, 14f, k.INK, "bold", maxLines = 1), 0, WRAP, 1f)
                    if (isCustom) {
                        row.addView(k.icon(R.drawable.ic_chevron_down, 18, k.MUTED), k.lp(k.dp(18), k.dp(18), ml = 8))
                        row.isClickable = true
                        row.setOnClickListener {
                            expanded = if (expanded == Ui.optString(item, "id")) null else Ui.optString(item, "id")
                            render(arr)
                        }
                    }
                    card.addView(row, MATCH, WRAP)
                    if (isCustom && expanded == Ui.optString(item, "id")) {
                        val actions = k.row()
                        actions.setPadding(0, 0, 0, k.dp(8))
                        val editChip = k.text("Edit", 12f, k.PRIMARY, "bold", Gravity.CENTER)
                        editChip.gravity = Gravity.CENTER
                        editChip.background = k.rect(k.SOFT, 12f, ripple = true)
                        editChip.setPadding(k.dp(12), k.dp(8), k.dp(12), k.dp(8))
                        editChip.isClickable = true
                        editChip.setOnClickListener {
                            host.open(
                                CategoryFormPage.newInstance(
                                    id = Ui.optString(item, "id"),
                                    name = name,
                                    icon = iconKey,
                                    color = Ui.optString(item, "color").takeIf { it.isNotBlank() } ?: "#005541",
                                    type = selectedType,
                                ),
                            )
                        }
                        val delChip = k.text("Hapus", 12f, k.DANGER, "bold", Gravity.CENTER)
                        delChip.gravity = Gravity.CENTER
                        delChip.background = k.rect(k.TILE_RED, 12f, ripple = true)
                        delChip.setPadding(k.dp(12), k.dp(8), k.dp(12), k.dp(8))
                        delChip.isClickable = true
                        delChip.setOnClickListener {
                            k.confirm("Hapus kategori?", "\"$name\" akan dihapus. Transaksi lama tetap tersimpan tanpa kategori ini.", "Hapus") {
                                Ui.background {
                                    val res = host.api.request("DELETE", "/categories/${Ui.optString(item, "id")}")
                                    Ui.post { if (!alive) return@post
                                        if (res.ok) {
                                            expanded = null
                                            k.toast("Kategori dihapus.")
                                            host.notifyDataChanged()
                                        } else {
                                            k.toast("Gagal menghapus: " + apiError(res))
                                        }
                                    }
                                }
                            }
                        }
                        actions.addView(editChip, k.lp(WRAP, WRAP, mr = 8))
                        actions.addView(delChip)
                        card.addView(actions, MATCH, WRAP)
                    }
                    if (idx != items.lastIndex) {
                        val d = View(k.ctx)
                        d.setBackgroundColor(k.LINE)
                        card.addView(d, k.lp(MATCH, 1))
                    }
                }
            }
            col.addView(card, k.lp(MATCH, WRAP, mb = 16))
        }

        section("BAWAAN", defaults, if (isIncome) "Belum ada kategori pemasukan bawaan." else "Belum ada kategori pengeluaran bawaan.")
        section(
            "BUATANMU",
            custom,
            if (isIncome) "Belum ada kategori pemasukan buatanmu. Buat kategori pertamamu di bawah."
            else "Belum ada kategori pengeluaran buatanmu. Buat kategori pertamamu di bawah.",
        )

        val addLabel = if (isIncome) "+ Buat kategori pemasukan" else "+ Buat kategori pengeluaran"
        val addBtn = k.btnPrimary(addLabel) { host.open(CategoryFormPage.forType(selectedType)) }
        col.addView(addBtn, k.lp(MATCH, WRAP, mt = 2))
        attachRoot(scroll)
    }
}

/** "Kategori baru" / edit form (POST or PATCH /categories). */
class CategoryFormPage : BasePageFragment() {
    override fun chrome(): Chrome = Chrome.SUB_NAV
    override fun navTab(): String = "manage"
    override fun buildView(root: FrameLayout) {}

    private val colorsList = listOf("#005541", "#2F5FA8", "#B06A00", "#C0392B", "#6B4BA3", "#2F8F4E")
    private var editId: String? = null
    private var iconKey = "coffee"
    private var colorHex = colorsList.first()
    private var type = "EXPENSE"
    private var saving = false

    override fun reload() {
        editId = arg("id").takeIf { it.isNotBlank() }
        val initialName = arg("name")
        iconKey = arg("icon").takeIf { it.isNotBlank() } ?: if (editId == null) "coffee" else Icons.CATEGORY_KEYS.first()
        colorHex = arg("color").takeIf { it.isNotBlank() } ?: colorsList.first()
        type = arg("type").takeIf { it.isNotBlank() }?.uppercase() ?: "EXPENSE"

        val (scroll, col) = bareScroll(150, 20)
        scroll.setPadding(0, k.dp(10), 0, k.dp(150))
        col.setPadding(k.dp(20), 0, k.dp(20), 0)
        header(col, "KATEGORI", if (editId == null) "Kategori baru" else "Edit kategori", null)

        if (editId == null) {
            col.addView(k.fieldLabel("Tipe kategori"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
            val seg = k.row(Gravity.CENTER_VERTICAL, k.SOFT, 4, 4, 12f)
            listOf("EXPENSE" to "Pengeluaran", "INCOME" to "Pemasukan").forEach { (code, text) ->
                val sel = code == type
                val tab = k.text(text, 12.5f, if (sel) k.WHITE else k.INK, if (sel) "bold" else "semi", Gravity.CENTER, maxLines = 1)
                tab.gravity = Gravity.CENTER
                tab.background = k.rect(if (sel) k.PRIMARY else Color.TRANSPARENT, 10f, ripple = true)
                tab.setPadding(k.dp(8), k.dp(11), k.dp(8), k.dp(11))
                tab.isClickable = true
                tab.setOnClickListener {
                    if (type != code) {
                        type = code
                        arguments?.putString("type", code)
                        reload()
                    }
                }
                seg.addView(tab, k.lp(0, k.dp(42), 1f))
            }
            col.addView(seg, k.lp(MATCH, WRAP))
            val hint = if (type == "INCOME") "Kategori ini hanya muncul untuk transaksi pemasukan." else "Kategori ini hanya muncul untuk transaksi pengeluaran."
            col.addView(k.text(hint, 11.5f, k.MUTED, lineMult = 1.35f), k.lp(MATCH, WRAP, mt = 8))
        } else {
            col.addView(k.spacer(12) as View)
            val badgeText = if (type == "INCOME") "Tipe: Pemasukan" else "Tipe: Pengeluaran"
            col.addView(k.text(badgeText, 11.5f, k.PRIMARY, "semi"), k.lp(MATCH, WRAP))
        }

        val nameField = k.field("Kopi & camilan", initialName)
        col.addView(k.fieldLabel("Nama kategori"), k.lp(MATCH, WRAP, mt = 18, mb = 6))
        col.addView(nameField.root, k.lp(MATCH, WRAP))

        col.addView(k.label("PILIH IKON", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 18, mb = 10))
        val iconViews = ArrayList<Pair<String, FrameLayout>>()
        fun styleIcons() {
            iconViews.forEach { (keyValue, box) ->
                val sel = keyValue == iconKey
                box.background = k.shape(if (sel) k.PRIMARY else k.SOFT, 14f)
                (box.getChildAt(0) as ImageView).imageTintList = ColorStateList.valueOf(if (sel) k.LIME else k.PRIMARY)
            }
        }
        val keys = Icons.CATEGORY_KEYS
        for (rowIdx in 0 until 2) {
            val iconRow = k.row()
            if (rowIdx > 0) iconRow.setPadding(0, k.dp(10), 0, 0)
            for (cIdx in 0 until 6) {
                val key = keys[rowIdx * 6 + cIdx]
                val box = FrameLayout(k.ctx)
                box.isClickable = true
                box.setOnClickListener {
                    iconKey = key
                    styleIcons()
                }
                val iv = k.icon(Icons.category(key), 22, k.PRIMARY)
                box.addView(iv, FrameLayout.LayoutParams(k.dp(22), k.dp(22), Gravity.CENTER))
                iconViews.add(key to box)
                iconRow.addView(box, k.lp(0, k.dp(48), 1f, ml = if (cIdx == 0) 0 else 8))
            }
            col.addView(iconRow, MATCH, WRAP)
        }
        styleIcons()

        col.addView(k.label("WARNA", k.PRIMARY, 11f), k.lp(MATCH, WRAP, mt = 20, mb = 10))
        val swatchRow = k.row()
        val swatches = ArrayList<Pair<String, FrameLayout>>()
        fun styleSwatches() {
            swatches.forEach { (hex, view) ->
                val sel = hex == colorHex
                view.background = k.circleBg(k.color(hex), 20, if (sel) k.INK else null, 2f)
                view.removeAllViews()
                if (sel) view.addView(k.icon(R.drawable.ic_check, 18, k.WHITE), FrameLayout.LayoutParams(k.dp(18), k.dp(18), Gravity.CENTER))
            }
        }
        colorsList.forEachIndexed { idx, hex ->
            val sw = FrameLayout(k.ctx)
            sw.isClickable = true
            sw.setOnClickListener {
                colorHex = hex
                styleSwatches()
            }
            swatches.add(hex to sw)
            swatchRow.addView(sw, k.lp(k.dp(40), k.dp(40), mr = if (idx == colorsList.lastIndex) 0 else 13))
        }
        col.addView(swatchRow, MATCH, WRAP)
        styleSwatches()

        val saveBtn = k.btnPrimary(if (editId == null) "Simpan kategori" else "Simpan perubahan")
        col.addView(saveBtn, k.lp(MATCH, WRAP, mt = 22))
        attachRoot(scroll)

        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val name = nameField.text
            if (name.isBlank()) {
                k.toast("Isi nama kategori terlebih dahulu")
                return@setOnClickListener
            }
            saving = true
            saveBtn.isEnabled = false
            saveBtn.alpha = 0.6f
            val body = JSONObject()
                .put("name", name)
                .put("icon", iconKey)
                .put("color", colorHex)
            val id = editId
            if (id == null) {
                body.put("type", type)
                apiCall("POST", "/categories", body) { res ->
                    saving = false
                    saveBtn.isEnabled = true
                    saveBtn.alpha = 1f
                    if (res.ok) {
                        k.toast("Kategori berhasil dibuat.")
                        host.notifyDataChanged()
                        host.onBackPressedDispatcher.onBackPressed()
                    } else {
                        k.toast("Gagal menyimpan: " + apiError(res))
                    }
                }
            } else {
                apiCall("PATCH", "/categories/$id", body) { res ->
                    saving = false
                    saveBtn.isEnabled = true
                    saveBtn.alpha = 1f
                    if (res.ok) {
                        k.toast("Kategori berhasil diperbarui.")
                        host.notifyDataChanged()
                        host.onBackPressedDispatcher.onBackPressed()
                    } else {
                        k.toast("Gagal menyimpan: " + apiError(res))
                    }
                }
            }
        }
    }

    companion object {
        fun forType(type: String) = CategoryFormPage().apply {
            arguments = android.os.Bundle().apply {
                putString("type", type)
            }
        }

        fun newInstance(id: String, name: String, icon: String, color: String, type: String) =
            CategoryFormPage().apply {
                arguments = android.os.Bundle().apply {
                    putString("id", id)
                    putString("name", name)
                    putString("icon", icon)
                    putString("color", color)
                    putString("type", type)
                }
            }
    }
}
