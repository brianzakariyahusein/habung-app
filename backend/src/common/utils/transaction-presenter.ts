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

export function presentTransactionRow(
  row: TransactionPublicRow,
  transferCounterpart: TransferCounterpart | null = null,
) {
  return {
    id: row.id,
    accountId: row.accountId,
    transferCounterpart,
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
