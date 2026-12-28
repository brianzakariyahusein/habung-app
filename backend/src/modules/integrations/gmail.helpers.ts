import { DEFAULT_EMAIL_DOMAINS } from '../../common/catalog';

export interface GmailPayload {
  mimeType?: string;
  body?: { data?: string };
  parts?: GmailPayload[];
}

/**
 * Gmail search query covering every supported bank/e-wallet sender domain.
 * `from:(@domain ...)` matches any exact address at those domains (including
 * subdomains), and the 30-day window lets a fresh connection catch recent
 * transaction emails.
 */
export function buildGmailSearchQuery(domains: string[] = DEFAULT_EMAIL_DOMAINS): string {
  const senders = domains.map((domain) => `@${domain}`).join(' OR ');
  return `from:(${senders}) newer_than:30d`;
}

function decodeGmailPart(data?: string): string {
  if (!data) return '';
  try {
    return Buffer.from(data.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8');
  } catch {
    return '';
  }
}

function collectGmailBodies(
  payload: GmailPayload | undefined,
  out: { plain: string[]; html: string[] },
): void {
  if (!payload) return;
  const mime = (payload.mimeType ?? '').toLowerCase();
  const content = decodeGmailPart(payload.body?.data);
  if (content) {
    if (mime === 'text/plain') out.plain.push(content);
    else if (mime === 'text/html') out.html.push(content);
  }
  for (const part of payload.parts ?? []) collectGmailBodies(part, out);
}

function htmlToPlainText(html: string): string {
  return html
    .replace(/<(script|style)[^>]*>[\s\S]*?<\/\1>/gi, ' ')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/(p|div|tr|li|h[1-6])>/gi, '\n')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&quot;/gi, '"')
    .replace(/[ \t]+\n/g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .replace(/[ \t]{2,}/g, ' ')
    .trim();
}

/**
 * Extracts readable text from a Gmail `format=full` message payload.
 * Bank emails are commonly nested multipart/alternative or multipart/mixed,
 * so parts are traversed recursively; HTML-only emails are converted to text
 * and the Gmail snippet is the final fallback.
 */
export function extractGmailMessageBody(detail: {
  snippet?: string;
  payload?: GmailPayload;
}): string {
  const bodies = { plain: [] as string[], html: [] as string[] };
  collectGmailBodies(detail.payload, bodies);
  const plain = bodies.plain.join('\n').trim();
  if (plain) return plain.slice(0, 20000);
  const html = bodies.html.join('\n').trim();
  if (html) {
    const converted = htmlToPlainText(html);
    if (converted) return converted.slice(0, 20000);
  }
  return (detail.snippet ?? '').slice(0, 20000);
}
