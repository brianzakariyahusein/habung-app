package id.habung.app.ui.navigation

/** Bottom navigation destinations (TDD §8.6). */
enum class HabungDestination(val route: String, val label: String) {
    BERANDA("beranda", "Beranda"),
    AKTIVITAS("aktivitas", "Aktivitas"),
    KELOLA("kelola", "Kelola"),
    PROFILE("profile", "Profile"),
}

/** Secondary routes (placeholder). */
object HabungRoutes {
    const val CHAT = "chat"
    const val TRANSACTION_FORM = "transaction/{type}"

    fun transactionForm(type: String): String = "transaction/$type"
}
