import { describe, expect, it } from 'vitest';
import { extractReceipt } from './receipt-parser';

describe('receipt deterministic extraction (TDD 6.9)', () => {
  it('extracts merchant, total, date and category hint', () => {
    const result = extractReceipt(
      ['WARUNG PADANG', 'Tanggal: 17/12/2026', 'Nasi Rendang Rp25.000', 'Es Teh Rp5.000', 'TOTAL Rp30.000'].join(
        '\n',
      ),
    );
    expect(result.merchant).toBe('WARUNG PADANG');
    expect(result.totalMinor).toBe(30000);
    expect(result.occurredAt).toBe('2026-12-17');
    expect(result.requiresConfirmation).toBe(true);
    expect(result.needsManualEntry).toBe(false);
  });

  it('falls back to the largest formatted amount when total label is absent', () => {
    const result = extractReceipt('INDOMARET\nSusu Rp18.000\nRoti Rp12.000');
    expect(result.totalMinor).toBe(18000);
    expect(result.categoryHint).toBe('Belanja');
    expect(result.requiresConfirmation).toBe(true);
  });

  it('flags manual entry when no amount can be extracted', () => {
    const result = extractReceipt('Struk tanpa nominal\nTerima kasih');
    expect(result.totalMinor).toBeNull();
    expect(result.needsManualEntry).toBe(true);
    expect(result.requiresConfirmation).toBe(true);
  });
});
