# Android Capture Area + Test Console

This module (`id.habung.app`) contains the non-production Android workspace:

1. **Capture components** migrated from the `testing/harness-extract` spike (TDD Bagian 8.2, 8.3, 8.8).
2. **A barebones test console UI** built from native Android Views + XML layouts + Fragments + ViewBinding.
   The UI is intentionally plain (no Compose, no production design system); it is a structure and
   wiring reference for the frontend developer, not the final product UI. Production UI, Room cache,
   OCR, speech, reminders, and FCM remain deferred.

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
│       ├── common/ui-helpers.kt            # Async bridge, formatting, raw response rendering
│       ├── components/
│       │   ├── top-bar-view.kt             # Reusable top bar (component_top_bar.xml)
│       │   ├── bottom-nav-view.kt          # Reusable bottom nav (component_bottom_nav.xml)
│       │   └── form-dialog.kt              # Generic form dialog (dialog_form.xml + form_field_*.xml)
│       ├── actions/
│       │   ├── transaction-actions.kt      # Income/expense/transfer form payloads
│       │   ├── manage-actions.kt           # Accounts/categories/budgets/savings/routines/investments forms
│       │   ├── capture-actions.kt          # Notification access, allowlist sync, test ingestion, Gmail
│       │   └── debug-actions.kt            # Raw request dialog
│       └── pages/
│           ├── auth/auth-fragment.kt       # fragment_auth.xml
│           ├── home/home-fragment.kt       # fragment_home.xml
│           ├── activity/activity-fragment.kt
│           ├── manage/manage-fragment.kt
│           ├── profile/profile-fragment.kt
│           └── chat/chat-fragment.kt
├── app/src/main/res/
│   ├── layout/                             # activity_main, fragment_*, component_*, form_field_*, dialog_*
│   ├── values/                             # colors.xml, dimens.xml, strings.xml, styles.xml, themes.xml
│   ├── color/habung_nav_text.xml           # Selected/unselected nav text color selector
│   └── drawable/                           # bg_card, bg_input, bg_output, bg_nav_item
├── app/build.gradle.kts                    # appcompat, fragment-ktx, WorkManager, viewBinding
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew / gradlew.bat / gradle/wrapper/
```

## UI architecture (native Views, not CSS)

- **Main hub:** `MainActivity` owns the shell (`activity_main.xml`: top bar, fragment container, bottom
  navigation, floating Chat AI button), switches pages by replacing a Fragment, and exposes shared
  actions (`transactionActions`, `manageActions`, `captureActions`, `debugActions`). It is the single
  entry point that gathers all pages.
- **Pages (`ui/pages/<fitur>/`):** each page is a Fragment bound to its own `fragment_*.xml` with
  ViewBinding. Pages only wire buttons to API calls/actions and render output; they do not contain
  styling. To add a page: add `fragment_<name>.xml`, create `ui/pages/<name>/<name>-fragment.kt`,
  register it in `MainActivity.showTab` and (if it is a main tab) in `component_bottom_nav.xml`/strings.
- **Reusable components (`ui/components/`):** `TopBarView` and `BottomNavView` are custom `LinearLayout`
  views inflating `component_*.xml`; `FormDialog` builds modal forms from `FormField` descriptors using
  `dialog_form.xml` + `form_field_text/choice/checkbox.xml`. New screens call them instead of
  copy-pasting markup.
- **Actions (`ui/actions/`):** form definitions and request payloads are kept out of pages so UI and
  API logic stay separated.
- **Layout & style separation:** markup is XML-only (`res/layout/`), visual tokens live in
  `res/values/` (`colors.xml`, `dimens.xml`, `strings.xml`, `styles.xml`, `themes.xml`), and reusable
  backgrounds/selectors live in `res/color/` and `res/drawable/`. This is the Android-native equivalent
  of separating CSS: change the theme/style file and every page/component follows. The app theme is
  `Theme.Habung` (parent `Theme.AppCompat.Light.NoActionBar`); no Material dependency is required.
- **Frontend handoff:** the frontend developer can restyle by editing `res/values/*` and
  `res/drawable/*`, restructure pages by replacing fragments, and keep the existing backend contract
  (OpenAPI in `contracts/openapi.yaml`) plus capture wiring untouched. The test console deliberately
  shows raw JSON alongside summaries so contract mismatches are visible.

## Test console UI

- **Auth screen:** register or login against the backend, edit backend URL (`URL` button). Default
  `http://10.0.2.2:3000/v1` works from an Android emulator. For a physical device on any network use a
  public HTTPS URL (see "Running without USB or same Wi-Fi" below); any URL saved in the app is read
  dynamically by both the UI client and the capture runtime.
- **Bottom navigation:** Beranda, Aktivitas, `+`, Kelola, Profile; separate **Chat AI** button above
  the bottom bar.
- **`+`:** Uang Masuk, Uang Keluar, Transfer Uang. Income/expense forms require selecting a category
  (income categories are populated from `GET /v1/categories?type=INCOME`), amount in Rupiah, account,
  description, and optional duplicate confirmation. Backend also guarantees an income category via
  keyword matching or the system `Lainnya` income fallback.
- **Beranda:** dashboard totals, insights list, refresh insights, notifications list, mark-all-read.
- **Aktivitas:** transaction list with category/status/account, void transaction, historical list,
  CSV export creation, export download URL.
- **Kelola:** list accounts, categories, budgets/budget status, savings goals, payment routine
  summary, investment portfolio/catalog; create accounts/categories/budgets/goals/contributions/
  routines/investment transactions.
- **Profile:** profile/preferences/reminders, notification list/read-all, notification access
  settings, allowlist sync, test notification ingestion, Gmail connect (opens backend OAuth URL),
  Gmail sync/disconnect, integrations list, sync pull, raw request dialog, logout.
- **Chat AI:** send a message; shows reply and draft; confirm or discard the draft explicitly. Drafts
  are never auto-posted.
- **Session:** access/refresh tokens are encrypted with an AES-GCM key in Android Keystore and stored
  in app-private SharedPreferences. Gmail OAuth tokens never exist on the device. Access tokens are
  refreshed automatically (`SessionTokenRefresher`) by both `ApiClient` and `BackendCaptureApi`, so
  background capture keeps working after the 15-minute access token expires.

The test UI is a development tool: it has no production design, offline cache, or full validation UX.
Clear app data or logout to reset local session/capture state.

## Capture contract

| Component | Backend endpoint | Notes |
|---|---|---|
| `NotificationSourceSyncWorker` | `GET /v1/notification-sources` | Stores `packageNames`, `emailDomains`, `parserVersion` as non-sensitive config. |
| `HabungNotificationListenerService` + `NotificationFlushWorker` | `POST /v1/ingestions/notification` | Sends only the minimal payload: `packageName`, `notificationKeyHash`, `title`, `text`, `bigText`, `subText`, `postTime`. |
| `GmailSyncScheduler.requestAuthorizationUrl()` | `POST /v1/integrations/gmail/connect` | Returns `authorizationUrl`; the app opens it in a browser/Custom Tab. |
| `GmailSyncWorker` / `GmailSyncScheduler.syncImmediate()` | `POST /v1/integrations/gmail/sync` | Triggered immediately by Gmail notifications (`com.google.android.gm`, throttled 10s), on login, or manually. |
| Backend worker (Docker `worker` service) | Gmail API | Polls every connected Gmail integration periodically (`GMAIL_SYNC_INTERVAL_SECONDS`, default 60, minimum 15) even when the phone is offline. |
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
   `NotificationFlushScheduler.flushImmediate()`: a background thread calls
   `POST /v1/ingestions/notification` directly within seconds instead of waiting for a job scheduler.
   If the direct flush fails (offline, 5xx, 401 after refresh), `WorkManager` retries with network
   constraints and exponential backoff.
3. For Gmail notifications, the listener calls `GmailSyncScheduler.onGmailNotification()`: throttled
   to once per 10 seconds, it immediately asks the backend to run `POST /v1/integrations/gmail/sync`
   and falls back to `WorkManager` if offline.
4. Even without any Gmail notification or when the phone is off, the backend `worker` polls connected
   Gmail integrations every `GMAIL_SYNC_INTERVAL_SECONDS` (default 60s) and ingests new bank/e-wallet
   emails. Already-seen Gmail message ids are skipped (`gmail:<messageId>` in `ingestion_events`).
5. Inserts go through the same backend dedupe as everything else: exact/strong matches (for example a
   transaction the user already entered manually) are `MERGED` into the existing transaction instead
   of creating a second one; ambiguous matches go to `PENDING_REVIEW` and do not affect balances.
   Realtime flushing narrows the window in which a manual entry and an automatic capture can race.

## Running without USB or the same Wi-Fi (public backend URL)

Capture works on mobile data or any network only if the phone can reach the backend, because Gmail
OAuth, tokens, parsing, and dedupe live on the server. The default `10.0.2.2` (emulator) and laptop
LAN IP (same Wi-Fi) are development-only; `adb reverse` is USB-only.

- **Local development without USB:** expose the local backend over HTTPS with a tunnel, for example
  Cloudflare Tunnel (`cloudflared tunnel --url http://localhost:3000`) or ngrok
  (`ngrok http 3000`), then set the app's URL button to `https://<public-host>/v1`.
- **Production:** deploy the backend behind HTTPS (VPS/container platform), set the app URL to
  `https://<api-host>/v1`, and allow cleartext to stay off (release builds already set
  `usesCleartextTraffic=false`).
- **Gmail OAuth redirect:** `GMAIL_REDIRECT_URI` in `.env` must use the same public HTTPS host, e.g.
  `https://<public-host>/v1/integrations/gmail/callback`, because the OAuth callback is opened by the
  phone browser. Restart `backend` and `worker` after changing it.
- If tunnel/LAN access fails from the phone while the laptop serves `0.0.0.0:3000`, check AP client
  isolation, VPN on the phone, or subnet mismatch; a public HTTPS tunnel avoids all of these.

## Behaviour and privacy boundaries

- **Allowlist fail-closed:** until `GET /v1/notification-sources` has been synced, the listener
  captures nothing. The test console syncs it after login and via Profile.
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
  or laptop LAN IP); release builds keep `usesCleartextTraffic=false`. Prefer HTTPS tunnels for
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
`http://10.0.2.2:3000/v1`. On a physical device, use a public HTTPS URL (tunnel/VPS) so capture works
on mobile data; `adb reverse tcp:3000 tcp:3000` + `http://127.0.0.1:3000/v1` remains a USB-only debug
option. After installing, enable Notification Access for the app and press "Sync Sumber Notifikasi".

## Not in this area yet

- Production UI design system, polished navigation/empty/loading states, permission rationale screens
- Room database and full offline cache/outbox migration
- Receipt camera/ML Kit OCR flow, speech recognition, local reminders, FCM
- Production auth hardening (biometric/PIN lock, refresh token rotation UI, device management UI)
