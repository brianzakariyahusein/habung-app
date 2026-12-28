# Habung

Habung is a personal finance manager for Android. It records income, expenses, and transfers, tracks budgets, savings goals, and investments, and automatically captures transactions from **bank/e-wallet notifications** and **Gmail**. Automatic and manual entries are deduplicated so the same transaction is never recorded twice.

The production backend used by this APK is already live at:

```text
https://habung-api.vercel.app/v1
```

## What you can try

- Register and sign in with email or phone number.
- Record income, expenses, and transfers between accounts.
- Automatically capture transactions from supported bank/e-wallet app notifications.
- Connect Gmail to ingest transactions from bank/e-wallet emails.
- See summaries on Home, history on Activity, and manage accounts/categories/budgets/savings/investments in Manage.
- Draft transactions via Chat (explicit confirmation required) and view the notification center.

> The Android UI is currently a **functional test console** for trying all features. The production UI design is handled separately.

## Try it on your phone (quickest path)

Requirements: Android 8.0+ (minSdk 26), internet connection, and the Habung app. Ask the repo owner for `app-debug.apk`, or build it yourself (see "Build the APK yourself").

1. **Install the APK.** Over USB:
   ```powershell
   adb install -r android\app\build\outputs\apk\debug\app-debug.apk
   ```
   Or copy the APK to your phone and open it.

2. **Open the app.** A short Habung splash screen appears, then the login screen (email/phone number + password). The APK is built with backend `https://habung-api.vercel.app/v1`. To point it at another backend, long-press the Habung logo on the login or register screen and enter the URL.

3. **Register or sign in.** On the login screen, enter your email or phone number and password, then tap **Masuk**. New here? Tap **Daftar sekarang** to create an account (full name, email, phone number, password at least 8 characters). The **Google** buttons show a notice because Google Sign-In is not configured in this build.

4. **Enable notification capture.**
   - Open the **Profil** (Profile) tab → **Capture & Gmail** section.
   - Tap **Sync Sumber Notifikasi (allowlist)** and wait for "Allowlist tersimpan".
   - Tap **Akses Notifikasi Android**, then enable **Habung**.
   - On Xiaomi/MIUI: Settings → Apps → Habung → Battery → **No restrictions**, and enable **Autostart**.

5. **Test notifications.**
   - Quick test: Profil → **Kirim Notifikasi Uji** → tap **Kirim**. The result appears in the output box below.
   - Real test: make a small transaction in a bank/e-wallet app (GoPay, DANA, OVO, m-banking, etc.) until a notification appears, then open the **Aktivitas** tab (it loads automatically) or tap **Muat Transaksi**.
   - Capture is sent immediately when the notification arrives with no extra delay. If the phone is offline, data is queued locally and retried when online.
   - Send the same notification twice to verify deduplication: it must not create a duplicate transaction.

6. **Test Gmail (optional).**
   - Profil → **Hubungkan Gmail** → **Buka Browser** → choose a Google account → allow Gmail read access.
   - After the browser shows `connected: true`, return to the app.
   - Tap **Sync Gmail** for a manual sync, or wait for the server cron that runs every minute. A summary shows how many emails were scanned, new transactions, duplicates, rejected emails, and `lastSyncAt`.
   - Tap **Integrations** to see the connected Gmail account and status (it also loads automatically when Profil opens).
   - The Google account must be listed as a **Test user** in Google Cloud Console while the OAuth app is in Testing mode.

7. **Check results.**
   - **Aktivitas** shows incoming transactions (including from notifications/email); the list loads automatically when opened, and **Muat Transaksi** refreshes it.
   - **Beranda** (Home) loads the balance and budget summary automatically.
   - **Kelola** (Manage) is used to create accounts, categories, budgets, savings goals, and investments.
   - **Profil** shows the current Gmail integration status as soon as it opens.

### Troubleshooting

- **Notifications are not captured:** make sure Notification Access is enabled, **Sync Sumber Notifikasi** has been run, the bank/e-wallet app is supported, and battery optimization is disabled. Group/ongoing notifications and promotional notifications are intentionally ignored.
- **New data is not visible yet:** reopen the Aktivitas/Beranda tab to reload, or tap the reload button on that page.
- **Gmail connect fails:**
  - `redirect_uri_mismatch` → the redirect URI in Google Cloud Console must be exactly
    `https://habung-api.vercel.app/v1/integrations/gmail/callback`.
  - `GOOGLE_OAUTH_NOT_CONFIGURED` → Google environment variables are not configured on the server.
- **Gmail sync shows `Email dipindai: 0`:** no email from a supported bank/e-wallet domain in the last 30 days, or the wrong Google account was connected.
- **Check the server:** open `https://habung-api.vercel.app/v1/health`; all `checks` should be `true`.

## Build the APK yourself (developer)

Requires JDK 17+ and Android SDK platform 36. The default backend URL is configured in `android/gradle.properties`:

```properties
habungApiBaseUrl=https://habung-api.vercel.app/v1
```

Build and install:

```powershell
cd android
.\gradlew.bat :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. If a different URL was saved earlier from the auth screen (long-press the Habung logo), that saved URL overrides the build default; change it the same way or clear app data.

## Run the backend yourself (optional)

For local development:

1. Copy `.env.example` to `.env` in the repo root and fill in the placeholders. Never commit `.env`.
2. Start the supporting services and backend:
   ```bash
   docker compose up -d postgres redis minio minio-init
   docker compose run --rm backend npm run prisma:migrate:deploy
   docker compose run --rm backend npm run seed
   docker compose up -d backend worker
   ```
3. Check `http://localhost:3000/v1/health`.

The production deployment guide (Vercel + Supabase + Upstash, including Gmail cron, Google OAuth, and database migration) is in [`infrastructure/README.md`](infrastructure/README.md). API/Postman/Newman testing instructions are in [`contracts/README.md`](contracts/README.md). Android details are in [`android/README.md`](android/README.md).

## Repository structure

```text
habung-app/
├── android/            # Android app (Kotlin, native Views/XML, Fragment, ViewBinding)
├── backend/            # NestJS + Prisma + PostgreSQL + Redis API, Gmail worker, tests
├── contracts/          # OpenAPI 3.1, Postman collection & environment
├── docs/               # PRD, SRS, TDD, and design assets
├── infrastructure/     # Local Docker notes + Vercel/Supabase guide + pg_cron SQL
├── docker-compose.yml  # PostgreSQL, Redis, S3 storage (Silo), backend, worker
└── README.md
```

## Documentation

- [`docs/1. PRODUCT_REQUIREMENT_DOCUMENT.md`](docs/1.%20PRODUCT_REQUIREMENT_DOCUMENT.md) — product goals and scope
- [`docs/2. SOFTWARE_REQUIREMENTS_SPECIFICATION.md`](docs/2.%20SOFTWARE_REQUIREMENTS_SPECIFICATION.md) — functional/non-functional requirements
- [`docs/3. TECHNICAL_DESIGN_DOCUMENT.md`](docs/3.%20TECHNICAL_DESIGN_DOCUMENT.md) — technical design matching the current stack
- [`android/README.md`](android/README.md) — structure, realtime capture, Android build
- [`infrastructure/README.md`](infrastructure/README.md) — Vercel + Supabase + Gmail cron deployment
- [`contracts/README.md`](contracts/README.md) — API contract and testing

## Current limitations

- The backend uses deterministic rules for chat/insights/categorization and seeded market data; external AI providers, on-device camera OCR, voice input, and push FCM are not enabled yet.
- Attachment/CSV uploads are limited to 4 MB to stay within Vercel's request-body limit.
- Vercel Hobby is free for non-commercial use; Supabase Free has no automatic backups and projects may pause after prolonged inactivity (the per-minute Gmail cron helps keep it active).
