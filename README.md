# Cat Contact

Aplikasi Android pencarian identitas nomor telepon dan deteksi spam berbasis crowdsourcing komunitas, dibangun dengan **Kotlin**, **XML (Material Design 3 + ViewBinding)**, arsitektur **MVVM + Repository**, serta **Firebase Realtime Database**.

Repositori: [https://github.com/FiqSky/CatContact](https://github.com/FiqSky/CatContact)

---

## Fitur Utama

- **Pencarian Identitas Nomor (`O(1)` Lookup):**
  - Normalisasi nomor otomatis melalui `PhoneNumberNormalizer` (menghapus simbol/spasi, mengubah awalan `08` menjadi `628`, menyaring USSD `*`/`#` dan nomor kurang dari 8 digit).
  - Tombol cepat **Clipboard** (dilengkapi proteksi non-teks/gambar agar tidak force close) dan **Pilih Kontak** yang langsung mengarahkan ke tab Kontak internal.
  - Menyimpan maksimal 10 riwayat pencarian terakhir secara lokal (`SearchHistoryManager`).
- **Halaman Detail Nomor (`SearchResultActivity`):**
  - Menampilkan **Nama Paling Populer (Top Tag)**, daftar seluruh tag komunitas beserta jumlah kontributornya, serta *hold-to-copy* pada nomor telepon.
  - Badge status keamanan (**Aman**, **Waspada**, **Terindikasi Spam**) dan kategori laporan terbanyak.
  - Tombol aksi cepat **Telepon**, **WhatsApp**, dan **Laporkan** (multi-kategori spam).
  - **Komentar Komunitas** (maksimal 1 komentar per kontributor per nomor) dengan lencana centang biru bagi kontributor yang telah menyinkronkan kontak.
- **Smart Delta Sync di Background (`ContactSyncManager`):**
  - Setelah izin `READ_CONTACTS` diberikan, sinkronisasi berjalan otomatis di background tanpa UI progress yang mengganggu.
  - Membandingkan kontak perangkat dengan cache lokal (`ContactSyncCache`) sehingga hanya kontak baru atau berubah nama yang diunggah per batch (100 kontak) dengan cooldown 6 jam.
- **Tab Kontak & Info Akun:**
  - Daftar kontak lokal dengan filter pencarian real-time; mengetuk kontak langsung membuka detail nomor.
  - Tab Info menampilkan kartu sapaan komunitas, ID kontributor (Firebase Anonymous Auth), pengubah alias, serta pengecekan versi aplikasi.
- **UX & Visual Modern:**
  - Splash screen native (`core-splashscreen`) dengan sapaan acak dan transisi lingkaran (`CircularReveal`) dari 5 titik acak (`SplashRevealHelper`).
  - Layar onboarding pertama kali berbasis **AppIntro** (`OnboardingActivity`) termasuk *prominent disclosure* izin kontak.
  - Navigasi bawah memakai **SmoothBottomBar** dengan transisi antar fragment yang halus, otomatis tersembunyi saat keyboard muncul, dan ketuk area luar input untuk menutup keyboard (`KeyboardUtils`).
- **Smart In-App Updater via GitHub Releases (`AppUpdateManager`):**
  - Mengecek rilis terbaru dari `FiqSky/CatContact` secara otomatis maupun manual dari tab Info.
  - Mengunduh APK langsung di dalam aplikasi dengan progress bar, cache APK lokal agar tidak mengunduh ulang, penanganan otomatis izin *"Izinkan dari sumber ini"* (Android 8+), serta fallback unduh via browser.

---

## Tech Stack

- **Bahasa:** Kotlin
- **UI:** XML murni, ViewBinding, Material Design 3, `androidx.core:core-splashscreen`, `AppIntro` (`6.3.1`), `SmoothBottomBar` (`1.7.9`)
- **Arsitektur:** MVVM + Repository Pattern, Kotlin Coroutines & StateFlow
- **Backend:** Firebase Anonymous Authentication & Firebase Realtime Database
- **Utilitas:** Gson (`2.15.0`)
- **SDK:** `minSdk = 24` (Android 7.0), `targetSdk = 36`, `compileSdk = 37`

---

## Struktur Proyek

```text
app/src/main/java/com/fiqsky/catcontact/
├── CatContactApp.kt                  # Application & AppContainer + trigger sync/cleanup
├── ads/
│   └── AdPlaceholderManager.kt       # Placeholder slot banner & interstitial
├── data/
│   ├── local/                        # AppPreferences, ContactSyncCache, SearchHistoryManager
│   ├── model/                        # Model data direktori, spam, komentar, analitik, update
│   ├── remote/                       # FirebaseService
│   └── repository/                   # AuthRepository & PhoneDirectoryRepository
├── sync/
│   └── ContactSyncManager.kt         # Smart Delta Sync & verifikasi kontributor
├── update/
│   └── AppUpdateManager.kt           # GitHub Releases checker, downloader, installer helper
├── ui/
│   ├── MainActivity.kt               # Host tab SmoothBottomBar, inset keyboard, splash reveal
│   ├── MainViewModel.kt
│   ├── onboarding/                   # OnboardingActivity (AppIntro)
│   ├── search/                       # SearchFragment, SearchResultActivity, adapter, dialog spam
│   ├── contacts/                     # ContactsFragment & LocalContactAdapter
│   ├── sync/                         # SyncInfoFragment
│   └── update/                       # AppUpdateBottomSheet
└── util/                             # PhoneNumberNormalizer, SplashRevealHelper, KeyboardUtils, dll.
```

---

## Struktur Firebase Realtime Database

- `phone_directory/{normalized_phone}/tags/{uid}` : `String`
- `phone_directory/{normalized_phone}/spam_reports/{uid}` : `{ category, timestamp }`
- `phone_directory/{normalized_phone}/comments/{uid}` : `{ sender_uid, sender_alias, is_verified, text, timestamp }`
- `phone_directory/{normalized_phone}/last_updated` : `Long`
- `phone_analytics/{normalized_phone}` : statistik pencarian, klik telepon/WhatsApp, laporan, komentar, dan hitungan harian
- `analytics_events/daily/{yyyy_MM_dd}` : agregasi aktivitas harian
- `users/{uid}` : `{ alias, contact_synced, last_sync, total_synced, total_searches, total_comments, total_spam_reports, last_active_at }`

Aturan keamanan tersedia di [`database.rules.json`](database.rules.json) (memblokir `.read` di root `phone_directory` dan memvalidasi panjang string serta kepemilikan UID).

---

## Konfigurasi & Build Lokal

1. **Clone repositori:**
   ```bash
   git clone https://github.com/FiqSky/CatContact.git
   ```
2. **Siapkan Firebase:**
   - Buat proyek di Firebase Console, aktifkan **Anonymous Authentication** dan **Realtime Database**.
   - Daftarkan aplikasi Android dengan package name **`com.fiqsky.catcontact`** lalu letakkan file `google-services.json` ke folder `app/`.
   - Sesuaikan `FIREBASE_DATABASE_URL` pada [`app/build.gradle.kts`](app/build.gradle.kts) jika menggunakan database URL berbeda.
   - Terapkan isi [`database.rules.json`](database.rules.json) ke **Realtime Database -> Rules** di Firebase Console.
3. **Build & Jalankan Unit Test:**
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```

---

## Cara Merilis Pembaruan (In-App Update)

1. Naikkan `versionCode` dan `versionName` di [`app/build.gradle.kts`](app/build.gradle.kts) (saat ini `versionCode = 1`, `versionName = "1.0"`).
2. Build APK release yang sudah ditandatangani (*signed APK*).
3. Buat **Release** baru di GitHub dengan tag versi baru (contoh: `v1.1`), tulis catatan rilis, lalu lampirkan file `.apk` sebagai asset rilis.
4. Aplikasi pengguna versi sebelumnya akan otomatis mendeteksi pembaruan dan menawarkan instalasi langsung dari dalam aplikasi.
