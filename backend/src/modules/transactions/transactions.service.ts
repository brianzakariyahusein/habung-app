import { Injectable } from '@nestjs/common';
import {
  CategorizationSource,
  CategoryType,
  IngestionStatus,
  Prisma,
  Transaction,
  TransactionAuditAction,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { ConfigService } from '@nestjs/config';
import { Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import { normalizeMerchantKey } from '../../common/utils/merchant';
import {
  TRANSACTION_PUBLIC_INCLUDE,
  TransferRowLike,
  TransferSummary,
  buildTransferSummaryMap,
  presentTransactionRow,
} from '../../common/utils/transaction-presenter';
import {
  codePrefixFor,
  nextTransactionCode,
} from '../../common/utils/transaction-code';
import { StorageService } from '../../storage/storage.service';
import { CategoriesService } from '../categories/categories.service';
import { CategorizationService, CategorizationResult } from '../categories/categorization.service';
import { LedgerService, transactionEffect } from '../ledger/ledger.service';
import { PrismaService } from '../../prisma/prisma.service';
import {
  ConfirmTransactionDto,
  ConfirmTransferDto,
  CreateTransactionDto,
  UpdateTransactionCategoryDto,
  UpdateTransactionDto,
} from './dto/transactions.dto';
import { TransfersService } from './transfers.service';

const TRANSACTION_INCLUDE = TRANSACTION_PUBLIC_INCLUDE;

type TransactionWithRelations = Prisma.TransactionGetPayload<{ include: typeof TRANSACTION_INCLUDE }>;

export interface InternalTransactionInput {
  accountId: string;
  type: TransactionType;
  amountMinor: number;
  currency?: string;
  occurredAt: Date;
  categoryId?: string | null;
  description?: string | null;
  notes?: string | null;
  status: TransactionStatus;
  source: TransactionSource;
  sourceIntegrationId?: string | null;
  sourceReference?: string | null;
  extractionConfidence?: number | null;
  extractionMetadata?: Record<string, unknown> | null;
  duplicateOfTransactionId?: string | null;
  clientMutationId?: string | null;
  postedAt?: Date | null;
  categorization?: CategorizationResult;
  adminFeeMinor?: number;
}

@Injectable()
export class TransactionsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly ledger: LedgerService,
    private readonly categories: CategoriesService,
    private readonly categorization: CategorizationService,
    private readonly config: ConfigService,
    private readonly transfers: TransfersService,
    private readonly storage: StorageService,
  ) {}

  async create(userId: string, dto: CreateTransactionDto) {
    if (dto.type !== TransactionType.INCOME && dto.type !== TransactionType.EXPENSE) {
      throw Errors.validation('Manual transactions accept only INCOME or EXPENSE; use /v1/transfers for transfers');
    }
    const occurredAt = new Date(dto.occurredAt);
    if (Number.isNaN(occurredAt.getTime())) throw Errors.validation('occurredAt is not a valid timestamp');

    return this.prisma.$transaction(async (tx) => {
      const account = await this.ledger.lockAccount(tx, userId, dto.accountId, true);
      this.assertOccurredAt(account.initialBalanceDate, occurredAt);
      this.assertCurrency(account.currency, dto.currency);

      let duplicateOfTransactionId: string | null = null;
      if (!dto.confirmDuplicate) {
        const candidates = await this.findManualDuplicateCandidates(tx, userId, {
          accountId: dto.accountId,
          type: dto.type,
          amountMinor: BigInt(dto.amountMinor),
          occurredAt,
        });
        if (candidates.length > 0) {
          throw Errors.unprocessable(
            'DUPLICATE_CANDIDATE',
            'A similar transaction already exists. Re-send with confirmDuplicate=true to save it as a separate transaction.',
            {
              candidates: candidates.map((candidate) => ({
                id: candidate.id,
                type: candidate.type,
                amountMinor: candidate.amountMinor,
                occurredAt: candidate.occurredAt,
                description: candidate.description,
                status: candidate.status,
              })),
            },
          );
        }
      } else {
        const candidates = await this.findManualDuplicateCandidates(tx, userId, {
          accountId: dto.accountId,
          type: dto.type,
          amountMinor: BigInt(dto.amountMinor),
          occurredAt,
        });
        duplicateOfTransactionId = candidates[0]?.id ?? null;
      }

      if (dto.attachmentIds?.length) {
        const attachments = await tx.receiptAttachment.count({
          where: { id: { in: dto.attachmentIds }, userId, deletedAt: null },
        });
        if (attachments !== dto.attachmentIds.length) throw Errors.notFound('Attachment not found');
      }

      const categorization = await this.resolveCategorization(tx, userId, {
        type: dto.type,
        description: dto.description,
        categoryId: dto.categoryId,
      });

      const created = await this.createInTransaction(tx, userId, {
        accountId: account.id,
        type: dto.type,
        amountMinor: dto.amountMinor,
        currency: dto.currency ?? account.currency,
        occurredAt,
        categoryId: categorization.categoryId,
        description: dto.description,
        notes: dto.notes,
        status: TransactionStatus.POSTED,
        source: TransactionSource.MANUAL,
        clientMutationId: dto.clientMutationId,
        duplicateOfTransactionId,
        postedAt: new Date(),
        categorization,
      });

      if (dto.attachmentIds?.length) {
        await tx.receiptAttachment.updateMany({
          where: { id: { in: dto.attachmentIds }, userId, transactionId: null },
          data: { transactionId: created.id },
        });
        await this.ledger.writeTransactionAudit(
          tx,
          userId,
          created.id,
          TransactionAuditAction.ATTACHMENT_LINKED,
          null,
          { attachmentIds: dto.attachmentIds },
        );
      }

      if (duplicateOfTransactionId) {
        await this.ledger.writeTransactionAudit(
          tx,
          userId,
          created.id,
          TransactionAuditAction.DUPLICATE_LINKED,
          null,
          { duplicateOfTransactionId },
        );
      }

      return this.present(await this.reload(tx, created.id));
    });
  }

  /**
   * Creates the ledger row inside an existing transaction. Callers are
   * responsible for account lock ordering where multiple accounts are touched.
   */
  async createInTransaction(
    tx: Prisma.TransactionClient,
    userId: string,
    input: InternalTransactionInput,
  ): Promise<Transaction> {
    const account = await this.ledger.lockAccount(tx, userId, input.accountId, true);
    this.assertOccurredAt(account.initialBalanceDate, input.occurredAt);
    this.assertCurrency(account.currency, input.currency);

    let categorization = input.categorization;
    if (!categorization) {
      categorization = await this.resolveCategorization(tx, userId, {
        type: input.type,
        description: input.description ?? undefined,
        categoryId: input.categoryId ?? undefined,
      });
    }

    const toDecimal = (value: number | null | undefined) =>
      value === null || value === undefined ? undefined : new Prisma.Decimal(value);

    const code = await nextTransactionCode(
      tx,
      userId,
      input.occurredAt,
      codePrefixFor(input.type, input.extractionMetadata),
    );

    const created = await tx.transaction.create({
      data: {
        userId,
        accountId: account.id,
        code,
        type: input.type,
        amountMinor: BigInt(input.amountMinor),
        adminFeeMinor: BigInt(input.adminFeeMinor ?? 0),
        currency: (input.currency ?? account.currency).toUpperCase(),
        occurredAt: input.occurredAt,
        description: input.description ?? null,
        notes: input.notes ?? null,
        categoryId: categorization.categoryId,
        status: input.status,
        source: input.source,
        sourceIntegrationId: input.sourceIntegrationId ?? null,
        sourceReference: input.sourceReference ?? null,
        extractionConfidence: toDecimal(input.extractionConfidence),
        extractionMetadata: input.extractionMetadata
          ? (JSON.parse(JSON.stringify(input.extractionMetadata)) as Prisma.InputJsonValue)
          : undefined,
        categorizationSource: categorization.source ?? undefined,
        categorizationConfidence: toDecimal(categorization.confidence),
        uncategorized: categorization.uncategorized,
        duplicateOfTransactionId: input.duplicateOfTransactionId ?? null,
        clientMutationId: input.clientMutationId ?? null,
        postedAt: input.postedAt ?? (input.status === TransactionStatus.POSTED ? new Date() : null),
      },
    });

    if (input.status === TransactionStatus.POSTED) {
      await this.ledger.applyBalanceDelta(
        tx,
        account.id,
        transactionEffect(input.type, created.amountMinor),
      );
    }

    await this.ledger.writeTransactionAudit(
      tx,
      userId,
      created.id,
      TransactionAuditAction.CREATED,
      null,
      {
        type: created.type,
        amountMinor: created.amountMinor.toString(),
        accountId: created.accountId,
        status: created.status,
        source: created.source,
      },
    );
    return created;
  }

  async list(
    userId: string,
    query: {
      cursor?: string;
      limit?: number;
      accountId?: string;
      categoryId?: string;
      type?: string;
      status?: string;
      source?: string;
      from?: string;
      to?: string;
      uncategorized?: string;
    },
  ) {
    const limit = Math.min(Math.max(query.limit ?? 20, 1), 100);
    const where: Prisma.TransactionWhereInput = { userId };
    if (query.accountId) where.accountId = query.accountId;
    if (query.categoryId) where.categoryId = query.categoryId;
    if (query.status && Object.values(TransactionStatus).includes(query.status as TransactionStatus)) {
      where.status = query.status as TransactionStatus;
    }
    if (query.source && Object.values(TransactionSource).includes(query.source as TransactionSource)) {
      where.source = query.source as TransactionSource;
    }
    if (query.type === 'TRANSFER') {
      where.type = { in: [TransactionType.TRANSFER_IN, TransactionType.TRANSFER_OUT] };
    } else if (query.type && Object.values(TransactionType).includes(query.type as TransactionType)) {
      where.type = query.type as TransactionType;
    }
    if (query.from || query.to) {
      where.occurredAt = {
        ...(query.from ? { gte: new Date(query.from) } : {}),
        ...(query.to ? { lte: new Date(query.to) } : {}),
      };
    }
    if (query.uncategorized === 'true') where.uncategorized = true;

    const rows = await this.prisma.transaction.findMany({
      where,
      include: TRANSACTION_INCLUDE,
      orderBy: [{ occurredAt: 'desc' }, { id: 'desc' }],
      take: limit + 1,
      ...(query.cursor ? { cursor: { id: query.cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > limit;
    const pageRows = hasMore ? rows.slice(0, limit) : rows;
    return {
      data: await this.presentRowsWithCounterparts(userId, pageRows),
      page: { nextCursor: hasMore ? pageRows[pageRows.length - 1].id : null },
    };
  }

  async get(userId: string, id: string) {
    const row = await this.prisma.transaction.findFirst({
      where: { id, userId },
      include: { ...TRANSACTION_INCLUDE, attachments: { where: { deletedAt: null } } },
    });
    if (!row) throw Errors.notFound('Transaction not found');
    const presented = (await this.presentRowsWithCounterparts(userId, [row]))[0];
    const ttl = this.config.get<number>('exports.urlTtlSeconds') ?? 900;
    const storeAvailable = this.storage.isConfigured();
    const attachments = await Promise.all(
      row.attachments.map(async (attachment) => {
        const url = storeAvailable
          ? await this.storage.getDownloadUrl(attachment.storageKey, ttl).catch(() => null)
          : null;
        return {
          id: attachment.id,
          mimeType: attachment.mimeType,
          fileSizeBytes: attachment.fileSizeBytes,
          ocrStatus: attachment.ocrStatus,
          storageKey: attachment.storageKey,
          createdAt: attachment.createdAt,
          url,
          ...(url ? { urlExpiresAt: new Date(Date.now() + ttl * 1000) } : {}),
        };
      }),
    );
    return { ...presented, attachments };
  }

  async update(userId: string, id: string, dto: UpdateTransactionDto) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status === TransactionStatus.VOIDED) {
        throw Errors.conflict('Voided transactions cannot be edited', 'TRANSACTION_VOIDED');
      }
      if (existing.type === TransactionType.TRANSFER_IN || existing.type === TransactionType.TRANSFER_OUT) {
        if (dto.accountId && dto.accountId !== existing.accountId) {
          throw Errors.unprocessable(
            'TRANSFER_ACCOUNT_CHANGE_NOT_ALLOWED',
            'Transfer accounts cannot be changed; void the transfer and create a new one',
          );
        }
        if (dto.type && dto.type !== existing.type) {
          throw Errors.unprocessable(
            'TRANSFER_TYPE_CHANGE_NOT_ALLOWED',
            'Transfers cannot be converted to income or expense; void the transfer instead',
          );
        }
        return this.updateTransferInTransaction(tx, userId, existing, dto);
      }
      const newType = dto.type ?? existing.type;
      if (newType !== TransactionType.INCOME && newType !== TransactionType.EXPENSE) {
        throw Errors.validation('Transaction type must be INCOME or EXPENSE');
      }
      const newAccountId = dto.accountId ?? existing.accountId;
      const newAmount = BigInt(dto.amountMinor ?? Number(existing.amountMinor));
      const occurredAt = dto.occurredAt ? new Date(dto.occurredAt) : existing.occurredAt;

      const oldAccount = await this.ledger.lockAccount(tx, userId, existing.accountId);
      const newAccount =
        newAccountId === existing.accountId
          ? oldAccount
          : await this.ledger.lockAccount(tx, userId, newAccountId);
      if (newAccountId !== existing.accountId && newAccount.status !== 'ACTIVE') {
        throw Errors.unprocessable('ACCOUNT_ARCHIVED', 'Archived account cannot be used for transactions');
      }
      this.assertOccurredAt(newAccount.initialBalanceDate, occurredAt);
      this.assertCurrency(newAccount.currency, dto.currency ?? existing.currency);

      const categoryChanged = dto.categoryId !== undefined && dto.categoryId !== existing.categoryId;
      const typeChanged = newType !== existing.type;
      let categorization: CategorizationResult | null = null;
      let assignCategory = false;
      if (categoryChanged) {
        categorization = await this.resolveCategorization(tx, userId, {
          type: newType,
          description: dto.description ?? existing.description ?? undefined,
          categoryId: dto.categoryId,
        });
        assignCategory = true;
      } else if (typeChanged) {
        // A category from the previous type may not match the new type; validate an
        // explicit categoryId or re-run categorization (income falls back to Lainnya).
        categorization = await this.resolveCategorization(tx, userId, {
          type: newType,
          description: dto.description ?? existing.description ?? undefined,
          categoryId: dto.categoryId,
        });
        assignCategory = true;
      } else if (existing.categoryId) {
        categorization = {
          categoryId: existing.categoryId,
          source: existing.categorizationSource,
          confidence: existing.categorizationConfidence ? Number(existing.categorizationConfidence) : null,
          uncategorized: false,
        };
      } else if (existing.uncategorized && (dto.description !== undefined || dto.type !== undefined)) {
        categorization = await this.resolveCategorization(tx, userId, {
          type: newType,
          description: dto.description ?? existing.description ?? undefined,
          categoryId: undefined,
        });
        assignCategory = true;
      }

      const updated = await tx.transaction.update({
        where: { id: existing.id },
        data: {
          accountId: newAccountId,
          type: newType,
          amountMinor: newAmount,
          currency: (dto.currency ?? existing.currency).toUpperCase(),
          occurredAt,
          ...(dto.categoryId !== undefined ? { categoryId: dto.categoryId } : {}),
          ...(dto.description !== undefined ? { description: dto.description } : {}),
          ...(dto.notes !== undefined ? { notes: dto.notes } : {}),
          ...(assignCategory && categorization
            ? {
                ...(dto.categoryId === undefined ? { categoryId: categorization.categoryId } : {}),
                categorizationSource: categorization.source ?? undefined,
                categorizationConfidence:
                  categorization.confidence === null ? null : new Prisma.Decimal(categorization.confidence),
                uncategorized: categorization.uncategorized,
              }
            : {}),
        },
      });

      if (categoryChanged && dto.categoryId) {
        await this.recordCategoryFeedback(tx, userId, existing, dto.categoryId, dto.description ?? existing.description);
        await this.ledger.writeTransactionAudit(
          tx,
          userId,
          existing.id,
          TransactionAuditAction.CATEGORY_CHANGED,
          { categoryId: existing.categoryId },
          { categoryId: dto.categoryId },
        );
      }

      const affectedAccounts = [...new Set([existing.accountId, newAccountId])];
      for (const accountId of affectedAccounts) {
        await this.ledger.recalculateAccount(tx, userId, accountId);
      }

      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        existing.id,
        TransactionAuditAction.UPDATED,
        {
          accountId: existing.accountId,
          type: existing.type,
          amountMinor: existing.amountMinor.toString(),
          occurredAt: existing.occurredAt,
          description: existing.description,
          notes: existing.notes,
        },
        {
          accountId: updated.accountId,
          type: updated.type,
          amountMinor: updated.amountMinor.toString(),
          occurredAt: updated.occurredAt,
          description: updated.description,
          notes: updated.notes,
        },
      );
      return this.present(await this.reload(tx, updated.id));
    });
  }

  private async updateTransferInTransaction(
    tx: Prisma.TransactionClient,
    userId: string,
    existing: Transaction,
    dto: UpdateTransactionDto,
  ) {
    const occurredAt = dto.occurredAt ? new Date(dto.occurredAt) : existing.occurredAt;
    if (Number.isNaN(occurredAt.getTime())) throw Errors.validation('occurredAt is not a valid timestamp');
    const amountMinor = BigInt(dto.amountMinor ?? Number(existing.amountMinor));
    const adminFeeMinor = BigInt(dto.adminFeeMinor ?? Number(existing.adminFeeMinor));
    if (adminFeeMinor < 0n) throw Errors.validation('adminFeeMinor must not be negative');
    const rows = existing.transferGroupId
      ? await tx.transaction.findMany({
          where: {
            userId,
            transferGroupId: existing.transferGroupId,
            status: { not: TransactionStatus.VOIDED },
          },
        })
      : [existing];
    if (existing.transferGroupId && rows.length < 2) {
      throw Errors.conflict('Transfer pair is incomplete; void it instead', 'TRANSFER_INCOMPLETE');
    }
    const accountIds = [...new Set(rows.map((row) => row.accountId))].sort();
    for (const accountId of accountIds) {
      const account = await this.ledger.lockAccount(tx, userId, accountId);
      if (occurredAt.getTime() < account.initialBalanceDate.getTime()) {
        throw Errors.unprocessable(
          'TRANSACTION_BEFORE_INITIAL_BALANCE',
          'occurredAt is before the account initial balance date; adjust the initial balance/date first',
        );
      }
    }

    const nextDescription = dto.description !== undefined ? dto.description : existing.description;
    const nextNotes = dto.notes !== undefined ? dto.notes : existing.notes;
    if (existing.transferGroupId) {
      await tx.transaction.updateMany({
        where: {
          userId,
          transferGroupId: existing.transferGroupId,
          status: { not: TransactionStatus.VOIDED },
        },
        data: {
          amountMinor,
          adminFeeMinor,
          occurredAt,
          description: nextDescription,
          notes: nextNotes,
        },
      });
    } else {
      await tx.transaction.update({
        where: { id: existing.id },
        data: {
          amountMinor,
          adminFeeMinor,
          occurredAt,
          description: nextDescription,
          notes: nextNotes,
        },
      });
    }

    for (const accountId of accountIds) {
      await this.ledger.recalculateAccount(tx, userId, accountId);
    }
    const updatedRows = existing.transferGroupId
      ? await tx.transaction.findMany({
          where: { userId, transferGroupId: existing.transferGroupId, status: { not: TransactionStatus.VOIDED } },
        })
      : [await tx.transaction.findUniqueOrThrow({ where: { id: existing.id } })];
    for (const row of updatedRows) {
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        row.id,
        TransactionAuditAction.UPDATED,
        {
          amountMinor: existing.amountMinor.toString(),
          occurredAt: existing.occurredAt,
          description: existing.description,
          notes: existing.notes,
        },
        {
          amountMinor: row.amountMinor.toString(),
          occurredAt: row.occurredAt,
          description: row.description,
          notes: row.notes,
        },
      );
    }
    const refreshed = await this.reload(tx, existing.id);
    const counterpart = refreshed.transferGroupId
      ? await this.findTransferCounterpart(userId, refreshed.id, refreshed.transferGroupId)
      : null;
    return this.present(refreshed, counterpart);
  }

  async updateCategory(userId: string, id: string, dto: UpdateTransactionCategoryDto) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status === TransactionStatus.VOIDED) {
        throw Errors.conflict('Voided transactions cannot be changed', 'TRANSACTION_VOIDED');
      }
      const categorization = await this.resolveCategorization(tx, userId, {
        type: existing.type,
        description: existing.description,
        categoryId: dto.categoryId,
      });
      await tx.transaction.update({
        where: { id },
        data: {
          categoryId: categorization.categoryId,
          categorizationSource: categorization.source ?? CategorizationSource.USER_CORRECTED,
          categorizationConfidence: new Prisma.Decimal(categorization.confidence ?? 1),
          uncategorized: false,
        },
      });
      await this.recordCategoryFeedback(tx, userId, existing, dto.categoryId, existing.description);
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        id,
        TransactionAuditAction.CATEGORY_CHANGED,
        { categoryId: existing.categoryId, categorizationSource: existing.categorizationSource },
        { categoryId: dto.categoryId, categorizationSource: CategorizationSource.USER_CORRECTED },
      );
      return this.present(await this.reload(tx, id));
    });
  }

  async confirm(userId: string, id: string, dto: ConfirmTransactionDto) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status !== TransactionStatus.PENDING_REVIEW) {
        throw Errors.conflict('Only PENDING_REVIEW transactions can be confirmed', 'TRANSACTION_NOT_PENDING');
      }
      const newType = dto.type ?? existing.type;
      if (newType !== TransactionType.INCOME && newType !== TransactionType.EXPENSE) {
        throw Errors.unprocessable(
          'TRANSFER_DESTINATION_UNCONFIRMED',
          'Pending transfer draft requires transfer review; use POST /v1/transfers',
        );
      }
      const newAccountId = dto.accountId ?? existing.accountId;
      const newAmount = BigInt(dto.amountMinor ?? Number(existing.amountMinor));
      const occurredAt = dto.occurredAt ? new Date(dto.occurredAt) : existing.occurredAt;
      const account = await this.ledger.lockAccount(tx, userId, newAccountId, true);
      this.assertOccurredAt(account.initialBalanceDate, occurredAt);
      this.assertCurrency(account.currency, existing.currency);

      const typeChanged = newType !== existing.type;
      const nextDescription = dto.description ?? existing.description ?? undefined;
      let categorization: CategorizationResult;
      if (dto.categoryId) {
        categorization = await this.resolveCategorization(tx, userId, {
          type: newType,
          description: nextDescription,
          categoryId: dto.categoryId,
        });
      } else if (existing.categoryId && !typeChanged) {
        categorization = {
          categoryId: existing.categoryId,
          source: existing.categorizationSource,
          confidence: existing.categorizationConfidence ? Number(existing.categorizationConfidence) : null,
          uncategorized: false,
        };
      } else {
        // Auto-fill with the predicted category for the final type/description.
        // A category from the previous type must never carry over after a type change.
        categorization = await this.resolveCategorization(tx, userId, {
          type: newType,
          description: nextDescription,
          categoryId: undefined,
        });
      }

      if (!categorization.categoryId) {
        throw Errors.unprocessable(
          'CATEGORY_REQUIRED',
          'Pilih kategori terlebih dahulu sebelum mengonfirmasi transaksi',
        );
      }

      const updated = await tx.transaction.update({
        where: { id },
        data: {
          accountId: newAccountId,
          type: newType,
          amountMinor: newAmount,
          occurredAt,
          categoryId: categorization.categoryId,
          categorizationSource: categorization.source ?? undefined,
          categorizationConfidence:
            categorization.confidence === null ? null : new Prisma.Decimal(categorization.confidence),
          uncategorized: false,
          ...(dto.description !== undefined ? { description: dto.description } : {}),
          ...(dto.notes !== undefined ? { notes: dto.notes } : {}),
          status: TransactionStatus.POSTED,
          postedAt: new Date(),
        },
      });

      if (dto.categoryId && dto.categoryId !== existing.categoryId) {
        await this.recordCategoryFeedback(tx, userId, existing, dto.categoryId, nextDescription ?? null);
      }

      if (newAccountId !== existing.accountId) {
        await this.ledger.recalculateAccount(tx, userId, existing.accountId);
      }
      await this.ledger.applyBalanceDelta(
        tx,
        account.id,
        transactionEffect(newType, updated.amountMinor),
      );
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        id,
        TransactionAuditAction.CONFIRMED,
        {
          status: existing.status,
          amountMinor: existing.amountMinor.toString(),
          accountId: existing.accountId,
          type: existing.type,
        },
        {
          status: updated.status,
          amountMinor: updated.amountMinor.toString(),
          accountId: updated.accountId,
          type: updated.type,
        },
      );
      return this.present(await this.reload(tx, id));
    });
  }

  /** Confirms a PENDING_REVIEW transfer draft as a real paired transfer. */
  async confirmTransfer(userId: string, id: string, dto: ConfirmTransferDto) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status !== TransactionStatus.PENDING_REVIEW) {
        throw Errors.conflict('Only PENDING_REVIEW transactions can be confirmed', 'TRANSACTION_NOT_PENDING');
      }
      // Claim the draft atomically so concurrent confirms cannot create two pairs.
      const claimed = await tx.transaction.updateMany({
        where: { id, userId, status: TransactionStatus.PENDING_REVIEW },
        data: { status: TransactionStatus.VOIDED, voidedAt: new Date() },
      });
      if (claimed.count !== 1) {
        throw Errors.conflict('Only PENDING_REVIEW transactions can be confirmed', 'TRANSACTION_NOT_PENDING');
      }
      const transfer = await this.transfers.createInTransaction(tx, userId, {
        fromAccountId: dto.fromAccountId,
        toAccountId: dto.toAccountId,
        amountMinor: dto.amountMinor,
        occurredAt: dto.occurredAt,
        description: dto.description ?? existing.description ?? undefined,
        notes: dto.notes ?? existing.notes ?? undefined,
        adminFeeMinor: dto.adminFeeMinor ?? 0,
      });
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        id,
        TransactionAuditAction.CONFIRMED,
        {
          status: existing.status,
          amountMinor: existing.amountMinor.toString(),
          accountId: existing.accountId,
          type: existing.type,
        },
        {
          status: TransactionStatus.VOIDED,
          transferGroupId: transfer.transferGroupId,
          fromAccountId: dto.fromAccountId,
          toAccountId: dto.toAccountId,
          amountMinor: String(dto.amountMinor),
          adminFeeMinor: String(dto.adminFeeMinor ?? 0),
        },
      );
      return { ...transfer, draftTransactionId: id };
    });
  }

  async dismiss(userId: string, id: string) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status !== TransactionStatus.PENDING_REVIEW) {
        throw Errors.conflict('Only PENDING_REVIEW transactions can be dismissed', 'TRANSACTION_NOT_PENDING');
      }
      await tx.transaction.update({
        where: { id },
        data: { status: TransactionStatus.VOIDED, voidedAt: new Date() },
      });
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        id,
        TransactionAuditAction.DISMISSED,
        { status: existing.status },
        { status: TransactionStatus.VOIDED },
      );
      return this.present(await this.reload(tx, id));
    });
  }

  async void(userId: string, id: string) {
    return this.prisma.$transaction(async (tx) => {
      const existing = await tx.transaction.findFirst({ where: { id, userId } });
      if (!existing) throw Errors.notFound('Transaction not found');
      if (existing.status === TransactionStatus.VOIDED) {
        return this.present(await this.reload(tx, id));
      }
      const rows = existing.transferGroupId
        ? await tx.transaction.findMany({
            where: { userId, transferGroupId: existing.transferGroupId, status: { not: TransactionStatus.VOIDED } },
          })
        : [existing];

      const accountIds = [...new Set(rows.map((row) => row.accountId))].sort();
      for (const accountId of accountIds) {
        await this.ledger.lockAccount(tx, userId, accountId);
      }
      const now = new Date();
      for (const row of rows) {
        const wasPosted = row.status === TransactionStatus.POSTED;
        await tx.transaction.update({
          where: { id: row.id },
          data: { status: TransactionStatus.VOIDED, voidedAt: now },
        });
        await this.ledger.writeTransactionAudit(
          tx,
          userId,
          row.id,
          TransactionAuditAction.VOIDED,
          { status: row.status, amountMinor: row.amountMinor.toString(), accountId: row.accountId },
          { status: TransactionStatus.VOIDED, balanceAffected: wasPosted },
        );
      }
      for (const accountId of accountIds) {
        await this.ledger.recalculateAccount(tx, userId, accountId);
      }
      return this.present(await this.reload(tx, id));
    });
  }

  async listSources(userId: string, id: string) {
    const transaction = await this.prisma.transaction.findFirst({ where: { id, userId }, select: { id: true } });
    if (!transaction) throw Errors.notFound('Transaction not found');
    const events = await this.prisma.ingestionEvent.findMany({
      where: { userId, transactionId: id },
      orderBy: { createdAt: 'asc' },
    });
    return {
      transactionId: id,
      sources: events.map((event) => ({
        eventId: event.id,
        source: event.source,
        sourceKey: event.sourceKey,
        status: event.processingStatus,
        parserVersion: event.parserVersion,
        errorCode: event.errorCode,
        parsed: event.parsedJson,
        processedAt: event.processedAt,
        createdAt: event.createdAt,
      })),
    };
  }

  async unmergeSource(userId: string, transactionId: string, eventId: string) {
    return this.prisma.$transaction(async (tx) => {
      await this.ledger.lockUser(tx, userId);
      const canonical = await tx.transaction.findFirst({ where: { id: transactionId, userId } });
      if (!canonical) throw Errors.notFound('Transaction not found');
      if (canonical.status === TransactionStatus.VOIDED) {
        throw Errors.conflict('Cannot split sources from a voided transaction', 'CANONICAL_TRANSACTION_VOIDED');
      }
      const event = await tx.ingestionEvent.findFirst({
        where: { id: eventId, userId, transactionId },
      });
      if (!event) throw Errors.notFound('Source event not found for this transaction');
      if (event.processingStatus !== IngestionStatus.MERGED) {
        throw Errors.conflict('Source event is not merged on this transaction', 'SOURCE_NOT_MERGED');
      }
      const parsed = (event.parsedJson ?? {}) as Record<string, unknown>;
      const amountMinor = Number(parsed.amountMinor ?? 0);
      if (!Number.isFinite(amountMinor) || amountMinor <= 0) {
        throw Errors.conflict('Source event has no usable amount to split', 'SOURCE_SPLIT_NOT_POSSIBLE');
      }
      const rawType = String(parsed.type ?? parsed.direction ?? 'EXPENSE');
      const type = rawType === 'INCOME' ? TransactionType.INCOME : TransactionType.EXPENSE;
      const occurredAt = parsed.occurredAt ? new Date(String(parsed.occurredAt)) : new Date();
      const description = parsed.description
        ? String(parsed.description)
        : parsed.merchant
          ? String(parsed.merchant)
          : canonical.description;

      // Validate account and confidence for the split transaction. The new row
      // is PENDING_REVIEW so it has no balance effect until confirmed.
      const created = await this.createInTransaction(tx, userId, {
        accountId: canonical.accountId,
        type,
        amountMinor,
        currency: canonical.currency,
        occurredAt: Number.isNaN(occurredAt.getTime()) ? new Date() : occurredAt,
        description,
        status: TransactionStatus.PENDING_REVIEW,
        source: event.source === 'EMAIL' ? TransactionSource.EMAIL : TransactionSource.NOTIFICATION,
        sourceReference: typeof parsed.sourceReference === 'string' ? parsed.sourceReference : null,
        extractionConfidence:
          typeof parsed.aggregateConfidence === 'number' ? parsed.aggregateConfidence : null,
        extractionMetadata: { splitFromTransactionId: canonical.id, eventId: event.id, ...parsed },
        duplicateOfTransactionId: canonical.id,
      });

      await tx.ingestionEvent.update({
        where: { id: event.id },
        data: {
          processingStatus: IngestionStatus.NEEDS_REVIEW,
          transactionId: created.id,
          processedAt: new Date(),
        },
      });
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        canonical.id,
        TransactionAuditAction.SOURCE_SPLIT,
        { eventId: event.id, transactionId: canonical.id },
        { eventId: event.id, transactionId: created.id },
      );
      return {
        event: {
          id: event.id,
          source: event.source,
          status: IngestionStatus.NEEDS_REVIEW,
          transactionId: created.id,
        },
        transaction: this.present(await this.reload(tx, created.id)),
      };
    });
  }

  async resolveCategorization(
    tx: Prisma.TransactionClient,
    userId: string,
    input: { type: TransactionType; description?: string | null; categoryId?: string | null },
  ): Promise<CategorizationResult> {
    if (input.categoryId) {
      const category = await this.categories.assertUsable(tx, userId, input.categoryId);
      const expectedType = input.type === TransactionType.INCOME ? CategoryType.INCOME : CategoryType.EXPENSE;
      if (category.type !== expectedType) {
        throw Errors.validation('Category type does not match transaction type');
      }
      return {
        categoryId: input.categoryId,
        source: CategorizationSource.USER_CORRECTED,
        confidence: 1,
        uncategorized: false,
      };
    }
    return this.categorization.categorize(tx, userId, {
      type: input.type,
      description: input.description,
    });
  }

  private async findManualDuplicateCandidates(
    tx: Prisma.TransactionClient,
    userId: string,
    input: { accountId: string; type: TransactionType; amountMinor: bigint; occurredAt: Date },
  ) {
    const hours = this.config.get<number>('ingestion.crossSourceWindowHours') ?? 24;
    const windowMs = hours * 3_600_000;
    return tx.transaction.findMany({
      where: {
        userId,
        accountId: input.accountId,
        type: input.type,
        amountMinor: input.amountMinor,
        status: { in: [TransactionStatus.POSTED, TransactionStatus.PENDING_REVIEW] },
        occurredAt: {
          gte: new Date(input.occurredAt.getTime() - windowMs),
          lte: new Date(input.occurredAt.getTime() + windowMs),
        },
      },
      orderBy: { occurredAt: 'desc' },
      take: 3,
    });
  }

  private async recordCategoryFeedback(
    tx: Prisma.TransactionClient,
    userId: string,
    transaction: Transaction,
    confirmedCategoryId: string,
    description: string | null,
  ): Promise<void> {
    const merchantKey = normalizeMerchantKey(description);
    await tx.categorizationFeedback.create({
      data: {
        userId,
        transactionId: transaction.id,
        suggestedCategoryId: transaction.categoryId,
        confirmedCategoryId,
        merchantKey,
      },
    });
    if (merchantKey !== 'unknown') {
      await tx.categoryRule.upsert({
        where: {
          userId_merchantKey_categoryId: { userId, merchantKey, categoryId: confirmedCategoryId },
        },
        create: {
          userId,
          merchantKey,
          categoryId: confirmedCategoryId,
          confidence: new Prisma.Decimal(1),
          hitCount: 1,
          lastConfirmedAt: new Date(),
        },
        update: {
          hitCount: { increment: 1 },
          confidence: new Prisma.Decimal(1),
          lastConfirmedAt: new Date(),
        },
      });
    }
  }

  private assertOccurredAt(initialBalanceDate: Date, occurredAt: Date): void {
    if (occurredAt.getTime() < initialBalanceDate.getTime()) {
      throw Errors.unprocessable(
        'TRANSACTION_BEFORE_INITIAL_BALANCE',
        'occurredAt is before the account initial balance date; adjust the initial balance/date first',
      );
    }
  }

  private assertCurrency(accountCurrency: string, requested?: string): void {
    if (requested && requested.toUpperCase() !== accountCurrency.toUpperCase()) {
      throw Errors.unprocessable(
        'CURRENCY_MISMATCH',
        `Transaction currency must match the account currency (${accountCurrency})`,
      );
    }
  }

  private async reload(tx: Prisma.TransactionClient, id: string): Promise<TransactionWithRelations> {
    return tx.transaction.findUniqueOrThrow({ where: { id }, include: TRANSACTION_INCLUDE });
  }

  private async findTransferCounterpart(
    userId: string,
    transactionId: string,
    transferGroupId: string,
  ) {
    const sibling = await this.prisma.transaction.findFirst({
      where: {
        userId,
        transferGroupId,
        id: { not: transactionId },
        status: { not: TransactionStatus.VOIDED },
      },
      include: { account: { select: { id: true, name: true, type: true } } },
    });
    if (!sibling) return null;
    return { id: sibling.account.id, name: sibling.account.name, type: sibling.account.type };
  }

  private async presentRowsWithCounterparts(
    userId: string,
    rows: TransactionWithRelations[],
  ) {
    const transferGroupIds = [
      ...new Set(
        rows
          .map((row) => row.transferGroupId)
          .filter((value): value is string => Boolean(value)),
      ),
    ];
    const siblings = transferGroupIds.length
      ? await this.prisma.transaction.findMany({
          where: {
            userId,
            transferGroupId: { in: transferGroupIds },
            status: { not: TransactionStatus.VOIDED },
          },
          include: { account: { select: { id: true, name: true, type: true } } },
        })
      : [];
    const summaryByTransaction = buildTransferSummaryMap([
      ...rows,
      ...siblings,
    ] as unknown as TransferRowLike[]);
    return rows.map((row) => {
      const summary = summaryByTransaction.get(row.id) ?? null;
      const counterpart = summary
        ? row.type === TransactionType.TRANSFER_OUT
          ? summary.toAccount
          : summary.fromAccount
        : null;
      return presentTransactionRow(row, counterpart, summary);
    });
  }

  present(
    row: TransactionWithRelations,
    transferCounterpart: { id: string; name: string; type: string | null } | null = null,
    transfer: TransferSummary | null = null,
  ) {
    return presentTransactionRow(row, transferCounterpart, transfer);
  }

  /** Generates a UUID v7 for transfer groups / new records. */
  newTransferGroupId(): string {
    return newId();
  }
}
