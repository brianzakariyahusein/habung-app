# Infrastructure

## Local development (Docker Compose)

Local development runs through the root `docker-compose.yml`:

| Service | Purpose | Default port(s) |
|---|---|---|
| `postgres` | Primary transactional database (PostgreSQL 16) | 5432 |
| `redis` | Cache, queue backend, idempotency/locks | 6379 |
| `minio` | Private S3-compatible object storage (Silo, MinIO-compatible image `pgsty/silo`) | 9000 (API), 9001 (console) |
| `minio-init` | One-shot bucket creation (`S3_BUCKET`) using `pgsty/mc` | — |
| `backend` | NestJS HTTP API (`/v1`) | 3000 |
| `worker` | Background worker process; polls connected Gmail integrations every `GMAIL_SYNC_INTERVAL_SECONDS` (default 60, minimum 15) | — |

All values come from the root `.env` file. No credentials are stored in this directory or in tracked Compose files.
MinIO community images (`minio/minio`, `minio/mc`) are no longer published on Docker Hub; the stack uses
`pgsty/silo` and `pgsty/mc`, a MinIO-compatible fork that keeps the same `MINIO_*` variables, S3 API,
and console port. Service names (`minio`, `minio-init`) and `S3_ENDPOINT=http://minio:9000` are unchanged.

## Production (free, no card): Vercel + Supabase

The production/demo-lomba setup uses only free tiers and a stable HTTPS URL
`https://<project>.vercel.app`, so the Android app works on mobile data from any network without a laptop
or tunnel running:

| Habung component | Free service | Notes |
|---|---|---|
| NestJS API (`/v1`) | Vercel Hobby (zero-config NestJS) | `backend/` is the Vercel project root; `backend/vercel.json` pins framework `nestjs` and region `sin1`; serverless function duration up to 300 s, body limit 4.5 MB |
| PostgreSQL + Prisma | Supabase Free Postgres | App uses the transaction pooler (port 6543, `pgbouncer=true&connection_limit=1`); migrations/seed use the session pooler (port 5432) through `DIRECT_URL` |
| Private object storage | Supabase Storage S3 protocol | Private bucket `habung-private`, S3 endpoint `https://<project-ref>.storage.supabase.co/storage/v1/s3`, path-style |
| Redis | Upstash Redis Free | `REDIS_URL=rediss://...` (TLS); used for health check, insight refresh rate limit, and internal cron lock |
| Gmail auto-sync every 60 s | Supabase `pg_cron` + `pg_net` | Calls `POST /v1/internal/gmail-sync` with header `x-cron-secret: <CRON_SECRET>`; replaces the Docker `worker` (which stays for local use) |
| Domain / TLS | `https://<project>.vercel.app` | Stable URL; no custom domain needed |

No account/card is required for Vercel Hobby, Supabase Free, or Upstash Free.

### Backend changes that make this work

- `backend/src/main.ts` keeps the standard Nest bootstrap (`app.listen`); Vercel's zero-config NestJS
  runtime wraps it as a single Vercel Function. `backend/src/config/validate-env.ts` fails fast in
  production if `DATABASE_URL`, `JWT_ACCESS_SECRET`, `REFRESH_TOKEN_PEPPER`, or `TOKEN_ENCRYPTION_KEY`
  are missing or still placeholders.
- `backend/prisma/schema.prisma` declares `directUrl = env("DIRECT_URL")` and Prisma engine targets
  `["native", "rhel-openssl-3.0.x"]` (Vercel Node 22 runtime). `backend/package.json` has
  `postinstall: prisma generate` and lists `prisma` in `dependencies` so the client is generated on
  every Vercel build.
- `backend/vercel.json` selects the NestJS framework on Vercel and Singapore (`sin1`) functions; deploy
  with the project root at `backend/`. Visiting `https://<project>.vercel.app/` returns service info
  (`{ "name": "Habung API", "status": "ok", "version": "v1", "health": "/v1/health" }`); every API route
  lives under `/v1`, and the health check is `GET /v1/health`.
- `POST /v1/internal/gmail-sync` (`x-cron-secret` header) runs `syncAllConnectedGmail()`. It is
  protected by `CRON_SECRET`, guarded by a Redis lock (so overlapping minute ticks are skipped), and
  returns only aggregate counts (`integrations`, `succeeded`, `failed`, `ingested`, `durationMs`).
- Object storage client (`StorageService`) sends checksum headers only when required so Supabase
  Storage's S3 protocol accepts uploads and presigned URLs.
- Multipart uploads (attachments/CSV imports) are capped at `UPLOAD_MAX_BYTES` (default 4 MB) via
  multer + service checks to stay under Vercel's 4.5 MB request-body limit. Larger files return 413
  `PAYLOAD_TOO_LARGE`.
- Gmail OAuth tokens are encrypted with `TOKEN_ENCRYPTION_KEY` (now actually wired into config); the
  encryption key must stay unchanged after connecting Gmail or stored tokens become unreadable.

### Step 1 — Create free accounts and projects

Do these once; all are free and require no credit card.

1. **Supabase** (https://supabase.com):
   - Create project `habung`, choose region **Southeast Asia (Singapore)** for low latency from Indonesia
     and from Vercel `sin1`, and save the database password you set.
   - Wait until the project is healthy.
2. **Upstash** (https://console.upstash.com):
   - Create a Redis database (regional, region Singapore, TLS enabled) on the Free plan.
   - Copy the `rediss://...` connection URL (with password) into `REDIS_URL`.
3. **Vercel** (https://vercel.com): sign in with GitHub (Hobby plan, no card).
4. **Google Cloud** (https://console.cloud.google.com): needed for Gmail. See Step 5.

### Step 2 — Prepare Supabase database (strings, migrate, seed)

In Supabase Dashboard open **Connect**:

- Copy the **Transaction pooler** string (port `6543`), replace the password placeholder, and append
  `pgbouncer=true&connection_limit=1&sslmode=require` (use `&` if the clipboard string already has `?`).
  Example:
  ```text
  postgresql://postgres.<REF>:<PASSWORD>@aws-0-<REGION>.pooler.supabase.com:6543/postgres?pgbouncer=true&connection_limit=1&sslmode=require
  ```
  This is `DATABASE_URL` (runtime).
- Copy the **Session pooler** string (port `5432`), replace the password, keep/add `sslmode=require`.
  This is `DIRECT_URL` (Prisma CLI migrations and seed; works on IPv4-only networks).
  ```text
  postgresql://postgres.<REF>:<PASSWORD>@aws-0-<REGION>.pooler.supabase.com:5432/postgres?sslmode=require
  ```
- If the password contains URL-reserved characters (`@ # ? & %`), percent-encode them or reset the DB
  password to an alphanumeric value.

From the laptop, migrate and seed the Supabase database (PowerShell):

```powershell
cd D:\projects\habung-app\backend
$env:DATABASE_URL = "postgresql://postgres.<REF>:<PASSWORD>@aws-0-<REGION>.pooler.supabase.com:6543/postgres?pgbouncer=true&connection_limit=1&sslmode=require"
$env:DIRECT_URL  = "postgresql://postgres.<REF>:<PASSWORD>@aws-0-<REGION>.pooler.supabase.com:5432/postgres?sslmode=require"
npx prisma migrate deploy
npm run seed
```

Bash equivalent:

```bash
cd backend
export DATABASE_URL='postgresql://...:6543/postgres?pgbouncer=true&connection_limit=1&sslmode=require'
export DIRECT_URL='postgresql://...:5432/postgres?sslmode=require'
npx prisma migrate deploy
npm run seed
```

`prisma migrate deploy` reads `DIRECT_URL` from the schema, so the pooler's transaction-mode
restrictions do not affect migrations. `seed` is idempotent and can be re-run.

### Step 3 — Supabase Storage bucket and S3 keys

1. Supabase Dashboard → **Storage** → **New bucket** → name `habung-private`, keep it **private**
   (do not enable public bucket).
2. Open the Storage **S3 connection / S3 access keys** settings (Storage settings or Project Settings →
   Storage depending on dashboard version), enable the S3 protocol if prompted, and create an access
   key pair. Copy the **Access key ID**, **Secret access key**, **Endpoint**, and **Region** shown there.
3. These fill `S3_*`:
   ```text
   S3_ENDPOINT=https://<PROJECT_REF>.storage.supabase.co/storage/v1/s3
   S3_REGION=<region shown in dashboard>
   S3_BUCKET=habung-private
   S3_ACCESS_KEY=<access key id>
   S3_SECRET_KEY=<secret access key>
   S3_FORCE_PATH_STYLE=true
   ```
   The access keys bypass RLS and are server-only; never put them in the Android app or commit them.

### Step 4 — Deploy backend to Vercel

1. From the repository root install dependencies once if you have not already (`cd backend && npm
   install`; the `postinstall` script runs `prisma generate`).
2. Deploy from the `backend` folder with the Vercel CLI (works with uncommitted local changes; a Git
   import also works — set **Root Directory = `backend`** and let Vercel detect **NestJS**):

   ```powershell
   cd D:\projects\habung-app\backend
   npx vercel login
   npx vercel link
   npx vercel --prod
   ```

   Create/link a project (for example `habung-api`). `vercel.json` in `backend/` sets the NestJS
   framework and `sin1` region. The first deploy prints the production URL
   `https://<project>.vercel.app`; save it.

3. In the Vercel dashboard open **Project → Settings → Environment Variables** and add these for
   **Production** (mark the secrets as Sensitive):

   | Variable | Value |
   |---|---|
   | `DATABASE_URL` | Supabase transaction pooler URL (6543, `pgbouncer=true&connection_limit=1&sslmode=require`) |
   | `DIRECT_URL` | Supabase session pooler URL (5432, used by Prisma CLI/generate) |
   | `REDIS_URL` | Upstash `rediss://default:<password>@<host>:6379` |
   | `S3_ENDPOINT` | `https://<PROJECT_REF>.storage.supabase.co/storage/v1/s3` |
   | `S3_REGION` | region from Supabase S3 settings |
   | `S3_BUCKET` | `habung-private` |
   | `S3_ACCESS_KEY` / `S3_SECRET_KEY` | Supabase S3 access key pair |
   | `S3_FORCE_PATH_STYLE` | `true` |
   | `JWT_ACCESS_SECRET` | strong random value (min 16 chars) |
   | `JWT_ACCESS_TTL` | `15m` |
   | `REFRESH_TOKEN_TTL` | `30d` |
   | `REFRESH_TOKEN_PEPPER` | strong random value |
   | `TOKEN_ENCRYPTION_KEY` | strong random value; keep it stable once Gmail is connected |
   | `CRON_SECRET` | strong random value; reuse in the pg_cron SQL script |
   | `GOOGLE_OAUTH_CLIENT_ID` | Google OAuth Web client ID (Step 5) |
   | `GOOGLE_OAUTH_CLIENT_SECRET` | Google OAuth Web client secret (Step 5) |
   | `GOOGLE_SIGN_IN_CLIENT_ID` | optional; set to the same Google OAuth Web client ID to enable `POST /v1/auth/google` |
   | `GMAIL_REDIRECT_URI` | `https://<project>.vercel.app/v1/integrations/gmail/callback` |
   | `UPLOAD_MAX_BYTES` | optional, default `4194304` (4 MB) |
   | `ADMIN_EMAILS` | optional, comma-separated account emails allowed to open `/v1/admin/logs` and the in-app log page |

   Generate strong values in PowerShell with
   `[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')` (run it separately for each
   secret). Do not set the `.env.example` placeholders: production startup rejects them on purpose.
   `NODE_ENV` is set by Vercel automatically. Optional AI/market/FCM variables can stay unset.

   Do not copy Docker-only values from the root `.env` into Vercel (`NODE_ENV=development`, `PORT`,
   `POSTGRES_*`, `REDIS_PORT`, `MINIO_*`, `API_BASE_URL=http://localhost:3000`). Vercel only needs the
   variables in the table above; on Vercel, `GMAIL_REDIRECT_URI` must be the `https://<project>.vercel.app`
   callback URL, not `http://localhost:3000/...`.

   Interactive CLI shortcut for the Google variables once Step 5 gives you the credentials (paste each
   value when prompted):
   ```powershell
   npx vercel env add GOOGLE_OAUTH_CLIENT_ID production --type config
   npx vercel env add GOOGLE_SIGN_IN_CLIENT_ID production --type config
   npx vercel env add GOOGLE_OAUTH_CLIENT_SECRET production --type secret
   npx vercel --prod
   ```

4. After adding/changing environment variables, redeploy so they take effect:

   ```powershell
   npx vercel --prod
   ```

5. Verify health and the internal cron endpoint:

   ```powershell
   curl.exe https://<project>.vercel.app/v1/health
   curl.exe -X POST https://<project>.vercel.app/v1/internal/gmail-sync -H "x-cron-secret: <CRON_SECRET>" -H "Content-Type: application/json" -d "{}"
   ```

   Expected: health shows `"status":"ok"` with `database`, `redis`, `storage` all `true`; the cron
   endpoint returns `{"ok":true,"skipped":false,"integrations":0,...}`. Without or with a wrong header
   it returns 401; if `CRON_SECRET` is missing on Vercel it returns 503 `CRON_NOT_CONFIGURED`.

### Step 5 — Google OAuth for Gmail

1. In Google Cloud Console create/select a project, enable **Gmail API** (APIs & Services → Library).
2. Configure **OAuth consent screen** (External), add scope
   `https://www.googleapis.com/auth/gmail.readonly`, and while the app is in **Testing** mode add the
   Google accounts that will connect Gmail under **Test users** (max 100). For public users outside
   the test list, Google requires OAuth app verification for the restricted Gmail scope.
3. Create credentials → **OAuth client ID** → Application type **Web application**, name it e.g.
   `Habung Web`:
   - **Authorized JavaScript origins** (optional for the server-side Gmail flow): `https://<project>.vercel.app`
   - **Authorized redirect URIs** (must match exactly, no trailing slash):
     `https://<project>.vercel.app/v1/integrations/gmail/callback`
   - Optional local redirect URI: `http://localhost:3000/v1/integrations/gmail/callback`
4. Copy the **Client ID** and **Client secret**, then add them to the backend env:
   - `GOOGLE_OAUTH_CLIENT_ID` = Client ID
   - `GOOGLE_OAUTH_CLIENT_SECRET` = Client secret
   - `GOOGLE_SIGN_IN_CLIENT_ID` = same Client ID (optional, only needed for Google Sign-In endpoint)
   - `GMAIL_REDIRECT_URI` = `https://<project>.vercel.app/v1/integrations/gmail/callback`
   Add them to Vercel (Production) and redeploy. Never put the client secret in the Android app or in
   git.

### Step 6 — Schedule Gmail auto-sync with Supabase Cron

Open `infrastructure/supabase/gmail-sync-cron.sql`, replace `__VERCEL_API_URL__` (for example
`https://habung-api.vercel.app`, no trailing slash) and `__CRON_SECRET__` (same value as Vercel), then
run the whole script in Supabase Dashboard → **SQL Editor**. The script enables `pg_cron`/`pg_net`
(you can also enable both in Database → Extensions), schedules the job every minute, and is safe to
re-run.

Verify in the SQL Editor:

```sql
select jobid, jobname, schedule, active from cron.job where jobname = 'habung-gmail-sync';
select id, status_code, timed_out, error_msg, created
from net._http_response order by id desc limit 5;
```

Status `200` means the Vercel endpoint answered; `401` means the secret does not match Vercel's
`CRON_SECRET`; `503` means `CRON_SECRET` is missing/unsafe on Vercel. The minute schedule also keeps
the Supabase Free project active so it is not paused for inactivity. The Docker `worker` is not used on
Vercel; it remains for local development.

### Step 7 — Point the Android app at Vercel and test end-to-end

1. Edit `android/gradle.properties` and uncomment/set:
   ```properties
   habungApiBaseUrl=https://<project>.vercel.app/v1
   ```
   (Or pass `.\gradlew.bat :app:assembleDebug -PhabungApiBaseUrl=https://<project>.vercel.app/v1`.)
   The URL is baked into `BuildConfig.API_BASE_URL`; the in-app URL button still overrides it.
2. Build and install:
   ```powershell
   cd D:\projects\habung-app\android
   .\gradlew.bat :app:assembleDebug
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```
   When reinstalling over a previous test build, open the app → **URL** and make sure it shows the
   Vercel URL (an old saved URL takes precedence over the build default), or clear app data.
3. Run Newman against Vercel from the repo root:
   ```bash
   npx newman run contracts/postman/habung-api.postman_collection.json \
     -e contracts/postman/habung-local.postman_environment.json \
     --env-var "baseUrl=https://<project>.vercel.app/v1"
   ```
   Expected: 146 requests, 292 assertions, 0 failures (first request may be slower due to cold start).
4. On the phone with Wi-Fi off / mobile data only: register/login, Profile → sync notification sources,
   enable Notification Access, send a test notification, make a real bank/e-wallet transaction or
   share email text, and connect Gmail (Profil → Hubungkan Gmail; add the account as a Google test user
   first). For Xiaomi/MIUI also set battery saver to no restrictions and allow autostart.

### Free-tier limits and caveats

- **Vercel Hobby** is free for personal/non-commercial use per Vercel's terms (appropriate for a
  student/competition project; commercial production would need Pro). Functions default to max 300 s
  duration with Fluid compute, cold starts of roughly 1–3 s after idle, and a **4.5 MB request-body
  limit** per invocation (hence the 4 MB app upload cap).
- **Supabase Free** includes 500 MB database, 1 GB storage, 5 GB egress/month, 2 active projects, no
  automatic backups/PITR, and projects pause after about one week without activity (the per-minute
  Gmail cron keeps it active). If not using Gmail, open the dashboard occasionally or schedule a
  similar keepalive.
- **Upstash Free** has monthly command/bandwidth quotas; the per-minute cron lock uses only a few
  commands per minute. If quota or connectivity fails, the app still works but Redis health shows
  false and insight-refresh rate limiting is skipped.
- **Uploads** above 4 MB are rejected (413 `PAYLOAD_TOO_LARGE`) because Vercel rejects bodies above
  4.5 MB before the function runs. Presigned direct-to-storage upload can be added later for larger
  receipts.
- **Google OAuth Testing mode** is limited to 100 test users; connecting Gmail for arbitrary public
  users requires Google verification of the restricted Gmail scope.
- Do not lower the Gmail cron interval below one minute unless needed; if Vercel function usage ever
  gets close to Hobby quotas, change `* * * * *` to `*/5 * * * *` in the SQL job.

## Temporary local tunnels (development only)

The Android app captures notifications locally but sends them to the backend, and Gmail OAuth/sync is
also handled by the backend. On mobile data or any network other than the laptop Wi-Fi, the phone must
reach the API over a public URL:

- Development without USB: run an HTTPS tunnel to port 3000 (for example
  `cloudflared tunnel --url http://localhost:3000` or `ngrok http 3000`), then use
  `https://<public-host>/v1` in the app's URL button and set
  `GMAIL_REDIRECT_URI=https://<public-host>/v1/integrations/gmail/callback` in `.env`, then restart
  `backend` and `worker`. Quick tunnels change URL on every restart; ngrok free has a static dev domain
  but requires the laptop to stay on.
- `10.0.2.2:3000` (emulator), the laptop LAN IP (same Wi-Fi only), and `adb reverse` (USB only) remain
  local debug options. Release builds of the Android app disallow cleartext HTTP.

For production, use the Vercel + Supabase steps above (or replace local containers with any managed
PostgreSQL, Redis, and S3-compatible storage and inject secrets through the platform's secret
manager, keeping the same environment variable names and `/v1` paths).
