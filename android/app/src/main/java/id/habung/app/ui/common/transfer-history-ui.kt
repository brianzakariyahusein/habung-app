package id.habung.app.ui.common

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import id.habung.app.MainActivity
import id.habung.app.R
import org.json.JSONObject

/**
 * Shared expandable transfer row used by every transaction history surface
 * (Aktivitas, Beranda, Detail akun, Detail anggaran, Detail langganan).
 *
 * A transfer renders once per transfer group. Tapping the row opens the combined
 * transfer detail; tapping the chevron dropdown reveals the two account sides
 * (money out of the source account and money into the destination account).
 * Tapping either child opens that specific account side.
 */
object TransferHistoryUi {
    private data class TransferInfo(
        val groupId: String,
        val code: String,
        val fromId: String,
        val fromName: String,
        val fromType: String,
        val toId: String,
        val toName: String,
        val toType: String,
        val amountMinor: Long,
        val adminFeeMinor: Long,
        val outTxId: String,
        val inTxId: String,
    ) {
        fun toJson(): JSONObject {
            val payment = JSONObject()
                .put("groupId", groupId)
                .put("code", code.ifBlank { JSONObject.NULL })
                .put("amountMinor", amountMinor)
                .put("adminFeeMinor", adminFeeMinor)
                .put("fromAccount", JSONObject().put("id", fromId).put("name", fromName).put("type", fromType.ifBlank { JSONObject.NULL }))
                .put("toAccount", JSONObject().put("id", toId).put("name", toName).put("type", toType.ifBlank { JSONObject.NULL }))
                .put("outTransactionId", outTxId)
                .put("inTransactionId", inTxId)
            return payment
        }
    }

    fun isTransfer(tx: JSONObject?): Boolean {
        if (tx == null) return false
        return Ui.optString(tx, "type").uppercase().startsWith("TRANSFER")
    }

    /** Stable key so both sides of one transfer are not rendered twice in the same list. */
    fun groupKey(tx: JSONObject?): String? {
        if (!isTransfer(tx) || tx == null) return null
        val transfer = tx.optJSONObject("transfer")
        val key = Ui.optString(transfer, "groupId")
            .ifBlank { Ui.optString(tx, "transferGroupId") }
            .ifBlank { Ui.optString(transfer, "code") }
            .ifBlank { Ui.optString(tx, "code") }
        return key.takeIf { it.isNotBlank() }
    }

    /** True when this transfer row duplicates a transfer group already rendered in the list. */
    fun isDuplicate(tx: JSONObject, seenGroups: MutableSet<String>): Boolean {
        if (!isTransfer(tx)) return false
        val key = groupKey(tx)
        if (key == null) {
            val id = Ui.optString(tx, "id")
            return id.isNotBlank() && !seenGroups.add("id:$id")
        }
        return !seenGroups.add(key)
    }

    private fun info(tx: JSONObject): TransferInfo {
        val type = Ui.optString(tx, "type").uppercase()
        val transfer = tx.optJSONObject("transfer")
        val account = tx.optJSONObject("account")
        val counterpart = tx.optJSONObject("transferCounterpart")
        val summaryFrom = transfer?.optJSONObject("fromAccount")
        val summaryTo = transfer?.optJSONObject("toAccount")
        val from = summaryFrom ?: if (type == "TRANSFER_OUT") account else counterpart
        val to = summaryTo ?: if (type == "TRANSFER_OUT") counterpart else account
        val fromName = Ui.optString(from, "name").ifBlank { "Akun asal" }
        val toName = Ui.optString(to, "name").ifBlank { "Akun tujuan" }
        val amount = transfer?.optLong("amountMinor", -1L)?.takeIf { it >= 0L }
            ?: tx.optLong("amountMinor", 0L)
        val fee = transfer?.optLong("adminFeeMinor", -1L)?.takeIf { it >= 0L }
            ?: tx.optLong("adminFeeMinor", 0L)
        val outId = Ui.optString(transfer, "outTransactionId").ifBlank {
            if (type == "TRANSFER_OUT") Ui.optString(tx, "id") else ""
        }
        val inId = Ui.optString(transfer, "inTransactionId").ifBlank {
            if (type == "TRANSFER_IN") Ui.optString(tx, "id") else ""
        }
        val group = Ui.optString(transfer, "groupId")
            .ifBlank { Ui.optString(tx, "transferGroupId") }
            .ifBlank { Ui.optString(tx, "id") }
        val code = Ui.optString(transfer, "code").ifBlank { Ui.optString(tx, "code") }
        return TransferInfo(
            groupId = group,
            code = code,
            fromId = Ui.optString(from, "id"),
            fromName = fromName,
            fromType = Ui.optString(from, "type"),
            toId = Ui.optString(to, "id"),
            toName = toName,
            toType = Ui.optString(to, "type"),
            amountMinor = amount,
            adminFeeMinor = fee,
            outTxId = outId,
            inTxId = inId,
        )
    }

    private fun sideTransaction(tx: JSONObject, info: TransferInfo, side: String): JSONObject {
        val copy = try {
            JSONObject(tx.toString())
        } catch (_: Exception) {
            JSONObject()
        }
        val out = side == "OUT"
        val ownId = if (out) info.outTxId.ifBlank { Ui.optString(tx, "id") } else info.inTxId.ifBlank { Ui.optString(tx, "id") }
        val ownAccount = if (out) info.fromId to info.fromName else info.toId to info.toName
        val otherAccount = if (out) info.toId to info.toName else info.fromId to info.fromName
        copy.put("id", ownId)
        copy.put("type", if (out) "TRANSFER_OUT" else "TRANSFER_IN")
        copy.put("amountMinor", info.amountMinor)
        copy.put("adminFeeMinor", info.adminFeeMinor)
        copy.put("account", JSONObject().put("id", ownAccount.first).put("name", ownAccount.second))
        copy.put("transferCounterpart", JSONObject().put("id", otherAccount.first).put("name", otherAccount.second))
        copy.put("transfer", info.toJson())
        if (info.code.isNotBlank()) copy.put("code", info.code)
        if (info.groupId.isNotBlank()) copy.put("transferGroupId", info.groupId)
        return copy
    }

    fun row(
        host: MainActivity,
        tx: JSONObject,
        hideAmount: Boolean = false,
        forceExpanded: Boolean = false,
        hideToggle: Boolean = false,
        flatChildren: Boolean = false,
        showDateTime: Boolean = true,
    ): View {
        val k = host.kit
        val info = info(tx)
        val type = Ui.optString(tx, "type").uppercase()
        val outline = k.column()

        // ---------- parent row ----------
        val parent = k.row(Gravity.CENTER_VERTICAL)
        parent.background = k.rect(k.WHITE, 0f, ripple = true)
        parent.setPadding(k.dp(16), k.dp(12), k.dp(if (hideToggle) 16 else 12), k.dp(12))
        parent.addView(
            k.iconTile(R.drawable.ic_swap, k.TILE_BLUE, k.BLUE, 40, 12f, 20),
            k.lp(k.dp(40), k.dp(40), mr = 12),
        )
        val col = k.column()
        val description = Ui.optString(tx, "description")
        val route = if (info.fromName.isNotBlank() && info.toName.isNotBlank()) {
            "${info.fromName} → ${info.toName}"
        } else {
            TxFormat.subtitle(type, Ui.optString(tx.optJSONObject("account"), "name"), "Transfer")
        }
        val title = description.ifBlank { route }
        col.addView(k.text(title, 13.5f, k.INK, "bold", maxLines = 1), MATCH, WRAP)
        val occurredLabel = Ui.formatDateTimeCompact(Ui.optString(tx, "occurredAt"))
        val subtitle = if (showDateTime && occurredLabel.isNotBlank()) {
            occurredLabel
        } else if (description.isNotBlank()) {
            route
        } else {
            "Transfer antar akun"
        }
        col.addView(k.text(subtitle, 11.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
        parent.addView(col, k.lp(0, WRAP, 1f))

        val amountText = if (hideAmount) "Rp••••" else Ui.idr(info.amountMinor)
        val amountTv = k.autoSize(
            k.text(amountText, 13f, k.INK, "bold", Gravity.END, maxLines = 1),
            8, 13,
        )
        amountTv.maxWidth = k.dp((k.screenWidthDp() * 0.32f).toInt())
        parent.addView(amountTv, k.lp(WRAP, WRAP, ml = 6))

        val chevron = k.icon(R.drawable.ic_chevron_down, 18, k.PRIMARY)
        if (!hideToggle) {
            val toggle = FrameLayout(k.ctx)
            toggle.background = k.circleBg(k.SOFT, 36, rippleColor = 0x1F005541)
            toggle.addView(chevron, FrameLayout.LayoutParams(k.dp(18), k.dp(18), Gravity.CENTER))
            toggle.contentDescription = "Tampilkan rincian transfer"
            toggle.isClickable = true
            toggle.isFocusable = true
            parent.addView(toggle, k.lp(k.dp(36), k.dp(36), ml = 6))
        }

        // ---------- child rows (expanded by default when requested) ----------
        val children = k.column()
        children.setPadding(
            if (flatChildren) 0 else k.dp(52),
            0,
            if (flatChildren) 0 else k.dp(12),
            if (flatChildren) 0 else k.dp(12),
        )
        var expanded = forceExpanded
        children.visibility = if (expanded) View.VISIBLE else View.GONE
        if (!hideToggle) chevron.rotation = if (expanded) 180f else 0f

        fun childRow(
            side: String,
            iconRes: Int,
            tileBg: Int,
            tint: Int,
            titleText: String,
            subtitleText: String,
            amountTextValue: String,
            amountColor: Int,
        ): LinearLayout {
            val child = k.row(Gravity.CENTER_VERTICAL)
            if (!flatChildren) {
                child.background = k.rect(k.SOFT, 12f, ripple = true)
                child.setPadding(k.dp(10), k.dp(9), k.dp(10), k.dp(9))
            } else {
                child.background = null
                child.setPadding(k.dp(16), k.dp(10), k.dp(16), k.dp(10))
            }
            child.addView(k.iconTile(iconRes, tileBg, tint, 30, 10f, 16), k.lp(k.dp(30), k.dp(30), mr = 10))
            val text = k.column()
            text.addView(k.text(titleText, 12f, k.INK, "semi", maxLines = 1), MATCH, WRAP)
            text.addView(k.text(subtitleText, 10.5f, k.MUTED, maxLines = 1), k.lp(MATCH, WRAP, mt = 2))
            child.addView(text, k.lp(0, WRAP, 1f))
            val amt = k.autoSize(
                k.text(amountTextValue, 12f, amountColor, "bold", Gravity.END, maxLines = 1),
                8, 12,
            )
            amt.maxWidth = k.dp((k.screenWidthDp() * 0.34f).toInt())
            child.addView(amt, k.lp(WRAP, WRAP, ml = 6))
            child.isClickable = true
            child.isFocusable = true
            child.setOnClickListener {
                val sideTx = sideTransaction(tx, info, side)
                host.open(
                    id.habung.app.ui.pages.activity.TransactionDetailPage.newInstance(
                        sideTx,
                        side,
                    ),
                )
            }
            return child
        }

        val outAmount = info.amountMinor + info.adminFeeMinor
        val outAmountStr = if (hideAmount) "-Rp••••" else "-" + Ui.idr(outAmount)
        val outSubtitle = if (info.adminFeeMinor > 0L && !hideAmount) {
            "${info.fromName} · biaya admin ${Ui.idr(info.adminFeeMinor)}"
        } else {
            info.fromName
        }
        val inAmountStr = if (hideAmount) "+Rp••••" else "+" + Ui.idr(info.amountMinor)
        val outChild = childRow(
            side = "OUT",
            iconRes = R.drawable.ic_arrow_up,
            tileBg = k.TILE_AMBER,
            tint = k.WARN_DARK,
            titleText = "Uang keluar",
            subtitleText = outSubtitle,
            amountTextValue = outAmountStr,
            amountColor = k.RED,
        )
        val inChild = childRow(
            side = "IN",
            iconRes = R.drawable.ic_arrow_dn,
            tileBg = k.TILE_TEAL,
            tint = k.PRIMARY,
            titleText = "Uang masuk",
            subtitleText = info.toName,
            amountTextValue = inAmountStr,
            amountColor = k.GREEN,
        )
        fun divider() {
            val d = View(k.ctx)
            d.setBackgroundColor(k.LINE)
            val inset = k.dp(if (flatChildren) 16 else 0)
            children.addView(d, k.lp(MATCH, 1, ml = inset, mr = inset))
        }
        if (flatChildren) divider()
        children.addView(outChild, k.lp(MATCH, WRAP))
        if (flatChildren) divider() else children.addView(View(k.ctx), k.lp(MATCH, k.dp(8)))
        children.addView(inChild, k.lp(MATCH, WRAP))

        if (!hideToggle) {
            val toggle = parent.getChildAt(parent.childCount - 1)
            toggle.setOnClickListener {
                expanded = !expanded
                children.visibility = if (expanded) View.VISIBLE else View.GONE
                chevron.animate()
                    .rotation(if (expanded) 180f else 0f)
                    .setDuration(180L)
                    .start()
                toggle.contentDescription = if (expanded) "Sembunyikan rincian transfer" else "Tampilkan rincian transfer"
            }
        }
        parent.isClickable = true
        parent.isFocusable = true
        parent.setOnClickListener {
            // Parent opens the combined transfer detail; the chevron expands the two child rows.
            val combined = try {
                JSONObject(tx.toString()).apply { put("transfer", info.toJson()) }
            } catch (_: Exception) {
                tx
            }
            host.open(id.habung.app.ui.pages.activity.TransactionDetailPage.newInstance(combined))
        }

        outline.addView(parent, MATCH, WRAP)
        outline.addView(children, MATCH, WRAP)
        return outline
    }
}
