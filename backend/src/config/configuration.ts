import { resolveUploadMaxBytes } from './upload-limit';

export default () => ({
  admin: {
    emails: (process.env.ADMIN_EMAILS ?? '')
      .split(',')
      .map((email) => email.trim().toLowerCase())
      .filter(Boolean),
  },
  app: {
    nodeEnv: process.env.NODE_ENV ?? 'development',
    port: Number.parseInt(process.env.PORT ?? '3000', 10),
  },
  database: {
    url: process.env.DATABASE_URL,
    directUrl: process.env.DIRECT_URL,
  },
  redis: {
    url: process.env.REDIS_URL ?? 'redis://localhost:6379',
  },
  cron: {
    secret: process.env.CRON_SECRET ?? '',
  },
  uploads: {
    maxBytes: resolveUploadMaxBytes(),
  },
  jwt: {
    accessSecret: process.env.JWT_ACCESS_SECRET ?? 'dev-only-change-me',
    accessTtl: process.env.JWT_ACCESS_TTL ?? '15m',
    refreshTtl: process.env.REFRESH_TOKEN_TTL ?? '30d',
    refreshPepper: process.env.REFRESH_TOKEN_PEPPER ?? 'dev-only-pepper',
  },
  google: {
    signInClientId: process.env.GOOGLE_SIGN_IN_CLIENT_ID ?? '',
    oauthClientId: process.env.GOOGLE_OAUTH_CLIENT_ID ?? '',
    oauthClientSecret: process.env.GOOGLE_OAUTH_CLIENT_SECRET ?? '',
    gmailRedirectUri: process.env.GMAIL_REDIRECT_URI ?? '',
    tokenEncryptionKey: process.env.TOKEN_ENCRYPTION_KEY ?? '',
  },
  gmail: {
    syncIntervalSeconds: Number.parseInt(process.env.GMAIL_SYNC_INTERVAL_SECONDS ?? '60', 10),
  },
  storage: {
    endpoint: process.env.S3_ENDPOINT ?? '',
    region: process.env.S3_REGION ?? 'us-east-1',
    bucket: process.env.S3_BUCKET ?? 'habung-private',
    accessKey: process.env.S3_ACCESS_KEY ?? '',
    secretKey: process.env.S3_SECRET_KEY ?? '',
    forcePathStyle: (process.env.S3_FORCE_PATH_STYLE ?? 'true') === 'true',
  },
  ingestion: {
    autoPostThreshold: Number.parseFloat(process.env.INGEST_AUTO_POST_THRESHOLD ?? '0.85'),
    duplicateExactThreshold: Number.parseFloat(process.env.INGEST_DUPLICATE_EXACT_THRESHOLD ?? '0.9'),
    duplicateReviewThreshold: Number.parseFloat(process.env.INGEST_DUPLICATE_REVIEW_THRESHOLD ?? '0.7'),
    crossSourceWindowHours: Number.parseFloat(process.env.INGEST_CROSS_SOURCE_WINDOW_HOURS ?? '24'),
    sameSourceWindowMinutes: 10,
  },
  categorization: {
    confidenceThreshold: Number.parseFloat(process.env.CATEGORIZATION_CONFIDENCE_THRESHOLD ?? '0.8'),
  },
  exports: {
    urlTtlSeconds: Number.parseInt(process.env.EXPORT_URL_TTL_SECONDS ?? '900', 10),
    retentionDays: Number.parseInt(process.env.EXPORT_RETENTION_DAYS ?? '7', 10),
  },
  market: {
    liveThresholdMinutes: Number.parseFloat(process.env.MARKET_QUOTE_LIVE_THRESHOLD_MINUTES ?? '15'),
  },
  chat: {
    draftTtlMinutes: Number.parseInt(process.env.CHAT_DRAFT_TTL_MINUTES ?? '1440', 10),
  },
});
