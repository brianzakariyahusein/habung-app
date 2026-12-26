# Android Capture Area + Test Console

This module (`id.habung.app`) contains:

1. **Capture components** migrated from the `testing/harness-extract` spike (TDD Bagian 8.2, 8.3, 8.8).
2. **A barebones test console UI** so the backend and capture flow can be exercised manually from an
   emulator or phone. The UI is intentionally plain (Android Views + XML layouts, no Compose); it is
   not the final product UI. Production Compose UI, Room cache, OCR, speech, reminders, and FCM
   remain deferred.

## Project structure

```text
android/app/src/main/
├── AndroidManifest.xml
├── res/
│   ├── layout/                             # Screens + reusable component layouts
│   │   ├── activity_main.xml               # Top bar + fragment container + bottom nav + Chat FAB
│   │   ├── view_top_bar.xml                # Reusable top bar component
│   │   ├── view_bottom_nav.xml             # Reusable bottom navigation component
│   │   ├── dialog_form.xml                 # Reusable generic form dialog
│   │   ├── view_form_text.xml / view_form_choice.xml / view_form_checkbox.xml
│   │   ├── fragment_auth.xml
│   │   ├── fragment_home.xml
│   │   ├── fragment_activity.xml
│   │   ├── fragment_manage.xml
│   │   ├── fragment_profile.xml
│   │   └── fragment_chat.xml
│   ├── values/
│   │   ├── colors.xml                      # Color palette
│   │   ├── dimens.xml                      # Spacing/text sizes
│   │   ├── strings.xml                     # App/nav labels
│   │   ├── styles.xml                      # Component styles (Button, Input, Card, Title, etc.)
│   │   └── themes.xml                      # App theme
│   └── drawable/bg_card.xml                # Card background/shape
└── java/id/habung/app/
    ├── habung-application.kt               # Rehydrates capture session at process start
    ├── main-activity.kt                    # Fragment host + form/dialog actions
    ├── data/
    │   ├── api-client.kt                   # HTTP client with one-shot token refresh
    │   └── session-store.kt                # Keystore AES-GCM tokens + background refresh
    ├── capture/                            # Listener, allowlist, outbox, workers, Gmail trigger
    └── ui/
        ├── common/ui-kit.kt                # Background/post helpers, loadInto, dialogs, IDR
        ├── components/
        │   ├── top-bar-view.kt             # Inflates view_top_bar.xml
        │   ├── bottom-nav-view.kt          # Inflates view_bottom_nav.xml
        │   └── form-dialog.kt              # Inflates dialog_form.xml + view_form_*.xml
        └── pages/
            ├── auth/auth-fragment.kt       # Inflates fragment_auth.xml
            ├── home/home-fragment.kt       # Inflates fragment_home.xml
            ├── activity/activity-fragment.kt
            ├── manage/manage-fragment.kt
            ├── profile/profile-fragment.kt
            └── chat/chat-fragment.kt
```

Android resource filenames must be `snake_case` (`fragment_home.xml`, `view_bottom_nav.xml`); Kotlin
classes use `PascalCase` (`HomeFragment`, `BottomNavView`).

## Styling

Android XML does not use CSS. Styling is separated into resources:

- `res/values/themes.xml` — app-wide theme/colors (equivalent to base CSS variables/theme).
- `res/values/styles.xml` — reusable component styles (`Habung.Button`, `Habung.Input`,
  `Habung.Card`, `Habung.Title`, `Habung.NavButton`, etc.) applied with `style="@style/..."`.
- `res/values/colors.xml` / `dimens.xml` / `strings.xml` — colors, spacing/text sizes, labels.
- `res/drawable/bg_card.xml` — shape/background (equivalent to CSS border/radius/background).
- Layouts only reference these resources; pages do not hardcode colors/sizes or build the navbar
  inline.

## Test console UI

- **Auth screen:** register or login against the backend, edit backend URL (`URL` button).
- **Bottom navigation:** Beranda, Aktivitas, `+`, Kelola, Profile; separate **Chat AI** button above
  the bottom bar. The top bar and bottom navigation are reusable components (not duplicated per page).
- **`+`:** Uang Masuk, Uang Keluar, Transfer Uang. Income/expense forms require selecting a category
  (income categories are loaded from `GET /v1/categories?type=INCOME`), amount in Rupiah, account,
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
- **Session:** access/refresh tokens are encrypted with an AES-GCM key in Android Keystore. Gmail
  OAuth tokens never exist on the device.

## Capture without USB and on mobile data

Capture does not depend on a USB cable. The phone needs a network route to the backend:

- **Emulator:** default `http://10.0.2.2:3000/v1` reaches the host laptop.
- **Phone on same Wi-Fi:** set `URL` to `http://<laptop-ip>:3000/v1`.
- **Phone on mobile data:** expose the backend through an HTTPS tunnel or host it. Example tunnel
  during local development:

  ```bash
  cloudflared tunnel --url http://localhost:3000
  # or: ngrok http 3000
  ```

  Then in the app tap `URL` and enter `https://<tunnel-host>/v1`. For Gmail OAuth also set
  `GMAIL_REDIRECT_URI=https://<tunnel-host>/v1/integrations/gmail/callback` in `.env` and restart the
  backend container. A VPS/container host with HTTPS works the same way; Vercel alone is not a fit
  for this NestJS API + worker + PostgreSQL/Redis/S3 stack.

For background capture, `HabungApplication` initializes the capture runtime at process start from
the encrypted session, so `NotificationFlushWorker` and `GmailSyncWorker` can flush queued
notifications and trigger Gmail sync even when `MainActivity` is closed. Capture API calls refresh an
expired access token automatically. The backend worker also runs a Gmail catch-up sync every 60s
(configurable via `GMAIL_SYNC_INTERVAL_SECONDS`) as a safety net; the device still triggers the
immediate sync when Gmail posts a notification.

On real phones, disable battery optimization for the test app and keep Notification Access enabled
so the listener keeps receiving notifications after the screen turns off. Queued notifications are
bounded to 200 local entries and are sent automatically when the phone is online again.

## Capture contract

| Component | Backend endpoint | Notes |
|---|---|---|
| `NotificationSourceSyncWorker` | `GET /v1/notification-sources` | Stores `packageNames`, `emailDomains`, `parserVersion` as non-sensitive config. |
| `HabungNotificationListenerService` + `NotificationFlushWorker` | `POST /v1/ingestions/notification` | Sends only the minimal payload: `packageName`, `notificationKeyHash`, `title`, `text`, `bigText`, `subText`, `postTime`. |
| `GmailSyncScheduler.requestAuthorizationUrl()` | `POST /v1/integrations/gmail/connect` | Returns `authorizationUrl`; the app opens it in a browser/Custom Tab. |
| `GmailSyncWorker` | `POST /v1/integrations/gmail/sync` | Triggered by Gmail notifications (`com.google.android.gm`, throttled) or a manual action. |
| `GmailSyncScheduler.disconnect()` | `DELETE /v1/integrations/gmail` | Revokes and removes tokens on the backend. |

The backend remains authoritative for `POSTED`, `PENDING_REVIEW`, `MERGED`, `DUPLICATE`, and
`REJECTED` decisions, parser versioning, dedupe, etc. The local allowlist is a privacy pre-filter;
the backend re-checks package and sender allowlists.

## Behaviour and privacy boundaries

- **Allowlist fail-closed:** until `GET /v1/notification-sources` has been synced, the listener
  captures nothing. The test console syncs it after login and via Profile.
- **Candidate payloads only:** group summaries (`FLAG_GROUP_SUMMARY`), ongoing notifications
  (`FLAG_ONGOING_EVENT`), and blank notifications are ignored. No raw notification archive is kept;
  the outbox is bounded to 200 entries and stores only the payload fields listed above.
- **Gmail is backend-owned:** the device never talks to Gmail APIs, never requests Gmail scopes, and
  never stores Google access/refresh tokens or authorization codes. There is no
  `play-services-auth` dependency.
- **Network and retries:** the listener only enqueues work. `NotificationFlushWorker`,
  `NotificationSourceSyncWorker`, and `GmailSyncWorker` use WorkManager with a connected-network
  constraint and exponential backoff. 401/403/408/429/5xx responses keep items queued for retry;
  validation-style 4xx responses drop only the poisoned item so the queue cannot stall. Logs never
  include notification text or amounts.
- **Deduplication:** each candidate uses a SHA-256 hash of the notification key as
  `notificationKeyHash` and the backend dedupes replays/reposts. Consecutive identical queue entries
  are also skipped locally.
- **Cleartext HTTP:** debug builds allow cleartext only for local emulator/device testing
  (`http://10.0.2.2:3000/v1` or laptop LAN IP); release builds keep `usesCleartextTraffic=false`.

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

## Not in this area yet

- Production Compose UI, design system, navigation polish, permission rationale screens
- Room database and full offline cache/outbox migration
- Receipt camera/ML Kit OCR flow, speech recognition, local reminders, FCM
- Production auth hardening (biometric/PIN lock, device management UI)
