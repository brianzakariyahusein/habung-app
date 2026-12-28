import { describe, expect, it } from 'vitest';
import {
  detectColumnMapping,
  extractField,
  historicalMerchantNormalized,
  normalizeHistoricalType,
  parseAmountValue,
  parseCsv,
  parseFlexibleDate,
} from './csv-parser';

describe('historical CSV parser', () => {
  it('parses quoted cells and detects column aliases', () => {
    const csv = 'Tanggal,Jenis,Nominal,Deskripsi,Kategori\n2026-12-17,Pengeluaran,"Rp25.000","Makan siang, nasi padang",Makan & Minum\n';
    const { headers, rows } = parseCsv(csv);
    expect(headers).toEqual(['tanggal', 'jenis', 'nominal', 'deskripsi', 'kategori']);
    expect(rows).toHaveLength(1);
    const mapping = detectColumnMapping(headers);
    expect(mapping.amount).toBe('nominal');
    expect(extractField(rows[0], mapping, 'description')).toBe('Makan siang, nasi padang');
  });

  it('parses Indonesian dates and amounts', () => {
    expect(parseFlexibleDate('17/12/2026')?.toISOString().slice(0, 10)).toBe('2026-12-17');
    expect(parseFlexibleDate('2026-12-17')?.toISOString().slice(0, 10)).toBe('2026-12-17');
    expect(parseFlexibleDate('not-a-date')).toBeNull();
    expect(parseAmountValue('Rp 1.250.000')).toBe(1250000);
    expect(parseAmountValue('25000')).toBe(25000);
    expect(parseAmountValue('100000')).toBe(100000);
    expect(parseAmountValue('-25.000')).toBe(25000);
    expect(parseAmountValue('abc')).toBeNull();
  });

  it('normalizes transaction types and merchant keys', () => {
    expect(normalizeHistoricalType('pemasukan')).toBe('INCOME');
    expect(normalizeHistoricalType('Debit')).toBe('EXPENSE');
    expect(normalizeHistoricalType('transfer')).toBeNull();
    expect(historicalMerchantNormalized('WARUNG PADANG  ')).toBe(historicalMerchantNormalized('warung padang'));
  });
});
