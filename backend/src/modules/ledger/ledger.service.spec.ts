import { TransactionType } from '@prisma/client';
import { describe, expect, it } from 'vitest';
import { transactionEffect } from './ledger.service';

describe('ledger transaction effects (TDD 6.1)', () => {
  it('increases balance for INCOME and TRANSFER_IN', () => {
    expect(transactionEffect(TransactionType.INCOME, 250000n)).toBe(250000n);
    expect(transactionEffect(TransactionType.TRANSFER_IN, 100000n)).toBe(100000n);
  });

  it('decreases balance for EXPENSE and TRANSFER_OUT', () => {
    expect(transactionEffect(TransactionType.EXPENSE, 25000n)).toBe(-25000n);
    expect(transactionEffect(TransactionType.TRANSFER_OUT, 100000n)).toBe(-100000n);
  });

  it('keeps an internal transfer net-neutral across both legs', () => {
    const amount = 100000n;
    const net = transactionEffect(TransactionType.TRANSFER_OUT, amount) + transactionEffect(TransactionType.TRANSFER_IN, amount);
    expect(net).toBe(0n);
  });

  it('keeps large minor-unit amounts exact', () => {
    const amount = 9_000_000_000_000_000n;
    expect(transactionEffect(TransactionType.EXPENSE, amount)).toBe(-9_000_000_000_000_000n);
  });
});
