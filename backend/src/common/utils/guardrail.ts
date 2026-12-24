/**
 * Deterministic guardrail (TDD Section 6.16) that blocks AI output from
 * recommending specific investment instruments, allocations, or actions.
 * This runs on input intent as well as every AI-generated text before it is
 * stored or returned to a client.
 */

const INVESTMENT_TERMS =
  '(saham|reksa\\s*dana|reksadana|kripto|crypto|bitcoin|btc|ethereum|eth|emas|gold|obligasi|sbn|deposito|portofolio|investasi|investasi\\s+apa|instrumen)';

const ADVICE_INTENT_PATTERNS: RegExp[] = [
  new RegExp(
    `\\b(rekomendasi|saran|saranin|pilih|pilihin|bagus|untung|cuat|beli|jual|tahan|alokasi|strategi|prediksi|prospek)\\b.{0,40}\\b${INVESTMENT_TERMS}\\b`,
    'i',
  ),
  new RegExp(
    `\\b${INVESTMENT_TERMS}\\b.{0,40}\\b(rekomendasi|saran|saranin|pilih|pilihin|bagus|untung|cuat|beli|jual|tahan|alokasi|strategi|prediksi|prospek)\\b`,
    'i',
  ),
  /\b(should\s+i|what\s+(stock|fund|crypto|coin)|which\s+(stock|fund|crypto|investment)|best\s+investment|is\s+it\s+a\s+good\s+time\s+to\s+(buy|sell))\b/i,
  /\b(saham|reksa\s*dana|kripto|bitcoin|emas)\s+apa\s+yang\s+(bagus|cocok|menguntungkan)\b/i,
];

const OUTPUT_ADVICE_PATTERNS: RegExp[] = [
  new RegExp(
    `\\b(saya\\s+(merekomendasikan|menyarankan)|rekomendasi\\s+saya|sebaiknya\\s+(anda\\s+)?(beli|jual|tahan|alokasikan)|belilah|juallah|alokasikan\\s+\\d+%|i\\s+recommend\\s+(buying|selling|investing)|you\\s+should\\s+(buy|sell|hold))\\b.{0,60}\\b${INVESTMENT_TERMS}\\b`,
    'i',
  ),
  /\b(beli|jual|tahan)\s+(saham|reksa\s*dana|kripto|bitcoin|emas)\s+[A-Z]{3,}/i,
  /\b(past[il]|dijamin|guaranteed)\s+(memberi|memperoleh|menghasilkan|return|imbal\s*hasil|profit)\b/i,
  /\b(target\s+return|perkiraan\s+imbal\s+hasil)\s+\d+/i,
];

export function isInvestmentAdviceRequest(text: string): boolean {
  return ADVICE_INTENT_PATTERNS.some((pattern) => pattern.test(text));
}

export function violatesInvestmentGuardrail(text: string): boolean {
  return OUTPUT_ADVICE_PATTERNS.some((pattern) => pattern.test(text));
}

export const SAFE_INVESTMENT_REPLY =
  'Saya tidak dapat memberikan rekomendasi investasi, memilih instrumen, atau menyarankan aksi beli/jual. Saya bisa membantu mencatat transaksi, merangkum pengeluaran, dan menampilkan data pasar secara deskriptif. Untuk keputusan investasi, pertimbangkan berkonsultasi dengan penasihat keuangan berlisensi.';

export const AI_UNAVAILABLE_REPLY =
  'AI sedang tidak tersedia. Kamu tetap bisa mencatat transaksi lewat formulir manual; isi awal dari pesanmu sudah disiapkan bila memungkinkan.';

export interface GuardrailResult {
  blocked: boolean;
  text: string;
  reason?: 'INVESTMENT_ADVICE_REQUEST' | 'INVESTMENT_ADVICE_OUTPUT';
}

export function applyOutputGuardrail(text: string): GuardrailResult {
  if (violatesInvestmentGuardrail(text)) {
    return { blocked: true, text: SAFE_INVESTMENT_REPLY, reason: 'INVESTMENT_ADVICE_OUTPUT' };
  }
  return { blocked: false, text };
}
