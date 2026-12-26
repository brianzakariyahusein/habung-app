# Infrastructure

Local development runs through the root `docker-compose.yml`:

| Service | Purpose | Default port(s) |
|---|---|---|
| `postgres` | Primary transactional database (PostgreSQL 16) | 5432 |
| `redis` | Cache, queue backend, idempotency/locks | 6379 |
| `minio` | Private S3-compatible object storage (Silo, MinIO-compatible image `pgsty/silo`) | 9000 (API), 9001 (console) |
| `minio-init` | One-shot bucket creation (`S3_BUCKET`) using `pgsty/mc` | — |
| `backend` | NestJS HTTP API (`/v1`) | 3000 |
| `worker` | Background worker process | — |

All values come from the root `.env` file. No credentials are stored in this directory or in tracked Compose files.
MinIO community images (`minio/minio`, `minio/mc`) are no longer published on Docker Hub; the stack uses
`pgsty/silo` and `pgsty/mc`, a MinIO-compatible fork that keeps the same `MINIO_*` variables, S3 API,
and console port. Service names (`minio`, `minio-init`) and `S3_ENDPOINT=http://minio:9000` are unchanged.

For production, replace local containers with managed PostgreSQL, Redis, and object storage, inject secrets through the platform secret manager, and keep the same environment variable names.

## Public/mobile testing

The Android app only needs an HTTP(S) URL to the backend; USB is not required. For a phone on mobile data:

- Quick local testing: expose the local backend with an HTTPS tunnel (`cloudflared tunnel --url http://localhost:3000` or `ngrok http 3000`), set `GMAIL_REDIRECT_URI=https://<tunnel-host>/v1/integrations/gmail/callback` in `.env`, restart `backend`, and enter `https://<tunnel-host>/v1` via the app's URL button.
- Stable testing/production: host `docker-compose` backend + worker with HTTPS, PostgreSQL, Redis, and S3-compatible storage (VPS, Render, Railway, Fly.io, Cloud Run, etc.). A serverless-only platform such as Vercel is not suitable for the long-running NestJS API + worker + database/Redis/S3 stack and does not provide a stable Gmail OAuth callback by itself.
- Gmail OAuth requires the redirect URI in Google Cloud Console to match `GMAIL_REDIRECT_URI`; tokens remain encrypted on the backend.

Gmail catch-up sync in the worker can be tuned with `GMAIL_SYNC_INTERVAL_SECONDS` (default 60).
