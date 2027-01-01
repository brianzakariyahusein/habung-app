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
  /\b(transfer|kirim|mengirim|terkirim|sent|pindah|top\s*up|topup|isi\s*saldo|dana\s+masuk|transfer\s+masuk)\b/i;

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

function accountAliases(account: TransferAccountCandidate): string[] {
  const raw = [account.name, account.institutionName, account.institutionCode]
    .map((value) => normalize(value))
    .filter((value) => value.length >= 3 && !GENERIC_ALIASES.has(value));
  const withoutBank = raw.map((value) => value.replace(/^bank\s+/, '')).filter((value) => value.length >= 3);
  return [...new Set([...raw, ...withoutBank])];
}

function containsAlias(normalizedText: string, alias: string): boolean {
  const pattern = new RegExp(`(?:^|\\s)${escapeRegex(alias)}(?:\\s|$)`);
  return pattern.test(normalizedText);
}

function appearsAfterKeyword(normalizedText: string, keyword: 'dari' | 'ke', alias: string): boolean {
  const pattern = new RegExp(
    `\\b${keyword}\\s+(?:(?:dari|bank|akun|dompet|rekening|saldo)\\s+){0,2}${escapeRegex(alias)}(?:\\s|$)`,
  );
  return pattern.test(normalizedText);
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

  const matchedFrom = appearsAfterKeyword(text, 'dari', bestAlias);
  const matchedTo = appearsAfterKeyword(text, 'ke', bestAlias);
  const sourceFrom = sourceAliases.some((alias) => appearsAfterKeyword(text, 'dari', alias));
  const sourceTo = sourceAliases.some((alias) => appearsAfterKeyword(text, 'ke', alias));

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
