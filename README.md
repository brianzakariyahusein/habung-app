# habung-app

Dokumen produk di `docs/` (PRD, SRS, TDD). Implementasi baru mulai dari slice pertama di bawah.

## Harness ekstraksi value dari notifikasi & email

Feature test untuk pipeline ingestion TDD §6.3: membaca nilai transaksi (amount, arah, merchant, tanggal) secara otomatis dari notifikasi HP dan email.

- `src/extract.ts` — parser inti: format angka IDR (`Rp25.000`, `Rp 1.250.000`, `Rp15.000,00`), keyword arah (expense/income/tarik tunai), merchant, tanggal + confidence per field dengan bobot §6.4.
- `src/ingest.ts` — lapisan keputusan: `POSTED` / `PENDING_REVIEW` / `REJECTED` sesuai threshold (default 0.85) dan daftar package/sender yang diizinkan.
- `test/ingest.test.ts` — fixture notifikasi & email realistis (BCA, GoPay), menarik FR-022–025, FR-028–029, FR-031–033, FR-037, AC-05–08, AC-21.

Jalankan: `npm test` — tanpa dependensi (built-in test runner Node + type stripping TypeScript; butuh Node ≥ 22.18).

## Android test build (run di HP)

App barebones satu layar untuk ngetest fitur ekstraksi langsung di HP — logikanya port dari `src/` ke `android/app/src/main/java/id/habung/extracttest/Extract.kt`.

- Pakai manual: isi package/sender + teks (atau tap preset fixture), tekan **Extract** → tampil STATUS (POSTED/PENDING_REVIEW/REJECTED), amount, direction, merchant, tanggal, confidence per field, dan aggregate vs threshold 0.85.
- Real-time notifikasi: tap **Aktifkan akses notifikasi** → aktifkan izin *Notification access* untuk app ini → notifikasi masuk dari package yang diizinkan langsung diparse otomatis oleh `HabungNotificationListener` dan muncul di daftar atas (tersimpan di SharedPreferences, maks 50 entri).
- Real-time email: buka email di Gmail → **Share/Bagikan** → pilih **Habung Extract Test** → teks email langsung diparse sebagai email (`ACTION_SEND`).
- Allowed notifications: BCA (`com.bca`), myBCA, Livin' by Mandiri, BRImo, BNI Mobile, OCTO CIMB, Permata ME, Bank Jago, SeaBank, BYOND BSI, bale by BTN, Allo Bank, Jenius, BNC, GoPay, Gojek, DANA, OVO, ShopeePay, LinkAja, Flip. Daftar lengkap di `ALLOWED_PACKAGES` (`Extract.kt` / `src/ingest.ts`).
- Allowed email domains: `bca.co.id`, `gopay.com`, `bankmandiri.co.id`, `bri.co.id`, `bni.co.id`, `cimbniaga.co.id`, `permatabank.com`, `jago.com`, `seabank.co.id`, `bankbsi.co.id`, `btn.co.id`, `allobank.com`, `btpn.com`, `jenius.com`, `bankneocommerce.co.id`, `dana.id`, `ovo.id`, `shopeepay.co.id`, `linkaja.id`, `flip.id` (subdomain ikut diizinkan, mis. `notif.bankmandiri.co.id`).
- Build: `cd android` lalu `.\gradlew.bat assembleDebug` → `android\app\build\outputs\apk\debug\app-debug.apk`.
- Install ke HP: USB debugging nyala → `adb install -r android\app\build\outputs\apk\debug\app-debug.apk`; atau copy APK-nya ke HP lalu buka.
- Toolchain (sudah terpasang di mesin ini): Android SDK di `%LOCALAPPDATA%\Android\Sdk` (platform 36, build-tools 36), JDK 17+, Gradle via wrapper.