# Habung

Habung is a personal finance manager for Android. It records income, expenses, and transfers, tracks budgets and savings goals, and automatically captures transactions from **bank/e-wallet notifications** and **Gmail**. Automatic and manual entries are deduplicated so the same transaction is never recorded twice.

The production backend used by this APK is already live at:

```text
https://habung-api.vercel.app/v1
```

## What you can try

- Register and sign in with email or phone number.
- Record income, expenses, and transfers between accounts.
- Automatically capture transactions from supported bank/e-wallet app notifications.
- Connect Gmail to ingest transactions from bank/e-wallet emails.
- See summaries on Home, history on Activity, and manage accounts/categories/budgets/savings in Manage.
- Draft transactions via Chat (explicit confirmation required) and view the notification center.

The Android app follows the Figma **Habung App - GDGOC IPB** design and reads/writes real API data for every page.

## Try it on your phone (quickest path)

Requirements: Android 8.0+ (minSdk 26), internet connection, and the Habung app. Ask the repo owner for `app-debug.apk`, or build it yourself (see "Build the APK yourself").

1. **Install the APK.** Over USB:
   ```powershell
   adb install -r android\app\build\outputs\apk\debug\app-debug.apk
   ```
   Or copy the APK to your phone and open it.

2. **Open the app.** A short Habung splash screen appears, then the login screen (email/phone number + password). The APK is built with backend `https://habung-api.vercel.app/v1`. To point it at another backend, long-press the Habung logo on the login or register screen and enter the URL.

3. **Register or sign in.** On the login screen, enter your email or phone number and password, then tap **Masuk**. New here? Tap **Daftar sekarang** to create an account (full name, email, phone number, password at least 8 characters). The **Google** buttons show a notice because Google Sign-In is not configured in this build.

4. **Enable notification capture (optional).**
   - Open Android **Settings → Apps → Habung → Notifications** (or Special app access → Notification access) and allow Habung. The allowlist of supported bank/e-wallet apps is synced automatically after login.
   - On Xiaomi/MIUI: Settings → Apps → Habung → Battery → **No restrictions**, and enable **Autostart**.

5. **Try the features.**
   - **Beranda:** total saldo, dompet cards (tap the eye to hide balances), anggaran bulan ini, kantong tabungan, and recent transactions (tap any transaction to open **Detail Transaksi**).
   - **Aktivitas:** transaction history with search/filter and CSV export, the Langganan / Pembayaran rutin tab ("Estimasi per bulan" card), and the **Perlu Ditinjau** tab where auto-detected notification/email drafts (status `PENDING_REVIEW`) can be completed, confirmed as pemasukan/pengeluaran, turned into a transfer, or dismissed. Tapping a transaction opens the **Detail Transaksi** page (hero summary + Informasi Transaksi).
   - **Kelola:** Dompet saya (accounts, add card, import, detail), Kategori, Anggaran, Tabungan (goals + setoran), Pembayaran rutin.
   - **Profil:** edit profil, keamanan, notifikasi, preferensi AI, tampilan, privasi, pengaturan aplikasi, logout / delete account.
   - **Chat AI:** the floating pill appears once you scroll a page; ask about spending/budgets, and transaction drafts require explicit confirmation.
   - **+ (FAB):** record Uang Masuk, Uang Keluar, or Transfer.
   - Capture from notifications and Gmail email keeps running in the background after login; auto-posted transactions appear in **Aktivitas** and **Beranda**, while low-confidence drafts wait in **Aktivitas → Perlu Ditinjau**.

6. **Test Gmail (optional, backend-owned).**
   - Gmail OAuth is configured on the backend (`GMAIL_REDIRECT_URI` must be `https://habung-api.vercel.app/v1/integrations/gmail/callback`) and the backend cron syncs supported bank/e-wallet emails every minute. The Google account must be listed as a **Test user** in Google Cloud Console while the OAuth app is in Testing mode.
   - On a local backend, trigger sync from the backend/cron (`POST /v1/integrations/gmail/sync`); captured transactions are deduplicated against manual entries.

### Troubleshooting

- **Notifications are not captured:** make sure Notification Access is enabled for Habung, the bank/e-wallet app is supported (the allowlist is synced after login), and battery optimization is disabled. Group/ongoing notifications and promotional notifications are intentionally ignored.
- **New data is not visible yet:** reopen the Aktivitas/Beranda tab (each page refetches its data when shown).
- **Gmail capture fails on the server:** `redirect_uri_mismatch` means `GMAIL_REDIRECT_URI` must be exactly `https://habung-api.vercel.app/v1/integrations/gmail/callback`; `GOOGLE_OAUTH_NOT_CONFIGURED` means the Google environment variables are missing on the server. Only emails from supported bank/e-wallet domains in the last 30 days are scanned.
- **Check the server:** open `https://habung-api.vercel.app/v1/health`; all `checks` should be `true`.
- **GoPay / email capture:** GoPay notifications are parsed from `com.gojek.gopay` / `com.gojek.app`; GoPay and Gojek emails come from `gopay.com` / `gojek.com`. After connecting Gmail in **Profil → Pengaturan aplikasi → Email Gmail**, trigger sync there or rely on the backend cron. Server-side fixes need a Vercel redeploy (`cd backend && npx vercel --prod`), not only a new APK.
- **Admin logs:** set `ADMIN_EMAILS` (comma-separated emails) on Vercel, run `npx prisma migrate deploy` from `backend/` so the `app_logs` table exists, then redeploy. Admin accounts see **Profil → Pengaturan aplikasi → Log aktivitas**.
- **Offline / slow loading:** the app now caches successful GET responses per user for 24 hours and shows skeleton placeholders, so previously loaded pages render instantly and stay visible when offline.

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
