import { describe, expect, it } from 'vitest';
import { extractFinancialValue } from './parser/extract';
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

describe('revision 2 realistic GoPay/Jago wordings', () => {
  it('detects Jago sending to GoPay using Indonesian transfer verbs', () => {
    for (const text of [
      'Kamu mengirim Rp100.000 ke GoPay berhasil',
      'Transfer Rp100.000 ke GoPay berhasil. Saldo Jago Rp500.000',
      'Rp100.000 telah dikirim ke GoPay',
      'Kamu berhasil transfer Rp100.000 ke GO-PAY',
    ]) {
      const result = detectInternalTransfer({
        text,
        direction: 'EXPENSE',
        sourceAccount: jago,
        accounts,
      });
      expect(result, text).not.toBeNull();
      expect(result?.fromAccount.id).toBe('jago');
      expect(result?.toAccount.id).toBe('gopay');
    }
  });

  it('detects GoPay incoming from Jago even with bank prefix', () => {
    for (const text of [
      'Dana masuk Rp100.000 dari Bank Jago ke GoPay kamu',
      'Kamu menerima Rp100.000 dari Jago. Saldo GoPay Rp500.000',
      'Transfer masuk Rp100.000 dari bank jago',
    ]) {
      const result = detectInternalTransfer({
        text,
        direction: 'INCOME',
        sourceAccount: gopay,
        accounts,
      });
      expect(result, text).not.toBeNull();
      expect(result?.fromAccount.id).toBe('jago');
      expect(result?.toAccount.id).toBe('gopay');
    }
  });

  it('extracts Jago outgoing and GoPay incoming direction from realistic notifications', () => {
    expect(
      extractFinancialValue('Transfer Rp100.000 ke GoPay berhasil').direction,
    ).toBe('EXPENSE');
    expect(
      extractFinancialValue('Dana masuk Rp100.000 dari Bank Jago').direction,
    ).toBe('INCOME');
    expect(
      extractFinancialValue('Kamu menerima transfer Rp100.000 dari Jago').direction,
    ).toBe('INCOME');
  });
});
