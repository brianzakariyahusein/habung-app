import { Injectable } from '@nestjs/common';
import {
  Prisma,
  TransactionAuditAction,
  TransactionSource,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import { nextTransactionCode } from '../../common/utils/transaction-code';
import { LedgerService } from '../ledger/ledger.service';
import { PrismaService } from '../../prisma/prisma.service';
import { CreateTransferDto } from './dto/transactions.dto';

@Injectable()
export class TransfersService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly ledger: LedgerService,
  ) {}

  async create(userId: string, dto: CreateTransferDto) {
    return this.prisma.$transaction((tx) => this.createInTransaction(tx, userId, dto));
  }

  /** Creates the paired TRANSFER_OUT/TRANSFER_IN rows inside an existing transaction. */
  async createInTransaction(tx: Prisma.TransactionClient, userId: string, dto: CreateTransferDto) {
    if (dto.fromAccountId === dto.toAccountId) {
      throw Errors.validation('fromAccountId and toAccountId must be different accounts');
    }
    const occurredAt = new Date(dto.occurredAt);
    if (Number.isNaN(occurredAt.getTime())) throw Errors.validation('occurredAt is not a valid timestamp');

    // Always lock accounts in a deterministic order to avoid deadlocks.
    const fromAccount = await this.ledger.lockAccount(tx, userId, dto.fromAccountId, true);
    const toAccount = await this.ledger.lockAccount(tx, userId, dto.toAccountId, true);
      if (fromAccount.currency !== toAccount.currency) {
        throw Errors.unprocessable('CURRENCY_MISMATCH', 'Transfer accounts must use the same currency');
      }
      for (const account of [fromAccount, toAccount]) {
        if (occurredAt.getTime() < account.initialBalanceDate.getTime()) {
          throw Errors.unprocessable(
            'TRANSACTION_BEFORE_INITIAL_BALANCE',
            'occurredAt is before the account initial balance date',
          );
        }
      }
      const amountMinor = BigInt(dto.amountMinor);
      const adminFeeMinor = BigInt(dto.adminFeeMinor ?? 0);
      if (adminFeeMinor < 0n) throw Errors.validation('adminFeeMinor must not be negative');
      const transferGroupId = newId();
      const code = await nextTransactionCode(tx, userId, occurredAt, 'TRF');
      const base = {
        userId,
        code,
        amountMinor,
        adminFeeMinor,
        currency: fromAccount.currency,
        occurredAt,
        description: dto.description ?? null,
        notes: dto.notes ?? null,
        status: TransactionStatus.POSTED,
        source: TransactionSource.MANUAL,
        transferGroupId,
        postedAt: new Date(),
      };
      const outTx = await tx.transaction.create({
        data: {
          ...base,
          accountId: fromAccount.id,
          type: TransactionType.TRANSFER_OUT,
          clientMutationId: dto.clientMutationId ?? null,
        },
      });
      const inTx = await tx.transaction.create({
        data: {
          ...base,
          accountId: toAccount.id,
          type: TransactionType.TRANSFER_IN,
        },
      });

      await this.ledger.applyBalanceDelta(tx, fromAccount.id, -(amountMinor + adminFeeMinor));
      await this.ledger.applyBalanceDelta(tx, toAccount.id, amountMinor);

      for (const row of [outTx, inTx]) {
        await this.ledger.writeTransactionAudit(
          tx,
          userId,
          row.id,
          TransactionAuditAction.CREATED,
          null,
          {
            type: row.type,
            amountMinor: row.amountMinor.toString(),
            adminFeeMinor: row.adminFeeMinor.toString(),
            accountId: row.accountId,
            transferGroupId,
            code,
            status: row.status,
          },
        );
      }

    const refreshed = await tx.account.findMany({ where: { id: { in: [fromAccount.id, toAccount.id] } } });
    return {
      transferGroupId,
      fromTransaction: this.present(outTx),
      toTransaction: this.present(inTx),
      accounts: refreshed.map((account) => ({
        id: account.id,
        name: account.name,
        type: account.type,
        currentBalanceMinor: account.currentBalanceMinor,
        version: account.version,
      })),
    };
  }

  private present(row: {
    id: string;
    code: string | null;
    accountId: string;
    type: TransactionType;
    amountMinor: bigint;
    adminFeeMinor: bigint;
    currency: string;
    occurredAt: Date;
    description: string | null;
    notes: string | null;
    status: TransactionStatus;
    source: TransactionSource;
    transferGroupId: string | null;
    clientMutationId: string | null;
    postedAt: Date | null;
    createdAt: Date;
  }) {
    return {
      id: row.id,
      code: row.code,
      accountId: row.accountId,
      type: row.type,
      amountMinor: row.amountMinor,
      adminFeeMinor: row.adminFeeMinor,
      currency: row.currency,
      occurredAt: row.occurredAt,
      description: row.description,
      notes: row.notes,
      status: row.status,
      source: row.source,
      transferGroupId: row.transferGroupId,
      clientMutationId: row.clientMutationId,
      postedAt: row.postedAt,
      createdAt: row.createdAt,
    };
  }
}
