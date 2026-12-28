# API Contracts and Testing Guide

This directory contains the API contract for the Habung backend and a runnable Postman/Newman
collection that exercises the full local flow.

| File | Purpose |
|---|---|
| `openapi.yaml` | OpenAPI 3.1.0 contract (all `/v1` routes, schemas, error envelope) |
| `postman/habung-api.postman_collection.json` | End-to-end collection, 146 requests in 15 folders |
| `postman/habung-local.postman_environment.json` | Local environment with `baseUrl = http://localhost:3000/v1` |
| `postman/fixtures/sample-import.csv` | Small historical CSV fixture for `POST /v1/imports` |
| `postman/fixtures/receipt-sample.png` | 1x1 PNG fixture for multipart `POST /v1/attachments` |

The OpenAPI server entry is `http://localhost:3000` and every path starts with `/v1`. The Postman
`baseUrl` already includes `/v1`, so requests use `{{baseUrl}}/...` without repeating the prefix.

## Conventions

- **Money:** integer minor units in fields ending in `Minor` (for example `amountMinor: 45000` for
  Rp45.000), plus a 3-letter `currency`. Responses from `GET /v1/sync/pull` serialize large money
  values as decimal strings to preserve precision; the Postman sync assertions reflect that.
- **Errors:** every failure uses `{ "error": { "code", "message", "details?" } }` with stable codes
  such as `VALIDATION_ERROR`, `UNAUTHORIZED`, `CONFLICT`, `DUPLICATE_CANDIDATE`,
  `TRANSACTION_NOT_PENDING`, `CATEGORY_EXISTS`, `INSTRUMENT_NOT_TRADABLE`, `INSUFFICIENT_HOLDINGS`.
- **Auth:** all protected requests use the collection-level Bearer token `{{accessToken}}`.
  `POST /v1/auth/register` and `POST /v1/auth/login` return `accessToken` and `refreshToken`; the
  collection stores them in collection variables.
- **Idempotency:** mutating requests that accept `Idempotency-Key` include one. A replay with the
  same key and same body returns the stored response; the same key with a different body returns
  409 `IDEMPOTENCY_CONFLICT`.
- **Timestamps:** request timestamps use ISO-8601 UTC. The collection pre-request script sets
  `txTime`, `ingestTime`, `todayDate`, `monthStartDate`, and date variables once per run.

## Prerequisites

1. Copy `.env.example` to `.env` in the repository root and fill local secrets.
2. Start the stack and seed it (see root `README.md`):

   ```bash
   docker compose up -d postgres redis minio minio-init
   docker compose run --rm backend npm run prisma:migrate:deploy
   docker compose run --rm backend npm run seed
   docker compose up -d backend worker
   ```

3. Confirm the API is healthy and seeded:

   ```bash
   curl http://localhost:3000/v1/health
   curl http://localhost:3000/v1/catalogs/institutions
   ```

   `GET /v1/health` returns `status: "ok"` only when PostgreSQL, Redis, and the object storage
   (Silo, MinIO-compatible) all pass. The
   collection asserts all three checks. Seed data provides the system categories (`Makan & Minum`,
   `Gaji`, etc.) and the instrument catalog (`BBCA`, `TLKM`, `BANKMANDIRI-RD`, `SCHRODER-RD`,
   `BTC-IDR`, `ETH-IDR`, `XAU-IDR`, plus informational index `IHSG`).

## Running with Postman

1. Import `postman/habung-api.postman_collection.json`.
2. Import `postman/habung-local.postman_environment.json` and select **Habung Local**.
3. Verify the environment `baseUrl` is `http://localhost:3000/v1`.
4. Open the collection in Collection Runner, select the environment, and run all folders in order.
   The collection pre-request script generates a unique email, phone number, password, and suffix per
   iteration, so repeated runs do not collide.
5. Keep the working directory at the repository root when running multipart requests, or set the
   fixture paths in folder `12 Attachments, Imports & Exports` to absolute paths. The file paths are
   relative: `contracts/postman/fixtures/receipt-sample.png` and
   `contracts/postman/fixtures/sample-import.csv`.

## Running with Newman

From the repository root:

```bash
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json \
  --reporters cli
```

Expected result against the local Compose stack: 146 requests, 292 assertions, 0 failures. Re-running
or using `--iteration-count 2` creates a fresh user per iteration and should also finish with 0
failures.

Useful options:

```bash
# Fail fast on the first failed assertion
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json \
  --bail

# Save a machine-readable run report
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json \
  --reporters cli,json --reporter-json-export tmp/newman-report.json
```

If the backend runs on a different host or port, override `baseUrl` without editing the file:

```bash
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json \
  --env-var "baseUrl=http://localhost:3100/v1"
```

### Running against the Vercel + Supabase deployment

After deploying the backend to Vercel (see `infrastructure/README.md`), seed the Supabase database and
run the same collection against the public URL:

```bash
npx newman run contracts/postman/habung-api.postman_collection.json \
  -e contracts/postman/habung-local.postman_environment.json \
  --env-var "baseUrl=https://<project>.vercel.app/v1"
```

The first request can be slower because of a Vercel cold start. Multipart fixtures in folder 12 are
small; the backend caps multipart uploads at `UPLOAD_MAX_BYTES` (default 4 MB) so requests stay under
Vercel's 4.5 MB function body limit (larger requests return 413 `PAYLOAD_TOO_LARGE`).

The Gmail cron endpoint `POST /v1/internal/gmail-sync` is intentionally not in the public Postman
collection; verify it manually with the `x-cron-secret` header (see `infrastructure/README.md`).

## Collection flow

Folders run in order and share variables captured from earlier responses.

| Folder | Requests | What it proves |
|---|---:|---|
| `00 Health & Catalog` | 3 | Health checks for database/Redis/storage, institution catalog, notification allowlist |
| `01 Auth & Profile` | 15 | Register, login, refresh rotation, profile/preferences, reminders, devices, negative auth cases |
| `02 Categories` | 4 | System categories, custom category create/update, duplicate-name 409 |
| `03 Accounts` | 9 | E-wallet, bank, and cash accounts; masked list vs full detail; optimistic `version`; balance audit; stale-version 409 |
| `04 Transactions & Transfers` | 18 | Manual expense, idempotent replay, duplicate candidate 422 and confirm, update/category correction, void, income with explicit category and income fallback to `Lainnya`, category type mismatch 400, transfer pair, same-account 400, archive/restore |
| `05 Ingestion & Dedupe` | 10 | GoPay notification auto-post, replay `DUPLICATE`, matching email `MERGED`, sources, unmerge to `PENDING_REVIEW`, confirm split, withdrawal review, rejected package/sender/non-financial email |
| `06 Budgets` | 7 | Create/list/status/update/archive budget and non-applied recommendations |
| `07 Savings Goals` | 11 | Goal CRUD, contribution, source account balance unchanged, progress estimate, void contribution |
| `08 Payment Routines` | 9 | Preferences, routine CRUD, summary estimate, suggestions, archive |
| `09 Investments` | 11 | Instruments and history, quotes, BUY/SELL without account balance effect, portfolio, void, non-tradable index and over-sell rejections |
| `10 Chat & Guardrails` | 9 | Session/messages, draft create/confirm/discard, investment-advice guardrail, speech 503 `AI_UNAVAILABLE` |
| `11 Insights, Dashboard & Notifications` | 13 | Insights list/refresh, dashboard home/summary/categories/cashflow/budgets/savings, notification list/count/read-all/404 |
| `12 Attachments, Imports & Exports` | 14 | Receipt extraction (no auto-post), upload/detail/link/delete attachment, CSV preview/commit, historical isolation, CSV export and signed URL |
| `13 Integrations & Sync` | 9 | Integrations list, Gmail sync without connection 404, disconnect, callback without params 400, pull initial/incremental, push create/replay/stale-version conflict |
| `14 Session Cleanup` | 4 | Logout revokes refresh token, refresh after logout 401, delete account, access after deletion 401 |

### Key assertions and fixtures

- **Unique test user:** the collection pre-request script derives `runSuffix`, `runDigits`,
  `runEmail`, `runPhone`, `runPassword`, and idempotency keys from `pm.info.iteration`. Each run
  registers a fresh user and deletes it at the end, so runs are isolated and repeatable.
- **Receipt OCR fixture:** `POST /v1/receipts/extract` receives OCR text containing
  `WARUNG PADANG`, `17/12/2026`, `Nasi Rendang Rp25.000`, `Es Teh Rp5.000`, `TOTAL Rp30.000`.
  Expected draft: merchant `WARUNG PADANG`, amount/total `30000`, `requiresConfirmation: true`,
  `autoPosted: false`. With an `attachmentId`, the attachment is linked to the draft; it still
  never creates a transaction automatically.
- **Import fixture:** `sample-import.csv` has two valid rows (one `EXPENSE`, one `INCOME`) with
  `tanggal,jenis,nominal,deskripsi,kategori` headers. Upload returns `PREVIEW_READY` with
  `rowCountValid: 2`, `rowCountInvalid: 0`; commit returns `COMPLETED`; rows are returned under
  `/v1/historical-transactions` with `isHistorical: true` and never affect operational totals.
- **Ingestion dedupe:** the GoPay notification is auto-posted (`POSTED`); replaying the same
  `notificationKeyHash` returns `DUPLICATE` with the same canonical transaction; a matching email
  returns `MERGED` on the same canonical transaction. `POST .../unmerge` creates a new
  `PENDING_REVIEW` transaction for the split email source.
- **Income categories:** `POST /v1/transactions` with `type = INCOME` always ends up with an income
  category. If no `categoryId` is sent, categorization matches income keywords (`Gaji`, `Freelance`,
  `Investasi`) and otherwise falls back to the system `Lainnya` income category. Supplying an
  expense category for an income transaction returns 400 `VALIDATION_ERROR`.
- **Stale account version:** `PATCH /v1/accounts/{id}` with an outdated `version` returns 409
  `CONFLICT` and `details.current` contains the current account snapshot. The same rule applies to
  `ACCOUNT` update mutations through `POST /v1/sync/push`, which returns a 200 envelope with the
  mutation marked `REJECTED`.
- **Sync push idempotency:** replaying the same `clientMutationId` and payload returns the same
  created category id under the stored idempotency result.
- **Gmail auto-sync (worker):** connected Gmail integrations are polled by the `worker` service every
  `GMAIL_SYNC_INTERVAL_SECONDS` (default 60, minimum 15). New messages are fetched with
  `newer_than:7d` (max 20 per tick), already-ingested `gmail:<messageId>` events are skipped, and
  results use the same dedupe rules as the manual `POST /v1/integrations/gmail/sync` call in folder 13.
  For phone testing, `GMAIL_REDIRECT_URI` must be a public HTTPS URL reachable from the device
  (tunnel or deployed host), not `localhost`.
- **Cleanup:** the final folder revokes the current refresh token, confirms refresh fails with 401,
  deletes the user, and confirms the old access token is rejected with 401. This also verifies the
  guard checks the user status, not only the JWT signature.

## Contract versus implementation checks

- `openapi.yaml` is the source for request/response schemas, enums, status codes, and the shared
  `Error` envelope. Every backend controller route under `/v1` is represented.
- The Postman collection adds executable assertions on top of the contract: exact status codes,
  error codes, state transitions (`POSTED`/`PENDING_REVIEW`/`MERGED`/`DUPLICATE`/`VOIDED`/`ARCHIVED`),
  balance and progress invariants, and cross-source dedupe behavior.
- When a controller response shape changes, update `openapi.yaml` and the generator/collection
  assertions together. The collection is regenerated from a local script that is not committed;
  edit the JSON directly only for small fixes.
- PostgreSQL/Prisma integration checks live in `backend/src/prisma/*.spec.ts` and run via
  `cd backend && DATABASE_URL=<local-url> npm run test:db` (skipped when `DATABASE_URL` is unset).
  They verify migration SQL replay on a fresh shadow database and the key PostgreSQL constraints.

## Manual smoke tests with curl

```bash
# Register and capture the access token
curl -s -X POST http://localhost:3000/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Smoke User","email":"smoke@habung.test","phoneNumber":"081234567890","password":"Habung!12345"}'

# Health
curl -s http://localhost:3000/v1/health

# Notification allowlist (used by Android capture)
curl -s http://localhost:3000/v1/notification-sources

# Notification ingestion with a bearer token
curl -s -X POST http://localhost:3000/v1/ingestions/notification \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"packageName":"com.gojek.gopay","notificationKeyHash":"smoke-1","title":"GoPay","text":"Transaksi berhasil. Rp15.500 ke TOKO SIAP"}'
```

## Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| `ECONNREFUSED` on `localhost:3000` | Backend container is not running or failed migrations. Run `docker compose logs -f backend` and `docker compose ps`. |
| `docker compose up` fails pulling `minio/minio` or `minio/mc` | Those repositories are no longer on Docker Hub. Use the current `docker-compose.yml` images `pgsty/silo` and `pgsty/mc`; old service names remain compatible. |
| `P1000: Authentication failed` during migrate/seed | An old `postgres_data` volume has a different `POSTGRES_PASSWORD`. Reset local dev data with `docker compose down -v`, then repeat the startup steps (or align the existing role password). |
| Health returns `degraded` | Check `checks.database`, `checks.redis`, `checks.storage`. Ensure `.env` hosts are `postgres`, `redis`, `minio` for containers and that `minio-init` completed. |
| Upload requests return `STORAGE_UNAVAILABLE` | `S3_ENDPOINT` is not reachable or the bucket was not created. Confirm `docker compose up -d minio minio-init` and `S3_BUCKET` in `.env`. |
| First seeded category lookup fails | Database was not seeded. Run `docker compose run --rm backend npm run seed` after migrations. |
| `EADDRINUSE` or port conflict | Change `PORT`, `POSTGRES_PORT`, `REDIS_PORT`, `MINIO_API_PORT`, or `MINIO_CONSOLE_PORT` in `.env`, and adjust `baseUrl` for Postman/Newman. |
| Multipart request cannot find fixture | Run Newman from the repository root or update the fixture paths in folder 12 to absolute paths. |
| `401 UNAUTHORIZED` after cleanup | Expected: the collection deletes its test user at the end. Re-run from the beginning to create a fresh user. |
| `RATE_LIMITED` on `POST /v1/insights/refresh` | The endpoint is limited to once per minute per user. Wait a minute or use a fresh run iteration. |
| Android capture does not arrive from mobile data | The phone cannot reach the local backend. Expose port 3000 over an HTTPS tunnel (`cloudflared tunnel --url http://localhost:3000` or `ngrok http 3000`), set the app URL to `https://<public-host>/v1`, set `GMAIL_REDIRECT_URI` to the same host, enable Notification Access, and sync the notification allowlist. |
| Gmail sync returns no new transactions | Check `docker compose logs worker` for `Gmail auto-sync` lines, confirm the integration is `CONNECTED` via `GET /v1/integrations`, and verify `GMAIL_*` credentials plus a public `GMAIL_REDIRECT_URI`. |
| Login with the registered email fails with 401 | Passwords are hashed with Argon2; ensure the `runPassword` variable was not overwritten and that the user was not deleted by an earlier run with the same email. |

## Related documents

- Root setup and local stack: `README.md`
- Infrastructure notes: `infrastructure/README.md`
- Android capture + test console: `android/README.md`
- Product, requirements, and design details: `docs/`
