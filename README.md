# Habung — Panduan Instalasi & Setup Lingkungan

Dokumen ini hanya menjelaskan lingkungan yang sudah terpasang dan cara menjalankannya. Seluruh implementasi (backend API, logic, unit/E2E test, dan UI Android) sengaja belum ada dan akan dibangun sendiri.

## Isi repo saat ini

```
habung-app/
├── infra/     # docker-compose.yml (PostgreSQL 16 + Redis 7)
├── android/   # harness ekstraksi awal (Extract.kt, GmailSync.kt, MainActivity.kt, NotificationListener.kt)
├── src/, test/ # harness parser TypeScript lama
└── docs/      # PRD, SRS, TDD, materi brainstorming & spesifikasi lomba
```

## Tool yang sudah terpasang

| Tool | Lokasi / Versi |
|---|---|
| Node.js | `v22.22.3` (nvm-windows; juga tersedia 26.1.0, 18.20.6, 16.20.2) |
| pnpm | `12.30.1` |
| JDK | 21 di `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot` |
| Android SDK | `C:\Users\Brian\AppData\Local\Android\Sdk` |
| Android SDK packages | `platforms;android-36`, `build-tools;36.0.0`, `platform-tools` (`adb.exe`), `cmdline-tools`, `emulator` |
| Gradle wrapper | `android/`: Gradle 9.9.4, AGP 9.5.3, Kotlin bawaan 2.2.10 |
| Docker Desktop | `C:\Users\Brian\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe` |

Catatan:
- `scrcpy` belum terpasang; `adb` tersedia di `platform-tools`.
- Hindari JDK 25 yang mungkin ada di `PATH` — arahkan `JAVA_HOME` ke JDK 21 saat build Android.
- IDE yang dipakai VS Code (tanpa Android Studio).

## Database & Redis (Docker)

Container `habung-postgres` dan `habung-redis` sedang berjalan dengan status healthy dan data masih kosong (belum ada skema/tabel). Untuk menyalakan ulang kapan saja:

```bash
docker compose -f infra/docker-compose.yml -p habung-infra up -d
```

| Service | Host / Port | Kredensial / Database |
|---|---|---|
| PostgreSQL 16 | `localhost:5432` | user `habung`, password `habung`, db `habung` |
| Redis 7 | `localhost:6379` | tanpa password |

Contoh koneksi:
- `DATABASE_URL=postgresql://habung:habung@localhost:5432/habung?schema=public`
- `REDIS_URL=redis://localhost:6379`

Volume Postgres bernama `pgdata` (lihat `infra/docker-compose.yml`). MinIO/S3 opsional (contoh konfigurasi ter-comment di compose).

## Android

Build harness yang ada:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
cd android
.\gradlew.bat :app:assembleDebug --console=plain
# APK: android\app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Baseline `android/app/build.gradle.kts` memakai `applicationId = "id.habung.extracttest"`, `minSdk 26`, `targetSdk 36`, dan hanya dependency `play-services-auth:22.0.0`. Tambahkan dependency UI/network sendiri sesuai kebutuhan.

## TypeScript (root)

```bash
npm install
```

`package.json` berisi `"test": "node --test test/"`. Di Node 22, direktori tidak otomatis di-expand; jalankan file tes secara eksplisit jika perlu:

```bash
node --test test/ingest.test.ts
```
