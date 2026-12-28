import { describe, expect, it } from 'vitest';
import { scoreDuplicate } from './dedupe';

const base = {
  amountMinor: 25000,
  type: 'EXPENSE' as const,
  occurredAt: new Date('2026-12-17T11:20:00Z'),
  description: 'WARUNG PADANG',
  accountId: 'account-1',
  institutionCode: 'BCA',
  sourceReference: null,
};

describe('cross-source duplicate scoring (TDD 6.6)', () => {
  it('returns null when amount or direction differs', () => {
    expect(
      scoreDuplicate({ ...base, amountMinor: 26000 }, base, 1440),
    ).toBeNull();
    expect(scoreDuplicate({ ...base, type: 'INCOME' }, base, 1440)).toBeNull();
  });

  it('returns null outside the time window', () => {
    const existing = { ...base, occurredAt: new Date('2026-12-15T11:20:00Z') };
    expect(scoreDuplicate(base, existing, 1440)).toBeNull();
  });

  it('treats an exact source reference as a perfect match within the window', () => {
    const result = scoreDuplicate(
      { ...base, sourceReference: 'REF-123' },
      { ...base, sourceReference: 'REF-123', occurredAt: new Date('2026-12-17T11:25:00Z') },
      1440,
    );
    expect(result?.score).toBe(1);
    expect(result?.referenceExact).toBe(true);
  });

  it('scores notification and email for the same payment highly', () => {
    const existing = {
      ...base,
      occurredAt: new Date('2026-12-17T11:22:00Z'),
      description: 'Warung Padang',
      accountId: null,
    };
    const result = scoreDuplicate(
      { ...base, accountId: null, description: 'WARUNG PADANG' },
      existing,
      1440,
    );
    expect(result).not.toBeNull();
    expect(result!.score).toBeGreaterThanOrEqual(0.7);
  });

  it('scores unrelated merchants on the same amount lower', () => {
    const result = scoreDuplicate(
      { ...base, description: 'TOKO BANGUNAN JAYA', accountId: null, institutionCode: null },
      {
        ...base,
        description: 'WARUNG PADANG',
        accountId: null,
        institutionCode: null,
        occurredAt: new Date('2026-12-17T18:00:00Z'),
      },
      1440,
    );
    expect(result).not.toBeNull();
    expect(result!.score).toBeLessThan(0.7);
  });
});
