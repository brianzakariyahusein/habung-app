export function normalizeMerchantKey(value: string | null | undefined): string {
  if (!value) return 'unknown';
  const tokens = value
    .toLowerCase()
    .replace(/\b\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4}\b/g, ' ')
    .replace(/\b\d+([.,]\d+)*\b/g, ' ')
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((token) => token.length > 1);
  return tokens.slice(0, 8).join(' ') || 'unknown';
}

export function tokenSet(value: string | null | undefined): Set<string> {
  const key = normalizeMerchantKey(value);
  if (key === 'unknown') return new Set();
  return new Set(key.split(' '));
}

export function merchantSimilarity(a: string | null | undefined, b: string | null | undefined): number {
  const left = tokenSet(a);
  const right = tokenSet(b);
  if (left.size === 0 && right.size === 0) return 0.5;
  if (left.size === 0 || right.size === 0) return 0.2;
  let intersection = 0;
  for (const token of left) if (right.has(token)) intersection++;
  const union = left.size + right.size - intersection;
  return union === 0 ? 0 : intersection / union;
}
