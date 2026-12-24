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
