import { Injectable } from '@nestjs/common';
import {
  NotificationType,
  PaymentRoutineStatus,
  Prisma,
  ReminderType,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { Errors } from '../../common/errors';
import {
  addDays,
  daysInMonth,
  diffDays,
  formatDateOnly,
  localDateOnly,
  monthlyEstimate,
  nextDueDate,
  parseDateOnly,
} from '../../common/utils/dates';
import { normalizeMerchantKey } from '../../common/utils/merchant';
import {
  TRANSACTION_PUBLIC_INCLUDE,
  presentTransactionRow,
} from '../../common/utils/transaction-presenter';
import { PrismaService } from '../../prisma/prisma.service';
import { CategoriesService } from '../categories/categories.service';
import {
  AcceptRoutineSuggestionDto,
  CreatePaymentRoutineDto,
  UpdatePaymentRoutineDto,
  UpdatePaymentRoutinePreferencesDto,
} from './dto/payment-routines.dto';

@Injectable()
export class PaymentRoutinesService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly categories: CategoriesService,
  ) {}

  async list(userId: string, includeArchived = false) {
    const context = await this.getContext(userId);
    const routines = await this.prisma.paymentRoutine.findMany({
      where: { userId, ...(includeArchived ? {} : { status: { not: PaymentRoutineStatus.ARCHIVED } }) },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
      orderBy: [{ nextDueDate: 'asc' }, { createdAt: 'asc' }],
    });
    return routines.map((routine) => this.present(routine, context.today));
  }

  async get(userId: string, id: string) {
    const context = await this.getContext(userId);
    const routine = await this.findOwned(userId, id);
    return this.present(routine, context.today);
  }

  /** Routine detail + matching payment history in one request. */
  async detailOverview(userId: string, id: string) {
    const context = await this.getContext(userId);
    const routine = await this.findOwned(userId, id);
    const name = routine.name.trim();
    const match: Prisma.TransactionWhereInput[] = [];
    if (name) {
      match.push({ description: { contains: name, mode: 'insensitive' } });
    }
    if (routine.categoryId && routine.amountMinor > 0n) {
      match.push({ categoryId: routine.categoryId, amountMinor: routine.amountMinor });
    }
    if (routine.sourceTransactionId) {
      match.push({ id: routine.sourceTransactionId });
    }
    const rows =
      match.length === 0
        ? []
        : await this.prisma.transaction.findMany({
            where: {
              userId,
              type: TransactionType.EXPENSE,
              status: TransactionStatus.POSTED,
              occurredAt: { gte: parseDateOnly(routine.startDate) },
              OR: match,
            },
            include: TRANSACTION_PUBLIC_INCLUDE,
            orderBy: [{ occurredAt: 'desc' }, { id: 'desc' }],
            take: 50,
          });
    const paidMinor = rows.reduce((sum, row) => sum + Number(row.amountMinor), 0);
    return {
      routine: this.present(routine, context.today),
      paymentSummary: {
        count: rows.length,
        totalPaidMinor: paidMinor,
        lastPaidAt: rows[0]?.occurredAt ?? null,
      },
      transactions: { data: rows.map((row) => presentTransactionRow(row)) },
    };
  }

  async create(userId: string, dto: CreatePaymentRoutineDto, autoDetected = false, sourceTransactionId?: string) {
    if (dto.categoryId) await this.categories.assertUsable(this.prisma, userId, dto.categoryId);
    const context = await this.getContext(userId);
    const startDate = parseDateOnly(dto.startDate);
    const due = nextDueDate(startDate, dto.periodType, context.today);
    const routine = await this.prisma.paymentRoutine.create({
      data: {
        userId,
        name: dto.name.trim(),
        amountMinor: BigInt(dto.amountMinor),
        currency: (dto.currency ?? context.currency).toUpperCase(),
        periodType: dto.periodType,
        startDate,
        nextDueDate: due,
        categoryId: dto.categoryId ?? null,
        reminder7dEnabled: dto.reminder7dEnabled ?? true,
        reminder1dEnabled: dto.reminder1dEnabled ?? true,
        autoDetected,
        sourceTransactionId: sourceTransactionId ?? null,
        status: PaymentRoutineStatus.ACTIVE,
      },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.present(routine, context.today);
  }

  async update(userId: string, id: string, dto: UpdatePaymentRoutineDto) {
    const existing = await this.findOwned(userId, id);
    if (dto.categoryId) await this.categories.assertUsable(this.prisma, userId, dto.categoryId);
    const context = await this.getContext(userId);
    const periodType = dto.periodType ?? existing.periodType;
    const startDate = dto.startDate ? parseDateOnly(dto.startDate) : parseDateOnly(existing.startDate);
    const status = dto.status ?? existing.status;
    const shouldRecalculate =
      dto.startDate !== undefined ||
      dto.periodType !== undefined ||
      (dto.status === PaymentRoutineStatus.ACTIVE && existing.status !== PaymentRoutineStatus.ACTIVE);
    const routine = await this.prisma.paymentRoutine.update({
      where: { id },
      data: {
        ...(dto.name !== undefined ? { name: dto.name.trim() } : {}),
        ...(dto.amountMinor !== undefined ? { amountMinor: BigInt(dto.amountMinor) } : {}),
        ...(dto.periodType !== undefined ? { periodType: dto.periodType } : {}),
        ...(dto.startDate !== undefined ? { startDate } : {}),
        ...(dto.categoryId !== undefined ? { categoryId: dto.categoryId } : {}),
        ...(dto.reminder7dEnabled !== undefined ? { reminder7dEnabled: dto.reminder7dEnabled } : {}),
        ...(dto.reminder1dEnabled !== undefined ? { reminder1dEnabled: dto.reminder1dEnabled } : {}),
        ...(dto.status !== undefined ? { status: dto.status } : {}),
        ...(shouldRecalculate && status !== PaymentRoutineStatus.ARCHIVED
          ? { nextDueDate: nextDueDate(startDate, periodType, context.today) }
          : {}),
      },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.present(routine, context.today);
  }

  async archive(userId: string, id: string) {
    await this.findOwned(userId, id);
    const context = await this.getContext(userId);
    const routine = await this.prisma.paymentRoutine.update({
      where: { id },
      data: { status: PaymentRoutineStatus.ARCHIVED },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.present(routine, context.today);
  }

  async summary(userId: string) {
    const context = await this.getContext(userId);
    return this.buildSummary(userId, context);
  }

  /** Combined payload for the routines tab so summary and preferences share one context lookup. */
  async overview(userId: string) {
    const context = await this.getContext(userId);
    const summary = await this.buildSummary(userId, context);
    return {
      ...summary,
      preferences: this.preferencesFromContext(context),
    };
  }

  private async buildSummary(
    userId: string,
    context: { today: Date; paymentRoutinesEnabled: boolean; currency: string },
  ) {
    const routines = await this.prisma.paymentRoutine.findMany({
      where: { userId, status: PaymentRoutineStatus.ACTIVE },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
      orderBy: [{ nextDueDate: 'asc' }, { name: 'asc' }],
    });
    const items = routines.map((routine) => this.present(routine, context.today));
    const monthlyEstimateMinor = items.reduce(
      (sum, item) => sum + monthlyEstimate(Number(item.amountMinor), item.periodType),
      0,
    );
    return {
      enabled: context.paymentRoutinesEnabled,
      currency: context.currency,
      monthlyEstimateMinor,
      activeCount: items.length,
      nextBills: items,
    };
  }

  async getPreferences(userId: string) {
    return this.preferencesFromContext(await this.getContext(userId));
  }

  private preferencesFromContext(context: {
    paymentRoutinesEnabled: boolean;
    reminder7dEnabled: boolean;
    reminder1dEnabled: boolean;
  }) {
    return {
      paymentRoutinesEnabled: context.paymentRoutinesEnabled,
      reminder7dEnabled: context.reminder7dEnabled,
      reminder1dEnabled: context.reminder1dEnabled,
    };
  }

  async updatePreferences(userId: string, dto: UpdatePaymentRoutinePreferencesDto) {
    await this.prisma.userPreference.upsert({
      where: { userId },
      create: { userId, paymentRoutinesEnabled: dto.paymentRoutinesEnabled ?? true },
      update:
        dto.paymentRoutinesEnabled !== undefined
          ? { paymentRoutinesEnabled: dto.paymentRoutinesEnabled }
          : {},
    });
    const updates: Array<[ReminderType, boolean | undefined]> = [
      [ReminderType.PAYMENT_ROUTINE_7D, dto.reminder7dEnabled],
      [ReminderType.PAYMENT_ROUTINE_1D, dto.reminder1dEnabled],
    ];
    for (const [type, enabled] of updates) {
      if (enabled === undefined) continue;
      await this.prisma.reminderPreference.upsert({
        where: { userId_type: { userId, type } },
        create: { userId, type, enabled },
        update: { enabled },
      });
    }
    return this.getPreferences(userId);
  }

  async suggestions(userId: string) {
    const context = await this.getContext(userId);
    const from = new Date(Date.now() - 90 * 86_400_000);
    const expenses = await this.prisma.transaction.findMany({
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        occurredAt: { gte: from },
      },
      orderBy: { occurredAt: 'asc' },
    });
    const groups = new Map<
      string,
      { amountMinor: bigint; description: string | null; categoryId: string | null; transactions: typeof expenses }
    >();
    for (const tx of expenses) {
      const key = `${normalizeMerchantKey(tx.description)}:${tx.amountMinor.toString()}`;
      if (normalizeMerchantKey(tx.description) === 'unknown') continue;
      const existing = groups.get(key);
      if (existing) existing.transactions.push(tx);
      else {
        groups.set(key, {
          amountMinor: tx.amountMinor,
          description: tx.description,
          categoryId: tx.categoryId,
          transactions: [tx],
        });
      }
    }
    const suggestions = [];
    for (const group of groups.values()) {
      if (group.transactions.length < 2) continue;
      const dates = group.transactions.map((tx) => localDateOnly(tx.occurredAt, context.timeZone));
      const diffs: number[] = [];
      for (let i = 1; i < dates.length; i++) diffs.push(diffDays(dates[i], dates[i - 1]));
      const averageDiff = diffs.reduce((sum, diff) => sum + diff, 0) / diffs.length;
      let periodType: 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY' | null = null;
      if (averageDiff >= 0.5 && averageDiff <= 1.5) periodType = 'DAILY';
      else if (averageDiff >= 6 && averageDiff <= 8) periodType = 'WEEKLY';
      else if (averageDiff >= 25 && averageDiff <= 35) periodType = 'MONTHLY';
      else if (averageDiff >= 350 && averageDiff <= 380) periodType = 'YEARLY';
      if (!periodType) continue;
      const latest = group.transactions[group.transactions.length - 1];
      suggestions.push({
        id: latest.id,
        name: latest.description ?? 'Pembayaran Rutin',
        amountMinor: group.amountMinor,
        periodType,
        categoryId: latest.categoryId,
        occurrences: group.transactions.length,
        averageIntervalDays: Math.round(averageDiff * 10) / 10,
        confidence: Math.min(0.95, 0.6 + group.transactions.length * 0.1),
        sourceTransactionId: latest.id,
        firstOccurredAt: group.transactions[0].occurredAt,
        lastOccurredAt: latest.occurredAt,
      });
    }
    return { data: suggestions, empty: suggestions.length === 0 };
  }

  async acceptSuggestion(userId: string, transactionId: string, dto: AcceptRoutineSuggestionDto) {
    const transaction = await this.prisma.transaction.findFirst({
      where: {
        id: transactionId,
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
      },
    });
    if (!transaction) throw Errors.notFound('Suggestion source transaction not found');
    const periodType = dto.periodType ?? PaymentPeriodGuesser.monthly;
    const context = await this.getContext(userId);
    const startDate = formatDateOnly(localDateOnly(transaction.occurredAt, context.timeZone));
    return this.create(
      userId,
      {
        name: dto.name ?? transaction.description ?? 'Pembayaran Rutin',
        amountMinor: Number(transaction.amountMinor),
        periodType,
        startDate,
        categoryId: dto.categoryId ?? transaction.categoryId ?? undefined,
        reminder7dEnabled: true,
        reminder1dEnabled: true,
      },
      true,
      transaction.id,
    );
  }

  /**
   * Rolls active routines forward and emits 7-day / 1-day reminders exactly once
   * per due date using reminder_deliveries unique keys. Executed by the worker.
   */
  async rollAndGenerateReminders(now = new Date()): Promise<{ remindersCreated: number }> {
    const prefs = await this.prisma.userPreference.findMany({
      select: {
        userId: true,
        timezone: true,
        paymentRoutinesEnabled: true,
      },
    });
    const prefByUser = new Map(prefs.map((pref) => [pref.userId, pref]));
    const routines = await this.prisma.paymentRoutine.findMany({
      where: { status: PaymentRoutineStatus.ACTIVE },
    });
    let remindersCreated = 0;

    for (const routine of routines) {
      const pref = prefByUser.get(routine.userId);
      if (pref && pref.paymentRoutinesEnabled === false) continue;
      const timeZone = pref?.timezone ?? 'Asia/Jakarta';
      const today = localDateOnly(now, timeZone);
      const due = nextDueDate(parseDateOnly(routine.startDate), routine.periodType, today);
      if (formatDateOnly(due) !== formatDateOnly(routine.nextDueDate)) {
        await this.prisma.paymentRoutine.update({
          where: { id: routine.id },
          data: { nextDueDate: due },
        });
      }

      const routineCreatedDate = localDateOnly(routine.createdAt, timeZone);
      const checks: Array<{ type: ReminderType; days: number; enabled: boolean; suffix: string }> = [
        {
          type: ReminderType.PAYMENT_ROUTINE_7D,
          days: 7,
          enabled: routine.reminder7dEnabled,
          suffix: '7D',
        },
        {
          type: ReminderType.PAYMENT_ROUTINE_1D,
          days: 1,
          enabled: routine.reminder1dEnabled,
          suffix: '1D',
        },
      ];

      for (const check of checks) {
        if (!check.enabled) continue;
        const reminderPref = await this.prisma.reminderPreference.findUnique({
          where: { userId_type: { userId: routine.userId, type: check.type } },
        });
        if (reminderPref && !reminderPref.enabled) continue;
        const reminderDate = addDays(due, -check.days);
        if (diffDays(reminderDate, today) !== 0) continue;
        // Routine created after the reminder date: skip the earlier 7-day reminder.
        if (routineCreatedDate > reminderDate) continue;

        const periodKey = `PAYMENT_ROUTINE:${routine.id}:${formatDateOnly(due)}:${check.suffix}`;
        try {
          await this.prisma.$transaction(async (tx) => {
            await tx.reminderDelivery.create({
              data: {
                userId: routine.userId,
                reminderType: `PAYMENT_ROUTINE_${check.suffix}`,
                periodKey,
                status: 'SENT',
                scheduledFor: now,
                sentAt: new Date(),
              },
            });
            await tx.notification.create({
              data: {
                userId: routine.userId,
                type: NotificationType.PAYMENT_ROUTINE_DUE,
                title: `Pembayaran rutin: ${routine.name}`,
                body: `${routine.name} sebesar Rp${Number(routine.amountMinor).toLocaleString('id-ID')} jatuh tempo dalam ${check.days} hari (${formatDateOnly(due)}).`,
                dataJson: {
                  paymentRoutineId: routine.id,
                  dueDate: formatDateOnly(due),
                  daysBefore: check.days,
                },
              },
            });
          });
          remindersCreated += 1;
        } catch (error) {
          if (
            !(error instanceof Prisma.PrismaClientKnownRequestError) ||
            error.code !== 'P2002'
          ) {
            throw error;
          }
        }
      }
    }
    return { remindersCreated };
  }

  private async getContext(userId: string) {
    const prefs = await this.prisma.userPreference.findUnique({ where: { userId } });
    const timeZone = prefs?.timezone ?? 'Asia/Jakarta';
    const today = localDateOnly(new Date(), timeZone);
    const reminder7 = await this.prisma.reminderPreference.findUnique({
      where: { userId_type: { userId, type: ReminderType.PAYMENT_ROUTINE_7D } },
    });
    const reminder1 = await this.prisma.reminderPreference.findUnique({
      where: { userId_type: { userId, type: ReminderType.PAYMENT_ROUTINE_1D } },
    });
    return {
      timeZone,
      today,
      currency: prefs?.currency ?? 'IDR',
      paymentRoutinesEnabled: prefs?.paymentRoutinesEnabled ?? true,
      reminder7dEnabled: reminder7?.enabled ?? true,
      reminder1dEnabled: reminder1?.enabled ?? true,
    };
  }

  private async findOwned(userId: string, id: string) {
    const routine = await this.prisma.paymentRoutine.findFirst({
      where: { id, userId },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    if (!routine) throw Errors.notFound('Payment routine not found');
    return routine;
  }

  private present(
    routine: Prisma.PaymentRoutineGetPayload<{
      include: { category: { select: { id: true; name: true; icon: true; color: true; type: true } } };
    }>,
    today: Date,
  ) {
    // Recompute from startDate so a stored stale value (e.g. next bill still
    // showing today's date for a routine starting today) is always corrected.
    const due = nextDueDate(parseDateOnly(routine.startDate), routine.periodType, today);
    const daysUntilDue = diffDays(due, today);
    return {
      id: routine.id,
      name: routine.name,
      amountMinor: routine.amountMinor,
      currency: routine.currency,
      periodType: routine.periodType,
      startDate: formatDateOnly(routine.startDate),
      nextDueDate: formatDateOnly(due),
      daysUntilDue,
      dueSoon: daysUntilDue <= 7,
      categoryId: routine.categoryId,
      category: routine.category,
      reminder7dEnabled: routine.reminder7dEnabled,
      reminder1dEnabled: routine.reminder1dEnabled,
      autoDetected: routine.autoDetected,
      sourceTransactionId: routine.sourceTransactionId,
      status: routine.status,
      monthlyEstimateMinor: monthlyEstimate(Number(routine.amountMinor), routine.periodType),
      createdAt: routine.createdAt,
      updatedAt: routine.updatedAt,
    };
  }
}

// Placeholder constant object keeps the default readable without importing the
// Prisma enum into the DTO-facing module (monthly is the safest default guess).
const PaymentPeriodGuesser = { monthly: 'MONTHLY' as const };
