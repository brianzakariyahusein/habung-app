# Infrastructure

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

## Exposing the API to physical Android devices

The Android app captures notifications locally but sends them to the backend, and Gmail OAuth/sync is
also handled by the backend. On mobile data or any network other than the laptop Wi-Fi, the phone must
reach the API over a public URL:

- Development without USB: run an HTTPS tunnel to port 3000 (for example
  `cloudflared tunnel --url http://localhost:3000` or `ngrok http 3000`), then use
  `https://<public-host>/v1` in the app's URL button and set
  `GMAIL_REDIRECT_URI=https://<public-host>/v1/integrations/gmail/callback` in `.env`, then restart
  `backend` and `worker`.
- Production: terminate TLS at a reverse proxy/load balancer in front of the `backend` service and
  keep the same `/v1` paths and environment variable names.
- `10.0.2.2:3000` (emulator), the laptop LAN IP (same Wi-Fi only), and `adb reverse` (USB only) remain
  local debug options. Release builds of the Android app disallow cleartext HTTP.

For production, replace local containers with managed PostgreSQL, Redis, and object storage, inject secrets through the platform secret manager, and keep the same environment variable names.
