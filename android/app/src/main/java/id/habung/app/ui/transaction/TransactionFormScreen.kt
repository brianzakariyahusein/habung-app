package id.habung.app.ui.transaction

import androidx.compose.runtime.Composable
import id.habung.app.ui.components.PlaceholderScreen

/**
 * Transaction form (M3) — placeholder.
 * @param type expected values: "income" (Pemasukan), "expense" (Pengeluaran), "transfer".
 * TODO: amount/account/category/date/description, receipt attachment, idempotency key.
 */
@Composable
fun TransactionFormScreen(type: String) {
    PlaceholderScreen(
        title = when (type) {
            "income" -> "Pemasukan"
            "transfer" -> "Transfer"
            else -> "Pengeluaran"
        },
        description = "TODO(M3): transaction form ($type) + validation + offline outbox.",
    )
}
