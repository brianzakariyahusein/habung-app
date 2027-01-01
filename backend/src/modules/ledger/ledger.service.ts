import { Injectable } from '@nestjs/common';
import { AccountStatus, Prisma, TransactionAuditAction, TransactionType } from '@prisma/client';
import { Errors } from '../../common/errors';

export type LedgerTx = Prisma.TransactionClient;

export function transactionEffect(type: TransactionType, amountMinor: bigint): bigint {
  return type === TransactionType.INCOME || type === TransactionType.TRANSFER_IN ? amountMinor : -amountMinor;
}

@Injectable()
export class LedgerService {
  async lockAccount(tx: LedgerTx, userId: string, accountId: string, requireActive = false) {
    const rows = await tx.$queryRaw<Array<{ id: string }>>`
      SELECT "id" FROM "accounts" WHERE "id" = ${accountId}::uuid AND "user_id" = ${userId}::uuid FOR UPDATE
    `;
    if (rows.length === 0) throw Errors.notFound('Account not found');
    const account = await tx.account.findUnique({ where: { id: accountId } });
    if (!account) throw Errors.notFound('Account not found');
    if (requireActive && account.status !== AccountStatus.ACTIVE) {
      throw Errors.unprocessable('ACCOUNT_ARCHIVED', 'Archived account cannot be used for new transactions');
    }
    return account;
  }

  async lockAccounts(tx: LedgerTx, userId: string, accountIds: string[], requireActive = false) {
    const uniqueSorted = [...new Set(accountIds)].sort();
    const locked = [];
    for (const accountId of uniqueSorted) {
      locked.push(await this.lockAccount(tx, userId, accountId, requireActive));
    }
    return locked;
  }

  async lockUser(tx: LedgerTx, userId: string): Promise<void> {
    const rows = await tx.$queryRaw<Array<{ id: string }>>`
      SELECT "id" FROM "users" WHERE "id" = ${userId}::uuid FOR UPDATE
    `;
    if (rows.length === 0) throw Errors.notFound('User not found');
  }

  async computeCurrentBalance(
    tx: LedgerTx,
    userId: string,
    accountId: string,
    initialBalanceMinor: bigint,
  ): Promise<bigint> {
    const rows = await tx.$queryRaw<Array<{ delta: bigint | string | null }>>`
      SELECT COALESCE(SUM(
        CASE
          WHEN "type" IN ('INCOME', 'TRANSFER_IN') THEN "amount_minor"
          WHEN "type" = 'TRANSFER_OUT' THEN -("amount_minor" + "admin_fee_minor")
          ELSE -"amount_minor"
        END
      ), 0)::bigint AS delta
      FROM "transactions"
      WHERE "user_id" = ${userId}::uuid
        AND "account_id" = ${accountId}::uuid
        AND "status" = 'POSTED'
    `;
    const delta = BigInt(rows[0]?.delta ?? 0);
    return initialBalanceMinor + delta;
  }

  async recalculateAccount(tx: LedgerTx, userId: string, accountId: string) {
    const account = await this.lockAccount(tx, userId, accountId);
    const current = await this.computeCurrentBalance(
      tx,
      userId,
      accountId,
      account.initialBalanceMinor,
    );
    return tx.account.update({
      where: { id: accountId },
      data: {
        currentBalanceMinor: current,
        version: { increment: 1 },
      },
    });
  }

  async applyBalanceDelta(tx: LedgerTx, accountId: string, delta: bigint): Promise<void> {
    await tx.account.update({
      where: { id: accountId },
      data: {
        currentBalanceMinor: { increment: delta },
        version: { increment: 1 },
      },
    });
  }

  async writeTransactionAudit(
    tx: LedgerTx,
    userId: string,
    transactionId: string,
    action: TransactionAuditAction,
    before: unknown,
    after: unknown,
  ): Promise<void> {
    const toJson = (value: unknown) =>
      JSON.parse(
        JSON.stringify(value, (_key, entry) => (typeof entry === 'bigint' ? entry.toString() : entry)),
      ) as Prisma.InputJsonValue;
    await tx.transactionAuditLog.create({
      data: {
        userId,
        transactionId,
        action,
        beforeJson: before === undefined ? undefined : toJson(before),
        afterJson: after === undefined ? undefined : toJson(after),
      },
    });
  }
}
