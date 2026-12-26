import { HttpStatus, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  AccountStatus,
  AccountType,
  ChatRole,
  DraftStatus,
  InputMode,
  Prisma,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { ApiError, Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import {
  AI_UNAVAILABLE_REPLY,
  SAFE_INVESTMENT_REPLY,
  applyOutputGuardrail,
  isInvestmentAdviceRequest,
} from '../../common/utils/guardrail';
import { CategorizationService } from '../categories/categorization.service';
import { LedgerService } from '../ledger/ledger.service';
import { extractFinancialValue } from '../ingestion/parser/extract';
import { TransactionsService } from '../transactions/transactions.service';
import { ConfirmChatDraftDto, SendChatMessageDto } from './dto/chat.dto';
import { PrismaService } from '../../prisma/prisma.service';

export interface ChatDraft {
  type: TransactionType;
  amountMinor: number;
  accountId: string;
  accountName: string;
  currency: string;
  categoryId: string | null;
  occurredAt: string;
  description: string;
  requiresConfirmation: true;
  isCash: boolean;
  confidence: number;
}

@Injectable()
export class ChatService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
    private readonly ledger: LedgerService,
    private readonly transactions: TransactionsService,
    private readonly categorization: CategorizationService,
  ) {}

  async listSessions(userId: string) {
    const messages = await this.prisma.chatMessage.findMany({
      where: { userId },
      orderBy: { createdAt: 'desc' },
      take: 500,
      select: { sessionId: true, content: true, role: true, createdAt: true },
    });
    const sessions = new Map<
      string,
      { id: string; title: string; lastMessage: string; lastMessageAt: Date; messageCount: number }
    >();
    for (const message of messages) {
      const current = sessions.get(message.sessionId);
      if (!current) {
        sessions.set(message.sessionId, {
          id: message.sessionId,
          title: message.content.slice(0, 80),
          lastMessage: message.content.slice(0, 160),
          lastMessageAt: message.createdAt,
          messageCount: 1,
        });
      } else {
        current.messageCount += 1;
      }
    }
    return { data: [...sessions.values()] };
  }

  async createSession(userId: string) {
    const sessionId = newId();
    // Touch the user row so an unknown session id is still scoped and persisted lazily.
    const session = { id: sessionId, userId, createdAt: new Date() };
    return {
      id: session.id,
      title: null,
      createdAt: session.createdAt,
    };
  }

  async getSessionMessages(userId: string, sessionId: string) {
    const messages = await this.prisma.chatMessage.findMany({
      where: { userId, sessionId },
      orderBy: { createdAt: 'asc' },
    });
    if (messages.length === 0) throw Errors.notFound('Chat session not found');
    return {
      sessionId,
      data: messages.map((message) => this.presentMessage(message)),
    };
  }

  async sendMessage(userId: string, dto: SendChatMessageDto) {
    const sessionId = dto.sessionId ?? newId();
    const inputMode = dto.inputMode ?? InputMode.TEXT;
    const content = dto.content.trim();

    if (dto.sessionId) {
      const existing = await this.prisma.chatMessage.findFirst({
        where: { userId, sessionId },
        select: { id: true },
      });
      if (!existing) throw Errors.notFound('Chat session not found');
    }

    await this.prisma.chatMessage.create({
      data: {
        userId,
        sessionId,
        role: ChatRole.USER,
        inputMode,
        content,
      },
    });

    if (isInvestmentAdviceRequest(content)) {
      const reply = await this.prisma.chatMessage.create({
        data: {
          userId,
          sessionId,
          role: ChatRole.ASSISTANT,
          inputMode,
          content: SAFE_INVESTMENT_REPLY,
          intent: 'INVESTMENT_ADVICE_REQUEST',
          draftStatus: DraftStatus.NONE,
        },
      });
      return {
        messageId: reply.id,
        sessionId,
        reply: SAFE_INVESTMENT_REPLY,
        draft: null,
        intent: 'INVESTMENT_ADVICE_REQUEST',
        guardrailBlocked: true,
        requiresConfirmation: false,
      };
    }

    const extraction = extractFinancialValue(content, { occurredAt: new Date(), sourceKnown: true });
    const direction = extraction.direction;
    if (
      extraction.amountMinor === null ||
      extraction.amountMinor <= 0 ||
      (direction !== 'INCOME' && direction !== 'EXPENSE')
    ) {
      const replyText =
        'Aku belum menemukan nominal dan jenis transaksi yang jelas. Tulis misalnya "beli kopi 25.000" atau gunakan formulir manual.';
      const reply = await this.prisma.chatMessage.create({
        data: {
          userId,
          sessionId,
          role: ChatRole.ASSISTANT,
          inputMode,
          content: replyText,
          intent: 'FINANCE_QUERY',
          draftStatus: DraftStatus.NONE,
        },
      });
      return {
        messageId: reply.id,
        sessionId,
        reply: replyText,
        draft: null,
        intent: 'FINANCE_QUERY',
        guardrailBlocked: false,
        requiresConfirmation: false,
      };
    }

    const type = direction === 'INCOME' ? TransactionType.INCOME : TransactionType.EXPENSE;
    const accounts = await this.prisma.account.findMany({
      where: { userId, status: AccountStatus.ACTIVE },
      orderBy: [{ sortOrder: 'asc' }, { createdAt: 'asc' }],
    });
    const wantsCash = /\b(tunai|cash|kas)\b/i.test(content);
    const account =
      (wantsCash ? accounts.find((item) => item.type === AccountType.CASH) : undefined) ??
      accounts.find((item) => item.type === AccountType.CASH) ??
      accounts[0];
    if (!account) {
      const reply = await this.prisma.chatMessage.create({
        data: {
          userId,
          sessionId,
          role: ChatRole.ASSISTANT,
          inputMode,
          content: 'Kamu belum punya akun aktif. Tambahkan akun dulu di Kelola agar draft transaksi bisa disimpan.',
          intent: 'CREATE_TRANSACTION',
          draftStatus: DraftStatus.NONE,
        },
      });
      return {
        messageId: reply.id,
        sessionId,
        reply: reply.content,
        draft: null,
        intent: 'CREATE_TRANSACTION',
        guardrailBlocked: false,
        requiresConfirmation: false,
      };
    }

    const categorization = await this.categorization.categorize(this.prisma, userId, {
      type,
      description: extraction.merchant ?? content,
    });
    const occurredAt = (extraction.occurredAt ?? new Date()).toISOString();
    const description = extraction.merchant ?? content.slice(0, 120);
    const draft: ChatDraft = {
      type,
      amountMinor: extraction.amountMinor,
      accountId: account.id,
      accountName: account.name,
      currency: account.currency,
      categoryId: categorization.categoryId,
      occurredAt,
      description,
      requiresConfirmation: true,
      isCash: wantsCash || account.type === AccountType.CASH,
      confidence: extraction.aggregateConfidence,
    };

    const rawReply = `Aku buat draft ${type === TransactionType.EXPENSE ? 'pengeluaran' : 'pemasukan'} Rp${draft.amountMinor.toLocaleString('id-ID')}${
      draft.isCash ? ' (tunai, wajib konfirmasi eksplisit)' : ''
    }. Cek dulu ya sebelum disimpan.`;
    const guarded = applyOutputGuardrail(rawReply);
    const reply = await this.prisma.chatMessage.create({
      data: {
        userId,
        sessionId,
        role: ChatRole.ASSISTANT,
        inputMode,
        content: guarded.text,
        intent: 'CREATE_TRANSACTION',
        draftJson: draft as unknown as Prisma.InputJsonValue,
        draftStatus: guarded.blocked ? DraftStatus.NONE : DraftStatus.DRAFT,
      },
    });

    return {
      messageId: reply.id,
      sessionId,
      reply: guarded.text,
      draft: guarded.blocked ? null : draft,
      intent: 'CREATE_TRANSACTION',
      guardrailBlocked: guarded.blocked,
      requiresConfirmation: true,
    };
  }

  async confirmDraft(userId: string, messageId: string, dto: ConfirmChatDraftDto) {
    return this.prisma.$transaction(async (tx) => {
      await this.ledger.lockUser(tx, userId);
      const message = await tx.chatMessage.findFirst({ where: { id: messageId, userId, role: ChatRole.ASSISTANT } });
      if (!message) throw Errors.notFound('Chat draft not found');
      if (message.draftStatus === DraftStatus.CONFIRMED || message.draftStatus === DraftStatus.DISCARDED) {
        throw new ApiError(
          'DRAFT_ALREADY_CONFIRMED',
          HttpStatus.CONFLICT,
          'Chat draft was already confirmed or discarded',
        );
      }
      if (message.draftStatus !== DraftStatus.DRAFT || !message.draftJson) {
        throw Errors.unprocessable('DRAFT_NOT_FOUND', 'Message does not contain a pending draft');
      }
      const ttlMinutes = this.config.get<number>('chat.draftTtlMinutes') ?? 1440;
      if (Date.now() - message.createdAt.getTime() > ttlMinutes * 60_000) {
        throw new ApiError('DRAFT_EXPIRED', HttpStatus.GONE, 'Chat draft has expired');
      }
      const draft = message.draftJson as unknown as ChatDraft;
      const type = dto.type ?? draft.type;
      if (type !== TransactionType.INCOME && type !== TransactionType.EXPENSE) {
        throw Errors.validation('Draft type must be INCOME or EXPENSE');
      }
      const amountMinor = dto.amountMinor ?? Number(draft.amountMinor);
      if (!Number.isInteger(amountMinor) || amountMinor <= 0) {
        throw Errors.validation('Draft amountMinor must be a positive integer');
      }
      const accountId = dto.accountId ?? draft.accountId;
      const occurredAt = dto.occurredAt ? new Date(dto.occurredAt) : new Date(draft.occurredAt);
      if (Number.isNaN(occurredAt.getTime())) throw Errors.validation('occurredAt is not a valid timestamp');
      const account = await tx.account.findFirst({ where: { id: accountId, userId } });
      if (!account) throw Errors.notFound('Account not found');

      const typeChanged = dto.type !== undefined && dto.type !== draft.type;
      const created = await this.transactions.createInTransaction(tx, userId, {
        accountId: account.id,
        type,
        amountMinor,
        currency: account.currency,
        occurredAt,
        categoryId: dto.categoryId ?? (typeChanged ? undefined : draft.categoryId ?? undefined),
        description: dto.description ?? draft.description,
        notes: dto.notes,
        status: TransactionStatus.POSTED,
        source: message.inputMode === InputMode.VOICE ? TransactionSource.VOICE : TransactionSource.CHAT,
        clientMutationId: message.id,
        postedAt: new Date(),
      });

      await tx.chatMessage.update({
        where: { id: message.id },
        data: {
          draftStatus: DraftStatus.CONFIRMED,
          linkedTransactionId: created.id,
          confirmedAt: new Date(),
        },
      });

      return {
        messageId: message.id,
        sessionId: message.sessionId,
        status: 'CONFIRMED',
        transaction: {
          id: created.id,
          accountId: created.accountId,
          type: created.type,
          amountMinor: created.amountMinor,
          currency: created.currency,
          occurredAt: created.occurredAt,
          description: created.description,
          notes: created.notes,
          categoryId: created.categoryId,
          status: created.status,
          source: created.source,
          clientMutationId: created.clientMutationId,
          postedAt: created.postedAt,
        },
      };
    });
  }

  async discardDraft(userId: string, messageId: string) {
    const message = await this.prisma.chatMessage.findFirst({
      where: { id: messageId, userId, role: ChatRole.ASSISTANT },
    });
    if (!message) throw Errors.notFound('Chat draft not found');
    if (message.draftStatus === DraftStatus.CONFIRMED || message.draftStatus === DraftStatus.DISCARDED) {
      throw new ApiError(
        'DRAFT_ALREADY_CONFIRMED',
        HttpStatus.CONFLICT,
        'Chat draft was already confirmed or discarded',
      );
    }
    if (message.draftStatus !== DraftStatus.DRAFT) {
      throw Errors.unprocessable('DRAFT_NOT_FOUND', 'Message does not contain a pending draft');
    }
    await this.prisma.chatMessage.update({
      where: { id: message.id },
      data: { draftStatus: DraftStatus.DISCARDED },
    });
    return { messageId: message.id, status: 'DISCARDED' };
  }

  speechTranscribe() {
    throw new ApiError('AI_UNAVAILABLE', HttpStatus.SERVICE_UNAVAILABLE, AI_UNAVAILABLE_REPLY);
  }

  private presentMessage(message: {
    id: string;
    sessionId: string;
    role: ChatRole;
    inputMode: InputMode;
    content: string;
    intent: string | null;
    draftJson: Prisma.JsonValue | null;
    draftStatus: DraftStatus;
    linkedTransactionId: string | null;
    confirmedAt: Date | null;
    createdAt: Date;
  }) {
    return {
      id: message.id,
      sessionId: message.sessionId,
      role: message.role,
      inputMode: message.inputMode,
      content: message.content,
      intent: message.intent,
      draft: message.draftJson,
      draftStatus: message.draftStatus,
      linkedTransactionId: message.linkedTransactionId,
      confirmedAt: message.confirmedAt,
      createdAt: message.createdAt,
    };
  }
}
