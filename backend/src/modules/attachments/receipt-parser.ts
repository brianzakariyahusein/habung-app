import { normalizeNumber } from '../ingestion/parser/extract';

export interface ReceiptExtraction {
  merchant: string | null;
  totalMinor: number | null;
  occurredAt: string | null;
  categoryHint: string | null;
  lineItems: string[];
  confidence: {
    merchant: number;
    total: number;
    date: number;
    category: number;
  };
  aggregateConfidence: number;
  needsManualEntry: boolean;
  requiresConfirmation: true;
  rawText: string;
}

const CATEGORY_HINTS: Array<{ name: string; pattern: RegExp }> = [
  { name: 'Makan & Minum', pattern: /\b(resto|restoran|warung|kafe|cafe|kopi|coffee|bakery|makan|minum|nasi|ayam|bakso|mie)\b/i },
  { name: 'Belanja', pattern: /\b(minimarket|supermarket|indomaret|alfamart|market|toko|belanja|store)\b/i },
  { name: 'Transportasi', pattern: /\b(bensin|bbm|pertalite|pertamax|parkir|tol|taksi|ojek|transport)\b/i },
  { name: 'Kesehatan', pattern: /\b(apotek|apotik|klinik|rumah sakit|obat|dokter)\b/i },
  { name: 'Tagihan & Utilitas', pattern: /\b(listrik|pln|pdam|internet|wifi|pulsa|tagihan)\b/i },
  { name: 'Hiburan', pattern: /\b(bioskop|cinema|netflix|spotify|hiburan|game)\b/i },
];

export function extractReceipt(text: string): ReceiptExtraction {
  const normalized = text.replace(/\r\n/g, '\n').trim();
  const lines = normalized
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
  const rawText = normalized;

  const merchant = lines[0] && !/^(total|struk|receipt|invoice|nota)\b/i.test(lines[0]) ? lines[0].slice(0, 120) : null;

  let totalRaw: string | null = null;
  const totalPatterns = [
    /(?:grand\s*total|total\s*(?:bayar|belanja|pembayaran)?|jumlah\s*(?:total|bayar)?|total)\s*[:=]?\s*(?:rp\.?\s*)?([\d.,]+)/i,
    /(?:bayar|tunai|amount)\s*[:=]?\s*(?:rp\.?\s*)?([\d.,]+)/i,
  ];
  for (const pattern of totalPatterns) {
    const match = normalized.match(pattern);
    if (match) {
      totalRaw = match[1];
      break;
    }
  }
  let totalMinor: number | null = null;
  if (totalRaw) {
    const parsed = normalizeNumber(totalRaw);
    if (parsed !== null && parsed > 0) totalMinor = Math.round(parsed);
  }
  if (totalMinor === null) {
    // Fallback: largest standalone formatted amount on the receipt.
    const amounts = [...normalized.matchAll(/(?:rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+)/gi)]
      .map((match) => normalizeNumber(match[1]))
      .filter((value): value is number => value !== null && value > 0);
    if (amounts.length > 0) totalMinor = Math.round(Math.max(...amounts));
  }

  let occurredAt: string | null = null;
  const numericDate = normalized.match(/\b(\d{1,2})[/-](\d{1,2})[/-](\d{4})\b/);
  if (numericDate) {
    const day = Number(numericDate[1]);
    const month = Number(numericDate[2]);
    const year = Number(numericDate[3]);
    const date = new Date(Date.UTC(year, month - 1, day));
    if (!Number.isNaN(date.getTime()) && month >= 1 && month <= 12 && day >= 1 && day <= 31) {
      occurredAt = date.toISOString().slice(0, 10);
    }
  }
  if (!occurredAt) {
    const isoDate = normalized.match(/\b(\d{4})-(\d{2})-(\d{2})\b/);
    if (isoDate) occurredAt = `${isoDate[1]}-${isoDate[2]}-${isoDate[3]}`;
  }

  const categoryHint = CATEGORY_HINTS.find((item) => item.pattern.test(normalized))?.name ?? null;
  const lineItems = lines.filter((line) => /\d/.test(line) && !/total/i.test(line)).slice(0, 20);

  const confidence = {
    merchant: merchant ? 0.75 : 0,
    total: totalMinor !== null ? (totalRaw ? 0.85 : 0.5) : 0,
    date: occurredAt ? 0.8 : 0.2,
    category: categoryHint ? 0.7 : 0.2,
  };
  const aggregateConfidence =
    Math.round((confidence.merchant * 0.25 + confidence.total * 0.45 + confidence.date * 0.2 + confidence.category * 0.1) * 10000) /
    10000;

  return {
    merchant,
    totalMinor,
    occurredAt,
    categoryHint,
    lineItems,
    confidence,
    aggregateConfidence,
    needsManualEntry: totalMinor === null || aggregateConfidence < 0.6,
    requiresConfirmation: true,
    rawText,
  };
}
