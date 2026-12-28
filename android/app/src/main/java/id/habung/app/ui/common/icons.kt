package id.habung.app.ui.common

import id.habung.app.R

/** Maps backend icon keys (categories, savings goals, accounts, card styles) to drawables. */
object Icons {
    fun category(name: String?): Int = when (name?.trim()?.lowercase()) {
        "utensils", "food", "makanan", "restaurant" -> R.drawable.ic_utensils
        "car", "transport", "transportasi" -> R.drawable.ic_car
        "bag", "shopping", "shopping-bag", "belanja", "cart", "briefcase" -> R.drawable.ic_bag
        "zap", "listrik", "bill", "tagihan", "utilities" -> R.drawable.ic_zap
        "receipt" -> R.drawable.ic_nav_activity
        "coffee", "kopi", "drink" -> R.drawable.ic_coffee
        "gift", "hadiah" -> R.drawable.ic_gift
        "heart", "heart-pulse", "kesehatan", "health" -> R.drawable.ic_heart
        "tv", "film", "hiburan", "entertainment" -> R.drawable.ic_tv
        "plane", "travel", "liburan" -> R.drawable.ic_plane
        "home", "rumah", "house" -> R.drawable.ic_nav_home
        "phone", "pulsa", "internet" -> R.drawable.ic_phone
        "wallet", "dompet" -> R.drawable.ic_wallet
        "target" -> R.drawable.ic_target
        "trending-up", "trending" -> R.drawable.ic_trending
        "graduation-cap" -> R.drawable.ic_nav_activity
        "ellipsis" -> R.drawable.ic_dot
        "savings", "tabungan", "shield", "dana" -> R.drawable.ic_savings
        else -> R.drawable.ic_tag
    }

    /** Savings goal icon keys used by the "Target baru" form. */
    val SAVINGS_KEYS = listOf("target", "plane", "home", "gift", "heart", "savings")

    /** Category form icon keys (6 x 2 grid in "Kategori baru"). */
    val CATEGORY_KEYS = listOf(
        "utensils", "car", "bag", "zap", "heart", "tv",
        "coffee", "gift", "phone", "home", "plane", "wallet",
    )

    val CARD_ICON_KEYS = listOf("wallet", "card", "star")

    fun cardIcon(name: String?): Int = when (name) {
        "card" -> R.drawable.ic_card
        "star" -> R.drawable.ic_star
        else -> R.drawable.ic_wallet
    }

    fun accountTileBg(institutionCode: String?): Int = when (institutionCode?.uppercase()) {
        "BCA" -> 0xFFE7EEFA.toInt()
        "GOPAY", "OVO", "DANA", "SHOPEEPAY" -> 0xFFDEF3ED.toInt()
        "MANDIRI", "BRI", "BNI", "CIMB" -> 0xFFF4EBD8.toInt()
        else -> 0xFFEAF2E6.toInt()
    }

    /** Gradient pair for a wallet card preview. */
    fun walletGradient(code: String?, fallbackColor: String? = null): Pair<Int, Int> {
        return when (code?.uppercase()) {
            "BCA" -> Pair(0xFF7D2A3B.toInt(), 0xFF310E1B.toInt())
            "GOPAY" -> Pair(0xFF0A626C.toInt(), 0xFF073748.toInt())
            "MANDIRI" -> Pair(0xFF194272.toInt(), 0xFF0C1F3D.toInt())
            "BRI" -> Pair(0xFF0A4C9B.toInt(), 0xFF062B5C.toInt())
            "BNI" -> Pair(0xFFE0632A.toInt(), 0xFF7A2E0C.toInt())
            "DANA" -> Pair(0xFF1479D6.toInt(), 0xFF0A3F78.toInt())
            "OVO" -> Pair(0xFF5B3B9E.toInt(), 0xFF2C1B56.toInt())
            else -> {
                val base = try {
                    android.graphics.Color.parseColor(fallbackColor)
                } catch (_: Exception) {
                    0xFF0B4A3C.toInt()
                }
                val alpha = (base ushr 24) and 0xFF
                val opaque = if (alpha == 0) base or 0xFF000000.toInt() else base
                Pair(opaque, darkenHex(opaque, 0.5f))
            }
        }
    }

    private fun darkenHex(color: Int, factor: Float): Int {
        val r = (android.graphics.Color.red(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (android.graphics.Color.green(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (android.graphics.Color.blue(color) * (1f - factor)).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(r, g, b)
    }

    fun accountTypeLabel(type: String?): String = when (type?.uppercase()) {
        "DEBIT" -> "Rekening bank"
        "EWALLET" -> "E-wallet"
        "CASH" -> "Tunai"
        "CREDIT" -> "Kartu kredit"
        else -> "Akun lain"
    }

    fun accountTypeShort(type: String?): String = when (type?.uppercase()) {
        "DEBIT" -> "Rekening"
        "EWALLET" -> "E-wallet"
        "CASH" -> "Tunai"
        "CREDIT" -> "Kredit"
        else -> "Lainnya"
    }

    fun periodLabel(periodType: String?): String = when (periodType?.uppercase()) {
        "DAILY" -> "Harian"
        "WEEKLY" -> "Mingguan"
        "MONTHLY" -> "Bulanan"
        "YEARLY" -> "Tahunan"
        else -> periodType.orEmpty()
    }

    fun assetTypeLabel(assetType: String?): String = when (assetType?.uppercase()) {
        "STOCK" -> "Saham"
        "MUTUAL_FUND" -> "Reksa dana"
        "CRYPTO" -> "Kripto"
        "GOLD" -> "Emas"
        "INDEX" -> "Indeks"
        else -> assetType.orEmpty()
    }

    fun assetTileBg(assetType: String?): Int = when (assetType?.uppercase()) {
        "STOCK" -> 0xFFE7EEFA.toInt()
        "MUTUAL_FUND" -> 0xFFE0F1E9.toInt()
        "GOLD" -> 0xFFFBF0D9.toInt()
        "CRYPTO" -> 0xFFFBE5E0.toInt()
        "INDEX" -> 0xFFE7EEFA.toInt()
        else -> 0xFFEAF2E6.toInt()
    }

    fun assetIcon(assetType: String?): Int = when (assetType?.uppercase()) {
        "STOCK" -> R.drawable.ic_bars
        "MUTUAL_FUND" -> R.drawable.ic_trending
        "GOLD" -> R.drawable.ic_coin
        "CRYPTO" -> R.drawable.ic_pulse
        "INDEX" -> R.drawable.ic_bars
        else -> R.drawable.ic_trending
    }

    fun assetTint(assetType: String?): Int = when (assetType?.uppercase()) {
        "STOCK" -> 0xFF2F5FA8.toInt()
        "MUTUAL_FUND" -> 0xFF0B6B52.toInt()
        "GOLD" -> 0xFFA8610A.toInt()
        "CRYPTO" -> 0xFFC0392B.toInt()
        else -> 0xFF005541.toInt()
    }
}

/** Transaction amount / colour conventions shared by Beranda and Aktivitas. */
object TxFormat {
    fun amount(type: String, amountMinor: Long): String = when (type.uppercase()) {
        "INCOME", "TRANSFER_IN" -> "+" + Ui.idr(amountMinor)
        "EXPENSE", "TRANSFER_OUT" -> "-" + Ui.idr(amountMinor)
        else -> Ui.idr(amountMinor)
    }

    fun color(type: String, k: Kit): Int = when (type.uppercase()) {
        "INCOME" -> k.GREEN
        "EXPENSE" -> k.RED
        "TRANSFER_OUT" -> k.INK
        "TRANSFER_IN" -> k.PRIMARY
        else -> k.INK
    }

    fun icon(type: String, categoryIcon: String?): Int = when (type.uppercase()) {
        "TRANSFER_IN", "TRANSFER_OUT" -> R.drawable.ic_swap
        "INCOME" -> if (categoryIcon.isNullOrBlank()) R.drawable.ic_arrow_dn else Icons.category(categoryIcon)
        else -> if (categoryIcon.isNullOrBlank()) R.drawable.ic_bag else Icons.category(categoryIcon)
    }

    fun subtitle(type: String, accountName: String?, categoryName: String?): String {
        val kind = when (type.uppercase()) {
            "TRANSFER_IN", "TRANSFER_OUT" -> "Transfer"
            else -> categoryName?.takeIf { it.isNotBlank() } ?: when (type.uppercase()) {
                "INCOME" -> "Pemasukan"
                "EXPENSE" -> "Pengeluaran"
                else -> type
            }
        }
        return if (accountName.isNullOrBlank()) kind else "$accountName · $kind"
    }
}
