// Kotlin port of src/extract.ts + src/ingest.ts (TDD §6.3/§6.4) — kept in sync manually
// until the real backend/Android split exists. Single source of truth: the TS harness tests.
package id.habung.extracttest

import java.util.Calendar
import java.util.Date
import java.util.TimeZone

enum class Direction { INCOME, EXPENSE, TRANSFER }

data class FieldConfidence(
    val amount: Double,
    val direction: Double,
    val occurredAt: Double,
    val account: Double,
    val merchant: Double,
)

data class Extraction(
    val amountMinor: Long?,
    val currency: String,
    val direction: Direction?,
    val merchant: String?,
    val occurredAt: Date?,
    val confidence: FieldConfidence,
    val aggregateConfidence: Double,
)

data class IngestResult(val status: String, val reason: String?, val extraction: Extraction?)

// TDD §6.4 default weights — config-driven, calibrated through fixtures (§14.2).
private val WEIGHTS = listOf(
    "amount" to 0.35,
    "direction" to 0.20,
    "occurredAt" to 0.20,
    "account" to 0.15,
    "merchant" to 0.10,
)

private const val AUTO_POST_THRESHOLD = 0.85

// Spike outcome (§14.2); config-driven so coverage grows without app releases.
// Package IDs verified against Play Store listings (2026-12-19).
val ALLOWED_PACKAGES: Set<String> = setOf(
    // banks
    "com.bca", // BCA mobile
    "com.bca.mybca.omni.android", // myBCA
    "id.bmri.livin", // Livin' by Mandiri
    "id.co.bri.brimo", // BRImo
    "src.com.bni", // BNI Mobile Banking
    "id.co.cimbniaga.mobile.android", // OCTO by CIMB Niaga
    "net.myinfosys.PermataMobileX", // Permata ME
    "com.jago.digitalBanking", // Bank Jago
    "id.co.bankbkemobile.digitalbank", // SeaBank
    "co.id.bankbsi.superapp", // BYOND by BSI
    "id.co.btn.mobilebanking.android", // bale by BTN
    "com.alloapp.yump", // Allo Bank
    "com.btpn.dc", // Jenius
    "com.bnc.finance", // BNC Digital
    // e-wallets
    "com.gojek.gopay", // GoPay
    "com.gojek.app", // Gojek
    "id.dana", // DANA
    "ovo.id", // OVO
    "com.shopeepay.id", // ShopeePay
    "com.telkom.mwallet", // LinkAja
    "id.flip", // Flip
)

val ALLOWED_EMAIL_DOMAINS: Set<String> = setOf(
    "bca.co.id",
    "gopay.com",
    "bankmandiri.co.id",
    "bri.co.id",
    "bni.co.id",
    "cimbniaga.co.id",
    "permatabank.com",
    "jago.com",
    "seabank.co.id",
    "bankbsi.co.id",
    "btn.co.id",
    "allobank.com",
    "btpn.com",
    "jenius.com",
    "bankneocommerce.co.id",
    "dana.id",
    "ovo.id",
    "shopeepay.co.id",
    "linkaja.id",
    "flip.id",
)

fun isAllowedPackage(packageName: String): Boolean = packageName in ALLOWED_PACKAGES

// Subdomains of an allowed domain (e.g. notif.bca.co.id) are allowed too.
fun isAllowedEmailSender(sender: String): Boolean {
    val domain = sender.substringAfter('@', "").lowercase()
    if (domain.isEmpty()) return false
    return ALLOWED_EMAIL_DOMAINS.any { allowed -> domain == allowed || domain.endsWith(".$allowed") }
}

private val WITHDRAWAL_RE =
    Regex("""\b(tarik\s*tunai|penarikan\s*(?:tunai)?|withdrawal)\b""", RegexOption.IGNORE_CASE)
private val INCOME_RE =
    Regex("""\b(masuk|diterima|terima|cashback|cash\s*back|refund|kredit|received|gaji)\b""", RegexOption.IGNORE_CASE)
private val EXPENSE_RE =
    Regex("""\b(dibayar|dibeli|pembayaran|payment|paid|berhasil|terdebite|debit|terkirim|sent|beli|top\s*?up|isi\s*saldo)\b""", RegexOption.IGNORE_CASE)
private val AMOUNT_PREFIXED_RE = Regex("""Rp\.?\s*([\d.,]+)""", RegexOption.IGNORE_CASE)
private val AMOUNT_BARE_RE = Regex("""(?<![\d.,%])(\d{1,3}(?:[.,]\d{3})+)(?![\d.,%])""")
private val MERCHANT_LABELLED_RE = Regex("""merchant\s*[:=]\s*([^\n]+)""", RegexOption.IGNORE_CASE)
private val MERCHANT_AFTER_PREP_RE =
    Regex("""(?:\bdi|\bke|\bto|\buntuk|\bdari)\s+([A-Z0-9][A-Za-z0-9&'-]*(?:\s+[A-Z0-9][A-Za-z0-9&'-]*){0,4})""")
private val DATE_NUMERIC_RE = Regex("""\b(\d{1,2})[/\-](\d{1,2})[/\-](\d{4})\b""")
private val DATE_NAMED_RE = Regex("""\b(\d{1,2})\s+([A-Za-z]{3,9})\.?\s+(\d{4})\b""")

private val MONTHS = mapOf(
    "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "may" to 5, "jun" to 6,
    "jul" to 7, "agu" to 8, "ags" to 8, "aug" to 8, "sep" to 9, "oct" to 10, "okt" to 10,
    "nov" to 11, "des" to 12, "dec" to 12,
)

private fun normalizeNumber(raw: String): Double? {
    val groups = raw.split('.', ',').filter { it.isNotEmpty() }
    if (groups.isEmpty()) return null
    // shortcut: trailing 3-digit group = Indonesian thousands separator (25.000 = 25000);
    // otherwise the last separator is decimal. Revisit if a currency with decimals is added.
    val last = groups.last()
    if (groups.size > 1 && last.length == 3) return groups.joinToString("").toDoubleOrNull()
    val head = groups.dropLast(1).joinToString("")
    val value = if (groups.size > 1) "$head.$last" else head
    return value.toDoubleOrNull()
}

private fun parseAmount(text: String): Pair<Long, Double>? {
    AMOUNT_PREFIXED_RE.find(text)?.let { match ->
        normalizeNumber(match.groupValues[1])?.takeIf { it > 0 }?.let {
            return Pair(Math.round(it), 0.95)
        }
    }
    // Bare grouped number without Rp prefix ("25.000"); % and decimals excluded.
    AMOUNT_BARE_RE.find(text)?.let { match ->
        normalizeNumber(match.groupValues[1])?.takeIf { it > 0 }?.let {
            return Pair(Math.round(it), 0.85)
        }
    }
    return null
}

private fun parseDirection(text: String): Pair<Direction?, Double> {
    if (WITHDRAWAL_RE.containsMatchIn(text)) return Direction.TRANSFER to 0.9
    val income = INCOME_RE.containsMatchIn(text)
    val expense = EXPENSE_RE.containsMatchIn(text)
    return when {
        income && expense -> null to 0.5 // ambiguous => review
        income -> Direction.INCOME to 0.9
        expense -> Direction.EXPENSE to 0.9
        else -> null to 0.3
    }
}

private fun parseMerchant(text: String): Pair<String?, Double> {
    MERCHANT_LABELLED_RE.find(text)?.let { return it.groupValues[1].trim() to 0.8 }
    MERCHANT_AFTER_PREP_RE.find(text)?.let { return it.groupValues[1].trim() to 0.9 }
    return null to 0.2
}

private fun utcDateOrNull(year: Int, month1Based: Int, day: Int): Date? {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    cal.clear()
    cal.set(year, month1Based - 1, day, 0, 0, 0)
    // lenient Calendar rolls over (31/02 -> 03/03); mirror the TS NaN check.
    return if (cal.get(Calendar.MONTH) == month1Based - 1 && cal.get(Calendar.DAY_OF_MONTH) == day) {
        cal.time
    } else {
        null
    }
}

private fun parseDate(text: String): Date? {
    DATE_NUMERIC_RE.find(text)?.let { match ->
        return utcDateOrNull(
            match.groupValues[3].toInt(),
            match.groupValues[2].toInt(),
            match.groupValues[1].toInt(),
        )
    }
    DATE_NAMED_RE.find(text)?.let { match ->
        MONTHS[match.groupValues[2].take(3).lowercase()]?.let { month ->
            return utcDateOrNull(match.groupValues[3].toInt(), month, match.groupValues[1].toInt())
        }
    }
    return null
}

data class ExtractContext(val occurredAt: Date? = null, val sourceKnown: Boolean = false)

fun extractFinancialValue(text: String, ctx: ExtractContext = ExtractContext()): Extraction {
    val amount = parseAmount(text)
    val (direction, directionConfidence) = parseDirection(text)
    val (merchant, merchantConfidence) = parseMerchant(text)
    val parsedDate = parseDate(text)
    val occurredAt = parsedDate ?: ctx.occurredAt

    val confidence = FieldConfidence(
        amount = amount?.second ?: 0.0,
        direction = directionConfidence,
        occurredAt = if (parsedDate != null) 0.95 else if (occurredAt != null) 0.9 else 0.3,
        account = if (ctx.sourceKnown) 0.9 else 0.4,
        merchant = merchantConfidence,
    )

    val weightFor = mapOf(
        "amount" to confidence.amount,
        "direction" to confidence.direction,
        "occurredAt" to confidence.occurredAt,
        "account" to confidence.account,
        "merchant" to confidence.merchant,
    )
    val aggregate = WEIGHTS.sumOf { (field, weight) -> weight * (weightFor[field] ?: 0.0) }

    return Extraction(
        amountMinor = amount?.first,
        currency = "IDR",
        direction = direction,
        merchant = merchant,
        occurredAt = occurredAt,
        confidence = confidence,
        aggregateConfidence = Math.round(aggregate * 10000) / 10000.0,
    )
}

fun ingestNotification(packageName: String, text: String, postTime: Date?): IngestResult {
    if (!isAllowedPackage(packageName)) return IngestResult("REJECTED", "UNALLOWED_PACKAGE", null)
    return decide(text, ExtractContext(occurredAt = postTime, sourceKnown = true))
}

fun ingestEmail(sender: String, subject: String?, body: String): IngestResult {
    if (!isAllowedEmailSender(sender)) return IngestResult("REJECTED", "UNALLOWED_SENDER", null)
    return decide("${subject ?: ""}\n$body", ExtractContext(sourceKnown = true))
}

// Shared email text (ACTION_SEND from Gmail etc.): sender is unknown,
// the user sharing it explicitly is treated as intent.
fun ingestSharedText(text: String): IngestResult = decide(text, ExtractContext(sourceKnown = true))

private fun decide(text: String, ctx: ExtractContext): IngestResult {
    val extraction = extractFinancialValue(text, ctx)

    if (extraction.amountMinor == null && extraction.direction == null) {
        return IngestResult("REJECTED", "NO_FINANCIAL_CONTENT", extraction) // FR-037
    }
    // Withdrawal wording yields a TRANSFER draft to Cash; destination unconfirmed => review (TDD §6.2).
    if (extraction.direction == Direction.TRANSFER) {
        return IngestResult("PENDING_REVIEW", "TRANSFER_DESTINATION_UNCONFIRMED", extraction)
    }
    val threshold = AUTO_POST_THRESHOLD
    val criticalOk =
        extraction.confidence.amount >= threshold &&
        extraction.confidence.direction >= threshold &&
        extraction.confidence.occurredAt >= threshold &&
        extraction.confidence.account >= threshold
    return if (!criticalOk || extraction.aggregateConfidence < threshold) {
        IngestResult("PENDING_REVIEW", "LOW_CONFIDENCE", extraction) // FR-033
    } else {
        IngestResult("POSTED", null, extraction) // FR-032 / AC-08
    }
}