import { describe, expect, it, vi } from 'vitest';
import { CategoryStatus, CategoryType, TransactionType } from '@prisma/client';
import { CategorizationService } from './categorization.service';
import { PrismaService } from '../../prisma/prisma.service';

const categories = [
  { id: 'expense-food', userId: null, name: 'Makan & Minum', type: CategoryType.EXPENSE, status: CategoryStatus.ACTIVE },
  { id: 'expense-other', userId: null, name: 'Lainnya', type: CategoryType.EXPENSE, status: CategoryStatus.ACTIVE },
  { id: 'income-salary', userId: null, name: 'Gaji', type: CategoryType.INCOME, status: CategoryStatus.ACTIVE },
  { id: 'income-other', userId: null, name: 'Lainnya', type: CategoryType.INCOME, status: CategoryStatus.ACTIVE },
];

function createService() {
  const category = {
    findFirst: vi.fn(async ({ where }: { where: Record<string, unknown> }) =>
      categories.find(
        (item) =>
          item.name === where.name &&
          item.type === where.type &&
          item.status === where.status &&
          item.userId === where.userId,
      ) ?? null,
    ),
  };
  const categoryRule = { findFirst: vi.fn(async () => null) };
  const prisma = { category, categoryRule } as unknown as PrismaService;
  return { service: new CategorizationService(prisma), prisma, categoryRule, category };
}

describe('CategorizationService', () => {
  it('auto-categorizes income keywords to the matching system category', async () => {
    const { service, prisma } = createService();
    const result = await service.categorize(prisma, 'user-1', {
      type: TransactionType.INCOME,
      description: 'Gaji bulanan',
    });
    expect(result).toMatchObject({
      categoryId: 'income-salary',
      uncategorized: false,
    });
  });

  it('always assigns a fallback category to income without a keyword match', async () => {
    const { service, prisma } = createService();
    const result = await service.categorize(prisma, 'user-1', {
      type: TransactionType.INCOME,
      description: 'Terima uang dari teman',
    });
    expect(result).toMatchObject({
      categoryId: 'income-other',
      uncategorized: false,
    });
  });

  it('keeps unmatched expenses uncategorized for later review', async () => {
    const { service, prisma } = createService();
    const result = await service.categorize(prisma, 'user-1', {
      type: TransactionType.EXPENSE,
      description: 'Sesuatu yang tidak jelas',
    });
    expect(result).toMatchObject({
      categoryId: null,
      uncategorized: true,
    });
  });
});
