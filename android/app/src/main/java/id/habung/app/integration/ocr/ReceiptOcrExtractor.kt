package id.habung.app.integration.ocr

/**
 * Receipt/bill OCR contract placeholder (M5, TDD §6.3.3, §8.4).
 *
 * TODO: implement with CameraX / photo picker + ML Kit Text Recognition v2 on-device,
 * compress image before upload, and send OCR text to POST /v1/receipts/extract.
 * Uncertain fields must never be auto-posted.
 */
interface ReceiptOcrExtractor {
    suspend fun extractText(imageUri: String): String
}
