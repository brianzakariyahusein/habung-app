package id.habung.app.domain.model

/**
 * Example transaction draft model for manual/OCR/chat flows (TDD §6.12, §7.3).
 * TODO(M3/M15): replace string fields with proper enums/value objects and validation.
 */
data class TransactionDraft(
    val type: String,
    val amountMinor: Long,
    val currency: String = "IDR",
    val accountId: String? = null,
    val categoryId: String? = null,
    val occurredAt: String? = null,
    val description: String? = null,
    val isCash: Boolean = false,
    val requiresConfirmation: Boolean = true,
)
