# Technical Design Document (TDD)

**Product:** Habung (Halo Bung, Ayo Nabung)  
**Version:** 1.0 (MVP)  
**Status:** Draft for implementation  
**Related documents:** `PRODUCT_REQUIREMENT_DOCUMENT.md`, `SOFTWARE_REQUIREMENTS_SPECIFICATION.md`

---

## 1. Purpose and Scope

This Technical Design Document translates the Habung PRD and SRS into an implementable architecture for the MVP. It defines:

- System architecture and technology choices.
- Module responsibilities and requirement traceability.
- Database schema and integrity rules.
- Transaction ingestion, extraction, deduplication, and categorization pipelines.
- Balance, budgeting, savings, dashboard, AI, and reminder logic.
- API contracts, Android client design, offline synchronization, security, and testing.

MVP scope includes onboarding, multiple accounts, manual transactions, internal transfers, cash withdrawal handling, notification/email collection, receipt OCR and attachments, historical import, AI categorization with confirmation learning, daily/weekly/monthly budgets, savings goals, dashboard, AI insights, and reminders.

Post-MVP items (investment monitoring, voice input, customizable interface, conversational chatbot, advanced analytics/integrations) are intentionally excluded from MVP implementation but the design leaves extension points for them.

---

## 2. Architecture Overview

### 2.1 High-Level Architecture

```text
+---------------------------------------------------------------+
|                        Android App                            |
|  Kotlin + Jetpack Compose                                     |
|                                                               |
|  UI / ViewModel / Use Cases                                   |
|  Room (local cache + outbox)   DataStore                      |
|  WorkManager (sync, reminders, retries)                       |
|  NotificationListenerService (financial app filter)           |
|  CameraX / Photo Picker + ML Kit Text Recognition (OCR)       |
|  FCM client (notifications)                                   |
+------------------------------+--------------------------------+
                               | HTTPS / REST JSON
                               | JWT access + refresh token
                               v
+---------------------------------------------------------------+
|                     Backend API (NestJS)                      |
|  Auth / Profile / Onboarding                                  |
|  Accounts / Transactions / Transfers / Cash Withdrawals       |
|  Ingestion / Parsing / Dedup / Categorization                 |
|  Budgets / Savings Goals / Dashboard                          |
|  Historical Import / Receipt Extraction                       |
|  AI Orchestration / Insights / Reminders / Notifications      |
|  OpenAPI 3.1 contract                                         |
+------------------+-------------------------+------------------+
                   |                         |
                   v                         v
       +-----------------------+   +-------------------------+
       | PostgreSQL 16         |   | Redis 7 + BullMQ        |
       | Source of truth       |   | Queues, locks, cache    |
       | ledger, history, etc. |   | retries, scheduling     |
       +-----------------------+   +-------------------------+
                   |                         |
                   v                         v
       +-----------------------+   +-------------------------+
       | S3-compatible storage |   | External integrations   |
       | receipt attachments   |   | Gmail API (OAuth 2.0)   |
       | exports/import files  |   | AI provider (abstract)  |
       +-----------------------+   | FCM (push delivery)     |
                                   +-------------------------+
```

### 2.2 Component Responsibilities

| Component | Responsibilities |
|---|---|
| Android App | UI, local cache, offline outbox, notification listener, receipt capture + local OCR text extraction, local reminders, permission flows, attachment upload. |
| Backend API | Authentication, ownership checks, validation, ledger mutations, parsers, extraction confidence, duplicate detection, categorization, budgets/savings/dashboard calculations, import processing, AI orchestration, API contracts. |
| PostgreSQL | Canonical transactional storage. Operational transactions, Pending Review transactions, historical transactions, accounts, categories, budgets, savings goals, feedback, integrations, attachments metadata, insights, preferences. |
| Redis + BullMQ | Asynchronous jobs: parsing, categorization, AI insights, budget recommendations, email sync, import processing, attachment follow-up, reminder dispatch, dedupe locks, rate limits. |
| Object Storage | Receipt/bill images and temporary import files. Private access via short-lived signed URLs. |
| Gmail API | Authorized email retrieval with OAuth 2.0; no password storage. |
| ML Kit OCR (on-device) | Extract text from receipt/bill photo locally; OCR text is sent for server-side field parsing; image is uploaded only as user attachment. |
| AI Provider | Categorization suggestions, financial insights, budget recommendations. Accessed through an internal provider interface with strict JSON schema. |
| FCM | Optional push delivery for server-triggered notifications; local WorkManager notifications remain the fallback. |

### 2.3 Primary Data Flows

1. **Manual transaction:** Android creates local draft/outbox item → `POST /v1/transactions` with `Idempotency-Key` → backend validates ownership/account/date/category → ledger posts transaction and updates cached balance atomically → Android reconciles local record.
2. **Notification:** NotificationListenerService filters allowed packages → extracts minimal notification fields → queues in Room if offline → `POST /v1/ingestions/notification` → parser → extraction confidence → duplicate check → auto-post or Pending Review → notification result.
3. **Email:** User connects Gmail via OAuth → backend stores encrypted tokens → scheduled worker polls incremental Gmail history → filters/parses messages → same validation/dedup/categorization pipeline → auto-post or Pending Review.
4. **Receipt OCR:** Camera/photo picker → local compression and ML Kit OCR → optional image upload to object storage → `POST /v1/receipts/extract` with OCR text → parsed draft with field confidences → user reviews/edits → transaction created with `source = RECEIPT`, attachment linked. Uncertain fields are never silently posted.
5. **Historical import:** User uploads CSV → backend validates structure → preview/column mapping → creates import batch → parses rows asynchronously → stores in `historical_transactions` only → error report; ledger unchanged.
6. **AI jobs:** Transaction posted/updated or scheduled trigger → BullMQ job → learned rules/dictionary first, AI fallback if needed → category/insight saved → optional notification.

---

## 3. Technology Choices and ADRs

### 3.1 Proposed Stack

| Layer | Choice | Rationale |
|---|---|---|
| Android language/UI | Kotlin, Jetpack Compose, Material 3 | Modern Android standard, testable UI, aligns with SRS Android target. |
| Android architecture | MVVM + unidirectional data flow, Hilt DI, Coroutines/Flow | Clear separation, lifecycle-safe, testable. |
| Android local storage | Room (cache + outbox), DataStore (preferences), EncryptedSharedPreferences/Keystore for sensitive tokens | Offline support, secure local secrets. |
| Android background | WorkManager, NotificationListenerService, CameraX, ML Kit Text Recognition v2 | Required OS integration and local OCR; WorkManager handles retries/reminders. |
| Backend | Node.js 22 + NestJS + TypeScript | Strong module structure, validation, OpenAPI support, shared types. |
| API contract | REST/JSON, OpenAPI 3.1, cursor pagination, `Idempotency-Key` for mutations | Simple Android consumption, explicit contracts. |
| Database | PostgreSQL 16 + Prisma migrations | Relational integrity, transactions, aggregate queries, JSONB only for flexible raw metadata. |
| Queue/cache | Redis 7 + BullMQ | Async parsing/AI/reminder jobs, retries, locks, rate limiting. |
| Object storage | S3-compatible (MinIO dev, S3/R2 in deployment) | Private attachments with signed URLs. |
| OCR | ML Kit Text Recognition v2 on-device; server-side text parser | Lower cost/privacy risk; OCR text parsed centrally; offline-capable capture. |
| Email | Gmail API OAuth 2.0 (PKCE), incremental sync | No password storage, authorized access, aligns with SRS. |
| AI | Provider-agnostic interface (e.g., Gemini/OpenAI-compatible) with JSON schema validation | Avoid lock-in and control cost/fallback. |
| Push/reminders | FCM for server events, WorkManager local reminders | Reliable on Android with fallback. |
| Observability | Structured JSON logs, request IDs, queue metrics, error tracking | Debuggable ingestion and async pipelines. |
| Testing | Jest/Vitest backend, Testcontainers, Jest contract tests, Android JUnit/Robolectric/Compose UI tests, Espresso E2E | Coverage across unit/integration/E2E. |

### 3.2 Architecture Decision Records (Summary)

| ADR | Decision | Rationale / Consequences |
|---|---|---|
| ADR-001 | Server-authoritative ledger with offline-first client | Android keeps a local cache and outbox for manual entry; server validates and is the source of truth for balances. Amounts are never computed only on-device for final reporting. |
| ADR-002 | Separate operational and historical storage | Historical transactions live in dedicated tables and never enter ledger/balance queries. This enforces PRD/SRS rules structurally rather than by UI filtering. |
| ADR-003 | Pending Review as a transaction status | Detection creates a transaction row with `status = PENDING_REVIEW`; all balance, budget, dashboard, and deduction queries filter `status = POSTED`. |
| ADR-004 | Config-driven parsers and confidence thresholds | Parser versions, allowed packages, and threshold values are stored in configuration/feature flags so calibration changes do not require app releases. |
| ADR-005 | OCR text parsed server-side, image stored as attachment | On-device OCR reduces cloud image exposure; field extraction rules and versioning remain centralized on the backend. |
| ADR-006 | Transfers/cash withdrawals as paired ledger rows | A `transfer_group_id` links transfer-out and transfer-in rows; both post or both fail atomically. |
| ADR-007 | Analytics/AI derived from posted operational data only | Historical data may inform personalization, but operational reports and balances never include historical rows. |

---

## 4. Module Breakdown and Traceability

| Module | Functional Requirements | Key Non-Functional Requirements | TDD Sections |
|---|---|---|---|
| M1 Auth, Profile, Onboarding | FR-001, FR-002, FR-003, FR-004, FR-005 | NFR-001, NFR-002, NFR-003, NFR-006, NFR-018, NFR-019 | §7, §8, §9 |
| M2 Accounts | FR-006, FR-007, FR-008, FR-009, FR-010, FR-011, FR-012 | NFR-013, NFR-014 | §5.2, §6.1 |
| M3 Transactions, Transfers, Cash Withdrawal | FR-013, FR-014, FR-015, FR-016, FR-017, FR-018, FR-019, FR-020, FR-076, FR-077 | NFR-010, NFR-013, NFR-014, NFR-018, NFR-019, NFR-020 | §6.1–6.2, §7 |
| M4 Notification & Email Ingestion | FR-021, FR-022, FR-023, FR-024, FR-025, FR-026, FR-027, FR-028, FR-029, FR-030, FR-031, FR-032, FR-033, FR-034, FR-035, FR-036, FR-037 | NFR-004, NFR-005, NFR-006, NFR-009, NFR-015, NFR-016, NFR-017, NFR-024 | §6.3–6.5, §7, §9 |
| M5 Receipt OCR & Attachments | FR-067, FR-068, FR-069 | NFR-021, NFR-022, NFR-024 | §6.3.3, §8, §9 |
| M6 Historical Import | FR-038, FR-039, FR-040, FR-041, FR-042, FR-043, FR-044 | NFR-013, NFR-016, NFR-019 | §6.3.4, §7 |
| M7 Categorization & Learning | FR-045, FR-046, FR-047, FR-048, FR-049, FR-070, FR-071 | NFR-009, NFR-023 | §6.6, §5.2 |
| M8 Budgets & Budget AI | FR-050, FR-051, FR-052, FR-053, FR-054, FR-072, FR-073 | NFR-019 | §6.7, §6.10, §7 |
| M9 Savings Goals | FR-074, FR-075, FR-080 | NFR-019 | §6.8, §7 |
| M10 Financial Dashboard | FR-055, FR-056, FR-057, FR-058, FR-059, FR-060, FR-061, FR-080 | NFR-010, NFR-011, NFR-012 | §6.9, §7 |
| M11 AI Insights, Reminders, Notifications | FR-062, FR-063, FR-064, FR-065, FR-066, FR-078, FR-079, FR-081 | NFR-009, NFR-016, NFR-025 | §6.10–6.11, §7, §9 |
| M12 Platform, Security, Sync | All modules | NFR-001, NFR-002, NFR-003, NFR-004, NFR-005, NFR-006, NFR-007, NFR-008, NFR-009, NFR-010, NFR-011, NFR-012, NFR-013, NFR-014, NFR-015, NFR-016, NFR-017, NFR-018, NFR-019, NFR-020, NFR-021, NFR-022, NFR-023, NFR-024, NFR-025, NFR-026 | §8, §9, §10, §11 |

---

## 5. Data Model

### 5.1 Conventions

- Primary keys: UUID v7 (time-sortable).
- Money: `amount_minor BIGINT > 0` plus `currency CHAR(3)` (default `IDR`). No floating-point arithmetic for money.
- Timestamps: `TIMESTAMPTZ` stored in UTC; period boundaries computed in user timezone (`user_preferences.timezone`).
- User-owned rows carry `user_id`; every query filters by authenticated `user_id`. Authorization is enforced in the service/repository layer.
- Soft delete/audit: financial mutations are never hard-deleted without audit; `voided_at`, `deleted_at`, and `transaction_audit_logs` preserve traceability.
- Idempotency: client mutation ID / source event key stored with unique constraints.

### 5.2 Core Tables

#### `users`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `email` | CITEXT | UNIQUE, NOT NULL |
| `password_hash` | TEXT | NULL (null for federated-only accounts) |
| `status` | ENUM(`ACTIVE`,`DISABLED`) | NOT NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

#### `user_profiles`

| Column | Type | Constraints / Description |
|---|---|---|
| `user_id` | UUID | PK, FK → `users.id` |
| `display_name` | TEXT | NULL |
| `onboarding_completed_at` | TIMESTAMPTZ | NULL |
| `residence_location` | TEXT | NULL |
| `daily_needs_notes` | TEXT | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

#### `user_preferences`

| Column | Type | Constraints / Description |
|---|---|---|
| `user_id` | UUID | PK, FK → `users.id` |
| `timezone` | TEXT | NOT NULL, default `Asia/Jakarta` |
| `currency` | CHAR(3) | NOT NULL, default `IDR` |
| `week_start` | ENUM(`MONDAY`,`SUNDAY`) | NOT NULL, default `MONDAY` |
| `locale` | TEXT | NOT NULL, default `id-ID` |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

#### `reminder_preferences`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `type` | ENUM(`UNCATEGORIZED_EVENING`,`BUDGET_ALERT`,`NEW_TRANSACTION`,`SAVINGS_PROGRESS`) | NOT NULL |
| `enabled` | BOOLEAN | NOT NULL, default `true` |
| `preferred_time` | TIME | NULL (e.g. `20:00` for evening reminder) |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

Constraint: UNIQUE(`user_id`, `type`).

#### `accounts`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `name` | TEXT | NOT NULL |
| `type` | ENUM(`BANK`,`EWALLET`,`CASH`,`OTHER`) | NOT NULL |
| `currency` | CHAR(3) | NOT NULL, default `IDR` |
| `initial_balance_minor` | BIGINT | NOT NULL |
| `initial_balance_date` | TIMESTAMPTZ | NOT NULL; date boundary in user timezone |
| `current_balance_minor` | BIGINT | NOT NULL; transactionally maintained cache (see §6.1) |
| `status` | ENUM(`ACTIVE`,`ARCHIVED`) | NOT NULL, default `ACTIVE` |
| `version` | INTEGER | NOT NULL, default `1`; optimistic concurrency |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |
| `archived_at` | TIMESTAMPTZ | NULL |

Index: `(user_id, status)`.

#### `categories`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | NULL, FK → `users.id`; NULL means system category |
| `name` | TEXT | NOT NULL |
| `type` | ENUM(`INCOME`,`EXPENSE`) | NOT NULL |
| `description` | TEXT | NULL |
| `is_custom` | BOOLEAN | NOT NULL, default `false` |
| `status` | ENUM(`ACTIVE`,`ARCHIVED`) | NOT NULL, default `ACTIVE` |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

Constraint: unique partial index on `(COALESCE(user_id, '00000000-0000-0000-0000-000000000000'), lower(name), type)` where `status = 'ACTIVE'` to avoid duplicate active categories per owner.

#### `transactions` (operational and pending only)

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `account_id` | UUID | FK → `accounts.id`, NOT NULL |
| `type` | ENUM(`INCOME`,`EXPENSE`,`TRANSFER_OUT`,`TRANSFER_IN`) | NOT NULL |
| `amount_minor` | BIGINT | NOT NULL, CHECK (`amount_minor > 0`) |
| `currency` | CHAR(3) | NOT NULL |
| `occurred_at` | TIMESTAMPTZ | NOT NULL |
| `description` | TEXT | NULL |
| `notes` | TEXT | NULL |
| `category_id` | UUID | NULL, FK → `categories.id` |
| `status` | ENUM(`PENDING_REVIEW`,`POSTED`,`VOIDED`) | NOT NULL |
| `source` | ENUM(`MANUAL`,`NOTIFICATION`,`EMAIL`,`RECEIPT`) | NOT NULL |
| `transfer_group_id` | UUID | NULL; both transfer rows share this value |
| `source_integration_id` | UUID | NULL, FK → `integration_sources.id` |
| `source_reference` | TEXT | NULL |
| `extraction_confidence` | NUMERIC(5,4) | NULL |
| `extraction_metadata` | JSONB | NULL; parser version and field confidences only, no full email bodies |
| `categorization_source` | ENUM(`SYSTEM_DEFAULT`,`USER_CORRECTED`,`LEARNED_RULE`,`AI`) | NULL |
| `categorization_confidence` | NUMERIC(5,4) | NULL |
| `uncategorized` | BOOLEAN | NOT NULL, default `false` |
| `duplicate_of_transaction_id` | UUID | NULL, FK → `transactions.id` |
| `client_mutation_id` | UUID | NULL |
| `posted_at` | TIMESTAMPTZ | NULL |
| `voided_at` | TIMESTAMPTZ | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

Constraints and indexes:
- UNIQUE(`user_id`, `client_mutation_id`) where `client_mutation_id IS NOT NULL`.
- UNIQUE(`user_id`, `transfer_group_id`, `type`) where `transfer_group_id IS NOT NULL` (one out + one in per group).
- CHECK: transfer rows require `transfer_group_id` and must have no category; `INCOME`/`EXPENSE` must have null `transfer_group_id`.
- CHECK: posted operational transactions must have `occurred_at >= account.initial_balance_date` unless explicitly confirmed as balance adjustment (enforced in service; see §6.1).
- Indexes: `(user_id, occurred_at DESC)`, `(user_id, account_id, status, occurred_at)`, `(user_id, category_id, status, occurred_at)`, `(user_id, status)`.

#### `transaction_audit_logs`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `transaction_id` | UUID | FK → `transactions.id`, NOT NULL |
| `user_id` | UUID | NOT NULL |
| `action` | ENUM(`CREATED`,`UPDATED`,`CONFIRMED`,`DISMISSED`,`VOIDED`,`CATEGORY_CHANGED`,`DUPLICATE_LINKED`) | NOT NULL |
| `before_json` | JSONB | NULL |
| `after_json` | JSONB | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |

#### `ingestion_events`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `source` | ENUM(`NOTIFICATION`,`EMAIL`,`RECEIPT`) | NOT NULL |
| `source_key` | TEXT | NOT NULL; e.g. package+postTime+hash or Gmail message ID |
| `dedupe_hash` | TEXT | NOT NULL |
| `parser_version` | TEXT | NOT NULL |
| `raw_payload_encrypted` | BYTEA/TEXT | NULL; retained short-term only if policy allows |
| `processing_status` | ENUM(`RECEIVED`,`PARSED`,`NEEDS_REVIEW`,`POSTED`,`REJECTED`,`DUPLICATE`,`FAILED`) | NOT NULL |
| `transaction_id` | UUID | NULL, FK → `transactions.id` |
| `error_code` | TEXT | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `processed_at` | TIMESTAMPTZ | NULL |

Constraints: UNIQUE(`user_id`, `source`, `source_key`) and UNIQUE(`user_id`, `dedupe_hash`).

#### `receipt_attachments`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `transaction_id` | UUID | NULL, FK → `transactions.id`; nullable until attached |
| `storage_key` | TEXT | NOT NULL, UNIQUE |
| `mime_type` | TEXT | NOT NULL |
| `file_size_bytes` | INTEGER | NOT NULL |
| `ocr_status` | ENUM(`NOT_STARTED`,`TEXT_EXTRACTED`,`PARSED`,`FAILED`) | NOT NULL |
| `ocr_text` | TEXT | NULL; access restricted |
| `ocr_result` | JSONB | NULL; merchant, date, amount, confidence |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `deleted_at` | TIMESTAMPTZ | NULL |

#### `historical_import_batches`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `file_name` | TEXT | NULL |
| `file_type` | TEXT | NULL |
| `storage_key` | TEXT | NULL |
| `status` | ENUM(`UPLOADED`,`VALIDATING`,`PREVIEW_READY`,`IMPORTING`,`COMPLETED`,`PARTIAL`,`FAILED`) | NOT NULL |
| `account_id` | UUID | NULL, FK → `accounts.id` |
| `row_count_total` | INTEGER | NULL |
| `row_count_valid` | INTEGER | NULL |
| `row_count_invalid` | INTEGER | NULL |
| `column_mapping` | JSONB | NULL |
| `error_report` | JSONB | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `completed_at` | TIMESTAMPTZ | NULL |

#### `historical_transactions`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `import_batch_id` | UUID | FK → `historical_import_batches.id`, NOT NULL |
| `account_id` | UUID | NULL, FK → `accounts.id`; reference only, never ledger |
| `amount_minor` | BIGINT | NOT NULL, CHECK (`amount_minor > 0`) |
| `currency` | CHAR(3) | NOT NULL |
| `type` | ENUM(`INCOME`,`EXPENSE`) | NOT NULL |
| `occurred_at` | TIMESTAMPTZ | NOT NULL |
| `description` | TEXT | NULL |
| `merchant_normalized` | TEXT | NULL |
| `category_id` | UUID | NULL, FK → `categories.id` |
| `raw_row` | JSONB | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |

Indexes: `(user_id, occurred_at DESC)`, `(user_id, category_id)`.

#### `budgets`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `category_id` | UUID | FK → `categories.id`, NOT NULL |
| `amount_minor` | BIGINT | NOT NULL, CHECK (`amount_minor > 0`) |
| `currency` | CHAR(3) | NOT NULL |
| `period_type` | ENUM(`DAILY`,`WEEKLY`,`MONTHLY`) | NOT NULL |
| `start_date` | DATE | NOT NULL |
| `end_date` | DATE | NULL |
| `status` | ENUM(`ACTIVE`,`ARCHIVED`) | NOT NULL, default `ACTIVE` |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

Index: `(user_id, status, category_id)`.

#### `savings_goals`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `name` | TEXT | NOT NULL |
| `target_amount_minor` | BIGINT | NOT NULL, CHECK (`target_amount_minor > 0`) |
| `currency` | CHAR(3) | NOT NULL |
| `target_date` | DATE | NULL |
| `planned_amount_minor` | BIGINT | NULL, CHECK (`planned_amount_minor > 0`) |
| `planned_period` | ENUM(`DAILY`,`WEEKLY`,`MONTHLY`) | NULL |
| `status` | ENUM(`ACTIVE`,`COMPLETED`,`ARCHIVED`) | NOT NULL, default `ACTIVE` |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

#### `savings_contributions`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `savings_goal_id` | UUID | FK → `savings_goals.id`, NOT NULL |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `amount_minor` | BIGINT | NOT NULL, CHECK (`amount_minor > 0`) |
| `contributed_at` | DATE | NOT NULL |
| `status` | ENUM(`CONFIRMED`,`VOIDED`) | NOT NULL, default `CONFIRMED` |
| `created_at` | TIMESTAMPTZ | NOT NULL |

Index: `(user_id, savings_goal_id, contributed_at)`. This table never writes to `transactions` or `accounts`.

#### `categorization_feedback`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `transaction_id` | UUID | FK → `transactions.id`, NOT NULL |
| `suggested_category_id` | UUID | NULL, FK → `categories.id` |
| `confirmed_category_id` | UUID | FK → `categories.id`, NOT NULL |
| `merchant_key` | TEXT | NOT NULL; normalized merchant/description key |
| `created_at` | TIMESTAMPTZ | NOT NULL |

Stored append-only as feedback history. An optional aggregation index on `(user_id, merchant_key)` can support rule updates.

#### `category_rules` (learned per user)

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `merchant_key` | TEXT | NOT NULL |
| `category_id` | UUID | FK → `categories.id`, NOT NULL |
| `confidence` | NUMERIC(5,4) | NOT NULL |
| `hit_count` | INTEGER | NOT NULL, default `1` |
| `last_confirmed_at` | TIMESTAMPTZ | NULL |

Constraints and index: UNIQUE(`user_id`, `merchant_key`, `category_id`); index on `(user_id, merchant_key)`.

#### `integration_sources`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `provider` | ENUM(`GMAIL`) | NOT NULL |
| `integration_type` | ENUM(`EMAIL`) | NOT NULL |
| `external_account_ref` | TEXT | NULL |
| `encrypted_refresh_token` | BYTEA/TEXT | NOT NULL |
| `encrypted_access_token` | BYTEA/TEXT | NULL |
| `token_expires_at` | TIMESTAMPTZ | NULL |
| `scopes` | TEXT[] | NOT NULL |
| `status` | ENUM(`CONNECTED`,`ERROR`,`DISCONNECTED`) | NOT NULL |
| `last_sync_at` | TIMESTAMPTZ | NULL |
| `last_history_id` | TEXT | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |
| `updated_at` | TIMESTAMPTZ | NOT NULL |

Constraint: UNIQUE(`user_id`, `provider`, `external_account_ref`).

#### `ai_insights`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `type` | ENUM(`SPENDING_PATTERN`,`BUDGET_SUGGESTION`,`UNUSUAL_SPENDING`,`GENERAL`) | NOT NULL |
| `title` | TEXT | NOT NULL |
| `body` | TEXT | NOT NULL |
| `data_json` | JSONB | NULL |
| `provider` | TEXT | NULL |
| `model` | TEXT | NULL |
| `generated_at` | TIMESTAMPTZ | NOT NULL |
| `expires_at` | TIMESTAMPTZ | NULL |

Index: `(user_id, generated_at DESC)`.

#### `reminder_deliveries`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `reminder_type` | TEXT | NOT NULL |
| `period_key` | TEXT | NOT NULL; dedupe key, e.g. `2026-12-17:UNCATEGORIZED` |
| `status` | ENUM(`SCHEDULED`,`SENT`,`FAILED`,`SKIPPED`) | NOT NULL |
| `scheduled_for` | TIMESTAMPTZ | NULL |
| `sent_at` | TIMESTAMPTZ | NULL |

Constraint: UNIQUE(`user_id`, `reminder_type`, `period_key`).

#### `devices`

| Column | Type | Constraints / Description |
|---|---|---|
| `id` | UUID | PK |
| `user_id` | UUID | FK → `users.id`, NOT NULL |
| `platform` | TEXT | NOT NULL, default `ANDROID` |
| `fcm_token` | TEXT | UNIQUE, NOT NULL |
| `last_seen_at` | TIMESTAMPTZ | NULL |
| `created_at` | TIMESTAMPTZ | NOT NULL |

### 5.3 Entity Relationships

```text
users 1---N accounts
users 1---N categories (custom; also system categories with user_id null)
users 1---N transactions N---1 accounts
transactions N---1 categories
transactions 1---N receipt_attachments
transactions 1---N transaction_audit_logs
transactions 1---0..1 categorization_feedback N---1 categories
users 1---N category_rules N---1 categories
users 1---N budgets N---1 categories
users 1---N savings_goals 1---N savings_contributions
users 1---N integration_sources 1---N ingestion_events 0..1---1 transactions
users 1---N historical_import_batches 1---N historical_transactions
users 1---N ai_insights
users 1---N reminder_preferences / reminder_deliveries / devices
```

There is no foreign-key or query path from `historical_transactions` into the operational ledger. Historical categorization may reference `categories` IDs only.

---

## 6. Domain Logic and Algorithms

### 6.1 Ledger and Balance Calculation

For an account, canonical balance:

```text
current_balance =
  initial_balance
  + SUM(amount for POSTED INCOME)
  - SUM(amount for POSTED EXPENSE)
  + SUM(amount for POSTED TRANSFER_IN)
  - SUM(amount for POSTED TRANSFER_OUT)
```

Filtered to `account_id = :id` and `status = POSTED`. `PENDING_REVIEW`, `VOIDED`, historical, savings contributions, and budget records are excluded.

**Implementation rules:**
- Posting/editing/voiding a transaction runs in a PostgreSQL transaction with account row locking (`SELECT ... FOR UPDATE`), inserts/updates the ledger, writes audit log, updates `accounts.current_balance_minor`, and increments version.
- The cached `current_balance_minor` must always equal the formula; a scheduled reconciliation job recomputes balances from ledger and reports/fixes drift with an alert.
- Only accounts with status `ACTIVE` can receive new transactions; archived accounts remain readable.
- Operational transaction dates before `initial_balance_date` are rejected with error `TRANSACTION_BEFORE_INITIAL_BALANCE` unless the user explicitly confirms updating the initial balance/date or chooses historical import. This prevents silent balance corruption.
- Voiding a `POSTED` transaction reverses its balance effect and marks `VOIDED`; audit remains. Pending transactions have no balance effect.
- Transfers create two rows with one `transfer_group_id` (`TRANSFER_OUT` source, `TRANSFER_IN` destination), same amount/currency/time, both `POSTED` (or both `PENDING_REVIEW` if confirmation needed); atomic in one DB transaction. Destination/source must belong to same user and be different accounts.

### 6.2 Cash Withdrawals and Cash Spending

- Recording a withdrawal = internal transfer: `TRANSFER_OUT` from bank/e-wallet account, `TRANSFER_IN` to user's `CASH` account. No `EXPENSE` row is created, so it is not counted as expense or budget spending.
- If no `CASH` account exists, client guides user to create one (or backend can create a default "Cash" account only with explicit user action).
- Later cash spending is a normal `EXPENSE` from the `CASH` account with a category. No special double-count guard is needed because the withdrawal was never an expense; a test invariant confirms withdrawal does not increase expense totals.
- If notification/email parser detects withdrawal wording ("tarik tunai", "cash withdrawal"), it extracts a draft suggesting TRANSFER to Cash; uncertain destination/source sends to Pending Review. It never auto-posts as `EXPENSE`.

### 6.3 Transaction Ingestion Pipeline

Common state machine for detected transactions:

```text
Event received
  -> parse (versioned parser)
  -> normalize fields
  -> validate required fields / ownership / date / currency
  -> extraction confidence evaluation
  -> duplicate detection
  -> if reliable & no duplicate blocker: POSTED (source NOTIFICATION/EMAIL)
     else: PENDING_REVIEW (unless rejected as non-financial)
  -> categorization job enqueued if not manual category
```

#### 6.3.1 Notification Ingestion

- Android `NotificationListenerService` receives notifications.
- Local filter checks configured allowed package list (synced from backend config) and simple financial keywords/pattern prefilter; unrelated notifications are discarded on-device and never uploaded.
- Allowed payload fields: package name, title, text, bigText, subText, postTime, notification key hash. No full notification archive.
- Offline: store minimal candidate payloads in Room outbox with unique local ID and flush via WorkManager when network available.
- Backend `NotificationParserRegistry` selects parser by package/parser version. Parser extracts amount, direction, merchant/description, account hint, reference/transaction ID, date/time.
- Source key: `package + notificationKeyHash + postTime + hash(title,text)`; dedupe hash prevents duplicate delivery from Android retries.
- If critical fields unreliable → `PENDING_REVIEW`; insufficient financial content → `REJECTED` (not transaction).
- Parser fixtures are versioned; parser changes can be rolled back via config.

#### 6.3.2 Email Ingestion

- Connect flow: Android opens backend-generated Google OAuth consent URL (Authorization Code + PKCE); callback stores `encrypted_refresh_token` and metadata in `integration_sources`; user can disconnect, revoke token, and delete stored tokens.
- No email password requested/stored.
- Server worker syncs incrementally using Gmail `historyId` and supported allowlisted sender/subject query filters. It fetches only headers and relevant message bodies for candidate transaction emails.
- Parser registry by sender/domain/template extracts fields; same validation → confidence → dedup → POSTED/PENDING_REVIEW flow.
- Non-matching emails are not parsed into transactions. Store only minimal metadata needed for dedupe/audit; full body not retained long-term.
- Gmail restricted-scope verification/security assessment is a technical spike (§14.2); design supports disabling email integration without affecting core app/manual features.

#### 6.3.3 Receipt OCR and Attachments

- Android acquires image via CameraX capture or photo picker; validates size/type, compresses to bounded resolution/quality.
- ML Kit Text Recognition v2 extracts text on-device.
- Attachment upload: request presigned URL or multipart upload endpoint; object stored privately; metadata in `receipt_attachments`.
- Backend `ReceiptParser` parses OCR text into draft fields: merchant, total amount, date, possible category hints, raw lines, per-field confidence. If OCR text is too poor for critical fields, returns empty/uncertain draft with `needs_manual_entry = true`.
- Client shows review screen prefilled from draft; user must confirm or edit before creating transaction (OCR-created transactions require review per business rule). On confirmation, create transaction with `source = RECEIPT`, attach `receipt_attachments.transaction_id`, apply categorization job.
- Receipt images can also be attached to existing manual/operational transactions; attachment failure never blocks transaction save; retry independently.
- Allowed types: JPEG/PNG/WebP/PDF? MVP supports JPEG/PNG/WebP (max e.g. 10 MB configurable); reject unsupported types with clear error.

#### 6.3.4 Historical Import

- MVP supported format: CSV (UTF-8) with configurable column mapping; additional structured formats post-MVP/optional.
- Flow: upload → validate headers/types/size → preview mapping (date, amount, direction/type, description, optional category) and selected account → commit → worker processes rows in chunks → store valid rows only in `historical_transactions`, collect invalid rows in error report → batch status `COMPLETED`/`PARTIAL`/`FAILED`.
- Pre-import notice explicitly states data is analysis-only and does not change balances.
- Duplicate rows within file/batches can be flagged using hash of row fields per batch to avoid repeated import; never write ledger.
- Categorization job can process historical rows and store category references; AI personalization may use historical data in minimized/aggregated form.

### 6.4 Extraction Confidence

- Each parser returns field values plus confidence `[0,1]` and parser version.
- Critical fields: account/account hint, amount, direction, occurred_at. Missing/ambiguous critical field immediately implies `PENDING_REVIEW` (or user review for receipts).
- Weighted aggregate: amount 35%, direction 20%, date 20%, account/source 15%, merchant/description 10% (config defaults; calibrated with fixtures).
- Auto-post enabled only for NOTIFICATION/EMAIL when all critical field confidences ≥ configured threshold (initial default `0.85`; config key `ingest.auto_post_threshold`) AND aggregate ≥ threshold AND no duplicate blocker. OCR requires user confirmation; manual is user-initiated.
- Thresholds stored in config/feature flags, validated through fixture testing, not assumed immutable.
- If auto-post later found wrong, user can edit/void; audit logged.

### 6.5 Duplicate Detection

Layered approach:

1. **Exact event idempotency:** unique `(user_id, source, source_key)` and `dedupe_hash` in `ingestion_events`; exact replay ignored/returns existing result.
2. **Candidate search:** same user, same direction/type (expense/income), same amount, same account if known, `occurred_at` within window; same-source default ±10 minutes, cross-source default ±24 hours, configurable per source/parser. If reference/transaction ID present, exact match check regardless of description.
3. **Scoring:** fields include amount exact (mandatory), account match, time proximity, direction, reference exact, normalized merchant/description similarity (normalized lowercase token Jaccard/trigram). Score `[0,1]`, weights configurable.
4. **Decision thresholds (initial defaults, config-driven):**
   - Score ≥ `0.90` or exact source reference → duplicate: do not create new posted transaction; link/reject with duplicate result. If source differs and user might need visibility, create `PENDING_REVIEW` with duplicate candidate rather than silently dropping.
   - Score `0.70–0.90` → create/keep `PENDING_REVIEW` with `duplicate_of_transaction_id` candidate displayed to user; user can mark "not a duplicate" to post.
   - Score < `0.70` → proceed normally.
5. Manual transactions can warn on likely duplicate but user confirmation overrides; duplicate audit is recorded.

### 6.6 AI Categorization and Learning

Pipeline (async and non-blocking):

1. If user explicitly selected category → use it, source `USER_CORRECTED`/`MANUAL`.
2. Apply user `category_rules` for normalized merchant key (highest confidence/hit count); source `LEARNED_RULE`.
3. Apply system merchant/keyword dictionary rules.
4. Call AI classifier with transaction description/merchant, amount, direction, category list (system + user active custom), and compact user history patterns (not raw email/notification payloads); require strict JSON: `{category_id, confidence, reason}` validated against allowed category IDs. If invalid category or failure → no category.
5. If confidence ≥ configured threshold (initial default `0.80`) → assign category with `categorization_source = AI`; else leave `uncategorized = true`, category null and flag for review.
6. User correction/confirmation creates `categorization_feedback`, updates/creates `category_rules` confidence and hit count for `merchant_key` (normalization: lowercased merchant/description tokens, strip volatile numbers/dates). User can override any category; AI/learned source is visibly labeled (NFR-023).
7. Historical transaction categorization follows same steps but writes only to historical rows.
8. User custom category create/edit/archive: archived category cannot be newly assigned but remains on existing transactions; deletion is archive/soft-delete for history integrity.

### 6.7 Budgets

- Budget definition: category, amount, period type, effective start/end.
- Calculation window using user timezone:
  - DAILY: `[date 00:00, date+1 00:00)`
  - WEEKLY: start from `start_date` or user `week_start`; 7-day interval `[weekStart, weekStart+7d)`
  - MONTHLY: calendar month `[YYYY-MM-01 00:00, next month 01 00:00)` in user timezone.
- Spent = sum `amount_minor` of `transactions` where `type = EXPENSE`, `status = POSTED`, same `user_id`, same `category_id`, `occurred_at` inside window. Historical, pending, transfers, and income excluded.
- Utilization = spent / budget amount; remaining = amount - spent (can go negative); statuses: `NORMAL`, `APPROACHING` (default ≥80%), `EXCEEDED` (≥100%) configurable.
- Alert job checks after posted transaction insertion/update and period rollover; `reminder_deliveries` unique period key prevents duplicate alerts per threshold/period.
- AI budget recommendation endpoint produces suggestions from profile/needs/income/expense patterns; suggestions are not auto-applied; user explicitly accepts to create/update budget.

### 6.8 Savings Goals

- Goal: target amount, optional target date, planned contribution amount/period.
- Confirmed contribution = sum of `savings_contributions` with `status = CONFIRMED`; progress percent = min(100%, confirmed/target * 100) (UI may show over-target).
- Contribution save/void never touches `transactions`/`accounts`. If user wants actual fund movement, they separately record a transfer between accounts.
- When progress reaches/exceeds target, optional completion notification; goal can be marked `COMPLETED` by user/system.
- Dashboard shows progress per goal; no effect on total balance.

### 6.9 Dashboard and Reporting

All operational endpoints use `status = POSTED` transactions only:

- **Total current balance:** sum of active accounts' canonical/cached balances (reconciled).
- **Period income/expense:** sum posted INCOME / EXPENSE within selected period in user timezone.
- **Account balances:** per-account balances.
- **Expense by category:** group posted EXPENSE by `category_id`; include `uncategorized` bucket; include custom categories.
- **Cash flow:** income, expenses, net cash flow (`income - expenses`), transfers excluded; time buckets by day/week/month.
- **Budget progress:** §6.7.
- **Savings goal progress:** §6.8.
- **Historical data:** separate endpoint/section or explicit `include_historical` flag returning separately labeled data; never merged into operational totals. UI labels historical vs operational (FR-061).
- **Transaction history:** paginated cursor by `occurred_at, id`; filters date/account/type/category/status/source.
- Performance: indexes listed in §5.2; aggregation queries limited by date range; cache short-lived dashboard summaries in Redis keyed by user/period and invalidate on posted transaction mutations. For large histories, query optimization/pagination; NFR-012 validated with seed data.

### 6.10 AI Insights, Budget Recommendations, and Unusual Spending

- Jobs triggered on schedule (e.g., after first posted transaction of day/period, manual refresh, and periodic background job) and rate-limited per user.
- Inputs to AI are minimized: aggregated totals, category/merchant summaries, budget status, savings progress, selected profile preferences; no raw full email/notification bodies, tokens, or attachment images.
- Strict JSON output validated and stored in `ai_insights` with provider/model/timestamp/expiry; client displays as informational, not guaranteed financial outcomes (FR-066).
- Fallbacks when AI unavailable: skip insight generation or use deterministic rule-based summary (e.g., top category, budget threshold, uncategorized count) without corrupting data (NFR-016).
- Cost controls: per-user daily limit, caching/dedupe identical input hash, batching, timeout/circuit breaker, configurable model/provider.

### 6.11 Reminders and Notifications

- User preferences in `reminder_preferences` (enabled, time, timezone).
- **Evening uncategorized reminder:** Android WorkManager periodic/daily local notification scheduled at user-configured local time (default 20:00); checks locally cached/synced count of posted uncategorized transactions for that day; if >0 and enabled, shows notification; tapping opens review/filter screen.
- **Budget alerts, savings progress, new detected transactions:** server evaluates after relevant mutation; creates `reminder_deliveries` dedupe key; sends via FCM to registered devices. If push unavailable, app displays in-app notification center; local scheduling handles reminder type where possible.
- Respect Android 13+ notification permission; if denied, silently degrade to in-app notice and explain in settings.
- Quiet hours/disabled types are respected; user can disable each reminder type (FR-081, NFR-025).

---

## 7. API Design

### 7.1 Conventions

- Base path: `/v1`; JSON; UTF-8.
- Auth: `Authorization: Bearer <access_jwt>`; short-lived access token (~15 min) + rotating refresh token stored securely.
- Mutation idempotency: `Idempotency-Key` header for POST/PATCH financial mutations; server stores key/user/result for a retention window (e.g., 24h) and returns same result for replay.
- Money fields: integer `amount_minor` + `currency`; never floats.
- Timestamps: ISO-8601 UTC; date fields ISO `YYYY-MM-DD`; timezone in user preferences.
- Pagination: cursor (`cursor`, `limit`); response `{data, page: {next_cursor}}`.
- Errors: `{error: {code, message, details?}}` with stable codes (e.g., `TRANSACTION_BEFORE_INITIAL_BALANCE`, `DUPLICATE_CANDIDATE`, `VALIDATION_ERROR`, `NOT_FOUND`, `CONFLICT`, `RATE_LIMITED`).
- Ownership: every resource query includes `user_id` from authenticated principal; cross-user access returns 404/403 without leaking existence.
- OpenAPI 3.1 spec generated and contract-tested.

### 7.2 Representative Endpoints

#### Auth, Profile, Onboarding
| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/auth/register` | Register account. |
| POST | `/v1/auth/login` | Authenticate; issue access/refresh tokens. |
| POST | `/v1/auth/refresh` | Rotate refresh token. |
| POST | `/v1/auth/logout` | Revoke refresh token. |
| GET/PATCH | `/v1/users/me` | Read/update profile and onboarding personalization. |
| GET/PATCH | `/v1/users/me/preferences` | Read/update timezone, currency, week start, preferences. |

#### Accounts & Categories
| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/v1/accounts` | List/create accounts (initial balance/date). |
| GET/PATCH/DELETE | `/v1/accounts/:id` | Read/update/archive account. |
| GET/POST | `/v1/categories` | List/create categories (system + custom). |
| PATCH/DELETE | `/v1/categories/:id` | Edit/archive custom category (system categories not editable). |

#### Transactions, Transfers, Pending Review
| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/v1/transactions` | List/filter or create manual income/expense. |
| GET/PATCH/DELETE | `/v1/transactions/:id` | Read/edit/void or delete per rules. |
| POST | `/v1/transactions/:id/confirm` | Confirm Pending Review transaction (may include corrections). |
| POST | `/v1/transactions/:id/dismiss` | Dismiss Pending Review transaction. |
| POST | `/v1/transfers` | Create atomic internal transfer pair (including cash withdrawal to Cash). |
| POST | `/v1/transactions/:id/category` | Change transaction category (feedback recorded). |

#### Receipts & Attachments
| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/attachments` | Upload receipt/bill image (multipart) -> attachment metadata. |
| GET | `/v1/attachments/:id` | Get attachment metadata/signed URL. |
| DELETE | `/v1/attachments/:id` | Remove attachment per retention rules. |
| POST | `/v1/receipts/extract` | Parse OCR text into draft fields + confidences. |
| POST | `/v1/transactions/:id/attachments` | Link attachment to transaction. |

#### Automatic Ingestion & Integrations
| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/ingestions/notification` | Submit filtered notification candidate payload. |
| POST | `/v1/notifications/rules` or GET `/v1/integrations/notification-sources` | Fetch allowed package/parser config (authenticated). |
| POST | `/v1/integrations/gmail/connect` | Start OAuth flow / return consent URL. |
| GET | `/v1/integrations/gmail/callback` | OAuth callback (server-side exchange), configure redirect per deployment. |
| GET | `/v1/integrations` | List connected sources/status. |
| POST | `/v1/integrations/gmail/sync` | Trigger incremental sync. |
| DELETE | `/v1/integrations/gmail` | Disconnect, revoke token/delete stored tokens. |

#### Historical Import
| Method | Path | Purpose |
|---|---|---|
| POST | `/v1/imports` | Upload CSV and selected account; returns batch/preview. |
| GET | `/v1/imports/:id` | Batch status, counts, error report. |
| POST | `/v1/imports/:id/commit` | Confirm mapping and commit async import. |

#### Budgets & Savings
| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/v1/budgets` | List/create budget (category, amount, period). |
| PATCH/DELETE | `/v1/budgets/:id` | Update/archive budget. |
| GET | `/v1/budgets/status` | Utilization/status for current/selected period. |
| GET/POST | `/v1/savings-goals` | List/create savings goals. |
| PATCH/DELETE | `/v1/savings-goals/:id` | Update/archive goal. |
| GET/POST | `/v1/savings-goals/:id/contributions` | List/record confirmed contributions. |
| POST | `/v1/savings-goals/:id/contributions/:cid/void` | Void contribution. |

#### Dashboard, AI, Reminders, Sync
| Method | Path | Purpose |
|---|---|---|
| GET | `/v1/dashboard/summary` | Total balance, period income/expense, net cash flow, counts. |
| GET | `/v1/dashboard/categories` | Expense distribution by category (operational). |
| GET | `/v1/dashboard/cashflow` | Time-bucketed cash flow. |
| GET | `/v1/dashboard/budgets` | Budget progress summary. |
| GET | `/v1/dashboard/savings` | Savings goal progress summary. |
| GET | `/v1/historical-transactions` | Paginated historical data (separate from operational). |
| GET | `/v1/insights` | List/generate/cached insights. |
| POST | `/v1/insights/refresh` | Request refresh (rate-limited). |
| POST | `/v1/budget-recommendations` | Generate AI budget suggestions (not auto-applied). |
| GET/PATCH | `/v1/reminders/preferences` | Read/update reminder types, time, enabled flag. |
| POST | `/v1/devices` | Register/update FCM device token. |
| GET | `/v1/sync/pull?cursor=` | Pull changed entities for offline reconciliation. |
| POST | `/v1/sync/push` | Push queued offline mutations with idempotency keys. |

### 7.3 Key Payload Examples

**Create transaction request:**
```json
{
  "account_id": "018f...uuid",
  "type": "EXPENSE",
  "amount_minor": 25000,
  "currency": "IDR",
  "occurred_at": "2026-12-17T11:20:00Z",
  "category_id": "018f...cat",
  "description": "Makan siang",
  "notes": "Nasi padang",
  "attachment_ids": ["018f...att"],
  "client_mutation_id": "018f...mut"
}
```
Response includes `status`, `categorization_source`, `uncategorized`, updated account balance summary.

**Notification ingestion request:**
```json
{
  "package_name": "com.example.bank",
  "notification_key_hash": "sha256:...",
  "title": "Transaksi Berhasil",
  "text": "Pembayaran Rp25.000 di WARUNG PADANG berhasil",
  "big_text": null,
  "post_time": "2026-12-17T11:20:05Z"
}
```
Response: `{ "event_id": "...", "status": "POSTED" | "PENDING_REVIEW" | "REJECTED" | "DUPLICATE", "transaction": {...}? }`.

**Receipt extraction request:**
```json
{
  "ocr_text": "WARUNG PADANG\n17/12/2026\nNasi Padang 25.000\nTOTAL 25.000",
  "attachment_id": "018f...att"
}
```
Response: `{ "merchant": "WARUNG PADANG", "amount_minor": 25000, "occurred_at": "2026-12-17", "confidence": {"amount": 0.93, "date": 0.88, "merchant": 0.95}, "needs_review": true }`.

**Transition/error rule:** client shows review UI for any `PENDING_REVIEW` or OCR draft; auto-posted transaction returns notification with link to detail and undo/edit option.

---

## 8. Android Application Design

### 8.1 Layers and Packages

- `ui/`: Compose screens, navigation, ViewModels (onboarding, accounts, transaction list/detail/form, receipt camera/review, budgets, savings, dashboard, review inbox, settings/permissions).
- `domain/`: use cases (CreateTransaction, CreateTransfer, DetectDuplicateLocally?, ManageBudget, ConfirmPending, CategorizeTransaction, ScheduleReminder, etc.).
- `data/local/`: Room entities/DAOs matching server read models + `OutboxEntity`, `LocalAttachmentDraft`, `PendingNotificationEvent`.
- `data/remote/`: Retrofit/OkHttp API services, DTOs, token interceptor/authenticator.
- `integration/notification/`: `HabungNotificationListenerService`, package filter, payload mapper.
- `integration/ocr/`: CameraX capture/photo picker, ML Kit text recognizer, image compression.
- `work/`: WorkManager workers — OutboxSyncWorker, NotificationFlushWorker, AttachmentUploadWorker, SyncPullWorker, ReminderWorker, EmailSyncTriggerWorker (optional).
- `di/`: Hilt modules.

### 8.2 Offline and Sync Design

- Room stores accounts, categories, transactions (including pending), budgets, savings (read cache), preferences, allowed notification sources/parser config.
- Mutations while offline: create local record with `client_mutation_id` and outbox entry; UI marks `syncing`; server response replaces optimistic record; conflicts show prompt.
- Financial mutations are idempotent via `client_mutation_id` / `Idempotency-Key`; exponential backoff with jitter; dead-letter status visible to user ("failed to sync") with manual retry.
- Pull sync uses cursor/updated_at; soft-deleted/voided entities propagate. Server is authoritative for balance; local balance is display cache reconciled after sync.
- Server conflict policy: optimistic concurrency `version`; on mismatch return `CONFLICT` with latest record; user chooses or client re-applies edit with explicit confirmation.
- Local cache cleared on logout; tokens in Keystore-backed storage; sensitive local DB encrypted where supported (SQLCipher optional post-MVP if performance viable; at minimum no plaintext secrets).

### 8.3 Notification Listener and Permissions UX

- Explain rationale screens before requesting Notification Access, Camera, Notifications (Android 13+), Internet.
- Deep-link to system Notification Access settings if needed; show current authorization state and allow disconnect/reset.
- Listener filters by allowed packages synced from server config; if package list updates, app refreshes local filter.
- Never upload unrelated notifications; immediate local discard. Only candidate payloads queued/sent.
- Battery/background: WorkManager constraints (network connected), foreground service not required for MVP; document OS-specific battery optimization caveats.

### 8.4 Receipt Flow (UI)

1. Permission explanation (camera/photos).
2. Capture/select → compress → ML Kit OCR on-device.
3. Upload attachment (can proceed while user reviews; failure retry).
4. Call `/receipts/extract`; show review form with extracted fields, confidence hints, attachment preview.
5. User confirms/edits; save creates transaction (source RECEIPT), links attachment; if extraction uncertain, fields highlighted and user must fill critical fields.
6. Option to attach receipt to existing transaction from transaction detail.

### 8.5 Reminder Scheduling

- ReminderWorker calculates local time from user preference/timezone; schedules daily work; checks uncategorized count for today (locally cached/synced) and posts local notification channel if enabled and count > 0.
- Notification channels: Transaction alerts, Budget alerts, Reminders (evening uncategorized), Savings progress; user can disable channels/preferences in app and OS settings.
- FCM message handling for server-triggered events; fallback in-app inbox (`notifications` screen) when push permission denied.

---

## 9. Security and Privacy Design

- **Authentication:** Argon2id password hashing; JWT access (~15 min) + opaque/rotating refresh tokens stored hashed server-side; logout revokes; rate limiting on auth endpoints; account lockout/backoff.
- **Transport:** HTTPS/TLS only (TLS 1.2+); certificate pinning optional/considered for production.
- **Token storage:** Gmail refresh/access tokens encrypted at rest with server-side KMS/envelope encryption; never returned to client; disconnect revokes and deletes.
- **Local secrets:** Android Keystore/EncryptedSharedPreferences for auth refresh token/local secrets.
- **Authorization:** every query scoped by authenticated user; IDOR tests; no cross-user references allowed in account/category/transaction/attachment.
- **Attachments:** private bucket; no public URLs; short-lived signed URLs; MIME/size validation; malware/exif sanitization where applicable; access only owner; deletion removes object per retention policy.
- **Notification/email privacy:** local allowlist filtering; minimal payload upload; do not retain full email bodies or unrelated notifications; redact logs; configurable short retention for `raw_payload_encrypted`.
- **AI privacy:** send minimal aggregated/necessary data; never send auth tokens, full email bodies, or receipt images unless explicitly required for future OCR upgrade (not MVP); provider opt-out/no-training configuration requested where available; document provider data handling.
- **Permissions:** request only needed (notification access, camera/photo, notifications, internet); rationale screens (NFR-006); allow revoking/disconnecting sources (NFR-007/008/025).
- **Audit/logging:** transaction mutation audit; structured logs without sensitive amounts/descriptions at info level or with hashing; request IDs; error tracking scrubbed.
- **Data deletion:** account deletion cascades/anonymizes user data subject to backup/legal retention; delete object storage attachments; document policy.

---

## 10. Reliability, Idempotency, and Error Handling

- Ledger mutations use PostgreSQL transactions + row locks; transfer pairs atomic; unique constraints enforce idempotency.
- Queue jobs are idempotent: event dedupe unique keys; job retries with exponential backoff and max attempts; failed jobs moved to dead-letter with observable status.
- AI/OCR/email external failures never roll back posted financial data; failures degrade to manual entry/pending state (NFR-016/017).
- Parsers/configuration versioned; parser version recorded in `ingestion_events` and extraction metadata for debugging and rollback.
- Validation errors returned with stable codes and user-friendly messages (NFR-019).
- Background job concurrency: per-account or per-user lock where needed to prevent race conditions on balance updates/dedup; use DB locks as source of truth.
- Duplicate/already-processed events return idempotent results; client retries safe.
- Reminder delivery dedupe via unique period keys; no duplicate alert spam.
- Nightly reconciliation: recompute all active account balances from ledger, compare with cached balances, alert/fix drift; verify no historical row affects operational queries.

---

## 11. Non-Functional and Performance Design

- **Responsiveness:** Android Compose UI uses coroutines/Flow; heavy operations (OCR after image capture, import, sync) run off main thread with progress indicators; API list endpoints paginated.
- **Query performance:** composite indexes in §5.2; dashboard date windows bounded/cached in Redis with invalidation on posted transaction changes; budgets/dashboards aggregate using covering indexes; consider materialized daily summaries later if volume grows.
- **Scale assumptions:** personal finance data per user up to tens of thousands of transactions; design supports pagination, background import, and chunked aggregation; validate NFR-011/012 with seeded load tests.
- **Reliability:** database backups/PITR strategy, object storage versioning/backup, queue monitoring, health checks.
- **Availability degradation:** manual core features work when AI/email/OCR backend unavailable; local outbox continues; sync upon recovery.
- **Accessibility/usability:** clear pending vs posted badges, semantic labels, content descriptions, meaningful error feedback, empty states (NFR-018–020).
- **Observability:** metrics for ingestion success/reject rate, parser errors, duplicate rate, job latency/backlog, AI failure/latency/cost, sync lag, balance reconciliation mismatches; alerts on anomalies.

---

## 12. Testing Strategy

### 12.1 Backend Unit Tests
- Ledger/balance invariants: initial + income - expense + transfer in - transfer out; pending/historical/voided excluded; pre-initial-date rejection.
- Transfer atomicity and pair integrity; cash withdrawal not counted as expense; cash spending counted once.
- Budget window calculations for daily/weekly/monthly across timezone boundaries/week start; only posted expenses counted.
- Savings goal progress; contributions never touch balances.
- Duplicate detection thresholds/scoring/time windows; idempotent replay handling.
- Extraction confidence rules; parser registry fixtures per supported notification/email source and OCR text sample.
- Categorization precedence (manual -> learned rule -> dictionary -> AI), confidence threshold, uncategorized fallback, feedback rule update/override.
- Historical import row parsing/validation/error report; no ledger writes.
- Auth/authorization checks and ownership isolation.

### 12.2 Backend Integration/Contract Tests
- Testcontainers PostgreSQL + Redis + MinIO: end-to-end API flows (register → account → manual tx → transfer → cash withdrawal → dashboard).
- OpenAPI contract validation against Android DTOs/mock client.
- Queue job tests: notification ingestion state machine, email sync mocks (Gmail API stub), OCR extraction endpoint, AI provider stub with malformed/timeout responses, reminder dispatch dedupe.
- Migration tests and seed data.
- Property-based tests for balance/reconciliation invariants and dedupe false-positive/negative fixture sets.

### 12.3 Android Tests
- JVM unit tests: ViewModels/use cases, format/money handling, outbox retry/conflict logic, package filter, reminder time calculation, OCR draft mapping.
- Room test/DAO tests; WorkManager test harness.
- Compose UI tests: onboarding, account/initial balance, transaction form validation, review inbox confirm/dismiss/correct, budget creation/status, savings goal, receipt review, reminder settings, dashboard separation of historical vs operational.
- Instrumented/E2E: notification listener service payload mapping (mock events), permission flows, offline create/retry, camera/OCR mocked flow, attachment upload failure/retry.
- Manual QA matrix on supported Android OS versions/devices (min SDK determined in §14.2).

### 12.4 Acceptance Traceability
- Each SRS acceptance criterion (AC-01–AC-23) mapped to automated or manual test cases in test plan; CI gates unit + integration + contract; E2E smoke on release candidate.
- Security tests: authorization/IDOR, token storage, attachment access, log redaction, permission denial flows.
- Performance smoke: dashboard query latency with seeded 10k+ transactions per user; parser/import throughput.

---

## 13. Deployment and Operations

- **Environments:** local (Docker Compose: Postgres, Redis, MinIO, backend), staging, production.
- **Config/feature flags:** parser versions, allowed notification packages, confidence/duplicate thresholds, AI provider/limits, attachment limits, reminder defaults. Changes auditable and versioned.
- **CI/CD:** lint/typecheck, unit/integration/contract tests, Android build + unit tests, migration check, container build; staged rollout for backend; Android release signing/Play Store internal testing track.
- **Database:** Prisma migrations reviewed/backed up; expand-contract migration approach; no destructive migrations without backups.
- **Monitoring:** health endpoints, structured logs, metrics dashboards, alerting for ingestion failures/queue backlog/balance drift/AI cost spikes.
- **Backups/recovery:** PostgreSQL automated backups/PITR, object storage backup, restore drills; documented RPO/RTO targets to be agreed with team.
- **Runbooks:** Gmail token revocation/disconnect, parser rollback, AI provider outage fallback, queue dead-letter reprocessing, account balance reconciliation fix.

---

## 14. Implementation Roadmap and Technical Spikes

### 14.1 Phased Roadmap

| Phase | Deliverables | Exit Criteria |
|---|---|---|
| Phase 0 — Foundation | Repo setup (backend + Android), CI, auth/users/profile/preferences, DB migrations, OpenAPI skeleton, error/idempotency conventions. | Register/login/refresh works; migrations/CI green. |
| Phase 1 — Core Ledger | Accounts + initial balance, categories (system + custom), manual income/expense, internal transfers, cash withdrawal, Pending Review confirm/dismiss/void, audit log, balance reconciliation, basic budget CRUD + status. | Balance/transfer/cash invariants tested; core APIs + Android screens usable offline/online. |
| Phase 2 — Import, Receipt, Savings | Historical CSV import with preview/error report, separate historical tables/read API; attachment upload, ML Kit OCR + `/receipts/extract`, receipt review flow; savings goals/contributions + dashboard progress. | Import does not change balances; OCR draft review works with failure fallback; savings tracked without ledger effect. |
| Phase 3 — Notification Ingestion | NotificationListenerService, allowed package config, local filter/outbox, server parsers + extraction confidence + duplicate detection + auto-post/Pending Review. | Fixture tests for supported packages; duplicate/pending flows validated; fallback manual intact. |
| Phase 4 — Email Ingestion | Gmail OAuth connect/callback/disconnect, encrypted token storage, incremental sync worker, email parsers, integration into ingestion/dedup/categorization. | Gmail sandbox/dev account end-to-end; disconnect revokes/deletes tokens; non-financial emails ignored. |
| Phase 5 — AI, Categorization, Reminders, Dashboard | Categorization pipeline + learned rules/custom categories/feedback; dashboards/cash flow/category/budget/savings endpoints + UI; AI insights + budget recommendations with fallback/limits; notification/reminder preferences, evening reminder worker, FCM device registration, budget alerts. | Acceptance criteria AC-01–AC-23 covered by tests; AI outage degradation verified; reminder dedupe/preferences tested. |
| Phase 6 — Hardening/Release | Security review, performance/load tests, QA matrix, Play Store compliance/privacy docs, monitoring/runbooks, staged rollout. | No P0/P1 defects; performance/security checks pass; release checklist done. |

### 14.2 Technical Spikes (Validate Before Committing Provider Coverage)

| Spike | Scope | Validation / Exit Criteria |
|---|---|---|
| Android minimum SDK & device matrix | Confirm minSdk (initial proposal API 26+), NotificationListener, WorkManager, and background behavior across target OEMs. | Supported SDK/device matrix documented; background/reminder behavior verified. |
| Notification source formats | Collect representative notification samples for target Indonesian banks/e-wallets. | Supported package list, parser rules, and fixtures finalized. |
| Gmail OAuth scopes/verification | Confirm `gmail.readonly` restricted scope usage, Google verification/security assessment requirements, and quota limits. | OAuth flow tested in dev/sandbox; feasibility and fallback plan documented. |
| Receipt OCR accuracy | Test ML Kit Text Recognition v2 on Indonesian receipt/bill samples (thermal, blur, lighting). | Image limits/preprocessing, OCR adapter, and confidence mapping finalized. |
| AI provider selection/cost/limits | Evaluate providers, data processing terms, JSON output reliability, token costs, and rate limits. | Provider abstraction, fallback, and cost limits agreed. |
| Attachment storage/retention | Validate object storage, signed URL access, size/compression targets, and retention/deletion policy. | Storage and retention design approved and testable. |
| Reminder delivery | Validate local WorkManager reliability on Doze/OEM devices and FCM setup. | Reminder scheduling, fallback, and missed-reminder behavior verified. |
| Threshold calibration | Calibrate auto-post/categorization/duplicate thresholds using fixture datasets and dry-run/backtests. | Calibrated config values and acceptance test fixtures approved before broad auto-post rollout. |

---

## 15. Assumptions and Open Decisions

- The SRS FR IDs are preserved from the original baseline and extended with FR-067–FR-081; this TDD references the aligned PRD/SRS.
- MVP email integration targets Gmail via OAuth 2.0; other email providers are post-MVP/optional and require separate integration design.
- MVP historical import supports CSV first; additional formats are optional/post-MVP.
- Receipt OCR uses on-device ML Kit text extraction in MVP; server-side parser handles field extraction; replacing OCR engine or adding cloud OCR is an internal adapter change.
- Default thresholds/time windows/alert percentages in this document are initial configurable values pending calibration (§14.2); they are not hard-coded user promises.
- Exact supported bank/e-wallet packages, email sender/template coverage, AI provider, and min Android SDK remain technical spike outcomes; MVP architecture keeps manual entry and core finance management fully usable regardless of integration coverage.
- Investment monitoring, voice note input, customizable interface, conversational chatbot, and advanced analytics remain post-MVP as defined in PRD §5.3/§5.4 and SRS §10.
