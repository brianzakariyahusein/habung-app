import { HttpException, HttpStatus, Injectable } from '@nestjs/common';
import {
  AccountStatus,
  BudgetStatus,
  ChatRole,
  DraftStatus,
  InvestmentTransactionStatus,
  Notification,
  Prisma,
  SavingsContributionStatus,
  TransactionStatus,
} from '@prisma/client';
import { plainToInstance } from 'class-transformer';
import { validate } from 'class-validator';
import { ApiError, Errors } from '../../common/errors';
import { IdempotencyService } from '../../common/idempotency.service';
import { PrismaService } from '../../prisma/prisma.service';
import { AccountsService } from '../accounts/accounts.service';
import { CreateAccountDto, UpdateAccountDto } from '../accounts/dto/accounts.dto';
import { BudgetsService } from '../budgets/budgets.service';
import { CreateBudgetDto, UpdateBudgetDto } from '../budgets/dto/budgets.dto';
import { CategoriesService } from '../categories/categories.service';
import { CreateCategoryDto, UpdateCategoryDto } from '../categories/dto/categories.dto';
import { CreateInvestmentTransactionDto } from '../investments/dto/investments.dto';
import { InvestmentsService } from '../investments/investments.service';
import { CreatePaymentRoutineDto, UpdatePaymentRoutineDto } from '../payment-routines/dto/payment-routines.dto';
import { PaymentRoutinesService } from '../payment-routines/payment-routines.service';
import { CreateContributionDto, CreateSavingsGoalDto, UpdateSavingsGoalDto } from '../savings/dto/savings.dto';
import { SavingsService } from '../savings/savings.service';
import { CreateTransactionDto, CreateTransferDto, UpdateTransactionDto } from '../transactions/dto/transactions.dto';
import { TransactionsService } from '../transactions/transactions.service';
import { TransfersService } from '../transactions/transfers.service';
import { SyncMutationDto, SyncPullQueryDto, SyncPushDto } from './dto/sync.dto';

const PULL_LIMIT = 500;

@Injectable()
export class SyncService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly idempotency: IdempotencyService,
    private readonly accounts: AccountsService,
    private readonly categories: CategoriesService,
    private readonly transactions: TransactionsService,
    private readonly transfers: TransfersService,
    private readonly budgets: BudgetsService,
    private readonly savings: SavingsService,
    private readonly paymentRoutines: PaymentRoutinesService,
    private readonly investments: InvestmentsService,
  ) {}

  async pull(userId: string, query: SyncPullQueryDto) {
    const cursorDate = query.cursor ? new Date(query.cursor) : null;
    if (cursorDate && Number.isNaN(cursorDate.getTime())) {
      throw Errors.validation('cursor must be an ISO-8601 timestamp');
    }
    // Capture the cursor *before* querying so changes committed while we read
    // are never skipped: they may be returned twice (client upserts by id) but
    // will not be lost.
    const nextCursor = new Date();
    const changedAfter = cursorDate ? { gt: cursorDate } : undefined;

    const [
      accounts,
      categories,
      transactions,
      budgets,
      savingsGoals,
      savingsContributions,
      paymentRoutines,
      preferences,
      profile,
      notifications,
      investmentTransactions,
      chatDrafts,
    ] = await Promise.all([
      this.prisma.account.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.category.findMany({
        where: {
          OR: [{ userId: null }, { userId }],
          ...(changedAfter ? { updatedAt: changedAfter } : {}),
        },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.transaction.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.budget.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.savingsGoal.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.savingsContribution.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.paymentRoutine.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.userPreference.findUnique({ where: { userId } }),
      this.prisma.userProfile.findUnique({ where: { userId } }),
      this.prisma.notification.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      this.prisma.investmentTransaction.findMany({
        where: { userId, ...(changedAfter ? { updatedAt: changedAfter } : {}) },
        orderBy: [{ updatedAt: 'asc' }, { id: 'asc' }],
        take: PULL_LIMIT,
      }),
      // Pending chat drafts are server-authoritative until confirmed/discarded.
      this.prisma.chatMessage.findMany({
        where: { userId, role: ChatRole.ASSISTANT, draftStatus: DraftStatus.DRAFT },
        orderBy: { createdAt: 'desc' },
        take: 20,
      }),
    ]);

    return {
      cursor: nextCursor.toISOString(),
      previousCursor: query.cursor ?? null,
      serverTime: nextCursor,
      limitPerEntity: PULL_LIMIT,
      entities: {
        accounts,
        categories,
        transactions: transactions.map((row) => ({
          ...row,
          amountMinor: row.amountMinor.toString(),
        })),
        budgets: budgets.map((row) => ({ ...row, amountMinor: row.amountMinor.toString() })),
        savingsGoals: savingsGoals.map((row) => ({
          ...row,
          targetAmountMinor: row.targetAmountMinor.toString(),
        })),
        savingsContributions: savingsContributions.map((row) => ({
          ...row,
          amountMinor: row.amountMinor.toString(),
        })),
        paymentRoutines: paymentRoutines.map((row) => ({
          ...row,
          amountMinor: row.amountMinor.toString(),
        })),
        investmentTransactions: investmentTransactions.map((row) => ({
          ...row,
          amountMinor: row.amountMinor.toString(),
          quantity: row.quantity.toString(),
          unitPrice: row.unitPrice.toString(),
        })),
        notifications: notifications.map((row) => this.presentNotification(row)),
        preferences,
        profile: profile
          ? { ...profile, avatarAttachmentId: undefined }
          : null,
        pendingChatDrafts: chatDrafts.map((row) => ({
          id: row.id,
          sessionId: row.sessionId,
          content: row.content,
          draft: row.draftJson,
          draftStatus: row.draftStatus,
          createdAt: row.createdAt,
        })),
      },
      deleted: {
        // Operational deletes are soft deletes/voids and arrive in the entity
        // arrays above with VOIDED / ARCHIVED status; nothing is hard-deleted.
        transactions: 'status=VOIDED',
        accounts: 'status=ARCHIVED',
        budgets: 'status=ARCHIVED',
        savingsGoals: 'status=ARCHIVED',
        paymentRoutines: 'status=ARCHIVED',
        savingsContributions: 'status=VOIDED',
      },
    };
  }

  async push(userId: string, dto: SyncPushDto) {
    const results: Array<Record<string, unknown>> = [];
    for (const mutation of dto.mutations ?? []) {
      const outcome = await this.applyMutation(userId, mutation);
      results.push(outcome);
    }
    const appliedCount = results.filter((item) => item.status === 'APPLIED').length;
    return {
      results,
      appliedCount,
      rejectedCount: results.length - appliedCount,
      serverTime: new Date(),
    };
  }

  private async applyMutation(userId: string, mutation: SyncMutationDto) {
    try {
      const result = await this.idempotency.run(
        userId,
        `sync:${mutation.clientMutationId}`,
        'POST',
        `sync/push/${mutation.entity}/${mutation.operation}/${mutation.entityId ?? ''}`,
        mutation,
        () => this.dispatch(userId, mutation),
      );
      return {
        clientMutationId: mutation.clientMutationId,
        entity: mutation.entity,
        operation: mutation.operation,
        status: 'APPLIED',
        result,
      };
    } catch (error) {
      const normalized = this.normalizeError(error);
      return {
        clientMutationId: mutation.clientMutationId,
        entity: mutation.entity,
        operation: mutation.operation,
        status: 'REJECTED',
        error: normalized,
      };
    }
  }

  private async dispatch(userId: string, mutation: SyncMutationDto): Promise<unknown> {
    const payload = mutation.payload ?? {};
    const entityId = mutation.entityId;
    const requireId = () => {
      if (!entityId) throw Errors.validation('entityId is required for this operation');
      return entityId;
    };
    switch (mutation.entity) {
      case 'TRANSACTION':
        if (mutation.operation === 'CREATE') {
          return this.transactions.create(
            userId,
            await this.validate(CreateTransactionDto, {
              ...payload,
              clientMutationId: payload.clientMutationId ?? mutation.clientMutationId,
            }),
          );
        }
        if (mutation.operation === 'UPDATE') {
          return this.transactions.update(userId, requireId(), await this.validate(UpdateTransactionDto, payload));
        }
        if (mutation.operation === 'DELETE') {
          return this.transactions.void(userId, requireId());
        }
        break;
      case 'TRANSFER':
        if (mutation.operation === 'CREATE') {
          return this.transfers.create(
            userId,
            await this.validate(CreateTransferDto, {
              ...payload,
              clientMutationId: payload.clientMutationId ?? mutation.clientMutationId,
            }),
          );
        }
        break;
      case 'ACCOUNT':
        if (mutation.operation === 'CREATE') {
          return this.accounts.create(userId, await this.validate(CreateAccountDto, payload));
        }
        if (mutation.operation === 'UPDATE') {
          return this.accounts.update(
            userId,
            requireId(),
            await this.validate(UpdateAccountDto, {
              ...payload,
              ...(mutation.version !== undefined && payload.version === undefined ? { version: mutation.version } : {}),
            }),
          );
        }
        if (mutation.operation === 'DELETE') {
          return this.accounts.archive(userId, requireId());
        }
        break;
      case 'CATEGORY':
        if (mutation.operation === 'CREATE') {
          return this.categories.create(userId, await this.validate(CreateCategoryDto, payload));
        }
        if (mutation.operation === 'UPDATE') {
          return this.categories.update(userId, requireId(), await this.validate(UpdateCategoryDto, payload));
        }
        if (mutation.operation === 'DELETE') {
          return this.categories.archive(userId, requireId());
        }
        break;
      case 'BUDGET':
        if (mutation.operation === 'CREATE') {
          return this.budgets.create(userId, await this.validate(CreateBudgetDto, payload));
        }
        if (mutation.operation === 'UPDATE') {
          return this.budgets.update(userId, requireId(), await this.validate(UpdateBudgetDto, payload));
        }
        if (mutation.operation === 'DELETE') {
          return this.budgets.archive(userId, requireId());
        }
        break;
      case 'SAVINGS_GOAL':
        if (mutation.operation === 'CREATE') {
          return this.savings.create(userId, await this.validate(CreateSavingsGoalDto, payload));
        }
        if (mutation.operation === 'UPDATE') {
          return this.savings.update(userId, requireId(), await this.validate(UpdateSavingsGoalDto, payload));
        }
        if (mutation.operation === 'DELETE') {
          return this.savings.archive(userId, requireId());
        }
        break;
      case 'SAVINGS_CONTRIBUTION':
        if (mutation.operation === 'CREATE') {
          const goalId = (payload.savingsGoalId ?? payload.goalId) as string | undefined;
          if (!goalId) throw Errors.validation('payload.savingsGoalId is required');
          const { savingsGoalId: _goal, goalId: _goalAlias, ...rest } = payload;
          return this.savings.addContribution(
            userId,
            goalId,
            await this.validate(CreateContributionDto, rest),
          );
        }
        if (mutation.operation === 'DELETE') {
          const goalId = (payload.savingsGoalId ?? payload.goalId) as string | undefined;
          if (!goalId) throw Errors.validation('payload.savingsGoalId is required');
          return this.savings.voidContribution(userId, goalId, requireId());
        }
        break;
      case 'PAYMENT_ROUTINE':
        if (mutation.operation === 'CREATE') {
          return this.paymentRoutines.create(userId, await this.validate(CreatePaymentRoutineDto, payload));
        }
        if (mutation.operation === 'UPDATE') {
          return this.paymentRoutines.update(
            userId,
            requireId(),
            await this.validate(UpdatePaymentRoutineDto, payload),
          );
        }
        if (mutation.operation === 'DELETE') {
          return this.paymentRoutines.archive(userId, requireId());
        }
        break;
      case 'INVESTMENT_TRANSACTION':
        if (mutation.operation === 'CREATE') {
          return this.investments.createTransaction(
            userId,
            await this.validate(CreateInvestmentTransactionDto, {
              ...payload,
              clientMutationId: payload.clientMutationId ?? mutation.clientMutationId,
            }),
          );
        }
        if (mutation.operation === 'DELETE') {
          return this.investments.voidTransaction(userId, requireId());
        }
        break;
    }
    throw Errors.validation(`Unsupported sync mutation: ${mutation.entity}/${mutation.operation}`);
  }

  private async validate<T extends object>(cls: new () => T, payload: unknown): Promise<T> {
    const instance = plainToInstance(cls, payload ?? {});
    const errors = await validate(instance as object, {
      whitelist: true,
      forbidNonWhitelisted: true,
      forbidUnknownValues: false,
    });
    if (errors.length > 0) {
      throw Errors.validation(
        'Sync mutation payload failed validation',
        errors.map((error) => ({
          field: error.property,
          constraints: error.constraints ? Object.values(error.constraints) : undefined,
          children: error.children?.length ? error.children : undefined,
        })),
      );
    }
    return instance;
  }

  private normalizeError(error: unknown): { code: string; message: string; details?: unknown } {
    if (error instanceof ApiError) {
      return {
        code: error.code,
        message: error.message,
        ...(error.details !== undefined ? { details: error.details } : {}),
      };
    }
    if (error instanceof HttpException) {
      const response = error.getResponse();
      if (typeof response === 'object' && response !== null && 'error' in response) {
        const nested = (response as { error?: { code?: string; message?: string; details?: unknown } }).error;
        if (nested?.code && nested.message) {
          return { code: nested.code, message: nested.message, ...(nested.details !== undefined ? { details: nested.details } : {}) };
        }
      }
      return { code: `HTTP_${error.getStatus()}`, message: error.message };
    }
    if (error instanceof Prisma.PrismaClientKnownRequestError) {
      if (error.code === 'P2002') {
        return { code: 'CONFLICT', message: 'Unique constraint failed during sync mutation' };
      }
      if (error.code === 'P2025') {
        return { code: 'NOT_FOUND', message: 'Record not found during sync mutation' };
      }
    }
    return {
      code: 'SYNC_MUTATION_FAILED',
      message: error instanceof Error ? error.message : 'Unknown sync mutation failure',
    };
  }

  private presentNotification(row: Notification) {
    return {
      id: row.id,
      type: row.type,
      title: row.title,
      body: row.body,
      data: row.dataJson,
      read: row.readAt !== null,
      readAt: row.readAt,
      createdAt: row.createdAt,
      updatedAt: row.updatedAt,
    };
  }
}

// Keep imported enums/types referenced to document sync semantics for future
// entity extensions without changing the public surface.
void AccountStatus;
void BudgetStatus;
void InvestmentTransactionStatus;
void SavingsContributionStatus;
void TransactionStatus;
void HttpStatus;
