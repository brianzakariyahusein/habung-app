import { describe, expect, it } from 'vitest';
import {
  applyOutputGuardrail,
  isInvestmentAdviceRequest,
  SAFE_INVESTMENT_REPLY,
  violatesInvestmentGuardrail,
} from './guardrail';

describe('investment advice guardrail', () => {
  it.each([
    'Rekomendasi saham yang bagus buat pemula apa ya?',
    'Menurutmu reksa dana apa yang cocok untuk saya?',
    'Sebaiknya beli bitcoin sekarang atau tunggu?',
    'Which stock should I buy this year?',
    'Apakah emas bagus untuk investasi sekarang?',
  ])('blocks investment advice requests: %s', (input) => {
    expect(isInvestmentAdviceRequest(input)).toBe(true);
  });

  it.each([
    'Catat pengeluaran makan siang 25.000',
    'Berapa total pengeluaran saya bulan ini?',
    'Tampilkan riwayat harga BBCA',
    'Tolong buatkan ringkasan arus kas minggu lalu',
  ])('allows ordinary finance requests: %s', (input) => {
    expect(isInvestmentAdviceRequest(input)).toBe(false);
  });

  it('replaces prohibited AI output with the safe reply', () => {
    const raw = 'Saya merekomendasikan beli saham BBCA sekarang karena dijamin untung.';
    expect(violatesInvestmentGuardrail(raw)).toBe(true);
    const result = applyOutputGuardrail(raw);
    expect(result.blocked).toBe(true);
    expect(result.reason).toBe('INVESTMENT_ADVICE_OUTPUT');
    expect(result.text).toBe(SAFE_INVESTMENT_REPLY);
  });

  it('keeps descriptive non-advice output unchanged', () => {
    const raw = 'Pengeluaran terbesar bulan ini ada di kategori Makan & Minum.';
    const result = applyOutputGuardrail(raw);
    expect(result.blocked).toBe(false);
    expect(result.text).toBe(raw);
  });
});
