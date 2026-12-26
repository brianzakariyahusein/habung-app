import { HttpStatus, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  Account,
  IngestionSource,
  IngestionStatus,
  Prisma,
  Transaction,
  TransactionAuditAction,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { createHash } from 'node:crypto';
import {
  EMAIL_DOMAIN_INSTITUTION_CODES,
  PACKAGE_INSTITUTION_CODES,
} from '../../common/catalog';
import { ApiError, Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import { normalizeMerchantKey } from '../../common/utils/merchant';
import { PrismaService } from '../../prisma/prisma.service';
import { LedgerService } from '../ledger/ledger.service';
import { TransactionsService } from '../transactions/transactions.service';
import { scoreDuplicate } from './dedupe';
import { EmailIngestionDto, NotificationIngestionDto } from './dto/ingestion.dto';
import {
  DEFAULT_CONFIG,
  IngestConfig,
  IngestResult,
  ingestEmail,
  ingestNotification,
} from './parser/ingest';
import { CRITICAL_FIELDS, Extraction, PARSER_VERSION } from './parser/extract';

const SOURCE_OF: Record<IngestionSource, TransactionSource> = {
  NOTIFICATION: TransactionSource.NOTIFICATION,
  EMAIL: TransactionSource.EMAIL,
  RECEIPT: TransactionSource.RECEIPT,
};

const TRANSACTION_INCLUDE = {
  account: {
    select: {
      id: true,
      name: true,
      type: true,
      currency: true,
      currentBalanceMinor: true,
      status: true,
      color: true,
      icon: true,
      institutionCode: true,
    },
  },
  category: { select: { id: true, name: true, type: true, icon: true, color: true } },
} satisfies Prisma.TransactionInclude;

@Injectable()
export class IngestionService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
    private readonly ledger: LedgerService,
    private readonly transactions: TransactionsService,
  ) {}

  async ingestNotification(userId: string, dto: NotificationIngestionDto) {
    return this.prisma.$transaction(async (tx) => {
      await this.ledger.lockUser(tx, userId);
      const title = dto.title ?? '';
      const text = dto.text ?? '';
      const postTime = dto.postTime ?? new Date().toISOString();
      const sourceKey = sha256(
        [dto.packageName, dto.notificationKeyHash, postTime, sha256(`${title}|${text}`)].join('|'),
      );
      const dedupeHash = sha256(
        stableJson({
          source: 'NOTIFICATION',
          packageName: dto.packageName,
          notificationKeyHash: dto.notificationKeyHash,
          title,
          text,
          bigText: dto.bigText ?? null,
          subText: dto.subText ?? null,
          postTime,
        }),
      );
      const replay = await this.findReplay(tx, userId, IngestionSource.NOTIFICATION, sourceKey, dedupeHash);
      if (replay) return this.replayResponse(tx, replay);

      const parsed = ingestNotification(dto, this.ingestConfig());
      if (parsed.status === 'REJECTED') {
        return this.recordRejected(tx, userId, {
          source: IngestionSource.NOTIFICATION,
          sourceKey,
          dedupeHash,
          reason: parsed.reason ?? 'REJECTED',
          parsedJson: this.parsedJson(parsed, {
            packageName: dto.packageName,
            title,
            text,
          }),
        });
      }

      const institutionCode = PACKAGE_INSTITUTION_CODES[dto.packageName] ?? null;
      return this.processExtraction(tx, userId, {
        source: IngestionSource.NOTIFICATION,
        sourceKey,
        dedupeHash,
        parsed,
        institutionCode,
        fallbackDescription: dto.title?.trim() || dto.packageName,
        parsedMeta: {
          packageName: dto.packageName,
          notificationKeyHash: dto.notificationKeyHash,
          postTime,
          title: title.slice(0, 200),
        },
      });
    });
  }

  async ingestEmail(userId: string, dto: EmailIngestionDto, sourceIntegrationId?: string) {
    return this.prisma.$transaction(async (tx) => {
      await this.ledger.lockUser(tx, userId);
      const receivedAt = dto.receivedAt ?? new Date().toISOString();
      const sourceKey = dto.messageId
        ? `gmail:${dto.messageId}`
        : sha256([dto.sender.toLowerCase(), dto.subject ?? '', dto.body ?? '', receivedAt].join('|'));
      const dedupeHash = sha256(
        stableJson({
          source: 'EMAIL',
          sender: dto.sender.toLowerCase(),
          subject: dto.subject ?? '',
          body: dto.body ?? '',
          receivedAt,
        }),
      );
      const replay = await this.findReplay(tx, userId, IngestionSource.EMAIL, sourceKey, dedupeHash);
      if (replay) return this.replayResponse(tx, replay);

      const parsed = ingestEmail(
        {
          sender: dto.sender,
          subject: dto.subject,
          body: dto.body,
          receivedAt,
        },
        this.ingestConfig(),
      );
      if (parsed.status === 'REJECTED') {
        return this.recordRejected(tx, userId, {
          source: IngestionSource.EMAIL,
          sourceKey,
          dedupeHash,
          reason: parsed.reason ?? 'REJECTED',
          parsedJson: this.parsedJson(parsed, {
            sender: dto.sender.toLowerCase(),
            subject: (dto.subject ?? '').slice(0, 200),
          }),
          sourceIntegrationId,
        });
      }

      const domain = dto.sender.split('@').pop()?.toLowerCase() ?? '';
      const institutionCode =
        Object.entries(EMAIL_DOMAIN_INSTITUTION_CODES).find(
          ([allowed]) => domain === allowed || domain.endsWith(`.${allowed}`),
        )?.[1] ?? null;
      return this.processExtraction(tx, userId, {
        source: IngestionSource.EMAIL,
        sourceKey,
        dedupeHash,
        parsed,
        institutionCode,
        fallbackDescription: dto.subject?.trim() || domain,
        parsedMeta: {
          senderDomain: domain,
          subject: (dto.subject ?? '').slice(0, 200),
          receivedAt,
          messageId: dto.messageId ?? null,
        },
        sourceIntegrationId,
      });
    });
  }

  private async processExtraction(
    tx: Prisma.TransactionClient,
    userId: string,
    input: {
      source: IngestionSource;
      sourceKey: string;
      dedupeHash: string;
      parsed: IngestResult;
      institutionCode: string | null;
      fallbackDescription: string;
      parsedMeta: Record<string, unknown>;
      sourceIntegrationId?: string;
    },
  ) {
    const extraction = input.parsed.extraction;
    const eventId = newId();
    const parsedJson = this.parsedJson(input.parsed, input.parsedMeta);

    const baseEvent = {
      id: eventId,
      userId,
      source: input.source,
      sourceKey: input.sourceKey,
      dedupeHash: input.dedupeHash,
      parserVersion: input.parsed.parserVersion ?? PARSER_VERSION,
      parsedJson: parsedJson as Prisma.InputJsonValue,
    };

    if (
      !extraction ||
      extraction.amountMinor === null ||
      extraction.amountMinor <= 0 ||
      (extraction.direction !== 'INCOME' && extraction.direction !== 'EXPENSE')
    ) {
      const event = await tx.ingestionEvent.create({
        data: {
          ...baseEvent,
          processingStatus: IngestionStatus.NEEDS_REVIEW,
          errorCode: input.parsed.reason ?? 'MISSING_CRITICAL_FIELD',
          processedAt: new Date(),
        },
      });
      return {
        eventId: event.id,
        status: 'PENDING_REVIEW',
        eventStatus: event.processingStatus,
        transaction: null,
        merged: false,
        message:
          input.parsed.reason === 'TRANSFER_DESTINATION_UNCONFIRMED'
            ? 'Cash withdrawal detected; confirm the source and destination accounts via POST /v1/transfers.'
            : 'Extraction is incomplete or low confidence; review the event before posting.',
      };
    }

    const type = extraction.direction === 'INCOME' ? TransactionType.INCOME : TransactionType.EXPENSE;
    const account = await this.resolveAccount(tx, userId, input.institutionCode);
    if (!account) {
      const event = await tx.ingestionEvent.create({
        data: {
          ...baseEvent,
          processingStatus: IngestionStatus.NEEDS_REVIEW,
          errorCode: 'NO_ACTIVE_ACCOUNT',
          processedAt: new Date(),
        },
      });
      return {
        eventId: event.id,
        status: 'PENDING_REVIEW',
        eventStatus: event.processingStatus,
        transaction: null,
        merged: false,
        message: 'No active account is available; create an account and retry with a new notification.',
      };
    }

    const occurredAt = extraction.occurredAt ?? new Date();
    const description = extraction.merchant ?? input.fallbackDescription;
    const sourceReference =
      typeof input.parsedMeta.notificationKeyHash === 'string'
        ? input.parsedMeta.notificationKeyHash
        : typeof input.parsedMeta.messageId === 'string'
          ? input.parsedMeta.messageId
          : null;

    const duplicate = await this.findBestDuplicate(tx, userId, {
      account,
      type,
      amountMinor: BigInt(extraction.amountMinor),
      occurredAt,
      description,
      sourceReference,
    });

    const exactThreshold = this.config.get<number>('ingestion.duplicateExactThreshold') ?? 0.9;
    const reviewThreshold = this.config.get<number>('ingestion.duplicateReviewThreshold') ?? 0.7;
    const isStrong =
      duplicate && (duplicate.score >= exactThreshold || duplicate.referenceExact || duplicate.identityStrong);
    const isAmbiguous = duplicate && !isStrong && duplicate.score >= reviewThreshold;

    // Strong match, or any match to an existing pending-review transaction:
    // attach this source event to the canonical transaction without adding a row.
    if (duplicate && (isStrong || duplicate.transaction.status === TransactionStatus.PENDING_REVIEW)) {
      await this.mergeEventIntoTransaction(tx, userId, baseEvent, duplicate.transaction, {
        description,
        sourceReference,
        extraction,
      });
      return {
        eventId,
        status: 'MERGED',
        eventStatus: IngestionStatus.MERGED,
        transaction: this.presentTransaction(
          await this.reloadTransaction(tx, duplicate.transaction.id),
        ),
        merged: true,
        duplicateScore: duplicate.score,
        message: 'Matched an existing canonical transaction; this source was linked as MERGED.',
      };
    }

    // Ambiguous: keep a single PENDING_REVIEW transaction linked to the candidate.
    if (isAmbiguous && duplicate) {
      const existingPending = await tx.transaction.findFirst({
        where: {
          userId,
          duplicateOfTransactionId: duplicate.transaction.id,
          status: TransactionStatus.PENDING_REVIEW,
        },
        orderBy: { createdAt: 'asc' },
      });
      if (existingPending) {
        await this.mergeEventIntoTransaction(tx, userId, baseEvent, existingPending, {
          description,
          sourceReference,
          extraction,
        });
        return {
          eventId,
          status: 'MERGED',
          eventStatus: IngestionStatus.MERGED,
          transaction: this.presentTransaction(await this.reloadTransaction(tx, existingPending.id)),
          merged: true,
          duplicateScore: duplicate.score,
          message: 'Matched an existingPendingReview transaction; this source was linked as MERGED.',
        };
      }

      const pending = await this.transactions.createInTransaction(tx, userId, {
        accountId: duplicate.transaction.accountId,
        type,
        amountMinor: Number(duplicate.transaction.amountMinor),
        currency: duplicate.transaction.currency,
        occurredAt,
        description,
        status: TransactionStatus.PENDING_REVIEW,
        source: SOURCE_OF[input.source],
        sourceIntegrationId: input.sourceIntegrationId ?? null,
        sourceReference,
        extractionConfidence: extraction.aggregateConfidence,
        extractionMetadata: {
          ...input.parsedMeta,
          reason: input.parsed.reason ?? 'AMBIGUOUS_DUPLICATE',
          duplicateScore: duplicate.score,
          candidateTransactionId: duplicate.transaction.id,
          candidates: duplicate.candidates,
        },
        duplicateOfTransactionId: duplicate.transaction.id,
      });
      await tx.ingestionEvent.create({
        data: {
          ...baseEvent,
          processingStatus: IngestionStatus.MERGED,
          transactionId: pending.id,
          errorCode: null,
          processedAt: new Date(),
        },
      });
      await this.ledger.writeTransactionAudit(
        tx,
        userId,
        pending.id,
        TransactionAuditAction.SOURCE_MERGED,
        null,
        { eventId, source: input.source, candidateTransactionId: duplicate.transaction.id },
      );
      return {
        eventId,
        status: 'PENDING_REVIEW',
        eventStatus: IngestionStatus.MERGED,
        transaction: this.presentTransaction(await this.reloadTransaction(tx, pending.id)),
        merged: false,
        duplicateScore: duplicate.score,
        message:
          'Possible duplicate of an existing transaction; one PENDING_REVIEW row was created for review.',
      };
    }

    const autoPost = input.parsed.status === 'POSTED';
    const status = autoPost ? TransactionStatus.POSTED : TransactionStatus.PENDING_REVIEW;
    const created = await this.transactions.createInTransaction(tx, userId, {
      accountId: account.id,
      type,
      amountMinor: extraction.amountMinor,
      currency: account.currency,
      occurredAt,
      description,
      status,
      source: SOURCE_OF[input.source],
      sourceIntegrationId: input.sourceIntegrationId ?? null,
      sourceReference,
      extractionConfidence: extraction.aggregateConfidence,
      extractionMetadata: {
        ...input.parsedMeta,
        confidence: extraction.confidence,
        aggregateConfidence: extraction.aggregateConfidence,
        reason: input.parsed.reason ?? null,
        directionHint: extraction.direction,
      },
      ...(status === TransactionStatus.POSTED
        ? {}
        : {
            duplicateOfTransactionId: duplicate?.transaction.id ?? null,
          }),
    });
    const event = await tx.ingestionEvent.create({
      data: {
        ...baseEvent,
        processingStatus: autoPost ? IngestionStatus.POSTED : IngestionStatus.NEEDS_REVIEW,
        transactionId: created.id,
        errorCode: autoPost ? null : input.parsed.reason ?? 'LOW_CONFIDENCE',
        processedAt: new Date(),
      },
    });
    return {
      eventId: event.id,
      status: autoPost ? 'POSTED' : 'PENDING_REVIEW',
      eventStatus: event.processingStatus,
      transaction: this.presentTransaction(await this.reloadTransaction(tx, created.id)),
      merged: false,
      ...(duplicate ? { duplicateScore: duplicate.score } : {}),
      message: autoPost
        ? 'Transaction posted automatically from extraction.'
        : 'Extraction needs review before posting.',
    };
  }

  private async findBestDuplicate(
    tx: Prisma.TransactionClient,
    userId: string,
    input: {
      account: Account;
      type: TransactionType;
      amountMinor: bigint;
      occurredAt: Date;
      description: string;
      sourceReference: string | null;
    },
  ): Promise<
    | {
        transaction: Transaction;
        score: number;
        referenceExact: boolean;
        identityStrong: boolean;
        candidates: Array<{ id: string; score: number; status: string }>;
      }
    | null
  > {
    const hours = this.config.get<number>('ingestion.crossSourceWindowHours') ?? 24;
    const windowMs = hours * 3_600_000;
    const rows = await tx.transaction.findMany({
      where: {
        userId,
        type: input.type,
        amountMinor: input.amountMinor,
        status: { in: [TransactionStatus.POSTED, TransactionStatus.PENDING_REVIEW] },
        occurredAt: {
          gte: new Date(input.occurredAt.getTime() - windowMs),
          lte: new Date(input.occurredAt.getTime() + windowMs),
        },
      },
      include: { account: { select: { institutionCode: true } } },
      orderBy: { occurredAt: 'desc' },
    });
    if (rows.length === 0) return null;

    const incoming = {
      amountMinor: input.amountMinor,
      type: input.type,
      occurredAt: input.occurredAt,
      description: input.description,
      accountId: input.account.id,
      institutionCode: input.account.institutionCode,
      sourceReference: input.sourceReference,
    };
    const scored = rows
      .map((row) => {
          const result = scoreDuplicate(incoming, {
            amountMinor: row.amountMinor,
            type: row.type,
            occurredAt: row.occurredAt,
            description: row.description,
            accountId: row.accountId,
            institutionCode: row.account.institutionCode,
            sourceReference: row.sourceReference,
          }, hours * 60);
          return result ? { row, ...result } : null;
        })
      .filter((item): item is NonNullable<typeof item> => item !== null)
      .sort((a, b) => b.score - a.score);
    if (scored.length === 0) return null;
    const best = scored[0];
    const strongIdentityWindowMinutes =
      this.config.get<number>('ingestion.strongIdentityWindowMinutes') ?? 30;
    const sameAccountOrInstitution =
      best.row.accountId === input.account.id ||
      Boolean(
        input.account.institutionCode &&
          best.row.account.institutionCode === input.account.institutionCode,
      );
    const identityStrong =
      sameAccountOrInstitution && best.timeDiffMinutes <= strongIdentityWindowMinutes;
    return {
      transaction: best.row,
      score: best.score,
      referenceExact: best.referenceExact,
      identityStrong,
      candidates: scored.slice(0, 5).map((item) => ({
        id: item.row.id,
        score: item.score,
        status: item.row.status,
      })),
    };
  }

  private async mergeEventIntoTransaction(
    tx: Prisma.TransactionClient,
    userId: string,
    baseEvent: {
      id: string;
      userId: string;
      source: IngestionSource;
      sourceKey: string;
      dedupeHash: string;
      parserVersion: string;
      parsedJson: Prisma.InputJsonValue;
    },
    canonical: Transaction,
    enrichment: { description: string; sourceReference: string | null; extraction: Extraction },
  ) {
    await tx.ingestionEvent.create({
      data: {
        ...baseEvent,
        processingStatus: IngestionStatus.MERGED,
        transactionId: canonical.id,
        errorCode: null,
        processedAt: new Date(),
      },
    });
    const before = {
      description: canonical.description,
      sourceReference: canonical.sourceReference,
    };
    const updated = await tx.transaction.update({
      where: { id: canonical.id },
      data: {
        ...(canonical.description ? {} : { description: enrichment.description }),
        ...(canonical.sourceReference
          ? {}
          : enrichment.sourceReference
            ? { sourceReference: enrichment.sourceReference }
            : {}),
      },
    });
    await this.ledger.writeTransactionAudit(
      tx,
      userId,
      canonical.id,
      TransactionAuditAction.SOURCE_MERGED,
      before,
      {
        description: updated.description,
        sourceReference: updated.sourceReference,
        eventId: baseEvent.id,
        source: baseEvent.source,
        duplicateScore: enrichment.extraction.aggregateConfidence,
      },
    );
  }

  private async resolveAccount(
    tx: Prisma.TransactionClient,
    userId: string,
    institutionCode: string | null,
  ): Promise<Account | null> {
    const active = { userId, status: 'ACTIVE' as const };
    if (institutionCode) {
      const exact = await tx.account.findFirst({
        where: { ...active, institutionCode },
        orderBy: [{ sortOrder: 'asc' }, { createdAt: 'asc' }],
      });
      if (exact) return exact;
    }
    return tx.account.findFirst({
      where: active,
      orderBy: [{ sortOrder: 'asc' }, { createdAt: 'asc' }],
    });
  }

  private async findReplay(
    tx: Prisma.TransactionClient,
    userId: string,
    source: IngestionSource,
    sourceKey: string,
    dedupeHash: string,
  ) {
    return tx.ingestionEvent.findFirst({
      where: {
        userId,
        source,
        OR: [{ sourceKey }, { dedupeHash }],
      },
    });
  }

  private async replayResponse(
    tx: Prisma.TransactionClient,
    event: {
      id: string;
      processingStatus: IngestionStatus;
      transactionId: string | null;
      errorCode: string | null;
    },
  ) {
    const canonical = event.transactionId
      ? await this.reloadTransaction(tx, event.transactionId).catch(() => null)
      : null;
    return {
      eventId: event.id,
      status: 'DUPLICATE',
      originalStatus: event.processingStatus,
      transactionId: event.transactionId,
      transaction: canonical ? this.presentTransaction(canonical) : null,
      merged: false,
      message: 'Exact source replay detected; returning the original ingestion result idempotently.',
    };
  }

  private async recordRejected(
    tx: Prisma.TransactionClient,
    userId: string,
    input: {
      source: IngestionSource;
      sourceKey: string;
      dedupeHash: string;
      reason: string;
      parsedJson: Record<string, unknown>;
      sourceIntegrationId?: string;
    },
  ) {
    const event = await tx.ingestionEvent.create({
      data: {
        userId,
        source: input.source,
        sourceKey: input.sourceKey,
        dedupeHash: input.dedupeHash,
        parserVersion: PARSER_VERSION,
        parsedJson: input.parsedJson as Prisma.InputJsonValue,
        processingStatus: IngestionStatus.REJECTED,
        errorCode: input.reason,
        processedAt: new Date(),
      },
    });
    return {
      eventId: event.id,
      status: 'REJECTED',
      eventStatus: event.processingStatus,
      transaction: null,
      merged: false,
      message: `Rejected: ${input.reason}`,
    };
  }

  private parsedJson(parsed: IngestResult, meta: Record<string, unknown>): Record<string, unknown> {
    const extraction = parsed.extraction;
    return {
      parserVersion: parsed.parserVersion,
      reason: parsed.reason ?? null,
      meta,
      ...(extraction
        ? {
            amountMinor: extraction.amountMinor,
            type: extraction.direction,
            direction: extraction.direction,
            merchant: extraction.merchant,
            description: extraction.merchant,
            occurredAt: extraction.occurredAt?.toISOString() ?? null,
            aggregateConfidence: extraction.aggregateConfidence,
            confidence: extraction.confidence,
          }
        : {}),
    };
  }

  private ingestConfig(): IngestConfig {
    return {
      ...DEFAULT_CONFIG,
      autoPostThreshold: this.config.get<number>('ingestion.autoPostThreshold') ?? 0.85,
      criticalFields: CRITICAL_FIELDS,
    };
  }

  private async reloadTransaction(tx: Prisma.TransactionClient, id: string) {
    return tx.transaction.findUniqueOrThrow({ where: { id }, include: TRANSACTION_INCLUDE });
  }

  private presentTransaction(
    row: Prisma.TransactionGetPayload<{ include: typeof TRANSACTION_INCLUDE }>,
  ) {
    return {
      id: row.id,
      accountId: row.accountId,
      type: row.type,
      amountMinor: row.amountMinor,
      currency: row.currency,
      occurredAt: row.occurredAt,
      description: row.description,
      notes: row.notes,
      categoryId: row.categoryId,
      status: row.status,
      source: row.source,
      transferGroupId: row.transferGroupId,
      sourceReference: row.sourceReference,
      extractionConfidence: row.extractionConfidence,
      extractionMetadata: row.extractionMetadata,
      categorizationSource: row.categorizationSource,
      categorizationConfidence: row.categorizationConfidence,
      uncategorized: row.uncategorized,
      duplicateOfTransactionId: row.duplicateOfTransactionId,
      postedAt: row.postedAt,
      voidedAt: row.voidedAt,
      createdAt: row.createdAt,
      updatedAt: row.updatedAt,
      account: row.account,
      category: row.category,
      accountBalanceMinor: row.account.currentBalanceMinor,
    };
  }
}

function sha256(value: string): string {
  return createHash('sha256').update(value).digest('hex');
}

function stableJson(value: unknown): string {
  if (Array.isArray(value)) return `[${value.map(stableJson).join(',')}]`;
  if (value && typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>).sort(([a], [b]) =>
      a.localeCompare(b),
    );
    return `{${entries.map(([key, entry]) => `${JSON.stringify(key)}:${stableJson(entry)}`).join(',')}}`;
  }
  return JSON.stringify(value);
}
