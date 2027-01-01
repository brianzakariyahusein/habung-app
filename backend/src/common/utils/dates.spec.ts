import { describe, expect, it } from 'vitest';
import {
  addMonthsClamped,
  budgetWindowWithPreference,
  localDayWindowUtc,
  localMonthWindowUtc,
  monthlyEstimate,
  nextDueDate,
  parseDateOnly,
  zonedDateTimeToUtc,
} from './dates';

describe('timezone-aware windows', () => {
  it('computes local month boundaries in Asia/Jakarta (UTC+7)', () => {
    const window = localMonthWindowUtc(new Date('2026-12-17T11:20:00Z'), 'Asia/Jakarta');
    expect(window.start.toISOString()).toBe('2026-11-30T17:00:00.000Z');
    expect(window.end.toISOString()).toBe('2026-12-31T17:00:00.000Z');
  });

  it('computes local day windows in Asia/Jakarta', () => {
    const window = localDayWindowUtc(parseDateOnly('2026-12-17'), 'Asia/Jakarta');
    expect(window.start.toISOString()).toBe('2026-12-16T17:00:00.000Z');
    expect(window.end.toISOString()).toBe('2026-12-17T17:00:00.000Z');
  });

  it('converts local midnight to UTC', () => {
    expect(zonedDateTimeToUtc(2026, 12, 17, 0, 0, 0, 'Asia/Jakarta').toISOString()).toBe(
      '2026-12-16T17:00:00.000Z',
    );
  });
});

describe('budget windows (TDD 6.8)', () => {
  it('anchors monthly budget window to preference budgetMonthStartDay', () => {
    const window = budgetWindowWithPreference({
      periodType: 'MONTHLY',
      startDate: parseDateOnly('2026-01-01'),
      now: new Date('2026-12-05T05:00:00Z'),
      timeZone: 'Asia/Jakarta',
      weekStart: 'MONDAY',
      budgetMonthStartDay: 25,
    });
    // On 5 Dec local time, the cycle that started 25 Nov is active.
    expect(window.periodStart.toISOString().slice(0, 10)).toBe('2026-11-25');
    expect(window.periodEnd.toISOString().slice(0, 10)).toBe('2026-12-25');
    expect(window.start.toISOString()).toBe('2026-11-24T17:00:00.000Z');
    expect(window.end.toISOString()).toBe('2026-12-24T17:00:00.000Z');
  });

  it('uses weekly 7-day cycles anchored to startDate', () => {
    const window = budgetWindowWithPreference({
      periodType: 'WEEKLY',
      startDate: parseDateOnly('2026-12-03'),
      now: new Date('2026-12-17T05:00:00Z'),
      timeZone: 'Asia/Jakarta',
      weekStart: 'MONDAY',
      budgetMonthStartDay: 1,
    });
    expect(window.periodStart.toISOString().slice(0, 10)).toBe('2026-12-17');
    expect(window.periodEnd.toISOString().slice(0, 10)).toBe('2026-12-24');
  });

  it('uses daily local day window', () => {
    const window = budgetWindowWithPreference({
      periodType: 'DAILY',
      startDate: parseDateOnly('2026-12-01'),
      now: new Date('2026-12-17T05:00:00Z'),
      timeZone: 'Asia/Jakarta',
      weekStart: 'MONDAY',
      budgetMonthStartDay: 1,
    });
    expect(window.periodStart.toISOString().slice(0, 10)).toBe('2026-12-17');
    expect(window.start.toISOString()).toBe('2026-12-16T17:00:00.000Z');
  });
});

describe('payment routines (TDD 6.10)', () => {
  it('rolls monthly next due date with clamping', () => {
    const due = nextDueDate(parseDateOnly('2026-01-31'), 'MONTHLY', parseDateOnly('2026-02-01'));
    expect(due.toISOString().slice(0, 10)).toBe('2026-02-28');
  });

  it('returns the same or next future occurrence', () => {
    expect(
      nextDueDate(parseDateOnly('2026-01-01'), 'WEEKLY', parseDateOnly('2026-01-01'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2026-01-01');
    expect(
      nextDueDate(parseDateOnly('2026-01-01'), 'WEEKLY', parseDateOnly('2026-01-02'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2026-01-08');
  });

  it('rolls monthly/yearly routines forward when today is the billing date', () => {
    expect(
      nextDueDate(parseDateOnly('2026-12-31'), 'MONTHLY', parseDateOnly('2026-12-31'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2027-01-31');
    expect(
      nextDueDate(parseDateOnly('2026-01-31'), 'MONTHLY', parseDateOnly('2026-01-31'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2026-02-28');
    expect(
      nextDueDate(parseDateOnly('2026-01-31'), 'MONTHLY', parseDateOnly('2026-02-28'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2026-03-31');
    expect(
      nextDueDate(parseDateOnly('2026-12-31'), 'YEARLY', parseDateOnly('2026-12-31'))
        .toISOString()
        .slice(0, 10),
    ).toBe('2027-12-31');
  });

  it('clamps month addition', () => {
    expect(addMonthsClamped(parseDateOnly('2026-01-31'), 1, 31).toISOString().slice(0, 10)).toBe(
      '2026-02-28',
    );
  });

  it('estimates monthly totals per period', () => {
    expect(monthlyEstimate(100_000, 'DAILY')).toBe(3_000_000);
    expect(monthlyEstimate(100_000, 'WEEKLY')).toBe(433_333);
    expect(monthlyEstimate(100_000, 'MONTHLY')).toBe(100_000);
    expect(monthlyEstimate(120_000, 'YEARLY')).toBe(10_000);
  });
});
