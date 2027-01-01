import { Injectable } from '@nestjs/common';
import {
  BudgetPeriod,
  BudgetStatus,
  CategoryStatus,
  Prisma,
  TransactionStatus,
  TransactionType,
  UserPreference,
} from '@prisma/client';
import { Errors } from '../../common/errors';
import {
  budgetWindowWithPreference,
  formatDateOnly,
  localDateOnly,
  parseDateOnly,
} from '../../common/utils/dates';
import {
  TRANSACTION_PUBLIC_INCLUDE,
  presentTransactionRow,
} from '../../common/utils/transaction-presenter';
import { PrismaService } from '../../prisma/prisma.service';
import { CategoriesService } from '../categories/categories.service';
import { CreateBudgetDto, UpdateBudgetDto } from './dto/budgets.dto';

@Injectable()
export class BudgetsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly categories: CategoriesService,
  ) {}

  async list(userId: string, includeArchived = false) {
    const budgets = await this.prisma.budget.findMany({
      where: { userId, ...(includeArchived ? {} : { status: BudgetStatus.ACTIVE }) },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
      orderBy: [{ periodType: 'asc' }, { createdAt: 'asc' }],
    });
    return budgets.map((budget) => this.presentBudget(budget));
  }

  async create(userId: string, dto: CreateBudgetDto) {
    await this.categories.assertUsable(this.prisma, userId, dto.categoryId);
    const duplicate = await this.prisma.budget.findFirst({
      where: {
        userId,
        categoryId: dto.categoryId,
        periodType: dto.periodType,
        status: BudgetStatus.ACTIVE,
      },
    });
    if (duplicate) {
      throw Errors.conflict(
        'An active budget already exists for this category and period',
        'BUDGET_EXISTS',
      );
    }
    const prefs = await this.prisma.userPreference.findUnique({ where: { userId } });
    const budget = await this.prisma.budget.create({
      data: {
        userId,
        categoryId: dto.categoryId,
        amountMinor: BigInt(dto.amountMinor),
        currency: (dto.currency ?? prefs?.currency ?? 'IDR').toUpperCase(),
        periodType: dto.periodType,
        startDate: parseDateOnly(dto.startDate),
        endDate: dto.endDate ? parseDateOnly(dto.endDate) : null,
        status: BudgetStatus.ACTIVE,
      },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.presentBudget(budget);
  }

  async update(userId: string, id: string, dto: UpdateBudgetDto) {
    const existing = await this.prisma.budget.findFirst({ where: { id, userId } });
    if (!existing) throw Errors.notFound('Budget not found');
    const categoryId = dto.categoryId ?? existing.categoryId;
    const periodType = dto.periodType ?? existing.periodType;
    if (dto.categoryId) await this.categories.assertUsable(this.prisma, userId, dto.categoryId);

    if (dto.status === BudgetStatus.ACTIVE || periodType !== existing.periodType || categoryId !== existing.categoryId) {
      const duplicate = await this.prisma.budget.findFirst({
        where: {
          userId,
          id: { not: id },
          categoryId,
          periodType,
          status: BudgetStatus.ACTIVE,
        },
      });
      if (duplicate && dto.status !== BudgetStatus.ARCHIVED) {
        throw Errors.conflict(
          'An active budget already exists for this category and period',
          'BUDGET_EXISTS',
        );
      }
    }

    const budget = await this.prisma.budget.update({
      where: { id },
      data: {
        ...(dto.categoryId !== undefined ? { categoryId: dto.categoryId } : {}),
        ...(dto.amountMinor !== undefined ? { amountMinor: BigInt(dto.amountMinor) } : {}),
        ...(dto.periodType !== undefined ? { periodType: dto.periodType } : {}),
        ...(dto.startDate !== undefined ? { startDate: parseDateOnly(dto.startDate) } : {}),
        ...(dto.endDate !== undefined ? { endDate: parseDateOnly(dto.endDate) } : {}),
        ...(dto.status !== undefined ? { status: dto.status } : {}),
      },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.presentBudget(budget);
  }

  async archive(userId: string, id: string) {
    const existing = await this.prisma.budget.findFirst({ where: { id, userId } });
    if (!existing) throw Errors.notFound('Budget not found');
    const budget = await this.prisma.budget.update({
      where: { id },
      data: { status: BudgetStatus.ARCHIVED },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    return this.presentBudget(budget);
  }

  async getStatus(
    userId: string,
    period: BudgetPeriod = BudgetPeriod.MONTHLY,
    prefOverride?: Pick<UserPreference, 'timezone' | 'weekStart' | 'budgetMonthStartDay'> | null,
  ) {
    const prefs = prefOverride ?? (await this.prisma.userPreference.findUnique({ where: { userId } }));
    const timeZone = prefs?.timezone ?? 'Asia/Jakarta';
    const weekStart = prefs?.weekStart ?? 'MONDAY';
    const budgetMonthStartDay = prefs?.budgetMonthStartDay ?? 1;
    const now = new Date();
    const today = localDateOnly(now, timeZone);

    const budgets = await this.prisma.budget.findMany({
      where: { userId, status: BudgetStatus.ACTIVE, periodType: period },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
      orderBy: [{ createdAt: 'asc' }],
    });

    const active = budgets
      .map((budget) => {
        const startDate = parseDateOnly(budget.startDate);
        const endDate = budget.endDate ? parseDateOnly(budget.endDate) : null;
        if (startDate > today) return null;
        if (endDate && endDate < today) return null;

        const window = budgetWindowWithPreference({
          periodType: budget.periodType,
          startDate,
          endDate,
          now,
          timeZone,
          weekStart,
          budgetMonthStartDay,
        });

        return {
          budget,
          startDate,
          endDate,
          window,
          key: `${window.start.toISOString()}|${window.end.toISOString()}`,
        };
      })
      .filter((row): row is NonNullable<typeof row> => row !== null);

    const groups = new Map<string, { start: Date; end: Date; categoryIds: string[] }>();
    for (const row of active) {
      const group = groups.get(row.key) ?? {
        start: row.window.start,
        end: row.window.end,
        categoryIds: [],
      };
      group.categoryIds.push(row.budget.categoryId);
      groups.set(row.key, group);
    }

    const usedByWindow = new Map<string, Map<string, number>>();
    for (const [key, group] of groups) {
      const rows = await this.prisma.transaction.groupBy({
        by: ['categoryId'],
        where: {
          userId,
          categoryId: { in: group.categoryIds },
          type: TransactionType.EXPENSE,
          status: TransactionStatus.POSTED,
          occurredAt: { gte: group.start, lt: group.end },
        },
        _sum: { amountMinor: true },
      });

      const used = new Map<string, number>();
      for (const row of rows) {
        if (row.categoryId) used.set(row.categoryId, Number(row._sum.amountMinor ?? 0n));
      }
      usedByWindow.set(key, used);
    }

    const items = [];
    let totalLimitMinor = 0;
    let totalUsedMinor = 0;

    for (const row of active) {
      const { budget, startDate, endDate, window, key } = row;
      const limit = Number(budget.amountMinor);
      const used = usedByWindow.get(key)?.get(budget.categoryId) ?? 0;
      const remaining = limit - used;
      const utilization = limit > 0 ? used / limit : 0;
      const status = utilization >= 1 ? 'EXCEEDED' : utilization >= 0.8 ? 'APPROACHING' : 'NORMAL';

      totalLimitMinor += limit;
      totalUsedMinor += used;

      items.push({
        budgetId: budget.id,
        category: budget.category,
        amountMinor: limit,
        usedMinor: used,
        remainingMinor: remaining,
        utilizationPercent: Math.round(utilization * 10000) / 100,
        status,
        currency: budget.currency,
        periodType: budget.periodType,
        periodStart: formatDateOnly(window.periodStart),
        periodEnd: formatDateOnly(window.periodEnd),
        windowStart: window.start,
        windowEnd: window.end,
        startDate: formatDateOnly(startDate),
        endDate: endDate ? formatDateOnly(endDate) : null,
      });
    }

    const aggregateUtilization = totalLimitMinor > 0 ? totalUsedMinor / totalLimitMinor : 0;
    return {
      period,
      generatedAt: now,
      asOfDate: formatDateOnly(today),
      summary: {
        budgetCount: items.length,
        totalLimitMinor,
        totalUsedMinor,
        remainingMinor: totalLimitMinor - totalUsedMinor,
        utilizationPercent: Math.round(aggregateUtilization * 10000) / 100,
        status:
          aggregateUtilization >= 1
            ? 'EXCEEDED'
            : aggregateUtilization >= 0.8
              ? 'APPROACHING'
              : 'NORMAL',
      },
      items,
    };
  }

  async recommendations(userId: string) {
    const now = new Date();
    const from = new Date(now.getTime() - 30 * 86_400_000);
    const rows = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        occurredAt: { gte: from, lte: now },
        categoryId: { not: null },
      },
      _sum: { amountMinor: true },
      _count: { _all: true },
      orderBy: { _sum: { amountMinor: 'desc' } },
      take: 5,
    });
    const categoryIds = rows.map((row) => row.categoryId).filter((id): id is string => Boolean(id));
    const categories = await this.prisma.category.findMany({
      where: { id: { in: categoryIds }, status: CategoryStatus.ACTIVE },
    });
    const byId = new Map(categories.map((category) => [category.id, category]));
    const suggestions = rows
      .filter((row) => row.categoryId && byId.has(row.categoryId))
      .map((row) => {
        const average = Number(row._sum.amountMinor ?? 0n);
        const recommended = Math.max(10_000, Math.ceil((average * 1.05) / 10_000) * 10_000);
        const category = byId.get(row.categoryId as string)!;
        return {
          categoryId: category.id,
          categoryName: category.name,
          icon: category.icon,
          color: category.color,
          average30dMinor: average,
          transactionCount: row._count._all,
          recommendedLimitMinor: recommended,
          reason: `Rata-rata pengeluaran 30 hari terakhir untuk ${category.name} adalah Rp${average.toLocaleString('id-ID')}; saran ini tidak diterapkan otomatis.`,
        };
      });
    return {
      basedOnDays: 30,
      applied: false,
      suggestions,
      empty: suggestions.length === 0,
    };
  }

  /** Budget detail: budget + current period usage + category expense history. */
  async overview(userId: string, id: string) {
    const budget = await this.prisma.budget.findFirst({
      where: { id, userId },
      include: { category: { select: { id: true, name: true, icon: true, color: true, type: true } } },
    });
    if (!budget) throw Errors.notFound('Budget not found');
    const status = await this.getStatus(userId, budget.periodType);
    const item = status.items.find((entry) => entry.budgetId === id) ?? null;
    const rows = await this.prisma.transaction.findMany({
      where: {
        userId,
        categoryId: budget.categoryId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
      },
      include: TRANSACTION_PUBLIC_INCLUDE,
      orderBy: [{ occurredAt: 'desc' }, { id: 'desc' }],
      take: 50,
    });
    return {
      budget: this.presentBudget(budget),
      status: item,
      transactions: { data: rows.map((row) => presentTransactionRow(row)) },
    };
  }

  private presentBudget(
    budget: Prisma.BudgetGetPayload<{
      include: { category: { select: { id: true; name: true; icon: true; color: true; type: true } } };
    }>,
  ) {
    return {
      id: budget.id,
      categoryId: budget.categoryId,
      category: budget.category,
      amountMinor: budget.amountMinor,
      currency: budget.currency,
      periodType: budget.periodType,
      startDate: formatDateOnly(budget.startDate),
      endDate: budget.endDate ? formatDateOnly(budget.endDate) : null,
      status: budget.status,
      createdAt: budget.createdAt,
      updatedAt: budget.updatedAt,
    };
  }
}
