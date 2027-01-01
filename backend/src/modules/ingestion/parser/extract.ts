// Core value extraction shared by notification and email parsers.
// Ported from the testing/harness-extract spike (TDD Section 8.8) and aligned
// with the ingestion pipeline in TDD Sections 6.4-6.6.

export type Direction = 'INCOME' | 'EXPENSE' | 'TRANSFER';

export interface FieldConfidence {
  amount: number;
  direction: number;
  occurredAt: number;
  account: number;
  merchant: number;
}

export interface Extraction {
  amountMinor: number | null;
  currency: 'IDR';
  direction: Direction | null;
  merchant: string | null;
  occurredAt: Date | null;
  confidence: FieldConfidence;
  aggregateConfidence: number;
}

// Default aggregate weights (TDD Section 6.5). Calibrated via fixtures.
export const WEIGHTS: FieldConfidence = {
  amount: 0.35,
  direction: 0.2,
  occurredAt: 0.2,
  account: 0.15,
  merchant: 0.1,
};

export const CRITICAL_FIELDS: Array<keyof FieldConfidence> = [
  'amount',
  'direction',
  'occurredAt',
  'account',
];

export const PARSER_VERSION = '2026.12.3';

export interface ExtractContext {
  occurredAt?: Date;
  sourceKnown?: boolean;
}

const WITHDRAWAL_RE = /\b(tarik\s*tunai|penarikan\s*(?:tunai)?|withdrawal)\b/i;
// Top-ups / balance fills add money to the connected e-wallet account.
const TOPUP_RE = /\b(top\s*up|topup|isi\s*saldo|tambah\s*saldo|isi\s+dompet)\b/i;
// Transfers that explicitly land in the user's own account/wallet are incoming
// for the connected account even when the text also has sender verbs like
// "mengirim"/"kirim" ("Budi mengirim Rp50.000 ke GoPay kamu").
const INCOMING_TRANSFER_RE =
  /\b(transfer\s+masuk|dana\s+masuk|uang\s+masuk|kiriman\s+masuk|incoming\s+transfer|received\s+transfer)\b/i;
const OWN_ACCOUNT_RE =
  /\bke\s+(?:(?:akun|dompet|saldo|rekening)\s+)?(?:[a-z][a-z0-9'-]*\s+)?(?:kamu|anda|milikmu)\b/i;
const INCOME_RE =
  /\b(masuk|diterima|menerima|terima|bertambah|cashback|cash\s*back|refund|kredit|received|gaji|pendapatan|incoming|mendapat|mendapatkan)\b/i;
const EXPENSE_RE =
  /\b(dibayar|membayar|bayar|dibeli|membeli|pembelian|belanja|pembayaran|payment|paid|berhasil|terdebite|debit|terpotong|dipotong|terkirim|dikirim|ditransfer|mengirim|kirim|sent|beli|pengeluaran|transfer\s+keluar|transfer\s+ke|qris)\b/i;

const MONTHS: Record<string, number> = {
  jan: 1,
  feb: 2,
  mar: 3,
  apr: 4,
  mei: 5,
  may: 5,
  jun: 6,
  jul: 7,
  agu: 8,
  ags: 8,
  aug: 8,
  sep: 9,
  oct: 10,
  okt: 10,
  nov: 11,
  des: 12,
  dec: 12,
};

export function normalizeNumber(raw: string): number | null {
  const groups = raw.split(/[.,]/).filter((group) => group !== '');
  if (groups.length === 0) return null;
  if (groups.length === 1) {
    const value = Number(groups[0]);
    return Number.isFinite(value) ? value : null;
  }
  // Indonesian thousands separator when the trailing group has exactly 3 digits.
  const last = groups[groups.length - 1];
  if (groups.length > 1 && last.length === 3) {
    const value = Number(groups.join(''));
    return Number.isFinite(value) ? value : null;
  }
  const value = Number(groups.slice(0, -1).join('') + (groups.length > 1 ? `.${last}` : ''));
  return Number.isFinite(value) ? value : null;
}

export function parseAmountFromText(text: string): { minor: number; confidence: number } | null {
  const prefixed = text.match(/(?:Rp\.?|IDR)\s*([\d.,]+)/i);
  if (prefixed) {
    const value = normalizeNumber(prefixed[1]);
    if (value !== null && value > 0) return { minor: Math.round(value), confidence: 0.95 };
  }
  const bare = text.match(/(?<![\d.,%])(\d{1,3}(?:[.,]\d{3})+)(?![\d.,%])/);
  if (bare) {
    const value = normalizeNumber(bare[1]);
    if (value !== null && value > 0) return { minor: Math.round(value), confidence: 0.85 };
  }
  return null;
}

const STRONG_EXPENSE_RE =
  /\b(dibayar|membayar|bayar|dibeli|membeli|pembelian|pembayaran|payment|paid|terdebite|debit|terpotong|dipotong|terkirim|dikirim|ditransfer|mengirim|kirim|sent|beli|transfer\s+keluar|transfer\s+ke|qris)\b/i;

function parseDirection(text: string): { direction: Direction | null; confidence: number } {
  if (WITHDRAWAL_RE.test(text)) return { direction: 'TRANSFER', confidence: 0.9 };
  // Explicit incoming patterns win over generic sender verbs so transfers from
  // an unconnected account into the connected one are never recorded negative.
  if (INCOMING_TRANSFER_RE.test(text) || OWN_ACCOUNT_RE.test(text)) {
    return { direction: 'INCOME', confidence: 0.9 };
  }
  const topUp = TOPUP_RE.test(text);
  if (topUp) return { direction: 'INCOME', confidence: 0.9 };
  const income = INCOME_RE.test(text);
  const expense = EXPENSE_RE.test(text);
  if (income && expense) {
    // "Kamu berhasil menerima Rp..." mixes the generic success word with an
    // explicit income verb: trust the explicit verb unless the text really has
    // both an incoming and an outgoing transaction (e.g. payment + cashback).
    const strongExpense = STRONG_EXPENSE_RE.test(text);
    const strongIncome = INCOME_RE.test(text.replace(/\bberhasil\b/gi, ''));
    if (strongIncome && !strongExpense) return { direction: 'INCOME', confidence: 0.9 };
    if (strongExpense && !strongIncome) return { direction: 'EXPENSE', confidence: 0.9 };
    return { direction: null, confidence: 0.5 };
  }
  if (income) return { direction: 'INCOME', confidence: 0.9 };
  if (expense) return { direction: 'EXPENSE', confidence: 0.9 };
  return { direction: null, confidence: 0.3 };
}

function parseMerchant(text: string): { merchant: string | null; confidence: number } {
  const labelled = text.match(/merchant\s*[:=]\s*([^\n]+)/i);
  if (labelled) return { merchant: labelled[1].trim(), confidence: 0.8 };
  const afterPreposition = text.match(
    /(?:\bdi|\bke|\bto|\buntuk|\bdari)\s+([A-Z0-9][A-Za-z0-9&'-]*(?:\s+[A-Z0-9][A-Za-z0-9&'-]*){0,4})/,
  );
  if (afterPreposition) return { merchant: afterPreposition[1].trim(), confidence: 0.9 };
  return { merchant: null, confidence: 0.2 };
}

function parseDate(text: string): Date | null {
  const numeric = text.match(/\b(\d{1,2})[/-](\d{1,2})[/-](\d{4})\b/);
  if (numeric) {
    const date = new Date(
      Date.UTC(Number(numeric[3]), Number(numeric[2]) - 1, Number(numeric[1])),
    );
    return Number.isNaN(date.getTime()) ? null : date;
  }
  const named = text.match(/\b(\d{1,2})\s+([A-Za-z]{3,9})\.?\s+(\d{4})\b/);
  if (named) {
    const month = MONTHS[named[2].slice(0, 3).toLowerCase()];
    if (month) {
      return new Date(Date.UTC(Number(named[3]), month - 1, Number(named[1])));
    }
  }
  return null;
}

export function extractFinancialValue(text: string, ctx: ExtractContext = {}): Extraction {
  const amount = parseAmountFromText(text);
  const direction = parseDirection(text);
  const merchant = parseMerchant(text);
  const parsedDate = parseDate(text);
  const occurredAt = parsedDate ?? ctx.occurredAt ?? null;

  const confidence: FieldConfidence = {
    amount: amount?.confidence ?? 0,
    direction: direction.confidence,
    occurredAt: parsedDate ? 0.95 : occurredAt ? 0.9 : 0.3,
    account: ctx.sourceKnown ? 0.9 : 0.4,
    merchant: merchant.confidence,
  };

  // Merchant is optional: when it cannot be extracted, redistribute its weight
  // over the critical fields instead of permanently pushing receipts without
  // a merchant name (e.g. GoPay top-ups / generic payments) below the auto-post threshold.
  const merchantUsable = confidence.merchant >= 0.5;
  const activeWeights = Object.entries(WEIGHTS).filter(([field]) => field !== 'merchant' || merchantUsable);
  const totalWeight = activeWeights.reduce((sum, [, weight]) => sum + weight, 0);
  const weighted = activeWeights.reduce(
    (sum, [field, weight]) => sum + weight * confidence[field as keyof FieldConfidence],
    0,
  );
  const aggregateConfidence = totalWeight > 0 ? weighted / totalWeight : 0;

  return {
    amountMinor: amount?.minor ?? null,
    currency: 'IDR',
    direction: direction.direction,
    merchant: merchant.merchant,
    occurredAt,
    confidence,
    aggregateConfidence: Math.round(aggregateConfidence * 10000) / 10000,
  };
}
