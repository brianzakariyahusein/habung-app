const MIN_SECRET_LENGTH = 16;
const UNSAFE_PREFIXES = ['change-me', 'dev-only'];

function isUnsafeSecret(value: string | undefined): boolean {
  if (!value) return true;
  const trimmed = value.trim();
  if (trimmed.length < MIN_SECRET_LENGTH) return true;
  const lower = trimmed.toLowerCase();
  return UNSAFE_PREFIXES.some((prefix) => lower.startsWith(prefix));
}

/**
 * Fail fast on deployed environments (Vercel/production) when core secrets are
 * missing or still copied from `.env.example`. Local development keeps the
 * existing convenient defaults.
 */
export function validateRuntimeEnv(env: NodeJS.ProcessEnv = process.env): void {
  const deployed = env.NODE_ENV === 'production' || Boolean(env.VERCEL) || Boolean(env.VERCEL_ENV);
  if (!deployed) return;

  const invalid: string[] = [];
  if (!env.DATABASE_URL || !/^postgres(ql)?:\/\//.test(env.DATABASE_URL)) {
    invalid.push('DATABASE_URL');
  }
  for (const key of ['JWT_ACCESS_SECRET', 'REFRESH_TOKEN_PEPPER', 'TOKEN_ENCRYPTION_KEY'] as const) {
    if (isUnsafeSecret(env[key])) invalid.push(key);
  }
  if (env.CRON_SECRET && isUnsafeSecret(env.CRON_SECRET)) {
    invalid.push('CRON_SECRET');
  }
  if (invalid.length > 0) {
    throw new Error(
      `Production environment is not configured safely. Set strong values (min ${MIN_SECRET_LENGTH} chars, ` +
        `not placeholders from .env.example) for: ${invalid.join(', ')}`,
    );
  }
}
