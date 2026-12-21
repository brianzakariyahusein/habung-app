package id.habung.app.ui.chat

import androidx.compose.runtime.Composable
import id.habung.app.ui.components.PlaceholderScreen

/**
 * AI Chat & Voice (M15) — placeholder.
 * TODO: chat session, transaction draft review/confirm (cash always explicit),
 * voice transcript input, manual-entry fallback, investment-advice refusal (TDD §8.7).
 */
@Composable
fun ChatScreen() {
    PlaceholderScreen(
        title = "AI Chat",
        description = "TODO(M15): chat/voice transaction -> draft -> confirmation before posting.",
    )
}
