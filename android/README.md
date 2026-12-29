# Habung Android App

This module (`id.habung.app`) contains the Android app:

1. **Figma-based UI** built from native Android Views + XML + Fragments + ViewBinding (AppCompat only,
   no Compose/Material). Every screen follows the Habung App - GDGOC IPB design frames: splash, login,
   register, Beranda, Aktivitas (transaksi, langganan/pembayaran rutin, perlu ditinjau), Detail
   Transaksi, Kelola (akun, kategori,
   anggaran, tabungan, pembayaran rutin), Profil (edit profil, keamanan, notifikasi,
   personalisasi AI, tampilan, privasi, pengaturan aplikasi) and Chat AI. All pages read and mutate
   real API data; the old test-console forms are no longer exposed in the UI. The Investasi module
   was removed from the UI; investment endpoints/data on the backend are simply unused by the app. The
   layout is responsive: every page and sheet scrolls and adapts (auto-sizing balances/labels, wrapping
   cards) on narrow phones and large system font scales.
2. **Capture runtime** migrated from the `testing/harness-extract` spike (TDD Bagian 8.2, 8.3, 8.8):
   notification listener, Gmail sync trigger, allowlist sync, and WorkManager retry workers run in
   the background (allowlist is synced automatically after login).
3. Room cache, OCR, speech, local reminders, and FCM remain deferred.

## Project structure

```text
android/
├── app/src/main/AndroidManifest.xml
├── app/src/main/java/id/habung/app/
│   ├── habung-application.kt               # Process-level wiring: session, ApiClient, CaptureRuntime
│   ├── main-activity.kt                    # Main hub: shell + page switching (fragments) + add menu
│   ├── data/
│   │   ├── session-store.kt                # Keystore AES-GCM encrypted access/refresh tokens + baseUrl
│   │   ├── session-token-refresher.kt      # POST /auth/refresh shared by UI and background capture
│   │   └── api-client.kt                   # HTTP client with one-shot 401 refresh
│   ├── capture/
│   │   ├── habung-notification-listener-service.kt
│   │   ├── notification-payload-mapper.kt
│   │   ├── notification-source-allowlist.kt
│   │   ├── notification-source-sync-worker.kt
│   │   ├── notification-candidate-outbox.kt
│   │   ├── notification-flush-worker.kt    # Immediate flush + WorkManager retry
│   │   ├── gmail-sync-trigger.kt           # OAuth URL + immediate sync + WorkManager retry
│   │   ├── backend-capture-api.kt          # Capture endpoints with token refresh retry
│   │   └── capture-runtime.kt              # Providers (baseUrl, access token, refresher)
│   └── ui/
│       ├── common/
│       │   ├── kit.kt                      # Design-token UI kit (views, cards, fields, buttons, sheets)
│       │   ├── page.kt                     # BasePageFragment: API loading/error/empty helpers, chrome modes
│       │   ├── icons.kt                    # Icon-name → drawable mapping (categories, savings, cards)
│       │   └── ui-helpers.kt               # Async bridge, Rupiah/date formatting, legacy dialogs
│       ├── components/
│       │   ├── top-bar-view.kt             # Brand top bar with notification bell (component_top_bar.xml)
│       │   ├── bottom-nav-view.kt          # Floating bottom nav pill + FAB (component_bottom_nav.xml)
│       │   └── form-dialog.kt              # Legacy generic form dialog (used by old actions only)
│       ├── actions/                        # Legacy form payload builders (kept, not exposed in UI)
│       ├── sheets/
│       │   ├── transaction-sheets.kt       # "+" chooser, catat pengeluaran/pemasukan/transfer
│       │   ├── filter-sheet.kt             # Transaction filter sheet
│       │   └── notifications-sheet.kt      # Notification center sheet
│       └── pages/
│           ├── auth/splash-fragment.kt     # fragment_auth_splash.xml (brand splash, cold start)
│           ├── auth/auth-fragment.kt       # fragment_auth.xml (login + register panels)
│           ├── home/home-fragment.kt       # Beranda: saldo total, dompet, anggaran, tabungan, transaksi
│           ├── activity/activity-fragment.kt # Aktivitas: transaksi + langganan/pembayaran rutin + perlu ditinjau
│           ├── activity/transaction-detail-page.kt # Detail Transaksi (hero + Informasi Transaksi)
│           ├── manage/manage-fragment.kt   # Kelola: hub ke semua modul keuangan
│           ├── finance/                    # accounts, categories, budget, savings, routines pages
│           ├── profile/profile-fragment.kt # Profil + profile-pages.kt (edit, keamanan, notifikasi, dll.)
│           └── chat/chat-fragment.kt       # Chat AI with draft confirmation
├── app/src/main/res/
│   ├── layout/                             # activity_main, fragment_auth*, component_*, dialog_*, form_field_*
│   ├── values/                             # colors.xml (hb_* design tokens), themes.xml, strings.xml, dimens.xml
│   ├── font/                               # Plus Jakarta Sans (Regular, Medium, SemiBold, Bold, ExtraBold)
│   ├── color/habung_nav_text.xml           # Selected/unselected nav text color selector
│   └── drawable/                           # ic_* vector icons, auth/splash shapes, logo & wordmark
├── app/build.gradle.kts                    # appcompat, fragment-ktx, WorkManager, viewBinding, BuildConfig.API_BASE_URL
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew / gradlew.bat / gradle/wrapper/
```

## UI architecture (native Views)

- **Design tokens:** `res/values/colors.xml` holds the Habung palette (`hb_bg`, `hb_ink`, `hb_muted`,
  `hb_line`, `hb_primary`, `hb_dark`, `hb_lime`, `hb_soft`, `hb_red`, `hb_blue`, `hb_warn`, …). All
  programmatic screens pull from `kit.kt`, which wraps those tokens (radius, cards, pills, chips,
  fields, pickers, toggles, bottom sheets).
- **Shell:** `MainActivity` owns `activity_main.xml` (brand top bar, page container, floating bottom
  nav pill, lime Chat AI pill) and applies system-bar insets edge-to-edge. Pages declare their chrome
  via `BasePageFragment.chrome()`: `MAIN` (top bar + nav + Chat AI pill), `SUB_NAV` (own back header +
  nav), `SUB_BARE` (own back header only, e.g. bank detail/import/success). The bottom nav follows
  the Figma `Navbar-Component` (375×60 pill with 1dp `hb_line` border and 30dp radius, 8dp side
  insets, 12dp bottom margin); its "+" button is a 46dp primary circle with a 2dp white ring,
  centred on the top edge of the pill and protruding 15dp above it. Per the Figma navigation spec,
  tapping "+" opens a radial quick menu: three round white buttons appear around the "+"
  (**Penambahan uang** → `INCOME`, **Transfer antar akun** → `TRANSFER`, **Pengeluaran uang** →
  `EXPENSE`, each opening `TransactionSheets.showForm`), while the "+" itself turns into a lime
  sparkle AI button that opens Chat AI. Tapping the scrim, a nav tab, or Back closes the menu.
  The Chat AI pill is hidden at the top of a page and only fades in
  once the page's main `ScrollView` is scrolled down (48dp threshold) on `MAIN`/`SUB_NAV` pages; it
  fades out again when the page returns to the top or the page changes.
- **Pages (`ui/pages/<fitur>/`):** each page extends `BasePageFragment`, builds its view in code with
  the kit inside a scroll container, loads real API data through `apiGet`/`apiCall`, and shows loading,
  error-with-retry, or empty states. Returning to a page refetches its data.
- **Auth:** splash shows ~1.5 s on cold start while logged out, then login; logout goes straight to
  login. Login and register share `AuthFragment` (switch via footer links; back from register returns
  to login) and post to `/auth/login` and `/auth/register`, showing validation/API errors inline.
  Password fields have an eye toggle. **Google** buttons follow the design but show a "belum tersedia"
  notice because no Google Sign-In client is configured. Long-press the Habung logo to edit the
  backend URL. The default URL is baked into the APK from `habungApiBaseUrl`
  (`BuildConfig.API_BASE_URL`, default `https://habung-api.vercel.app/v1`). A saved URL overrides the
  build default per install and is read dynamically by both the UI client and the capture runtime.
- **Beranda:** total saldo card with budget usage, wallet card carousel (masked balance toggle),
  budget progress per category, savings goal snapshot, recent transactions, budget warning dialog.
- **Aktivitas:** transaction list (POSTED only, search/filter sheet, month grouping, CSV export),
  Langganan / Pembayaran rutin tab with the wave "Estimasi per bulan" hero card, add/edit,
  reminders, pay-now, and the **Perlu Ditinjau** tab. Perlu Ditinjau reads
  `GET /transactions?status=PENDING_REVIEW`: the first draft is expanded as an editable form (nama
  transaksi, arah Pemasukan/Pengeluaran/Transfer, nominal, kategori, akun or asal/tujuan for a
  transfer) and the rest are collapsed rows that expand on tap. Confirming posts
  `POST /transactions/{id}/confirm` (pemasukan/pengeluaran) or `POST /transfers` +
  `POST /transactions/{id}/dismiss` (transfer); "Abaikan transaksi" calls
  `POST /transactions/{id}/dismiss`.
- **Detail Transaksi:** opened from a Beranda recent transaction or an Aktivitas row; loads
  `GET /transactions/{id}` and shows the green hero card (category icon, title, category, status
  pill, nominal) plus the "Informasi Transaksi" card (Layanan + copy, Jenis Pembayaran, Tanggal
  Transaksi, Metode Pembayaran, optional Catatan, Nominal, Status) and a Kembali button. On narrow
  phones / large font scales the layout stacks vertically.
- **Kelola:** hub to Dompet saya (accounts, detail, edit, add card, import, success), Kategori
  (expense categories, icon/color picker), Anggaran (list, form, detail, delete), Tabungan (goals,
  new target, detail, add contribution), and Pembayaran rutin. On **Tambah kartu baru** the
  "Bank atau penyedia" field is a searchable dropdown (`Kit.searchPicker`): tapping it opens a bottom
  sheet with a search box and the `/catalogs/institutions` list (bank/e-wallet name, type, code,
  brand colour); picking an e-wallet also switches Jenis kartu to E-wallet, and a query that is not
  in the catalog can still be used as a custom provider.
- **Profil:** identity hero, Akun (Edit profil, Keamanan), Preferensi (Notifikasi, Preferensi AI,
  Tampilan, Privasi, Pengaturan aplikasi), plus logout / logout all / delete account and CSV export.
- **Chat AI:** greeting + suggestion cards, message thread, explicit confirm/discard for transaction
  drafts, and deep links to related pages. Drafts are never auto-posted.
- **Session:** access/refresh tokens are encrypted with an AES-GCM key in Android Keystore and stored
  in app-private SharedPreferences. Gmail OAuth tokens never exist on the device. Access tokens are
  refreshed automatically (`SessionTokenRefresher`) by both `ApiClient` and `BackendCaptureApi`, so
  background capture keeps working after the 15-minute access token expires.
- **Capture in background:** after login the app enqueues `NotificationSourceSyncScheduler`,
  `NotificationFlushScheduler`, and `GmailSyncScheduler`; notification/Gmail capture keeps working
  without any visible test-console controls. The legacy `ui/actions/*` form helpers and `FormDialog`
  remain in the codebase but are not reachable from the redesigned UI.

Clear app data or logout to reset local session/capture state.

## Capture contract

| Component | Backend endpoint | Notes |
|---|---|---|
| `NotificationSourceSyncWorker` | `GET /v1/notification-sources` | Stores `packageNames`, `emailDomains`, `parserVersion` as non-sensitive config. |
| `HabungNotificationListenerService` + `NotificationFlushWorker` | `POST /v1/ingestions/notification` | Sends only the minimal payload: `packageName`, `notificationKeyHash`, `title`, `text`, `bigText`, `subText`, `postTime`. |
| `GmailSyncScheduler.requestAuthorizationUrl()` | `POST /v1/integrations/gmail/connect` | Returns `authorizationUrl`; the app opens it in a browser/Custom Tab. |
| `GmailSyncWorker` / `GmailSyncScheduler.syncImmediate()` | `POST /v1/integrations/gmail/sync` | Triggered immediately by Gmail notifications (`com.google.android.gm`, no throttle), on login, or manually. Backend scans all supported sender domains over the last 30 days and parses nested MIME/HTML bodies. |
| Backend Gmail auto-sync | Gmail API | Local Docker: `worker` service polls every `GMAIL_SYNC_INTERVAL_SECONDS` (default 60, minimum 15). Vercel: Supabase `pg_cron` + `pg_net` calls `POST /v1/internal/gmail-sync` (`x-cron-secret`) every minute. Both ingest new emails even when the phone is offline. |
| `GmailSyncScheduler.disconnect()` | `DELETE /v1/integrations/gmail` | Revokes and removes tokens on the backend. |

The backend remains authoritative for `POSTED`, `PENDING_REVIEW`, `MERGED`, `DUPLICATE`, and
`REJECTED` decisions, parser versioning, dedupe, and Gmail token encryption. The local allowlist is
a privacy pre-filter; the backend re-checks package and sender allowlists.

## Realtime capture flow

1. `HabungApplication.onCreate` initializes `CaptureRuntime` with providers for `sessionStore.baseUrl`,
   the access token, and `SessionTokenRefresher`. Notification listeners and workers therefore work
   even when `MainActivity` was never opened or the process was restarted in the background.
2. When a notification from an allowlisted package arrives, `HabungNotificationListenerService`
   validates/dedupes it locally, writes the candidate to the bounded outbox, and triggers
   `NotificationFlushScheduler.flushImmediate()`: a background thread immediately calls
   `POST /v1/ingestions/notification` and drains the whole outbox, without initializing WorkManager
   on the listener main thread (no artificial delay). If the direct flush fails (offline, 5xx, 401
   after refresh), `WorkManager` retries with network constraints and exponential backoff.
3. For Gmail notifications, the listener calls `GmailSyncScheduler.onGmailNotification()`: it
   immediately asks the backend to run `POST /v1/integrations/gmail/sync` with no cooldown/throttle
   and falls back to `WorkManager` if offline/failed. Profile → **Sync Gmail** shows a readable
   summary (`scannedMessages`, `ingested`, `mergedOrDuplicate`, `rejected`, `lastSyncAt`).
4. Even without any Gmail notification or when the phone is off, backend auto-sync ingests new
   bank/e-wallet emails: locally the Docker `worker` polls every `GMAIL_SYNC_INTERVAL_SECONDS`
   (default 60s); on Vercel, Supabase Cron calls `POST /v1/internal/gmail-sync` every minute
   (`infrastructure/supabase/gmail-sync-cron.sql`). Already-seen Gmail message ids are skipped
   (`gmail:<messageId>` in `ingestion_events`).
5. Inserts go through the same backend dedupe as everything else: exact/strong matches (for example a
   transaction the user already entered manually) are `MERGED` into the existing transaction instead
   of creating a second one; ambiguous matches go to `PENDING_REVIEW` and do not affect balances.
   Realtime flushing narrows the window in which a manual entry and an automatic capture can race.

## Running without USB or the same Wi-Fi (public backend URL)

Capture works on mobile data or any network only if the phone can reach the backend, because Gmail
OAuth, tokens, parsing, and dedupe live on the server. `10.0.2.2` (emulator), the laptop LAN IP (same
Wi-Fi), and `adb reverse` (USB) are development-only.

- **Production and lomba (recommended, free, no card, stable URL):** deploy the backend to Vercel +
  Supabase (full guide in [`../infrastructure/README.md`](../infrastructure/README.md)). After the
  Vercel deploy, set `habungApiBaseUrl=https://<project>.vercel.app/v1` in `android/gradle.properties`
  (or pass `-PhabungApiBaseUrl=...`) and rebuild the APK. `GMAIL_REDIRECT_URI` on Vercel must be
  `https://<project>.vercel.app/v1/integrations/gmail/callback` and registered in Google Cloud Console.
  The release APK then works from any network without USB or a tunnel. Keep cleartext off in release
  builds (`usesCleartextTraffic=false` already set); Vercel serves HTTPS.
- **Local development without USB (temporary):** expose the local backend over HTTPS with a tunnel,
  for example Cloudflare Tunnel (`cloudflared tunnel --url http://localhost:3000`) or ngrok
  (`ngrok http 3000`), then long-press the Habung logo on the login screen and set the backend URL to `https://<public-host>/v1` and set
  `GMAIL_REDIRECT_URI=https://<public-host>/v1/integrations/gmail/callback` in `.env`, then restart
  `backend` and `worker`. Quick tunnels change URL on restart; ngrok free has a static dev domain but
  requires the laptop to stay awake.
- **Gmail OAuth redirect:** `GMAIL_REDIRECT_URI` must match the public host exactly because the OAuth
  callback is opened by the phone browser. Changing it requires redeploying/restarting the backend and
  updating the authorized redirect URI in Google Cloud Console.
- If tunnel/LAN access fails from the phone while the laptop serves `0.0.0.0:3000`, check AP client
  isolation, VPN on the phone, or subnet mismatch; a public HTTPS URL avoids all of these.

## Behaviour and privacy boundaries

- **Allowlist fail-closed:** until `GET /v1/notification-sources` has been synced, the listener
  captures nothing. The app syncs it automatically after login (`NotificationSourceSyncScheduler.enqueue`).
- **Candidate payloads only:** group summaries (`FLAG_GROUP_SUMMARY`), ongoing notifications
  (`FLAG_ONGOING_EVENT`), and blank notifications are ignored. No raw notification archive is kept;
  the outbox is bounded to 200 entries and stores only the payload fields listed above.
- **Gmail is backend-owned:** the device never talks to Gmail APIs, never requests Gmail scopes, and
  never stores Google access/refresh tokens or authorization codes. There is no
  `play-services-auth` dependency.
- **Network and retries:** immediate background flush gives near-real-time ingestion;
  `NotificationFlushWorker`, `NotificationSourceSyncWorker`, and `GmailSyncWorker` add WorkManager
  network constraints and exponential backoff when offline. 401/403/408/429/5xx responses keep items
  queued for retry (access tokens refresh once automatically); validation-style 4xx responses drop
  only the poisoned item so the queue cannot stall. Logs never include notification text or amounts.
- **Deduplication:** each candidate uses a SHA-256 hash of the notification key as
  `notificationKeyHash` and the backend dedupes replays/reposts. Consecutive identical queue entries
  are also skipped locally. Backend cross-source dedupe protects manual-vs-automatic duplicates.
- **Cleartext HTTP:** debug builds allow cleartext only for local testing (`http://10.0.2.2:3000/v1`
  or laptop LAN IP); release builds keep `usesCleartextTraffic=false`. Prefer an HTTPS URL (Vercel) for
  physical devices even on debug builds.

## Wiring for the app layer

`HabungApplication` (registered as `android:name=".HabungApplication"`) already performs this wiring:

```kotlin
CaptureRuntime.initialize(
    baseUrlProvider = { sessionStore.baseUrl },          // public HTTPS URL in production
    accessTokenProvider = { sessionStore.accessToken() },
    tokenRefresher = { tokenRefresher.refresh() },
)

NotificationSourceSyncScheduler.enqueue(this) // after login
NotificationFlushScheduler.enqueue(this)      // drains any queued notifications
GmailSyncScheduler.enqueue(this)              // optional backend sync hint
```

On logout the app calls `CaptureRuntime.clear()` and clears the allowlist/outbox.

## Build and install

Prerequisites: JDK 17+, Android SDK platform 36 and build-tools 36, `ANDROID_HOME` or
`ANDROID_SDK_ROOT` configured.

To bake the production backend URL into the APK, set it once in `android/gradle.properties`:

```properties
habungApiBaseUrl=https://<project>.vercel.app/v1
```

(or pass `-PhabungApiBaseUrl=https://<project>.vercel.app/v1` / set `HABUNG_API_BASE_URL` for a single
build). Without it the build falls back to `http://10.0.2.2:3000/v1` for the emulator.

```bash
cd android
./gradlew :app:assembleDebug
# Windows PowerShell:
.\gradlew.bat :app:assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk` (ignored by git).

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On an emulator the backend at `http://localhost:3000/v1` on the host is reachable as
`http://10.0.2.2:3000/v1`. On a physical device, use the Vercel HTTPS URL so capture works on mobile
data (or a temporary tunnel); `adb reverse tcp:3000 tcp:3000` + `http://127.0.0.1:3000/v1` remains a
USB-only debug option. A URL previously saved through the long-press logo dialog overrides the new
build default, so update it or clear app data after changing the default. After installing, enable
Notification Access for Habung in system settings (the allowlist is synced automatically on login),
and (on Xiaomi/MIUI) disable battery restrictions and allow autostart.

## Not in this area yet

- Permission rationale screens and an in-app capture/Gmail settings screen (capture currently runs in the background; enable notification access from system settings)
- Production auth hardening beyond the current email/password flow
- Room database and full offline cache/outbox migration
- Receipt camera/ML Kit OCR flow, speech recognition, local reminders, FCM
- Production auth hardening (biometric/PIN lock, refresh token rotation UI, device management UI)
