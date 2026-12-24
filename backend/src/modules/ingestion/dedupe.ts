import { merchantSimilarity } from '../../common/utils/merchant';

export interface DuplicateCandidate {
  amountMinor: bigint | number;
  type: 'INCOME' | 'EXPENSE' | string;
  occurredAt: Date;
  description?: string | null;
  accountId?: string | null;
  institutionCode?: string | null;
  sourceReference?: string | null;
}

export interface DuplicateQuery {
  amountMinor: bigint | number;
  type: 'INCOME' | 'EXPENSE' | string;
  occurredAt: Date;
  description?: string | null;
  accountId?: string | null;
  institutionCode?: string | null;
  sourceReference?: string | null;
}

export interface DuplicateScore {
  score: number;
  referenceExact: boolean;
  timeDiffMinutes: number;
}

/**
 * Duplicate scoring from TDD Section 6.6 (rule 4). Amount and direction must
 * match exactly; the remaining fields contribute a weighted [0,1] score.
 * Returns null when the candidate is not comparable (different amount/type).
 */
export function scoreDuplicate(
  incoming: DuplicateQuery,
  existing: DuplicateCandidate,
  windowMinutes: number,
): DuplicateScore | null {
  if (String(incoming.amountMinor) !== String(existing.amountMinor)) return null;
  if (incoming.type !== existing.type) return null;

  const timeDiffMinutes = Math.abs(incoming.occurredAt.getTime() - existing.occurredAt.getTime()) / 60_000;
  if (timeDiffMinutes > windowMinutes) return null;

  const referenceExact = Boolean(
    incoming.sourceReference &&
      existing.sourceReference &&
      incoming.sourceReference === existing.sourceReference,
  );
  if (referenceExact) {
    return { score: 1, referenceExact: true, timeDiffMinutes };
  }

  const amountScore = 1;
  const timeScore = Math.max(0, 1 - timeDiffMinutes / Math.max(1, windowMinutes));

  let accountScore = 0;
  if (incoming.accountId && existing.accountId && incoming.accountId === existing.accountId) {
    accountScore = 1;
  } else if (
    incoming.institutionCode &&
    existing.institutionCode &&
    incoming.institutionCode === existing.institutionCode
  ) {
    accountScore = 1;
  } else if (!incoming.accountId && !existing.accountId && !incoming.institutionCode && !existing.institutionCode) {
    accountScore = 0.4;
  } else if (!incoming.accountId || !existing.accountId) {
    accountScore = 0.2;
  }

  const merchantScore = merchantSimilarity(incoming.description, existing.description);
  const score = 0.4 * amountScore + 0.2 * timeScore + 0.25 * accountScore + 0.15 * merchantScore;
  return {
    score: Math.round(score * 10000) / 10000,
    referenceExact: false,
    timeDiffMinutes,
  };
}
