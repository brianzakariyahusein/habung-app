import { Injectable } from '@nestjs/common';
import { AccountStatus, BudgetPeriod, Prisma, TransactionStatus, TransactionType } from '@prisma/client';
import { localDateOnly, localMonthWindowUtc, formatDateOnly } from '../../common/utils/dates';
import {
  TRANSACTION_PUBLIC_INCLUDE,
  TransferRowLike,
  buildTransferSummaryMap,
  presentTransactionRow,
} from '../../common/utils/transaction-presenter';
import { PrismaService } from '../../prisma/prisma.service';
import { BudgetsService } from '../budgets/budgets.service';
import { InvestmentsService } from '../investments/investments.service';
import { NotificationsService } from '../notifications/notifications.service';
import { SavingsService } from '../savings/savings.service';

@Injectable()
export class DashboardService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly budgetsService: BudgetsService,
    private readonly savings: SavingsService,
    private readonly investments: InvestmentsService,
    private readonly notifications: NotificationsService,
  ) {}

  async home(userId: string) {
    const prefs = await this.getPreferences(userId);
    const now = new Date();
    const monthWindow = localMonthWindowUtc(now, prefs.timezone);
    const [
      accounts,
      latestTransactions,
      budgetStatus,
      savingsProgress,
      investmentValue,
      unread,
      categoryDistribution,
      periodSummary,
    ] = await Promise.all([
      this.prisma.account.findMany({
        where: { userId, status: AccountStatus.ACTIVE },
        orderBy: [{ sortOrder: 'asc' }, { createdAt: 'asc' }],
      }),
      this.prisma.transaction.findMany({
        where: { userId, status: TransactionStatus.POSTED },
        include: TRANSACTION_PUBLIC_INCLUDE,
        orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }],
        take: 8,
      }),
      this.budgetsService.getStatus(userId, BudgetPeriod.MONTHLY, prefs),
      this.savings.progressForUser(userId, prefs.timezone),
      this.investments.totalMarketValueMinor(userId),
      this.notifications.unreadCount(userId),
      this.categoryDistribution(userId, monthWindow.start, monthWindow.end),
      this.periodTotals(userId, monthWindow.start, monthWindow.end),
    ]);

    const totalBalanceMinor = accounts.reduce((sum, account) => sum + Number(account.currentBalanceMinor), 0);
    const savingsItems = savingsProgress.map((item) => ({
      id: item.id,
      name: item.name,
      icon: item.icon,
      targetAmountMinor: Number(item.targetAmountMinor),
      collectedMinor: item.progress.totalConfirmedMinor,
      remainingMinor: item.progress.remainingMinor,
      percentage: item.progress.percentage,
      reached: item.progress.reached,
    }));
    const totalSavingsTargetMinor = savingsItems.reduce((sum, item) => sum + item.targetAmountMinor, 0);
    const totalSavingsCollectedMinor = savingsItems.reduce((sum, item) => sum + item.collectedMinor, 0);

    return {
      generatedAt: now,
      hideBalance: prefs.hideBalance,
      currency: prefs.currency,
      balances: {
        totalBalanceMinor,
        accountCount: accounts.length,
      },
      wallets: accounts.slice(0, 3).map((account) => ({
        id: account.id,
        name: account.name,
        type: account.type,
        institutionCode: account.institutionCode,
        institutionName: account.institutionName,
        institutionLogoKey: account.institutionLogoKey,
        color: account.color,
        icon: account.icon,
        currentBalanceMinor: account.currentBalanceMinor,
        currency: account.currency,
      })),
      period: {
        from: monthWindow.start,
        to: monthWindow.end,
        ...periodSummary,
      },
      budgetSummary: budgetStatus.summary,
      budgetBars: budgetStatus.items.map((item) => ({
        budgetId: item.budgetId,
        categoryId: item.category.id,
        categoryName: item.category.name,
        icon: item.category.icon,
        color: item.category.color,
        amountMinor: item.amountMinor,
        usedMinor: item.usedMinor,
        remainingMinor: item.remainingMinor,
        utilizationPercent: item.utilizationPercent,
        status: item.status,
        periodEnd: item.periodEnd,
      })),
      latestTransactions: await this.presentLatestTransactions(userId, latestTransactions),
      savings: {
        empty: savingsItems.length === 0,
        totalTargetMinor: totalSavingsTargetMinor,
        totalCollectedMinor: totalSavingsCollectedMinor,
        items: savingsItems,
      },
      investments: {
        totalMarketValueMinor: investmentValue,
        includedInBalance: false,
      },
      categories: categoryDistribution,
      unreadNotificationCount: unread.unreadCount,
    };
  }

  async summary(userId: string, range?: { from?: string; to?: string }) {
    const prefs = await this.getPreferences(userId);
    const now = new Date();
    const window = this.resolveRange(prefs.timezone, now, range);
    const [accounts, totals] = await Promise.all([
      this.prisma.account.findMany({
        where: { userId, status: AccountStatus.ACTIVE },
        select: { currentBalanceMinor: true },
      }),
      this.periodTotals(userId, window.start, window.end),
    ]);
    return {
      from: window.start,
      to: window.end,
      totalBalanceMinor: accounts.reduce((sum, account) => sum + Number(account.currentBalanceMinor), 0),
      accountCount: accounts.length,
      ...totals,
    };
  }

  async categories(userId: string, range?: { from?: string; to?: string }) {
    const prefs = await this.getPreferences(userId);
    const window = this.resolveRange(prefs.timezone, new Date(), range);
    return {
      from: window.start,
      to: window.end,
      data: await this.categoryDistribution(userId, window.start, window.end),
    };
  }

  async cashflow(userId: string, range?: { from?: string; to?: string; bucket?: string }) {
    const prefs = await this.getPreferences(userId);
    const now = new Date();
    const window = this.resolveRange(prefs.timezone, now, range);
    const rows = await this.prisma.transaction.findMany({
      where: {
        userId,
        status: TransactionStatus.POSTED,
        type: { in: [TransactionType.INCOME, TransactionType.EXPENSE] },
        occurredAt: { gte: window.start, lt: window.end },
      },
      select: { type: true, amountMinor: true, occurredAt: true },
      orderBy: { occurredAt: 'asc' },
    });
    const buckets = new Map<string, { date: string; incomeMinor: number; expenseMinor: number }>();
    for (const row of rows) {
      const key = formatDateOnly(localDateOnly(row.occurredAt, prefs.timezone));
      const bucket = buckets.get(key) ?? { date: key, incomeMinor: 0, expenseMinor: 0 };
      if (row.type === TransactionType.INCOME) bucket.incomeMinor += Number(row.amountMinor);
      else bucket.expenseMinor += Number(row.amountMinor);
      buckets.set(key, bucket);
    }
    return {
      from: window.start,
      to: window.end,
      bucket: range?.bucket === 'weekly' || range?.bucket === 'monthly' ? range.bucket : 'daily',
      data: [...buckets.values()]
        .sort((a, b) => a.date.localeCompare(b.date))
        .map((bucket) => ({
          ...bucket,
          netMinor: bucket.incomeMinor - bucket.expenseMinor,
        })),
    };
  }

  async budgets(userId: string, period?: BudgetPeriod) {
    return this.budgetsService.getStatus(userId, period ?? BudgetPeriod.MONTHLY);
  }

  async savingsSummary(userId: string) {
    const items = await this.savings.progressForUser(userId);
    const totalCollectedMinor = items.reduce((sum, item) => sum + item.progress.totalConfirmedMinor, 0);
    const totalTargetMinor = items.reduce((sum, item) => sum + Number(item.targetAmountMinor), 0);
    return {
      summary: {
        goalCount: items.length,
        totalCollectedMinor,
        totalTargetMinor,
        remainingMinor: Math.max(0, totalTargetMinor - totalCollectedMinor),
        percentage: totalTargetMinor > 0 ? Math.round((totalCollectedMinor / totalTargetMinor) * 10000) / 100 : 0,
      },
      items,
    };
  }

  private async periodTotals(userId: string, start: Date, end: Date) {
    const grouped = await this.prisma.transaction.groupBy({
      by: ['type'],
      where: {
        userId,
        status: TransactionStatus.POSTED,
        type: { in: [TransactionType.INCOME, TransactionType.EXPENSE] },
        occurredAt: { gte: start, lt: end },
      },
      _sum: { amountMinor: true },
      _count: { _all: true },
    });
    const incomeMinor = Number(grouped.find((row) => row.type === TransactionType.INCOME)?._sum.amountMinor ?? 0n);
    const expenseMinor = Number(grouped.find((row) => row.type === TransactionType.EXPENSE)?._sum.amountMinor ?? 0n);
    const transactionCount = grouped.reduce((sum, row) => sum + row._count._all, 0);
    return {
      incomeMinor,
      expenseMinor,
      netCashflowMinor: incomeMinor - expenseMinor,
      transactionCount,
    };
  }

  private async categoryDistribution(userId: string, start: Date, end: Date) {
    const grouped = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        occurredAt: { gte: start, lt: end },
      },
      _sum: { amountMinor: true },
      _count: { _all: true },
      orderBy: { _sum: { amountMinor: 'desc' } },
    });
    const total = grouped.reduce((sum, row) => sum + Number(row._sum.amountMinor ?? 0n), 0);
    const categoryIds = grouped.map((row) => row.categoryId).filter((id): id is string => Boolean(id));
    const categories = categoryIds.length
      ? await this.prisma.category.findMany({ where: { id: { in: categoryIds } } })
      : [];
    const map = new Map(categories.map((category) => [category.id, category]));
    return grouped.map((row) => {
      const category = row.categoryId ? map.get(row.categoryId) : undefined;
      const amountMinor = Number(row._sum.amountMinor ?? 0n);
      return {
        categoryId: row.categoryId,
        categoryName: category?.name ?? (row.categoryId ? 'Kategori khusus' : 'Tanpa kategori'),
        icon: category?.icon ?? null,
        color: category?.color ?? '#64748B',
        amountMinor,
        transactionCount: row._count._all,
        percentage: total > 0 ? Math.round((amountMinor / total) * 10000) / 100 : 0,
      };
    });
  }

  private resolveRange(timeZone: string, now: Date, range?: { from?: string; to?: string }) {
    if (range?.from || range?.to) {
      const start = range?.from ? new Date(range.from) : new Date(now.getTime() - 30 * 86_400_000);
      const end = range?.to ? new Date(range.to) : now;
      return { start, end };
    }
    return localMonthWindowUtc(now, timeZone);
  }

  private async presentLatestTransactions(
    userId: string,
    rows: Awaited<ReturnType<DashboardService['findLatestRows']>>,
  ) {
    const firstPage = rows.slice(0, 5);
    const groupIds = [
      ...new Set(firstPage.map((row) => row.transferGroupId).filter((v): v is string => Boolean(v))),
    ];
    const siblings = groupIds.length
      ? await this.prisma.transaction.findMany({
          where: {
            userId,
            transferGroupId: { in: groupIds },
            status: { not: TransactionStatus.VOIDED },
          },
          include: { account: { select: { id: true, name: true, type: true } } },
        })
      : [];
    const summaries = buildTransferSummaryMap([
      ...firstPage,
      ...siblings,
    ] as unknown as TransferRowLike[]);
    const seenGroups = new Set<string>();
    const out = [];
    for (const row of firstPage) {
      if (row.transferGroupId) {
        if (seenGroups.has(row.transferGroupId)) continue;
        seenGroups.add(row.transferGroupId);
      }
      const summary = summaries.get(row.id) ?? null;
      const counterpart = summary
        ? row.type === TransactionType.TRANSFER_OUT
          ? summary.toAccount
          : summary.fromAccount
        : null;
      out.push(presentTransactionRow(row, counterpart, summary));
    }
    return out;
  }

  private findLatestRows() {
    return this.prisma.transaction.findMany({
      include: TRANSACTION_PUBLIC_INCLUDE,
    });
  }

  private async getPreferences(userId: string) {
    const prefs = await this.prisma.userPreference.findUnique({ where: { userId } });
    return {
      timezone: prefs?.timezone ?? 'Asia/Jakarta',
      currency: prefs?.currency ?? 'IDR',
      hideBalance: prefs?.hideBalance ?? false,
      weekStart: prefs?.weekStart ?? 'MONDAY',
      budgetMonthStartDay: prefs?.budgetMonthStartDay ?? 1,
    };
  }
}
