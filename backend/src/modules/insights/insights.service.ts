import { HttpStatus, Injectable } from '@nestjs/common';
import {
  AiInsightType,
  BudgetPeriod,
  CategoryStatus,
  Prisma,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { ApiError } from '../../common/errors';
import { applyOutputGuardrail } from '../../common/utils/guardrail';
import { PrismaService } from '../../prisma/prisma.service';
import { RedisService } from '../../redis/redis.service';
import { BudgetsService } from '../budgets/budgets.service';

const SAFE_ADVICE_PREFIX = 'Informasi ini bersifat ringkasan data, bukan saran investasi. ';

@Injectable()
export class InsightsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly redis: RedisService,
    private readonly budgets: BudgetsService,
  ) {}

  async list(userId: string, limit = 20) {
    const rows = await this.prisma.aiInsight.findMany({
      where: {
        userId,
        OR: [{ expiresAt: null }, { expiresAt: { gt: new Date() } }],
      },
      orderBy: { generatedAt: 'desc' },
      take: Math.min(Math.max(limit, 1), 50),
    });
    return {
      data: rows.map((row) => ({
        id: row.id,
        type: row.type,
        title: row.title,
        body: row.body,
        data: row.dataJson,
        provider: row.provider,
        model: row.model,
        generatedAt: row.generatedAt,
        expiresAt: row.expiresAt,
      })),
      disclaimer: 'Insight dihasilkan dari ringkasan data keuanganmu dan bukan jaminan hasil atau saran investasi.',
    };
  }

  async refresh(userId: string) {
    const rateKey = `insights:refresh:${userId}`;
    try {
      const client = this.redis.getClient();
      if (client.status === 'ready') {
        const allowed = await client.set(rateKey, '1', 'EX', 60, 'NX');
        if (!allowed) {
          throw new ApiError('RATE_LIMITED', HttpStatus.TOO_MANY_REQUESTS, 'Insight refresh is limited to once per minute');
        }
      }
    } catch (error) {
      if (error instanceof ApiError) throw error;
    }

    const now = new Date();
    const insights = await this.buildDeterministicInsights(userId, now);
    const created = [];
    for (const insight of insights) {
      const guarded = applyOutputGuardrail(insight.body);
      const body = guarded.blocked ? guarded.text : `${SAFE_ADVICE_PREFIX}${guarded.text}`;
      const row = await this.prisma.aiInsight.create({
        data: {
          userId,
          type: insight.type,
          title: insight.title,
          body,
          dataJson: insight.data as Prisma.InputJsonValue,
          provider: 'deterministic',
          model: 'rules-v1',
          generatedAt: now,
          expiresAt: new Date(now.getTime() + 7 * 86_400_000),
        },
      });
      created.push({
        id: row.id,
        type: row.type,
        title: row.title,
        body: row.body,
        data: row.dataJson,
        provider: row.provider,
        model: row.model,
        generatedAt: row.generatedAt,
        expiresAt: row.expiresAt,
      });
    }
    return { generated: created.length, data: created, refreshedAt: now };
  }

  private async buildDeterministicInsights(
    userId: string,
    now: Date,
  ): Promise<Array<{ type: AiInsightType; title: string; body: string; data: Record<string, unknown> }>> {
    const result: Array<{ type: AiInsightType; title: string; body: string; data: Record<string, unknown> }> = [];
    const last30 = new Date(now.getTime() - 30 * 86_400_000);
    const last7 = new Date(now.getTime() - 7 * 86_400_000);
    const prev21Start = new Date(now.getTime() - 28 * 86_400_000);

    const categoryRows = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        occurredAt: { gte: last30, lte: now },
      },
      _sum: { amountMinor: true },
      _count: { _all: true },
      orderBy: { _sum: { amountMinor: 'desc' } },
      take: 3,
    });
    if (categoryRows.length > 0) {
      const ids = categoryRows.map((row) => row.categoryId).filter((id): id is string => Boolean(id));
      const categories = await this.prisma.category.findMany({
        where: { id: { in: ids }, status: CategoryStatus.ACTIVE },
      });
      const nameById = new Map(categories.map((category) => [category.id, category.name]));
      const top = categoryRows[0];
      const topName = top.categoryId ? nameById.get(top.categoryId) ?? 'Kategori khusus' : 'Tanpa kategori';
      const total = categoryRows.reduce((sum, row) => sum + Number(row._sum.amountMinor ?? 0n), 0);
      const topAmount = Number(top._sum.amountMinor ?? 0n);
      result.push({
        type: AiInsightType.SPENDING_PATTERN,
        title: 'Pola pengeluaran 30 hari terakhir',
        body: `Pengeluaran terbesar berasal dari ${topName} sebesar Rp${topAmount.toLocaleString('id-ID')} (${total > 0 ? Math.round((topAmount / total) * 100) : 0}% dari total 30 hari).`,
        data: { categoryId: top.categoryId, topAmountMinor: topAmount, totalMinor: total, count: top._count._all },
      });
    }

    const budgetStatus = await this.budgets.getStatus(userId, BudgetPeriod.MONTHLY);
    const warning = budgetStatus.items.find((item) => item.status !== 'NORMAL');
    if (warning) {
      result.push({
        type: AiInsightType.BUDGET_SUGGESTION,
        title: `Perhatian anggaran ${warning.category.name}`,
        body: `Anggaran ${warning.category.name} sudah terpakai ${warning.utilizationPercent}% (sisa Rp${warning.remainingMinor.toLocaleString('id-ID')}). Kamu bisa menaikkan batas atau menyesuaikan pengeluaran berikutnya.`,
        data: { budgetId: warning.budgetId, utilizationPercent: warning.utilizationPercent },
      });
    }

    const weekly = await this.prisma.transaction.groupBy({
      by: ['type'],
      where: {
        userId,
        type: { in: [TransactionType.INCOME, TransactionType.EXPENSE] },
        status: TransactionStatus.POSTED,
        occurredAt: { gte: last7, lte: now },
      },
      _sum: { amountMinor: true },
      _count: { _all: true },
    });
    const income = Number(weekly.find((row) => row.type === TransactionType.INCOME)?._sum.amountMinor ?? 0n);
    const expense = Number(weekly.find((row) => row.type === TransactionType.EXPENSE)?._sum.amountMinor ?? 0n);
    const count = weekly.reduce((sum, row) => sum + row._count._all, 0);
    if (count > 0) {
      result.push({
        type: AiInsightType.WEEKLY_SUMMARY,
        title: 'Ringkasan 7 hari terakhir',
        body: `Dalam 7 hari terakhir tercatat pemasukan Rp${income.toLocaleString('id-ID')} dan pengeluaran Rp${expense.toLocaleString('id-ID')}; arus kas bersih Rp${(income - expense).toLocaleString('id-ID')}.`,
        data: { incomeMinor: income, expenseMinor: expense, netCashflowMinor: income - expense, transactionCount: count },
      });
    }

    const recentByCategory = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        categoryId: { not: null },
      },
      _sum: { amountMinor: true },
    });
    // Unusual spending: compare last 7 days against average of previous 21 days.
    const recent = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        categoryId: { not: null },
        occurredAt: { gte: last7, lte: now },
      },
      _sum: { amountMinor: true },
    });
    const previous = await this.prisma.transaction.groupBy({
      by: ['categoryId'],
      where: {
        userId,
        type: TransactionType.EXPENSE,
        status: TransactionStatus.POSTED,
        categoryId: { not: null },
        occurredAt: { gte: prev21Start, lt: last7 },
      },
      _sum: { amountMinor: true },
    });
    const prevMap = new Map(previous.map((row) => [row.categoryId, Number(row._sum.amountMinor ?? 0n)]));
    for (const row of recent) {
      if (!row.categoryId) continue;
      const current = Number(row._sum.amountMinor ?? 0n);
      const baseline = (prevMap.get(row.categoryId) ?? 0) / 3;
      if (baseline > 0 && current > baseline * 1.5) {
        const category = await this.prisma.category.findUnique({ where: { id: row.categoryId } });
        result.push({
          type: AiInsightType.UNUSUAL_SPENDING,
          title: `Pengeluaran ${category?.name ?? 'kategori'} meningkat`,
          body: `Pengeluaran ${category?.name ?? 'kategori'} 7 hari terakhir Rp${current.toLocaleString('id-ID')}, lebih tinggi dari rata-rata mingguan 3 pekan sebelumnya (Rp${Math.round(baseline).toLocaleString('id-ID')}).`,
          data: { categoryId: row.categoryId, currentMinor: current, baselineWeeklyMinor: Math.round(baseline) },
        });
        break;
      }
    }
    void recentByCategory;
    return result;
  }
}
