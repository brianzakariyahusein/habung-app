import { randomUUID } from 'node:crypto';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { PrismaClient, Prisma } from '@prisma/client';

const databaseUrl = process.env.DATABASE_URL;
const describeDb = databaseUrl ? describe : describe.skip;

const prisma = new PrismaClient();

async function expectConstraint(promise: Promise<unknown>, code = 'P2002') {
  await expect(promise).rejects.toMatchObject({ code });
}

describeDb('PostgreSQL schema constraints (runtime)', () => {
  const runId = `itest-${Date.now().toString(36)}`;
  let userId = '';
  let accountId = '';
  let expenseCategoryId = '';

  beforeAll(async () => {
    await prisma.$connect();
    const user = await prisma.user.create({
      data: {
        email: `${runId}@habung.test`,
        phoneNumber: `08${Date.now().toString().slice(-10)}`,
        passwordHash: 'not-a-real-hash',
        status: 'ACTIVE',
        profile: { create: { fullName: 'Integration Test' } },
        preferences: { create: {} },
      },
    });
    userId = user.id;

    const account = await prisma.account.create({
      data: {
        userId,
        name: 'Integration Account',
        type: 'CASH',
        color: '#2E7D32',
        icon: 'cash',
        initialBalanceMinor: 1_000_000n,
        initialBalanceDate: new Date('2020-01-01T00:00:00.000Z'),
        currentBalanceMinor: 1_000_000n,
      },
    });
    accountId = account.id;

    const expense = await prisma.category.findFirstOrThrow({
      where: { userId: null, name: 'Makan & Minum', type: 'EXPENSE', status: 'ACTIVE' },
    });
    expenseCategoryId = expense.id;
  });

  afterAll(async () => {
    if (userId) {
      await prisma.user.deleteMany({ where: { id: userId } });
    }
    await prisma.$disconnect();
  });

  it('seeded system categories cover income and expense', async () => {
    const income = await prisma.category.findMany({ where: { userId: null, type: 'INCOME', status: 'ACTIVE' } });
    const expense = await prisma.category.findMany({ where: { userId: null, type: 'EXPENSE', status: 'ACTIVE' } });
    expect(income.length).toBeGreaterThanOrEqual(4);
    expect(expense.length).toBeGreaterThanOrEqual(9);
  });

  it('cascades user-owned rows on user delete', async () => {
    const temp = await prisma.user.create({
      data: {
        email: `${runId}-cascade@habung.test`,
        passwordHash: 'x',
        profile: { create: { fullName: 'Cascade' } },
        preferences: { create: {} },
      },
    });
    await prisma.account.create({
      data: {
        userId: temp.id,
        name: 'Temp Account',
        type: 'CASH',
        color: '#000000',
        icon: 'cash',
        initialBalanceMinor: 0n,
        initialBalanceDate: new Date('2020-01-01T00:00:00.000Z'),
        currentBalanceMinor: 0n,
      },
    });
    await prisma.user.delete({ where: { id: temp.id } });
    const remaining = await prisma.account.count({ where: { userId: temp.id } });
    expect(remaining).toBe(0);
  });

  it('enforces positive amount check constraint on transactions', async () => {
    await expect(
      prisma.transaction.create({
        data: {
          userId,
          accountId,
          type: 'EXPENSE',
          amountMinor: 0n,
          currency: 'IDR',
          occurredAt: new Date(),
          status: 'POSTED',
          source: 'MANUAL',
        },
      }),
    ).rejects.toThrow();
  });

  it('enforces unique clientMutationId per user on transactions', async () => {
    const mutationId = randomUUID();
    const base = {
      userId,
      accountId,
      type: 'EXPENSE' as const,
      amountMinor: 1_000n,
      currency: 'IDR',
      occurredAt: new Date(),
      status: 'POSTED' as const,
      source: 'MANUAL' as const,
      clientMutationId: mutationId,
    };
    await prisma.transaction.create({ data: base });
    await expectConstraint(prisma.transaction.create({ data: { ...base, amountMinor: 2_000n } }));
  });

  it('allows at most one transfer group row per type', async () => {
    const transferGroupId = randomUUID();
    const base = {
      userId,
      accountId,
      type: 'TRANSFER_OUT' as const,
      amountMinor: 5_000n,
      currency: 'IDR',
      occurredAt: new Date(),
      status: 'POSTED' as const,
      source: 'MANUAL' as const,
      transferGroupId,
    };
    await prisma.transaction.create({ data: base });
    await expectConstraint(prisma.transaction.create({ data: { ...base, amountMinor: 6_000n } }));
  });

  it('enforces unique ingestion source events per user', async () => {
    const sourceKey = `${runId}-source`;
    await prisma.ingestionEvent.create({
      data: {
        userId,
        source: 'NOTIFICATION',
        sourceKey,
        dedupeHash: randomUUID(),
        parserVersion: 'test',
        processingStatus: 'POSTED',
      },
    });
    await expectConstraint(
      prisma.ingestionEvent.create({
        data: {
          userId,
          source: 'NOTIFICATION',
          sourceKey,
          dedupeHash: randomUUID(),
          parserVersion: 'test',
          processingStatus: 'POSTED',
        },
      }),
    );
  });

  it('enforces budget positive amount', async () => {
    await expect(
      prisma.budget.create({
        data: {
          userId,
          categoryId: expenseCategoryId,
          amountMinor: 0n,
          periodType: 'MONTHLY',
          startDate: new Date(),
          status: 'ACTIVE',
        },
      }),
    ).rejects.toThrow();
    await prisma.budget.create({
      data: {
        userId,
        categoryId: expenseCategoryId,
        amountMinor: 100_000n,
        periodType: 'MONTHLY',
        startDate: new Date(),
        status: 'ACTIVE',
      },
    });
  });

  it('enforces unique idempotency key and reminder delivery per period', async () => {
    const key = `${runId}-key`;
    await prisma.idempotencyKey.create({
      data: {
        userId,
        key,
        method: 'POST',
        path: '/v1/test',
        requestHash: 'hash',
        expiresAt: new Date(Date.now() + 60_000),
      },
    });
    await expectConstraint(
      prisma.idempotencyKey.create({
        data: {
          userId,
          key,
          method: 'POST',
          path: '/v1/test',
          requestHash: 'hash2',
          expiresAt: new Date(Date.now() + 60_000),
        },
      }),
    );
    const periodKey = `${runId}-period`;
    await prisma.reminderDelivery.create({
      data: {
        userId,
        reminderType: 'PAYMENT_ROUTINE_7D',
        periodKey,
        status: 'SENT',
        scheduledFor: new Date(),
      },
    });
    await expectConstraint(
      prisma.reminderDelivery.create({
        data: {
          userId,
          reminderType: 'PAYMENT_ROUTINE_7D',
          periodKey,
          status: 'SENT',
          scheduledFor: new Date(),
        },
      }),
    );
  });

  it('enforces unique clientMutationId per user on investment transactions', async () => {
    const instrument = await prisma.investmentInstrument.findFirstOrThrow({ where: { symbol: 'BBCA' } });
    const clientMutationId = randomUUID();
    const base = {
      userId,
      instrumentId: instrument.id,
      side: 'BUY' as const,
      amountMinor: 10_000n,
      quantity: new Prisma.Decimal(1),
      unitPrice: new Prisma.Decimal(10_000),
      occurredAt: new Date(),
      status: 'POSTED' as const,
      clientMutationId,
    };
    await prisma.investmentTransaction.create({ data: base });
    await expectConstraint(prisma.investmentTransaction.create({ data: base }));
  });
});
