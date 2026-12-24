# Android Capture Area (No UI)

This module is the non-UI Android workspace for Habung capture components migrated from the
`testing/harness-extract` spike. It follows TDD Bagian 8.2, 8.3, and 8.8 and deliberately contains
no screens, navigation, Compose UI, or local Gmail OAuth implementation. The UI, Room cache, OCR,
speech, reminders, and FCM layers are added later by the Android team.

## What is included

```text
android/
├── app/src/main/AndroidManifest.xml
├── app/src/main/java/id/habung/app/capture/
│   ├── capture-runtime.kt                    # backend client wiring via app-layer session
│   ├── backend-capture-api.kt                # capture-related backend endpoints
│   ├── notification-source-allowlist.kt      # server-synced package allowlist (fail closed)
│   ├── notification-candidate-outbox.kt      # bounded app-private candidate outbox
│   ├── notification-payload-mapper.kt        # StatusBarNotification -> backend payload
│   ├── habung-notification-listener-service.kt
│   ├── notification-flush-worker.kt          # WorkManager flush (network constraint)
│   ├── notification-source-sync-worker.kt    # WorkManager allowlist refresh
│   └── gmail-sync-trigger.kt                 # backend-only Gmail connect/sync trigger
├── app/build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradlew / gradlew.bat / gradle/wrapper/
```

## Capture contract

| Component | Backend endpoint | Notes |
|---|---|---|
| `NotificationSourceSyncWorker` | `GET /v1/notification-sources` | Stores `packageNames`, `emailDomains`, `parserVersion` as non-sensitive config. |
| `HabungNotificationListenerService` + `NotificationFlushWorker` | `POST /v1/ingestions/notification` | Sends only the minimal payload: `packageName`, `notificationKeyHash`, `title`, `text`, `bigText`, `subText`, `postTime`. |
| `GmailSyncScheduler.requestAuthorizationUrl()` | `POST /v1/integrations/gmail/connect` | Returns `authorizationUrl`; the app layer opens it in a browser/Custom Tab. |
| `GmailSyncWorker` | `POST /v1/integrations/gmail/sync` | Triggered by Gmail notifications (`com.google.android.gm`, throttled) or a manual action. |
| `GmailSyncScheduler.disconnect()` | `DELETE /v1/integrations/gmail` | Revokes and removes tokens on the backend. |

The backend remains authoritative for `POSTED`, `PENDING_REVIEW`, `MERGED`, `DUPLICATE`, and
`REJECTED` decisions, parser versioning, dedupe, and Gmail token encryption. The local allowlist is
a privacy pre-filter; the backend re-checks package and sender allowlists.

## Behaviour and privacy boundaries

- **Allowlist fail-closed:** until `GET /v1/notification-sources` has been synced, the listener
  captures nothing. Re-sync after login and when the server allowlist changes.
- **Candidate payloads only:** group summaries (`FLAG_GROUP_SUMMARY`), ongoing notifications
  (`FLAG_ONGOING_EVENT`), and blank notifications are ignored. No raw notification archive is kept;
  the outbox is bounded to 200 entries and stores only the payload fields listed above.
- **Gmail is backend-owned:** the device never talks to Gmail APIs, never requests Gmail scopes, and
  never stores Google access/refresh tokens or authorization codes. There is no
  `play-services-auth` dependency. `SharedPreferences` only holds the non-sensitive allowlist,
  throttle timestamp, and the bounded outbox file in app-private storage.
- **Network and retries:** the listener only enqueues work. `NotificationFlushWorker`,
  `NotificationSourceSyncWorker`, and `GmailSyncWorker` use WorkManager with a connected-network
  constraint and exponential backoff. 401/403/408/429/5xx responses keep items queued for retry;
  validation-style 4xx responses drop only the poisoned item so the queue cannot stall. Logs never
  include notification text or amounts.
- **Deduplication:** each candidate uses a SHA-256 hash of the notification key as
  `notificationKeyHash` and the backend dedupes replays/reposts. Consecutive identical queue entries
  are also skipped locally.
- **Cleartext HTTP:** debug builds allow cleartext only for local emulator testing
  (`http://10.0.2.2:3000/v1`); release builds keep `usesCleartextTraffic=false`.

## Wiring for the app/data layer

The app layer owns authentication and secure token storage (Android Keystore /
EncryptedSharedPreferences). Initialize the capture runtime after the base URL is known:

```kotlin
CaptureRuntime.initialize(
    baseUrl = "http://10.0.2.2:3000/v1", // production uses HTTPS
    accessTokenProvider = { sessionStore.accessToken() },
)

NotificationSourceSyncScheduler.enqueue(this)
NotificationFlushScheduler.enqueue(this)
GmailSyncScheduler.enqueue(this)
```

On logout, call `CaptureRuntime.clear()`, clear `NotificationSourceAllowlist(this)` and
`FileNotificationOutbox(this)`, and cancel capture work if the user disables capture. The UI phase
adds the permission rationale screens (Notification Access, notifications, camera, microphone,
internet) required by TDD Bagian 8.3, plus the manual Gmail connect/sync actions.

Gmail connect flow for UI later:

1. Call `GmailSyncScheduler.requestAuthorizationUrl()` off the main thread.
2. Open the returned `authorizationUrl` in a Custom Tab/browser.
3. The backend handles `GET /v1/integrations/gmail/callback`, stores encrypted tokens, and exposes
   connection state through `GET /v1/integrations`. The device polls or refreshes that state; it
   never receives tokens.

## Build

Prerequisites: JDK 17+, Android SDK platform 36 and build-tools 36, `ANDROID_HOME` or
`ANDROID_SDK_ROOT` configured.

```bash
cd android
./gradlew :app:assembleDebug
# Windows PowerShell:
.\gradlew.bat :app:assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk` (ignored by git).

## Not in this area yet

- Compose UI, navigation shell, permission explanation screens, and chat/investment screens
- Room database and full offline cache/outbox migration
- Receipt camera/ML Kit OCR flow, speech recognition, local reminders, FCM
- Session/token storage implementation (app data layer)
- Gmail OAuth callback UI and connection status screen
