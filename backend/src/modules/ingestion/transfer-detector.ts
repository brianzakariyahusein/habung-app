/**
 * Detects a transfer between two accounts owned by the same user from the raw
 * notification/email text. Example: a GoPay notification "Transfer Rp100.000
 * ke Bank Jago berhasil" with an initialized Bank Jago account is an internal
 * transfer (GoPay -> Bank Jago), not a generic expense.
 */

export interface TransferAccountCandidate {
  id: string;
  name: string;
  institutionCode?: string | null;
  institutionName?: string | null;
  currency?: string | null;
}

export interface DetectedInternalTransfer<T extends TransferAccountCandidate = TransferAccountCandidate> {
  fromAccount: T;
  toAccount: T;
  description: string;
}

const TRANSFER_HINT_RE =
  /\b(transfer|kirim|mengirim|terkirim|dikirim|ditransfer|sent|pindah|top\s*up|topup|isi\s*saldo|tambah\s*saldo|dana\s+masuk|uang\s+masuk|transfer\s+masuk|kiriman|terima|menerima|diterima|received|setor|pengiriman|transfer\s+keluar|uang\s+keluar|dana\s+keluar|saldo\s+berkurang|berkurang|masuk\s+ke|keluar\s+dari|tarik|penarikan)\b/i;

const GENERIC_ALIASES = new Set([
  'bank',
  'akun',
  'dompet',
  'rekening',
  'saldo',
  'cash',
  'tunai',
  'kas',
  'debit',
  'kredit',
  'credit',
  'ewallet',
  'e wallet',
  'tabungan',
  'utama',
  'harian',
  'digital',
  'mobile',
]);

function normalize(value: string | null | undefined): string {
  return (value ?? '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, ' ')
    .trim()
    .replace(/\s+/g, ' ');
}

function escapeRegex(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function stripFillers(value: string): string {
  return value
    .split(' ')
    .filter((token) => token && !GENERIC_ALIASES.has(token))
    .join(' ')
    .trim();
}

/**
 * Builds a tolerant matcher so "GoPay", "Go-Pay" and "Go Pay" all match while
 * still requiring the alias to appear as a standalone phrase.
 */
function aliasPattern(alias: string): string {
  const tokens = alias.split(' ').filter(Boolean);
  const parts = tokens.map((token) => {
    const chars = token.split('');
    return chars.map(escapeRegex).join('[\\s-]?');
  });
  return `(?<![a-z0-9])${parts.join('[\\s-]?')}(?![a-z0-9])`;
}

function accountAliases(account: TransferAccountCandidate): string[] {
  const raw = [account.name, account.institutionName, account.institutionCode]
    .map((value) => normalize(value))
    .filter((value) => value.length >= 3 && !GENERIC_ALIASES.has(value));
  const withoutBank = raw
    .map((value) => value.replace(/^bank\s+/, ''))
    .map(stripFillers)
    .filter((value) => value.length >= 3 && !GENERIC_ALIASES.has(value));
  const compact = raw.map((value) => value.replace(/\s+/g, '')).filter((value) => value.length >= 4);
  const compactWithoutBank = withoutBank
    .map((value) => value.replace(/\s+/g, ''))
    .filter((value) => value.length >= 4);
  return [...new Set([...raw, ...withoutBank, ...compact, ...compactWithoutBank])];
}

function containsAlias(normalizedText: string, alias: string): boolean {
  return new RegExp(aliasPattern(alias)).test(normalizedText);
}

function appearsAfterKeyword(
  normalizedText: string,
  keyword: 'dari' | 'ke' | 'from' | 'to',
  alias: string,
): boolean {
  const matcher = new RegExp(aliasPattern(alias), 'g');
  const filler = '(?:dari|ke|bank|akun|dompet|rekening|saldo|aplikasi|milik|u\\/s)';
  const before = new RegExp(`\\b${keyword}\\b(?:\\s+${filler}){0,3}\\s*$`);
  let match: RegExpExecArray | null;
  while ((match = matcher.exec(normalizedText)) !== null) {
    const start = match.index;
    const window = normalizedText.slice(Math.max(0, start - 48), start);
    if (before.test(window)) return true;
    if (match.index === matcher.lastIndex) matcher.lastIndex++;
  }
  return false;
}

export function detectInternalTransfer<T extends TransferAccountCandidate>(input: {
  text: string;
  direction: 'INCOME' | 'EXPENSE';
  sourceAccount: T;
  accounts: T[];
}): DetectedInternalTransfer<T> | null {
  const text = normalize(input.text);
  if (!text || !TRANSFER_HINT_RE.test(text)) return null;
  const sourceAliases = accountAliases(input.sourceAccount);

  let bestAccount: T | null = null;
  let bestAlias = '';
  let bestScore = 0;
  for (const account of input.accounts) {
    if (account.id === input.sourceAccount.id) continue;
    if (
      input.sourceAccount.currency &&
      account.currency &&
      input.sourceAccount.currency.toUpperCase() !== account.currency.toUpperCase()
    ) {
      continue;
    }
    for (const alias of accountAliases(account)) {
      if (alias.length < 3) continue;
      if (!containsAlias(text, alias)) continue;
      if (alias.length > bestScore) {
        bestAccount = account;
        bestAlias = alias;
        bestScore = alias.length;
      }
    }
  }
  if (!bestAccount) return null;

  const aliasForDirection =
    accountAliases(bestAccount).find((alias) => appearsAfterKeyword(text, 'ke', alias) || appearsAfterKeyword(text, 'dari', alias)) ??
    bestAlias;
  const matchedFrom =
    appearsAfterKeyword(text, 'dari', aliasForDirection) ||
    appearsAfterKeyword(text, 'from', aliasForDirection);
  const matchedTo =
    appearsAfterKeyword(text, 'ke', aliasForDirection) ||
    appearsAfterKeyword(text, 'to', aliasForDirection);
  const sourceFrom = sourceAliases.some(
    (alias) =>
      appearsAfterKeyword(text, 'dari', alias) || appearsAfterKeyword(text, 'from', alias),
  );
  const sourceTo = sourceAliases.some(
    (alias) => appearsAfterKeyword(text, 'ke', alias) || appearsAfterKeyword(text, 'to', alias),
  );

  let from = input.sourceAccount;
  let to = bestAccount;
  if (matchedFrom && sourceTo) {
    from = bestAccount;
    to = input.sourceAccount;
  } else if (matchedTo && sourceFrom) {
    from = input.sourceAccount;
    to = bestAccount;
  } else if (matchedFrom && !matchedTo) {
    from = bestAccount;
    to = input.sourceAccount;
  } else if (matchedTo && !matchedFrom) {
    from = input.sourceAccount;
    to = bestAccount;
  } else if (matchedFrom && matchedTo) {
    // Both accounts appear after prepositions; prefer the explicit "dari" side
    // when the text describes movement, otherwise fall back to notification side.
    if (sourceFrom) {
      from = input.sourceAccount;
      to = bestAccount;
    } else {
      from = bestAccount;
      to = input.sourceAccount;
    }
  } else if (input.direction === 'INCOME') {
    from = bestAccount;
    to = input.sourceAccount;
  }

  return {
    fromAccount: from,
    toAccount: to,
    description: `Transfer ${from.name} → ${to.name}`,
  };
}
