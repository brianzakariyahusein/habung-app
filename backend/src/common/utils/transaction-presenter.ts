import { Prisma } from '@prisma/client';

/** Shared relation selection + payload mapping for transaction history endpoints. */
export const TRANSACTION_PUBLIC_INCLUDE = {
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
  category: {
    select: { id: true, name: true, type: true, icon: true, color: true },
  },
} satisfies Prisma.TransactionInclude;

export type TransactionPublicRow = Prisma.TransactionGetPayload<{
  include: typeof TRANSACTION_PUBLIC_INCLUDE;
}>;

export interface TransferCounterpart {
  id: string;
  name: string;
  type: string | null;
}

export interface TransferParty {
  id: string;
  name: string;
  type: string | null;
}

export interface TransferSummary {
  groupId: string;
  code: string | null;
  amountMinor: bigint;
  adminFeeMinor: bigint;
  currency: string;
  occurredAt: Date;
  description: string | null;
  notes: string | null;
  fromAccount: TransferParty;
  toAccount: TransferParty;
  outTransactionId: string;
  inTransactionId: string;
}

export interface TransferRowLike {
  id: string;
  type: string;
  amountMinor: bigint;
  adminFeeMinor?: bigint | null;
  currency: string;
  occurredAt: Date;
  description: string | null;
  notes: string | null;
  code?: string | null;
  transferGroupId: string | null;
  account: TransferParty;
}

/**
 * Builds one logical transfer summary per transfer group from any collection of
 * transfer rows, then maps every row id (both sides) to that summary. Works
 * even when only one side of the transfer is present in the list.
 */
export function buildTransferSummaryMap<T extends TransferRowLike>(
  rows: T[],
): Map<string, TransferSummary> {
  const byGroup = new Map<string, T[]>();
  for (const row of rows) {
    if (!row.transferGroupId) continue;
    const list = byGroup.get(row.transferGroupId) ?? [];
    list.push(row);
    byGroup.set(row.transferGroupId, list);
  }
  const byTransaction = new Map<string, TransferSummary>();
  for (const [groupId, groupRows] of byGroup) {
    const outRow = groupRows.find((row) => row.type === 'TRANSFER_OUT');
    const inRow = groupRows.find((row) => row.type === 'TRANSFER_IN');
    if (!outRow || !inRow) continue;
    const summary: TransferSummary = {
      groupId,
      code: outRow.code ?? inRow.code ?? null,
      amountMinor: outRow.amountMinor,
      adminFeeMinor: outRow.adminFeeMinor ?? 0n,
      currency: outRow.currency,
      occurredAt: outRow.occurredAt,
      description: outRow.description ?? inRow.description ?? null,
      notes: outRow.notes ?? inRow.notes ?? null,
      fromAccount: outRow.account,
      toAccount: inRow.account,
      outTransactionId: outRow.id,
      inTransactionId: inRow.id,
    };
    byTransaction.set(outRow.id, summary);
    byTransaction.set(inRow.id, summary);
  }
  return byTransaction;
}

export function presentTransactionRow(
  row: TransactionPublicRow,
  transferCounterpart: TransferCounterpart | null = null,
  transfer: TransferSummary | null = null,
) {
  return {
    id: row.id,
    code: row.code ?? null,
    accountId: row.accountId,
    transferCounterpart,
    transfer,
    type: row.type,
    amountMinor: row.amountMinor,
    adminFeeMinor: row.adminFeeMinor ?? 0n,
    currency: row.currency,
    occurredAt: row.occurredAt,
    description: row.description,
    notes: row.notes,
    categoryId: row.categoryId,
    status: row.status,
    source: row.source,
    transferGroupId: row.transferGroupId,
    sourceIntegrationId: row.sourceIntegrationId,
    sourceReference: row.sourceReference,
    extractionConfidence: row.extractionConfidence,
    extractionMetadata: row.extractionMetadata,
    categorizationSource: row.categorizationSource,
    categorizationConfidence: row.categorizationConfidence,
    uncategorized: row.uncategorized,
    duplicateOfTransactionId: row.duplicateOfTransactionId,
    clientMutationId: row.clientMutationId,
    postedAt: row.postedAt,
    voidedAt: row.voidedAt,
    createdAt: row.createdAt,
    updatedAt: row.updatedAt,
    account: row.account,
    category: row.category,
    accountBalanceMinor: row.account.currentBalanceMinor,
  };
}
