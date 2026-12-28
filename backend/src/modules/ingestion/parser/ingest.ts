// Ingestion decision layer ported from testing/harness-extract (src/ingest.ts).
// Implements the extraction confidence gate from TDD Sections 6.4 and 6.5.

import { DEFAULT_EMAIL_DOMAINS, DEFAULT_NOTIFICATION_PACKAGES } from '../../../common/catalog';
import {
  CRITICAL_FIELDS,
  PARSER_VERSION,
  extractFinancialValue,
  type Extraction,
} from './extract';

export type IngestStatus = 'POSTED' | 'PENDING_REVIEW' | 'REJECTED';

export interface IngestConfig {
  autoPostThreshold: number;
  criticalFields: Array<'amount' | 'direction' | 'occurredAt' | 'account' | 'merchant'>;
  allowedNotificationPackages: string[];
  allowedEmailDomains: string[];
}

export const DEFAULT_CONFIG: IngestConfig = {
  autoPostThreshold: 0.85,
  criticalFields: CRITICAL_FIELDS,
  allowedNotificationPackages: DEFAULT_NOTIFICATION_PACKAGES,
  allowedEmailDomains: DEFAULT_EMAIL_DOMAINS,
};

export interface IngestResult {
  status: IngestStatus;
  reason?: string;
  extraction?: Extraction;
  parserVersion: string;
}

export function isEmailDomainAllowed(senderOrDomain: string, allowedDomains: string[]): boolean {
  const domain = senderOrDomain.includes('@')
    ? senderOrDomain.split('@').pop()?.toLowerCase() ?? ''
    : senderOrDomain.toLowerCase();
  return allowedDomains.some((allowed) => domain === allowed || domain.endsWith(`.${allowed}`));
}

export function ingestNotification(
  notification: {
    packageName: string;
    title?: string;
    text?: string;
    bigText?: string;
    subText?: string;
    postTime?: string;
  },
  config: IngestConfig = DEFAULT_CONFIG,
): IngestResult {
  if (!config.allowedNotificationPackages.includes(notification.packageName)) {
    return { status: 'REJECTED', reason: 'UNALLOWED_PACKAGE', parserVersion: PARSER_VERSION };
  }
  const body = [notification.title, notification.text, notification.bigText, notification.subText]
    .filter((part): part is string => Boolean(part && part.trim()))
    .join('\n');
  return decide(
    body,
    {
      sourceKnown: true,
      occurredAt: notification.postTime ? new Date(notification.postTime) : undefined,
    },
    config,
  );
}

export function ingestEmail(
  email: { sender: string; subject?: string; body?: string; receivedAt?: string },
  config: IngestConfig = DEFAULT_CONFIG,
): IngestResult {
  if (!isEmailDomainAllowed(email.sender, config.allowedEmailDomains)) {
    return { status: 'REJECTED', reason: 'UNALLOWED_SENDER', parserVersion: PARSER_VERSION };
  }
  const text = [email.subject, email.body].filter((part): part is string => Boolean(part)).join('\n');
  return decide(
    text,
    {
      sourceKnown: true,
      occurredAt: email.receivedAt ? new Date(email.receivedAt) : undefined,
    },
    config,
  );
}

function decide(
  text: string,
  ctx: { occurredAt?: Date; sourceKnown?: boolean },
  config: IngestConfig,
): IngestResult {
  const extraction = extractFinancialValue(text, ctx);
  const { amountMinor, direction } = extraction;

  if (amountMinor === null && direction === null) {
    return {
      status: 'REJECTED',
      reason: 'NO_FINANCIAL_CONTENT',
      extraction,
      parserVersion: PARSER_VERSION,
    };
  }
  // Withdrawal wording yields a transfer draft; destination is unconfirmed => review.
  if (direction === 'TRANSFER') {
    return {
      status: 'PENDING_REVIEW',
      reason: 'TRANSFER_DESTINATION_UNCONFIRMED',
      extraction,
      parserVersion: PARSER_VERSION,
    };
  }
  const criticalOk = config.criticalFields.every(
    (field) => extraction.confidence[field] >= config.autoPostThreshold,
  );
  if (!criticalOk || extraction.aggregateConfidence < config.autoPostThreshold) {
    return {
      status: 'PENDING_REVIEW',
      reason: 'LOW_CONFIDENCE',
      extraction,
      parserVersion: PARSER_VERSION,
    };
  }
  return { status: 'POSTED', extraction, parserVersion: PARSER_VERSION };
}
