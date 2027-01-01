import { Prisma } from '@prisma/client';

export type TransactionCodePrefix = 'IN' | 'EXP' | 'TRF';

export function codePrefixFor(
  type: string,
  metadata?: Record<string, unknown> | null,
): TransactionCodePrefix {
  if (type === 'INCOME') return 'IN';
  if (type === 'TRANSFER_OUT' || type === 'TRANSFER_IN') return 'TRF';
  if (metadata && metadata.directionHint === 'TRANSFER') return 'TRF';
  return 'EXP';
}

/** YYYYMMDD in Asia/Jakarta (WIB, UTC+7, no DST). */
export function transactionCodeDay(date: Date): string {
  const shifted = new Date(date.getTime() + 7 * 3_600_000);
  return shifted.toISOString().slice(0, 10).replace(/-/g, '');
}

type RawExecutor = Pick<Prisma.TransactionClient, '$queryRaw'>;

/**
 * Allocates the next human-readable code (e.g. IN-202701010001) atomically.
 * The per-user/prefix/day counter row is incremented with INSERT ... ON CONFLICT
 * so concurrent creations never collide.
 */
export async function nextTransactionCode(
  tx: RawExecutor,
  userId: string,
  occurredAt: Date,
  prefix: TransactionCodePrefix,
): Promise<string> {
  const day = transactionCodeDay(occurredAt);
  const rows = await tx.$queryRaw<Array<{ value: number | bigint }>>`
    INSERT INTO "transaction_code_sequences" ("user_id", "prefix", "day", "value")
    VALUES (${userId}::uuid, ${prefix}, ${day}, 1)
    ON CONFLICT ("user_id", "prefix", "day")
    DO UPDATE SET "value" = "transaction_code_sequences"."value" + 1
    RETURNING "value"
  `;
  const value = Number(rows[0]?.value ?? 1);
  return `${prefix}-${day}${String(value).padStart(4, '0')}`;
}
