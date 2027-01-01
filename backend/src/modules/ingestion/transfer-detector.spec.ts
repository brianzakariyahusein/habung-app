import { describe, expect, it } from 'vitest';
import { detectInternalTransfer } from './transfer-detector';

const gopay = {
  id: 'gopay',
  name: 'GoPay',
  institutionCode: 'GOPAY',
  institutionName: 'GoPay',
  currency: 'IDR',
};
const jago = {
  id: 'jago',
  name: 'Bank Jago',
  institutionCode: 'JAGO',
  institutionName: 'Bank Jago',
  currency: 'IDR',
};
const accounts = [gopay, jago];

describe('internal transfer detection', () => {
  it('detects a GoPay transfer to an initialized Bank Jago account', () => {
    const result = detectInternalTransfer({
      text: 'Transfer Rp100.000 ke Bank Jago berhasil. Saldo GoPay Rp340.500',
      direction: 'EXPENSE',
      sourceAccount: gopay,
      accounts,
    });
    expect(result).not.toBeNull();
    expect(result?.fromAccount.id).toBe('gopay');
    expect(result?.toAccount.id).toBe('jago');
    expect(result?.description).toBe('Transfer GoPay → Bank Jago');
  });

  it('detects the opposite Bank Jago incoming notification as the same transfer direction', () => {
    const result = detectInternalTransfer({
      text: 'Dana masuk Rp100.000 dari GoPay ke rekening Jago kamu',
      direction: 'INCOME',
      sourceAccount: jago,
      accounts,
    });
    expect(result?.fromAccount.id).toBe('gopay');
    expect(result?.toAccount.id).toBe('jago');
  });

  it('does not classify transfers to someone else as internal transfers', () => {
    const result = detectInternalTransfer({
      text: 'Transfer Rp100.000 ke BUDI SANTOSO berhasil. Saldo GoPay Rp340.500',
      direction: 'EXPENSE',
      sourceAccount: gopay,
      accounts,
    });
    expect(result).toBeNull();
  });

  it('does not classify a regular payment mentioned alongside a bank name', () => {
    const result = detectInternalTransfer({
      text: 'Pembayaran Rp50.000 di BANK JAGO berhasil',
      direction: 'EXPENSE',
      sourceAccount: gopay,
      accounts,
    });
    expect(result).toBeNull();
  });

  it('matches top-ups from another owned account', () => {
    const result = detectInternalTransfer({
      text: 'Top up GoPay Rp200.000 dari Bank Jago berhasil',
      direction: 'INCOME',
      sourceAccount: gopay,
      accounts,
    });
    expect(result?.fromAccount.id).toBe('jago');
    expect(result?.toAccount.id).toBe('gopay');
  });
});
