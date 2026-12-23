# Habung — Halo Bung, Ayo Nabung
ping
[![CI](https://github.com/brianzakariyahusein/habung-app/actions/workflows/ci.yml/badge.svg)](https://github.com/brianzakariyahusein/habung-app/actions/workflows/ci.yml)

An AI-powered personal finance Android app: track transactions (manual, notifications, email, receipt OCR, chat/voice), manage multiple accounts, budgets, savings goals, subscriptions, and investments, with AI that **must not provide investment advice**.

Full product and technical documentation lives in [`docs/`](docs/):

- [`docs/1. PRODUCT_REQUIREMENT_DOCUMENT.md`](docs/1.%20PRODUCT_REQUIREMENT_DOCUMENT.md) — PRD
- [`docs/2. SOFTWARE_REQUIREMENTS_SPECIFICATION.md`](docs/2.%20SOFTWARE_REQUIREMENTS_SPECIFICATION.md) — SRS
- [`docs/3. TECHNICAL_DESIGN_DOCUMENT.md`](docs/3.%20TECHNICAL_DESIGN_DOCUMENT.md) — TDD (architecture, data schema, domain logic, API, roadmap)

> **Repo status:** **setup / skeleton stage (Phase 0)**. Folder structure, dependencies, build config, and basic wiring are ready. UI, logic, API, and integrations are still **placeholders/examples** (marked `TODO(...)`) waiting to be implemented per the TDD.

---

## CI/CD (GitHub Actions)

Workflow: [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

It runs automatically on every **pull request**, on pushes to `main`, and on manual dispatch (`workflow_dispatch`). Runs for the same PR are cancelled when new commits are pushed.

| Job | Checks |
|---|---|
| **Backend** | `npm ci`, `prisma generate`, `lint`, unit tests (Vitest), e2e smoke test, `nest build` |
| **Android** | JDK 21 + Android SDK 36, `./gradlew :app:assembleDebug :app:testDebugUnitTest`, uploads `habung-debug-apk` artifact (7 days) |

Recommended GitHub setup for `main`:
1. Go to **Settings → Branches → Add branch protection rule** (or **Rulesets**).
2. Require a pull request before merging and require status checks **Backend (lint, test, build)** and **Android (build, unit tests)**.

CD (deployment/publishing) is not configured yet because no deployment target is defined; add a separate workflow once the target (VPS/Docker registry/Play Store) is decided.

---

## Architecture & Stack

| Layer | Technology | Location |
|---|---|---|
| Android app | Kotlin, Jetpack Compose, Material 3, MVVM + Hilt, Coroutines/Flow | `android/` |
| Android local | Room (cache + outbox), DataStore, WorkManager | `android/app/src/main/java/id/habung/app/data/local/` |
| Android integrations | NotificationListenerService, CameraX + ML Kit Text Recognition v2, SpeechRecognizer, Retrofit/OkHttp | `android/.../integration/`, `data/remote/` |
| Backend API | Node.js 22, NestJS 12, TypeScript, REST/JSON `/v1`, OpenAPI (`/docs`) | `backend/` |
| Database | PostgreSQL 16 + Prisma 6 | `backend/prisma/` |
| Queue / cache | Redis 7 + BullMQ | `backend/src/queue/` |
| Object storage | S3-compatible (local MinIO) | `backend/src/storage/` |
| Local infra | Docker Compose (Postgres, Redis, MinIO) | `infra/docker-compose.yml` |

The backend module map follows TDD §4 (M1–M17): auth/users, accounts, categories, transactions, transfers, ingestion, receipts, imports, budgets, savings, subscriptions, investments, chat, dashboard, insights, reminders, integrations, sync.

---

## Repository Structure

```text
habung-app/
├── android/                       # Android project (Gradle, Kotlin, Compose)
│   ├── app/src/main/java/id/habung/app/
│   │   ├── MainActivity.kt
│   │   ├── HabungApplication.kt
│   │   ├── ui/                    # theme, navigation, shell, beranda, aktivitas,
│   │   │                          # kelola, profile, chat, transaction, components
│   │   ├── domain/                # models & use cases (placeholder)
│   │   ├── data/
│   │   │   ├── local/             # Room (OutboxEntity, HabungDatabase), DataStore keys
│   │   │   └── remote/            # Retrofit HabungApiService + DTOs
│   │   ├── di/                    # Hilt modules (NetworkModule, DatabaseModule)
│   │   ├── integration/
│   │   │   ├── ocr/               # ReceiptOcrExtractor (contract)
│   │   │   └── speech/            # VoiceInputContract (contract)
│   │   ├── harness/               # Notification & email extraction harness (from testing/harness-extract)
│   │   │   ├── HarnessActivity.kt # manual test UI / share email / Gmail OAuth
│   │   │   ├── NotificationListener.kt # HabungNotificationListener + CaptureLog
│   │   │   ├── GmailSync.kt       # on-device Gmail API read-only
│   │   │   └── Extract.kt         # Kotlin port of extraction/ingest parser
│   │   └── work/                  # OutboxSyncWorker (stub)
│   ├── gradle/libs.versions.toml  # Version catalog dependencies
│   └── build.gradle.kts, settings.gradle.kts, gradlew
├── backend/                       # NestJS API
│   ├── prisma/schema.prisma       # Placeholder schema (example: User, Account)
│   ├── src/
│   │   ├── main.ts                # /v1 prefix, ValidationPipe, exception filter, Swagger /docs
│   │   ├── app.module.ts
│   │   ├── config/configuration.ts
│   │   ├── common/filters/        # Error envelope { error: { code, message, details? } }
│   │   ├── prisma/                # PrismaModule + PrismaService
│   │   ├── queue/                 # BullMQ queue registration
│   │   ├── storage/               # S3/MinIO client + StorageService
│   │   ├── health/                # GET /v1/health
│   │   └── modules/<name>/        # 19 feature modules (placeholder module/controller/service)
│   │       └── ingestion/parsers/ # extract.ts, ingest.ts + ingest.spec.ts (16 tests, from testing/harness-extract)
│   ├── test/                      # health endpoint e2e test
│   └── .env.example
├── infra/docker-compose.yml       # PostgreSQL 16, Redis 7, MinIO + bucket init
├── docs/                          # PRD, SRS, TDD
├── .env.example                   # Environment for Docker Compose
└── README.md
```

---

## Prerequisites

- **Node.js 22+** and npm (backend)
- **Docker Desktop** (for local PostgreSQL, Redis, MinIO)
- **JDK 17+** (JDK 17/21 recommended)
- **Android SDK** with Platform **Android 36 (API 36)** and Build Tools 36; `ANDROID_HOME`/`ANDROID_SDK_ROOT` set (or open via Android Studio)
- **Android Studio** (recommended for emulator/device)

---

## 1. Set Up Local Infra (Docker)

Make sure Docker Desktop is running.

```bash
# optional: copy compose env (defaults already match backend/.env.example)
cp .env.example .env

# start PostgreSQL 16, Redis 7, MinIO + bucket init
docker compose -f infra/docker-compose.yml up -d

# check status
docker compose -f infra/docker-compose.yml ps
```

Available services:

| Service | Local address | Credentials (development) |
|---|---|---|
| PostgreSQL 16 | `localhost:5432` | db `habung`, user `habung`, pass `habung` |
| Redis 7 | `localhost:6379` | — |
| MinIO API (S3) | `http://localhost:9000` | `habung` / `habungsecret` |
| MinIO Console | `http://localhost:9001` | `habung` / `habungsecret` |

Default private bucket: `habung-local`.

Stop infra: `docker compose -f infra/docker-compose.yml down` (add `-v` to also delete local data).

---

## 2. Set Up & Run the Backend

```bash
cd backend

# 1) environment configuration
cp .env.example .env
#    adjust as needed (DATABASE_URL, JWT secret, S3, etc.)

# 2) install dependencies
npm install

# 3) generate Prisma Client (schema is still a placeholder)
npm run prisma:generate

# 4) create initial migration + example tables (requires Docker infra running)
npx prisma migrate dev --name init

# 5) run in development mode (watch)
npm run start:dev
```

Verify:

- Health: `http://localhost:3000/v1/health`
- Swagger UI / OpenAPI: `http://localhost:3000/docs`

### Important backend scripts

| Command | Purpose |
|---|---|
| `npm run start:dev` | Run NestJS in watch mode |
| `npm run build` | Compile TypeScript to `dist/` |
| `npm run start:prod` | Run the build output (`node dist/main`) |
| `npm run lint` | Lint with oxlint |
| `npm run format` | Format with Prettier |
| `npm test` | Unit tests (Vitest) |
| `npm run test:e2e` | E2E smoke test (`GET /v1/health`, no DB) |
| `npm run prisma:generate` | Generate Prisma Client |
| `npm run prisma:migrate` | `prisma migrate dev` |
| `npm run prisma:studio` | Open Prisma Studio |

### Backend notes

- All routes use the **`/v1`** prefix and the error envelope `{ "error": { "code", "message", "details?" } }` (TDD §7.1).
- Each module in `src/modules/<name>/` currently has one **placeholder** route `GET /v1/<resource>` returning `{ module, status: "placeholder", todo }`. Replace it with the real endpoints per TDD §7.2.
- `prisma/schema.prisma` intentionally contains only minimal examples (`User`, `Account`) so the first migration works. Complete the other models per TDD §5.2 (transactions, historical_transactions, budgets, savings, subscriptions, investment_*, chat_messages, etc.).
- Centralized config lives in `src/config/configuration.ts`; ingestion/categorization thresholds are set in `.env`.
- BullMQ queues are registered (`ingestion`, `categorization`, `insights`, `reminders`, `imports`, `email-sync`) but have no processors yet.
- External integrations (AI provider, Gmail OAuth, FCM) are empty in `.env.example`; fill them in when working on the related module.

---

## 3. Set Up & Run Android

Easiest path: open the **`android/`** folder in Android Studio, wait for Gradle sync, then Run on an emulator/device.

Or from the terminal:

```bash
cd android

# build debug APK (also verifies Kotlin/Compose compilation)
./gradlew :app:assembleDebug
# on Windows CMD/PowerShell: .\gradlew.bat :app:assembleDebug

# run JVM unit tests
./gradlew :app:testDebugUnitTest
```

APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

Install to a connected emulator/device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### API base URL configuration

Configured via `BuildConfig.API_BASE_URL` in `android/app/build.gradle.kts`:

- **Debug (emulator):** `http://10.0.2.2:3000/v1/` (10.0.2.2 = host machine as seen from the emulator). Cleartext HTTP is allowed only in debug builds via `app/src/debug/AndroidManifest.xml`.
- **Release:** placeholder `https://api.habung.id/v1/` — replace with the production domain.
- For a physical device, replace `10.0.2.2` with your computer's LAN IP (and make sure the backend listens on `0.0.0.0` if needed).

### Already included in Android

- Kotlin + Jetpack Compose (BOM) + Material 3, Navigation Compose
- Hilt (DI) + KSP, `@HiltAndroidApp` / `@AndroidEntryPoint` integration
- Room (example `OutboxEntity` + `HabungDatabase` + `OutboxDao`) and DataStore preference keys
- WorkManager (stub `OutboxSyncWorker`)
- Retrofit + OkHttp + Gson converter + logging interceptor (`NetworkModule`, `HabungApiService`)
- ML Kit Text Recognition v2, CameraX core/camera2/lifecycle/view (dependencies ready; implementation in `integration/ocr`)
- Manifest permissions: internet, network state, notifications, camera, microphone
- `play-services-auth` 22.0.0 for Gmail OAuth in the harness
- Notification & email extraction harness in package `id.habung.app.harness` (see below)
- 4-tab bottom navigation shell (Beranda, Aktivitas, Kelola, Profile) + placeholder screens; **no** central action button (+) → Pemasukan/Transfer/Pengeluaran → AI Chat yet
- `minSdk 26`, `targetSdk/compileSdk 36`, Java 17

> AGP 9 note: the project uses **built-in Kotlin** from Android Gradle Plugin 9.5.3, so the `org.jetbrains.kotlin.android` plugin is not applied; the Compose compiler plugin remains `org.jetbrains.kotlin.plugin.compose`. KSP `2.2.10-2.0.2` still registers generated sources via `kotlin.sourceSets`, so `android.disallowKotlinSourceSets=false` in `gradle.properties` is required until KSP is upgraded.

### Notification & Email Extraction Harness (merged from `testing/harness-extract`)

Code from the teammate branch (`testing/harness-extract`) has been integrated into the new structure:

- **Android** (`android/app/src/main/java/id/habung/app/harness/`, package `id.habung.app.harness`):
  - `Extract.kt` — parser & decision layer (`POSTED` / `PENDING_REVIEW` / `REJECTED`), Kotlin port of the TypeScript parser.
  - `NotificationListener.kt` — `HabungNotificationListener` (NotificationListenerService) + `CaptureLog`.
  - `GmailSync.kt` — on-device OAuth 2.0 via Google Identity Services + Gmail REST read-only (temporary token stored in SharedPreferences `gmail`).
  - `HarnessActivity.kt` — test screen: watch notifications in real-time, share email text into the app, manual tests, Gmail sync button.
- **Backend** (`backend/src/modules/ingestion/parsers/`):
  - `extract.ts` + `ingest.ts` — parser and ingestion decisions (allowed notification packages & email domains are listed in `ingest.ts`).
  - `ingest.spec.ts` — 16 Vitest tests, run as part of `npm test` (17 tests total including the health test).
  - TODO(M4): connect the parser to Prisma `ingestion_events`, dedupe, BullMQ queues, and ingestion endpoints.

#### Using the harness on a phone/emulator

1. Build & install the debug APK (`./gradlew :app:assembleDebug` then `adb install -r ...`).
2. Open the app → **Profile** tab → **"Open Extraction Harness (Notifications & Email)"** button.
3. **Notifications:** open *Settings → Notification access* (or the button inside the harness), enable **Habung Extract Test**; the harness records incoming notifications and parses those from allowed bank/e-wallet packages (BCA, Livin, BRImo, BNI, OCTO, Permata, Jago, SeaBank, BSI, Gopay, DANA, ShopeePay, etc. — see `ALLOWED_PACKAGES` in `Extract.kt`).
   - Allowed packages and email domains are configured in `Extract.kt` (Android) and `ingest.ts` (backend) — **update both together** to keep them consistent.
   - Parser keywords and test fixtures intentionally use Indonesian notification/email text because those are the real inputs in production.
4. **Email via share:** open an email in Gmail → Share text → choose **Habung Extract Test** (`HarnessActivity` with `ACTION_SEND` `text/plain` intent). The sender must be from an allowed bank domain (e.g. `bca.co.id`, subdomain `bankmandiri.co.id`).
5. **Gmail sync (optional):** requires a valid Android OAuth client in Google Cloud:
   - Register an OAuth consent screen + Android OAuth client with package name **`id.habung.app`** (changed from `id.habung.extracttest` in the original branch).
   - Add your machine's **debug keystore SHA-1**. Get it with `./gradlew signingReport` (or `keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android`).
   - Add the `https://www.googleapis.com/auth/gmail.readonly` scope in the OAuth consent screen. Sync is also triggered by incoming Gmail notifications (`com.google.android.gm`).
   - The access token is stored only temporarily in SharedPreferences for testing.

---

## Development Location Map

| Need | Backend (`backend/src/modules/...`) | Android (`android/app/src/main/java/id/habung/app/...`) |
|---|---|---|
| Auth, profile, onboarding | `auth/`, `users/` | `ui/profile/`, `data/local/prefs/`, `di/NetworkModule` |
| Accounts & wallet card | `accounts/` | `ui/kelola/`, `ui/beranda/` |
| Transactions, transfers, cash withdrawal | `transactions/`, `transfers/` | `ui/transaction/`, `data/local/db/` (outbox), `domain/` |
| Notification/email ingestion | `ingestion/` (+ `parsers/`), `integrations/` | `harness/` (NotificationListener + GmailSync), `work/` |
| Receipt OCR & attachments | `receipts/`, `storage/` | `integration/ocr/` |
| CSV history import | `imports/` | `ui/kelola/` |
| Categorization & learning | `categories/` | `domain/` |
| Budgets, savings, subscriptions, investments | `budgets/`, `savings/`, `subscriptions/`, `investments/` | `ui/kelola/`, `ui/aktivitas/` |
| Dashboard / Beranda | `dashboard/` | `ui/beranda/` |
| AI insights, reminders, chat/voice | `insights/`, `reminders/`, `chat/`, `queue/` | `ui/chat/`, `integration/speech/` |
| Offline & background sync | `sync/` | `work/OutboxSyncWorker`, `data/local/` |

The phase-by-phase implementation roadmap (Phase 0–7) and technical spike list are in **TDD §14**.

---

## Setup Status Checklist

- [x] Monorepo: `android/`, `backend/`, `infra/`, `docs/`
- [x] Docker Compose: PostgreSQL 16, Redis 7, MinIO + bucket init
- [x] Backend NestJS 12 + TypeScript + Prisma 6 + BullMQ + S3 client + Swagger + error envelope + health check
- [x] 19 backend feature modules (placeholder controller/service/module)
- [x] Android Gradle project (AGP 9.5.3, Compose, Hilt, Room, WorkManager, Retrofit, ML Kit, CameraX) + placeholder navigation shell
- [x] Notification/email extraction harness integrated from `testing/harness-extract` (Android `harness/` + backend `ingestion/parsers/` + 16 Vitest tests)
- [x] `backend/.env.example`, root `.env.example`, `.gitignore`
- [x] Verified: `backend` — `npm run build`, `npm test` (17 tests), `npm run test:e2e`, `npm run lint` green
- [x] Verified: `android` — `./gradlew :app:assembleDebug` & `:app:testDebugUnitTest` succeed
- [ ] Gmail OAuth client setup (package `id.habung.app` + debug SHA-1) if testing Gmail sync
- [ ] Feature implementation per TDD §14.1 roadmap (Phase 1 and beyond)
