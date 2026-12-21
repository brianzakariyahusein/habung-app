// Ingestion decision layer (TDD §6.3 state machine, §6.4 thresholds, §6.2 withdrawals).
import { extractFinancialValue, WEIGHTS, type Extraction, type ExtractContext } from './extract.js';

export type IngestStatus = 'POSTED' | 'PENDING_REVIEW' | 'REJECTED';

export interface IngestConfig {
  autoPostThreshold: number;
  criticalFields: Array<keyof typeof WEIGHTS>;
  allowedNotificationPackages: string[];
  allowedEmailDomains: string[];
}

export const DEFAULT_CONFIG: IngestConfig = {
  autoPostThreshold: 0.85,
  criticalFields: ['amount', 'direction', 'occurredAt', 'account'],
  // Spike outcome (§14.2); config-driven so coverage grows without app releases.
  // Package IDs diverge from Play Store listing (verified 2026-12-19).
  allowedNotificationPackages: [
    // banks
    'com.bca', // BCA mobile
    'com.bca.mybca.omni.android', // myBCA
    'id.bmri.livin', // Livin' by Mandiri
    'id.co.bri.brimo', // BRImo
    'src.com.bni', // BNI Mobile Banking
    'id.co.cimbniaga.mobile.android', // OCTO by CIMB Niaga
    'net.myinfosys.PermataMobileX', // Permata ME
    'com.jago.digitalBanking', // Bank Jago
    'id.co.bankbkemobile.digitalbank', // SeaBank
    'co.id.bankbsi.superapp', // BYOND by BSI
    'id.co.btn.mobilebanking.android', // bale by BTN
    'com.alloapp.yump', // Allo Bank
    'com.btpn.dc', // Jenius
    'com.bnc.finance', // BNC Digital
    // e-wallets
    'com.gojek.gopay', // GoPay
    'com.gojek.app', // Gojek
    'id.dana', // DANA
    'ovo.id', // OVO
    'com.shopeepay.id', // ShopeePay
    'com.telkom.mwallet', // LinkAja
    'id.flip', // Flip
  ],
  allowedEmailDomains: [
    'bca.co.id',
    'gopay.com',
    'bankmandiri.co.id',
    'bri.co.id',
    'bni.co.id',
    'cimbniaga.co.id',
    'permatabank.com',
    'jago.com',
    'seabank.co.id',
    'bankbsi.co.id',
    'btn.co.id',
    'allobank.com',
    'btpn.com',
    'jenius.com',
    'bankneocommerce.co.id',
    'dana.id',
    'ovo.id',
    'shopeepay.co.id',
    'linkaja.id',
    'flip.id',
  ],
};

// Subdomains of an allowed domain (e.g. notif.bca.co.id) are allowed too.
function domainAllowed(domain: string, allowedDomains: string[]): boolean {
  return allowedDomains.some((allowed) => domain === allowed || domain.endsWith(`.${allowed}`));
}

export interface IngestResult {
  status: IngestStatus;
  reason?: string;
  extraction?: Extraction;
}

export function ingestNotification(
  notification: {
    packageName: string;
    title?: string;
    text?: string;
    postTime?: string;
  },
  config: IngestConfig = DEFAULT_CONFIG,
): IngestResult {
  if (!config.allowedNotificationPackages.includes(notification.packageName)) {
    return { status: 'REJECTED', reason: 'UNALLOWED_PACKAGE' };
  }
  const ctx: ExtractContext = {
    sourceKnown: true,
    occurredAt: notification.postTime ? new Date(notification.postTime) : undefined,
  };
  return decide(`${notification.title ?? ''}\n${notification.text ?? ''}`, ctx, config);
}

export function ingestEmail(
  email: { sender: string; subject?: string; body?: string; receivedAt?: string },
  config: IngestConfig = DEFAULT_CONFIG,
): IngestResult {
  const domain = email.sender.split('@')[1]?.toLowerCase() ?? '';
  if (!domainAllowed(domain, config.allowedEmailDomains)) {
    return { status: 'REJECTED', reason: 'UNALLOWED_SENDER' };
  }
  const ctx: ExtractContext = {
    sourceKnown: true,
    occurredAt: email.receivedAt ? new Date(email.receivedAt) : undefined,
  };
  return decide(`${email.subject ?? ''}\n${email.body ?? ''}`, ctx, config);
}

function decide(text: string, ctx: ExtractContext, config: IngestConfig): IngestResult {
  const extraction = extractFinancialValue(text, ctx);
  const { amountMinor, direction } = extraction;

  if (amountMinor === null && direction === null) {
    return { status: 'REJECTED', reason: 'NO_FINANCIAL_CONTENT', extraction }; // FR-037
  }
  // Withdrawal wording yields a TRANSFER draft to Cash; destination unconfirmed => review (TDD §6.2).
  if (direction === 'TRANSFER') {
    return { status: 'PENDING_REVIEW', reason: 'TRANSFER_DESTINATION_UNCONFIRMED', extraction };
  }
  const criticalOk = config.criticalFields.every(
    (field) => extraction.confidence[field] >= config.autoPostThreshold,
  );
  if (!criticalOk || extraction.aggregateConfidence < config.autoPostThreshold) {
    return { status: 'PENDING_REVIEW', reason: 'LOW_CONFIDENCE', extraction }; // FR-033
  }
  return { status: 'POSTED', extraction }; // FR-032 / AC-08
}