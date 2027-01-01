// Date/time helpers. Operational windows are always computed in the user's
// timezone (user_preferences.timezone) and converted to UTC boundaries.

export type PaymentPeriod = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export type BudgetPeriod = 'DAILY' | 'WEEKLY' | 'MONTHLY';

export interface ZonedParts {
  year: number;
  month: number;
  day: number;
  hour: number;
  minute: number;
  second: number;
}

export function parseDateOnly(value: string | Date): Date {
  if (value instanceof Date) {
    return new Date(Date.UTC(value.getUTCFullYear(), value.getUTCMonth(), value.getUTCDate()));
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value.trim());
  if (!match) throw new Error(`Invalid date: ${value}`);
  return new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
}

export function formatDateOnly(value: Date | string): string {
  const date = typeof value === 'string' ? parseDateOnly(value) : value;
  return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, '0')}-${String(
    date.getUTCDate(),
  ).padStart(2, '0')}`;
}

export function addDays(date: Date, days: number): Date {
  return new Date(date.getTime() + days * 86_400_000);
}

export function diffDays(later: Date, earlier: Date): number {
  return Math.floor((later.getTime() - earlier.getTime()) / 86_400_000);
}

export function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

export function getZonedParts(date: Date, timeZone: string): ZonedParts {
  const formatter = new Intl.DateTimeFormat('en-GB', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  });
  const parts = formatter.formatToParts(date);
  const read = (type: Intl.DateTimeFormatPartTypes): number =>
    Number(parts.find((part) => part.type === type)?.value ?? 0);
  return {
    year: read('year'),
    month: read('month'),
    day: read('day'),
    hour: read('hour'),
    minute: read('minute'),
    second: read('second'),
  };
}

export function zonedDateTimeToUtc(
  year: number,
  month: number,
  day: number,
  hour: number,
  minute: number,
  second: number,
  timeZone: string,
): Date {
  const targetAsUtc = Date.UTC(year, month - 1, day, hour, minute, second);
  let guess = targetAsUtc;
  for (let i = 0; i < 3; i++) {
    const parts = getZonedParts(new Date(guess), timeZone);
    const observedAsUtc = Date.UTC(
      parts.year,
      parts.month - 1,
      parts.day,
      parts.hour,
      parts.minute,
      parts.second,
    );
    const diff = observedAsUtc - targetAsUtc;
    if (diff === 0) break;
    guess -= diff;
  }
  return new Date(guess);
}

export function localDateOnly(date: Date, timeZone: string): Date {
  const parts = getZonedParts(date, timeZone);
  return new Date(Date.UTC(parts.year, parts.month - 1, parts.day));
}

export function localMidnightUtc(dateOnly: Date, timeZone: string): Date {
  return zonedDateTimeToUtc(
    dateOnly.getUTCFullYear(),
    dateOnly.getUTCMonth() + 1,
    dateOnly.getUTCDate(),
    0,
    0,
    0,
    timeZone,
  );
}

export function localDayWindowUtc(dateOnly: Date, timeZone: string): { start: Date; end: Date } {
  return {
    start: localMidnightUtc(dateOnly, timeZone),
    end: localMidnightUtc(addDays(dateOnly, 1), timeZone),
  };
}

export function localMonthWindowUtc(now: Date, timeZone: string): { start: Date; end: Date } {
  const parts = getZonedParts(now, timeZone);
  return {
    start: zonedDateTimeToUtc(parts.year, parts.month, 1, 0, 0, 0, timeZone),
    end: zonedDateTimeToUtc(
      parts.month === 12 ? parts.year + 1 : parts.year,
      parts.month === 12 ? 1 : parts.month + 1,
      1,
      0,
      0,
      0,
      timeZone,
    ),
  };
}

export function addMonthsClamped(dateOnly: Date, months: number, anchorDay: number): Date {
  const totalMonths = dateOnly.getUTCFullYear() * 12 + dateOnly.getUTCMonth() + months;
  const year = Math.floor(totalMonths / 12);
  const month = (totalMonths % 12) + 1;
  const day = Math.min(anchorDay, daysInMonth(year, month));
  return new Date(Date.UTC(year, month - 1, day));
}

/**
 * Budget usage window (TDD Section 6.8): DAILY local day, WEEKLY anchored to
 * startDate (7-day intervals), MONTHLY anchored to budgetMonthStartDay.
 */
export function budgetWindowUtc(
  options: {
    periodType: BudgetPeriod;
    startDate: Date;
    endDate?: Date | null;
    now: Date;
    timeZone: string;
  },
): { start: Date; end: Date; periodStart: Date; periodEnd: Date } {
  const { periodType, startDate, now, timeZone } = options;
  const today = localDateOnly(now, timeZone);
  const startDay = parseDateOnly(startDate);

  if (periodType === 'DAILY') {
    const effectiveDay = today < startDay ? startDay : today;
    return {
      ...localDayWindowUtc(effectiveDay, timeZone),
      periodStart: effectiveDay,
      periodEnd: addDays(effectiveDay, 1),
    };
  }

  if (periodType === 'WEEKLY') {
    const rawDiff = diffDays(today, startDay);
    const weeks = rawDiff < 0 ? 0 : Math.floor(rawDiff / 7);
    const periodStart = addDays(startDay, weeks * 7);
    const periodEnd = addDays(periodStart, 7);
    return {
      start: localMidnightUtc(periodStart, timeZone),
      end: localMidnightUtc(periodEnd, timeZone),
      periodStart,
      periodEnd,
    };
  }

  // MONTHLY: cycle anchored to budget_month_start_day (1-28 in user preferences).
  const todayParts = getZonedParts(now, timeZone);
  const startDayOfMonth = Math.min(
    28,
    Math.max(1, options.startDate ? startDay.getUTCDate() : 1),
  );
  // The service passes the user's budget_month_start_day through startDate fallback.
  const monthAnchor = (options as { monthStartDay?: number }).monthStartDay ?? startDayOfMonth;

  let year = todayParts.year;
  let month = todayParts.month;
  if (todayParts.day < monthAnchor) {
    month -= 1;
    if (month === 0) {
      month = 12;
      year -= 1;
    }
  }
  const periodStart = new Date(Date.UTC(year, month - 1, monthAnchor));
  const nextMonth = month === 12 ? 1 : month + 1;
  const nextYear = month === 12 ? year + 1 : year;
  const periodEnd = new Date(Date.UTC(nextYear, nextMonth - 1, monthAnchor));

  const effectiveStartDate = startDay > periodStart && startDay < periodEnd ? startDay : periodStart;
  const effectiveStartDay =
    effectiveStartDate > periodStart && effectiveStartDate < periodEnd
      ? effectiveStartDate
      : periodStart;

  return {
    start: localMidnightUtc(effectiveStartDay, timeZone),
    end: localMidnightUtc(periodEnd, timeZone),
    periodStart: effectiveStartDay,
    periodEnd,
  };
}

export function budgetWindowWithPreference(
  options: {
    periodType: BudgetPeriod;
    startDate: Date;
    endDate?: Date | null;
    now: Date;
    timeZone: string;
    weekStart: 'MONDAY' | 'SUNDAY';
    budgetMonthStartDay: number;
  },
): { start: Date; end: Date; periodStart: Date; periodEnd: Date } {
  const { periodType, startDate, now, timeZone, budgetMonthStartDay } = options;
  if (periodType === 'MONTHLY') {
    const todayParts = getZonedParts(now, timeZone);
    const anchor = Math.min(28, Math.max(1, budgetMonthStartDay));
    let year = todayParts.year;
    let month = todayParts.month;
    if (todayParts.day < anchor) {
      month -= 1;
      if (month === 0) {
        month = 12;
        year -= 1;
      }
    }
    const periodStart = new Date(Date.UTC(year, month - 1, anchor));
    const nextMonth = month === 12 ? 1 : month + 1;
    const nextYear = month === 12 ? year + 1 : year;
    const periodEnd = new Date(Date.UTC(nextYear, nextMonth - 1, anchor));
    const budgetStart = parseDateOnly(startDate);
    const effectiveStart =
      budgetStart > periodStart && budgetStart < periodEnd ? budgetStart : periodStart;
    return {
      start: localMidnightUtc(effectiveStart, timeZone),
      end: localMidnightUtc(periodEnd, timeZone),
      periodStart: effectiveStart,
      periodEnd,
    };
  }
  return budgetWindowUtc({ ...options, now, timeZone });
}

export function nextDueDate(
  startDate: Date,
  period: PaymentPeriod,
  today: Date,
): Date {
  const anchor = parseDateOnly(startDate);
  const target = parseDateOnly(today);

  if (period === 'DAILY') {
    const diff = diffDays(target, anchor);
    return diff <= 0 ? anchor : addDays(anchor, diff);
  }
  if (period === 'WEEKLY') {
    const diff = diffDays(target, anchor);
    const weeks = diff <= 0 ? 0 : Math.ceil(diff / 7);
    return addDays(anchor, weeks * 7);
  }
  if (period === 'MONTHLY') {
    const anchorDay = anchor.getUTCDate();
    let candidate = anchor;
    let k = 0;
    // Monthly/yearly routines show the NEXT upcoming occurrence, so landing on
    // the due date itself rolls forward to the following period (e.g. a monthly
    // routine starting 31 Dec shows 31 Jan next, not 31 Dec again).
    while (candidate <= target && k < 2400) {
      k += 1;
      const totalMonths =
        anchor.getUTCFullYear() * 12 + anchor.getUTCMonth() + k;
      const year = Math.floor(totalMonths / 12);
      const month = (totalMonths % 12) + 1;
      candidate = new Date(
        Date.UTC(year, month - 1, Math.min(anchorDay, daysInMonth(year, month))),
      );
    }
    return candidate;
  }
  // YEARLY
  const anchorMonth = anchor.getUTCMonth() + 1;
  const anchorDay = anchor.getUTCDate();
  let candidate = anchor;
  let k = 0;
  while (candidate <= target && k < 200) {
    k += 1;
    const year = anchor.getUTCFullYear() + k;
    candidate = new Date(
      Date.UTC(year, anchorMonth - 1, Math.min(anchorDay, daysInMonth(year, anchorMonth))),
    );
  }
  return candidate;
}

export function monthlyEstimate(amountMinor: number, period: PaymentPeriod): number {
  switch (period) {
    case 'DAILY':
      return Math.round(amountMinor * 30);
    case 'WEEKLY':
      return Math.round((amountMinor * 52) / 12);
    case 'MONTHLY':
      return amountMinor;
    case 'YEARLY':
      return Math.round(amountMinor / 12);
  }
}
