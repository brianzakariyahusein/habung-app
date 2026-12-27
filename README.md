# Habung — Backend, Infrastructure, and API Contracts

Habung is a personal finance manager for Android. This repository contains the documentation, the
NestJS backend, local Docker infrastructure, the OpenAPI/Postman contracts, and the `android/`
workspace with the notification capture components plus a barebones test-console app for manual
end-to-end testing. A production-grade Android UI is still deferred.

## Repository map

```text
habung-app/
├── android/            # Capture components + barebones test console UI (no production UI yet)
├── backend/            # NestJS API, Prisma schema/migrations, ingestion parser, tests
├── contracts/          # OpenAPI 3.1 contract + Postman collection/environment + testing guide
├── docs/               # PRD, SRS, TDD, UI reference material
├── infrastructure/     # Local infra notes + Vercel/Supabase deployment guide + pg_cron SQL
├── .env.example        # Environment template (no secrets)
├── docker-compose.yml  # PostgreSQL, Redis, S3 storage (Silo), backend, worker
└── README.md
```

## Implemented backend areas

All modules are wired in `backend/src/app.module.ts` and covered by `contracts/openapi.yaml`:

- Health and catalog (`/v1/health`, `/v1/catalogs/institutions`, `/v1/notification-sources`)
- Auth, users, preferences, reminders, devices (`/v1/auth/*`, `/v1/users/me`, `/v1/reminders/preferences`, `/v1/devices`)
- Categories, accounts with balance audits and versioned updates, transactions, transfers (`/v1/categories`, `/v1/accounts`, `/v1/transactions`, `/v1/transfers`)
- Ingestion and dedupe for notifications and emails (`/v1/ingestions/notification`, `/v1/ingestions/email`, sources, unmerge)
- Budgets and recommendations (`/v1/budgets`, `/v1/budget-recommendations`)
- Savings goals and contributions (`/v1/savings-goals`)
- Payment routines and suggestions (`/v1/payment-routines`)
- Investments: instruments, market quotes/history, portfolio, transactions (`/v1/instruments`, `/v1/market/quotes`, `/v1/investments`)
- Chat drafts with guardrails and speech fallback (`/v1/chat`, `/v1/speech/transcribe`)
- Dashboard, insights, notifications (`/v1/dashboard`, `/v1/insights`, `/v1/notifications`)
- Attachments, receipt OCR extraction, historical imports, CSV exports (`/v1/attachments`, `/v1/receipts/extract`, `/v1/imports`, `/v1/historical-transactions`, `/v1/exports`)
- Gmail backend integration and offline sync (`/v1/integrations`, `/v1/sync/pull`, `/v1/sync/push`)
- Internal machine endpoint for serverless Gmail auto-sync (`POST /v1/internal/gmail-sync`, protected by
  `x-cron-secret` / `CRON_SECRET`; not part of the public contract)

Money is stored as `BIGINT` minor units (for example Rp45.000 = `45000`) with a 3-letter currency.
Responses use camelCase JSON. Errors use `{ "error": { "code", "message", "details?" } }`.
Income and expense categories are validated against the transaction type; every `INCOME`
transaction receives an income category (auto-categorized by keyword such as `Gaji`, `Freelance`,
`Investasi`, or falls back to the system `Lainnya` income category), so income is never left
uncategorized.

## Prerequisites

- Node.js 22+ and npm
- Docker Desktop or another Docker Engine with Compose v2
- Java 17+ and Android SDK 36 only when building the Android capture module

## 1. Configure environment

Copy `.env.example` to `.env` in the repository root and replace the placeholder secrets. `.env` is
git-ignored and is the only place for environment-specific configuration and secrets.

PowerShell:

```powershell
Copy-Item .env.example .env
```

Bash:

```bash
cp .env.example .env
```

Docker Compose services use the container hostnames `postgres`, `redis`, and `minio` from
`.env.example`. If you run the backend directly on your host instead of in Docker, change
`DATABASE_URL`, `REDIS_URL`, and `S3_ENDPOINT` to `localhost` in your local `.env` (do not commit it).

## 2. Install backend dependencies

```bash
cd backend
npm install
npm run prisma:generate
```

## 3. Start local infrastructure and backend

From the repository root:

```bash
docker compose up -d postgres redis minio minio-init
docker compose run --rm backend npm run prisma:migrate:deploy
docker compose run --rm backend npm run seed
docker compose up -d backend worker
```

`backend` runs `prisma migrate deploy` then `node dist/main.js`; `worker` runs `node dist/worker.js`
and periodically syncs every connected Gmail integration (`GMAIL_SYNC_INTERVAL_SECONDS`, default 60,
minimum 15) so bank/e-wallet emails are ingested even when the phone is offline.
The seed creates system categories, the institution catalog, market instruments/quotes/daily history
(including informational index `IHSG`), and reminder defaults.

### 3.1 Production/demo hosting: Vercel + Supabase (free, no card, stable URL)

To let phones on mobile data use Habung without a laptop or tunnel, deploy the backend to **Vercel
Hobby** and use **Supabase Free** (Postgres + private S3-compatible Storage), **Upstash Redis Free**, and
**Supabase Cron** (`pg_cron` + `pg_net`) for the per-minute Gmail sync. Everything fits the free tiers
and keeps one stable URL `https://<project>.vercel.app/v1`.

Key points (full step-by-step guide with commands, env table, Google OAuth, cron SQL, and Android
build instructions: [`infrastructure/README.md`](infrastructure/README.md)):

- Vercel project root is `backend/`; `backend/vercel.json` selects zero-config NestJS on `sin1`.
- Supabase DB: `DATABASE_URL` = transaction pooler port 6543 with `pgbouncer=true&connection_limit=1`;
  `DIRECT_URL` = session pooler port 5432 for `npx prisma migrate deploy` + `npm run seed`.
- Supabase Storage: private bucket `habung-private` + S3 access keys (`S3_*` env vars).
- Upstash: `REDIS_URL=rediss://...`.
- Gmail auto-sync on Vercel: run `infrastructure/supabase/gmail-sync-cron.sql` in the Supabase SQL
  Editor (replace the URL and `CRON_SECRET`) so `pg_cron` calls `POST /v1/internal/gmail-sync` every
  minute; the Docker `worker` stays local-only.
- Uploads (attachments/CSV imports) default to a 4 MB limit (`UPLOAD_MAX_BYTES`) because Vercel caps
  request bodies at 4.5 MB.
- After deploy, set `habungApiBaseUrl=https://<project>.vercel.app/v1` in `android/gradle.properties`
  and rebuild the APK so the Vercel URL is the default; `GMAIL_REDIRECT_URI` must be
  `https://<project>.vercel.app/v1/integrations/gmail/callback` and registered in Google Cloud.
- No card is required, but Vercel Hobby is for personal/non-commercial use; Supabase Free pauses after
  about a week without activity (the minute cron keeps it active) and has no automatic backups.

MinIO community images (`minio/minio`, `minio/mc`) are no longer published on Docker Hub. Local
Compose therefore uses `pgsty/silo` and `pgsty/mc`, a MinIO-compatible fork with the same S3 API,
`MINIO_*` environment variables, console port, and `mc` CLI. Service names (`minio`, `minio-init`)
and `S3_ENDPOINT=http://minio:9000` are kept as the stable interface; the backend and health check
talk to it through the S3 SDK, so any S3-compatible service (Silo locally, MinIO self-hosted, or a
managed S3-compatible provider) works without application changes. The `minio` service uses
`silo healthcheck` and `minio-init` waits for it before creating `S3_BUCKET`.

Verify:

```bash
curl http://localhost:3000/v1/health
```

Expected: `status: "ok"`, `service: "habung-backend"`, and `checks.database`, `checks.redis`,
`checks.storage` all `true`. If storage is `false`, check that `minio-init` completed and `S3_BUCKET`
matches between `.env` and `docker-compose.yml`.

## 4. Test the API

See `contracts/README.md` for the full testing guide, request flow, and troubleshooting. Quick start:

1. Import `contracts/postman/habung-api.postman_collection.json`.
2. Import `contracts/postman/habung-local.postman_environment.json` and select **Habung Local**.
3. Confirm `baseUrl` is `http://localhost:3000/v1`.
4. Run the collection from Collection Runner or Newman from the repository root:

```bash
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json
```

The collection contains 146 requests across 15 folders covering health, auth, categories, accounts,
transactions/transfers, ingestion/dedupe, budgets, savings, payment routines, investments, chat and
guardrails, dashboard/insights/notifications, attachments/imports/exports, integrations/sync, and
session cleanup. It creates a unique user per iteration and deletes it at the end. Run Newman from
the repository root so multipart fixture paths resolve. Expected result: 292 assertions, 0 failures.

## 5. Run backend locally without Docker shell

With PostgreSQL, Redis, and S3-compatible storage (Silo) running and `.env` pointed at `localhost`:

```bash
cd backend
npm run start:dev
```

Unit tests (Vitest), build, and optional PostgreSQL/Prisma integration tests:

```bash
cd backend
npm test
npx tsc --noEmit --incremental false -p tsconfig.build.json
npm run build

# Integration tests against the running PostgreSQL (from host, use localhost):
DATABASE_URL="postgresql://habung:<password>@localhost:5432/habung?schema=public" npm run test:db
```

The unit test suite covers the parser/ingestion decision thresholds, dedupe scoring, ledger
invariants, date utilities, receipt parsing, CSV parsing, categorization, and guardrails. The
database integration suite (`src/prisma/schema.integration.spec.ts` and
`src/prisma/migration-replay.spec.ts`) verifies the migration SQL on a fresh shadow database and
PostgreSQL constraints: positive-amount checks, unique `clientMutationId`, transfer-group
uniqueness, unique ingestion source events, unique idempotency keys/reminder periods, investment
mutation uniqueness, and cascade deletes. It is skipped automatically when `DATABASE_URL` is unset.

## 6. API contracts

- OpenAPI 3.1: `contracts/openapi.yaml` (all `/v1` routes, schemas, error envelope)
- Postman collection: `contracts/postman/habung-api.postman_collection.json`
- Postman environment: `contracts/postman/habung-local.postman_environment.json`
- Testing guide: `contracts/README.md`

Mutating financial requests accept `Idempotency-Key`. Authenticated endpoints require
`Authorization: Bearer <accessToken>`. Offline sync uses `GET /v1/sync/pull?cursor=<ISO-8601>` and
`POST /v1/sync/push` with idempotent `clientMutationId` mutations for transactions, transfers,
accounts, categories, budgets, savings goals/contributions, payment routines, and investment
transactions.

## 7. Android capture area and test console

`android/` is a Gradle project (`id.habung.app`) containing:

- `id.habung.app.capture.*`: `HabungNotificationListenerService` with a server-synced package
  allowlist (fails closed until `GET /v1/notification-sources` is synced), `NotificationPayloadMapper`,
  a bounded app-private outbox, and realtime capture: each candidate triggers an immediate background
  flush (`POST /v1/ingestions/notification`) with WorkManager retry/backoff when offline. Gmail
  notifications trigger an immediate backend sync (`POST /v1/integrations/gmail/sync`, throttled);
  `HabungApplication` initializes `CaptureRuntime` at process start and both clients refresh expired
  access tokens through `SessionTokenRefresher`, so capture works without the UI open.
- Backend-only Gmail flow: connect (`POST /v1/integrations/gmail/connect` returns an authorization
  URL; tokens stay encrypted on the server; no Google OAuth SDK or token on the device) and periodic
  sync (local Docker `worker` via `GMAIL_SYNC_INTERVAL_SECONDS`; on Vercel via Supabase `pg_cron`
  calling `POST /v1/internal/gmail-sync`) that ingests new emails even when the phone is off.
  Manual and automatic records share backend dedupe (`MERGED`/`PENDING_REVIEW`), preventing double
  transactions.
- `MainActivity` as the main hub (shell + fragment switching) and a structured test-console UI:
  reusable components (`TopBarView`, `BottomNavView`, `FormDialog`), pages as Fragments under
  `ui/pages/*`, actions under `ui/actions/*`, XML layouts in `res/layout/`, and style tokens in
  `res/values/` (no CSS; native Android Views + ViewBinding). Screens cover register/login, Beranda,
  Aktivitas, `+` Uang Masuk/Uang Keluar/Transfer, Kelola, Chat AI drafts, and Profile with capture/
  Gmail/sync/debug actions. Session tokens are encrypted with an Android Keystore AES-GCM key; this
  UI is a test harness and structure reference, not the final product UI.
- Physical-device capture on mobile data needs a publicly reachable backend: deploy to Vercel +
  Supabase (section 3.1, recommended for publishing/testing) or temporarily expose local Docker
  through an HTTPS tunnel (Cloudflare Tunnel/ngrok). Set `GMAIL_REDIRECT_URI` to the same public host.
  The APK's default URL comes from `habungApiBaseUrl` in `android/gradle.properties` (baked into
  `BuildConfig.API_BASE_URL`, still overridable with the in-app URL button); `10.0.2.2`, LAN IP, and
  `adb reverse` are fallback/local development-only options.

See `android/README.md` for the folder map, realtime capture flow, privacy boundaries, frontend
extension guide, and build/install steps (`cd android && ./gradlew :app:assembleDebug`). Production
UI design, Room cache, OCR, speech, reminders, and FCM remain deferred to the Android product phase.

## 8. Harness integration notes

The `testing/harness-extract` branch is already in the repository history (ancestor of `HEAD`).
Its parser/ingestion logic (`src/extract.ts`, `src/ingest.ts`) was ported to
`backend/src/modules/ingestion/parser/` and all 16 fixture tests were ported to Vitest
(`ingest.spec.ts`, plus `dedupe.spec.ts`). Its `NotificationListener.kt` became the capture
components in `android/app/src/main/java/id/habung/app/capture/`. Device-side `GmailSync.kt`
(OAuth token in SharedPreferences + direct Gmail API calls) and the `Extract.kt` Kotlin parser were
not retained: Gmail authorization, token encryption, and sync live on the backend, and parsing is
centralized in the backend parser. The harness test UI (`MainActivity.kt`) was replaced by the
simple test console UI in `android/`. The harness commit history remains visible in git.

## 9. Troubleshooting

- Reset all local data: `docker compose down -v`, then repeat steps 1, 3, and 4.
- View logs: `docker compose logs -f backend worker`.
- Prisma validation/generation (no database needed for validate if `DATABASE_URL` is set):
  `cd backend && npx prisma validate`; `npx prisma generate`.
- If Docker Desktop is not running, start it first; the Compose stack requires the daemon.
- `P1000: Authentication failed` during migrate/seed: an old `postgres_data` volume was initialized
  with a different `POSTGRES_PASSWORD` than the current `.env`. Reset local dev data with
  `docker compose down -v` and repeat steps 1, 3, and 4 (or align the existing role password).
- Port conflicts: change `PORT`, `POSTGRES_PORT`, `REDIS_PORT`, `MINIO_API_PORT`, or
  `MINIO_CONSOLE_PORT` in `.env`; update `baseUrl` in Postman/Newman accordingly.
- Health `degraded` or `STORAGE_UNAVAILABLE`: verify `minio-init` finished and `S3_*` values in `.env`.
- Postman 401 after the final folder: expected, the run deletes its test user; start a new run.
