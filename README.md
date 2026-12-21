# TikScroll

**TikScroll** adalah aplikasi auto scroll Android untuk TikTok yang dirancang agar video benar-benar selesai diputar sebelum otomatis berpindah ke video berikutnya. Dibangun dengan Kotlin, Jetpack Compose, dan Material Design 3, seluruh pengaturan dan proses deteksi berjalan secara lokal di perangkat.

---

## Fitur Utama

### 1. Deteksi Durasi Video Berlapis & Anti Terpotong
- **Tunggu Video Benar-Benar Habis (aktif bawaan):** Menghindari video terpotong sebelum selesai dengan menunggu hingga 100% durasi plus jeda konfirmasi singkat sebelum menggulir.
- **Adaptasi Kecepatan & Lompat Durasi:** Menyesuaikan hitung mundur secara otomatis saat kecepatan putar diubah (0.25x–4.0x) atau saat pengguna menggeser menit video (seek/scrub).
- **Deteksi Loop Akurat:** Mengenali video yang selesai dan mengulang kembali ke `0:00`, sambil membedakan pengulangan alami dari gestur mundur manual.
- **Pengaman Konteks Cerdas:** Dapat menjeda otomatis saat komentar atau input teks terbuka, saat video dijeda, serta melewati siaran LIVE jika diaktifkan.
- **Opsi Jeda Sebelum Akhir Video:** Tersedia di layar Kontrol bila mode *Tunggu Video Benar-Benar Habis* dimatikan.

### 2. Smart Panel Mengambang (Always-On)
- Dapat disembunyikan menjadi pegangan tipis di tepi kiri atau kanan layar agar tidak mengganggu tontonan.
- Tetap siaga di layar dan otomatis melanjutkan pemantauan saat kembali ke TikTok atau setelah layanan tersambung ulang.
- Aksi cepat langsung dari panel: Play/Pause, Berikutnya, Sebelumnya, Suka (double-tap), pindah sisi tepi layar, serta pilihan mode otomatis atau interval cepat (10/15/20 detik).
- Mendukung mode ringkas, transparansi, peredupan otomatis saat idle, dan posisi aman setelah rotasi layar.

### 3. Kontrol Kecepatan & Kurva Gulir Mulus
- Tiga profil kurva bezier: **Sangat Mulus**, **Seimbang**, dan **Cepat**, lengkap dengan pratinjau kurva langsung.
- Pengaturan durasi transisi geser (`180–750 md`), jarak sapuan layar (`50–84%`), variasi posisi X alami, dan umpan balik haptik.
- Dilengkapi kartu simulator interaktif di dalam aplikasi untuk mencoba rasa transisi.

### 4. Gestur Tambahan
- **Goyang untuk Jeda (Shake-to-Pause):** Menghentikan auto scroll dengan dua puncak goyangan berurutan sesuai sensitivitas yang diatur.
- **Tombol Volume:** Volume Bawah untuk video berikutnya, Volume Atas untuk video sebelumnya (saat berada di aplikasi target).
- **Auto-Like Opsional:** Ketuk dua kali otomatis setiap *N* video yang ditonton.

### 5. Hemat Baterai & Kenyamanan Malam
- Tiga mode pemindaian adaptif: **Akurat** (`600 md`), **Eco Seimbang** (`1.1 dtk`), dan **Ultra Hemat** (`2.0 dtk`).
- Otomatis melonggarkan polling saat mode Penghemat Daya sistem aktif.
- Timer tidur otomatis, batas berhenti baterai rendah, jeda saat layar mati, dan **peredup layar OLED** untuk menonton di ruangan gelap.
- Mendukung **Mode Gelap** dan **Mode Terang** yang disinkronkan dengan ikon status bar.

---

## Cara Kerja Deteksi Durasi

TikScroll membaca progres video secara berurutan dari sumber yang paling akurat:

1. **MediaSession (`MediaSessionManager`):** Membaca durasi, posisi waktu, kecepatan putar, serta status putar/jeda secara eksak (memerlukan izin Akses Notifikasi opsional).
2. **Penanda Waktu di Layar:** Membaca pasangan teks waktu seperti `00:12 / 00:45`, `8 dari 30 detik`, atau dua stempel waktu yang sejajar pada baris yang sama.
3. **Estimasi `SeekBar` / `ProgressBar`:** Menghitung progres langsung dari bilah pemutar dan menahan *interval pintar cadangan* selama bilah progres masih aktif bergerak agar video tidak terpotong di tengah.
4. **Deteksi Loop Video:** Menangkap perpindahan posisi dari akhir video kembali ke awal (`0:00`) setelah konfirmasi agar tidak salah memicu saat pengguna mengulang manual.
5. **Interval Pintar Cadangan:** Digunakan hanya bila konten tidak menyediakan informasi durasi atau bilah progres (misalnya unggahan foto/carousel).

---

## Aplikasi TikTok yang Didukung

- `com.zhiliaoapp.musically` (TikTok Global)
- `com.ss.android.ugc.trill` (TikTok Regional/Asia)
- `com.zhiliaoapp.musically.go` (TikTok Lite)
- `com.ss.android.ugc.aweme` (Douyin / varian terkait)

Tersedia pula opsi untuk mengaktifkan auto scroll di semua aplikasi jika dimatikan filter *Hanya Aktif di TikTok*.

---

## Cara Menggunakan

1. Pasang dan buka **TikScroll**.
2. Aktifkan layanan **Aksesibilitas TikScroll** melalui tombol di Beranda atau pengaturan perangkat agar gestur gulir dan Smart Panel dapat bekerja.
3. *(Opsional, disarankan)* Aktifkan **Akses Notifikasi** di menu Kontrol untuk membuka deteksi durasi eksak berbasis `MediaSession`.
4. *(Opsional)* Kecualikan TikScroll dari optimasi baterai sistem agar layanan tidak mudah dimatikan di latar belakang.
5. Pilih profil cepat (**Santai**, **Cepat**, **Hemat**, atau **Malam OLED**) atau sesuaikan parameter secara manual, lalu buka TikTok dan tekan tombol Mulai.

---

## Izin & Privasi

- **`BIND_ACCESSIBILITY_SERVICE`:** Digunakan untuk mendeteksi aplikasi aktif, membaca posisi pemutar/penanda waktu pada layar TikTok, menampilkan Smart Panel mengambang, dan menjalankan gestur gulir/ketuk atas perintah pengguna.
- **`BIND_NOTIFICATION_LISTENER_SERVICE` *(opsional)*:** Digunakan semata-mata untuk memanggil `MediaSessionManager.getActiveSessions()` guna membaca durasi dan status putar video TikTok. Aplikasi **tidak** membaca, menyimpan, atau mengirim isi notifikasi maupun pesan.
- **`VIBRATE`:** Untuk umpan balik getar halus saat gestur otomatis atau manual dijalankan.
- **Penyimpanan Lokal:** Seluruh preferensi dan statistik disimpan lokal menggunakan Jetpack DataStore Preferences tanpa akun, server, maupun pengiriman data keluar.

---

## Teknologi & Struktur Proyek

- **Bahasa & UI:** Kotlin, Jetpack Compose, Material Design 3
- **Arsitektur:** MVVM + `StateFlow` / Kotlin Coroutines
- **Persistensi:** Jetpack DataStore Preferences
- **SDK:** `minSdk 24` | `targetSdk 37` | `compileSdk 37` | Java 11
- **Pengujian:** JUnit 4, Robolectric, `kotlinx-coroutines-test`

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Entry point & navigasi 4 tab (Beranda, Kontrol, Gestur, Baterai)
├── data/
│   ├── ScrollModels.kt                  # Model konfigurasi, preset, status runtime, daftar paket TikTok
│   └── ScrollPreferencesRepository.kt   # Penyimpanan preferensi atomik via DataStore
├── service/
│   ├── AutoScrollAccessibilityService.kt# Layanan inti auto scroll, timer, guard baterai & layar
│   ├── FloatingOverlayController.kt     # Smart Panel mengambang, pegangan tepi & peredup OLED
│   ├── MediaDurationListenerService.kt  # Pembacaan MediaSession eksak (lokal)
│   ├── ScrollGestureEngine.kt           # Generator gestur swipe bezier & double-tap like
│   ├── ScrollServiceState.kt            # State bus bersama antara UI dan layanan
│   ├── ShakePauseDetector.kt            # Detektor goyangan akselerometer dua puncak
│   └── VideoDurationDetector.kt         # Deteksi durasi berlapis & evaluator akhir video
└── ui/
    ├── MainViewModel.kt                 # State management UI dengan debounce penyimpanan
    ├── components/                      # Komponen UI bersama & simulator auto scroll
    ├── screens/                         # HomeScreen, ControlScreen, GestureScreen, BatteryScreen
    └── theme/                           # Tema Gelap & Terang Material 3

app/src/test/java/com/example/
├── TikScrollLogicTest.kt                # Pengujian parsing waktu, loop wrap, seek jump, & akhir video
├── ExampleRobolectricTest.kt            # Pengujian Robolectric
└── ExampleUnitTest.kt                   # Pengujian unit dasar
```

---

## Build & Pengujian

```bash
# Kompilasi aplikasi debug
./gradlew :app:assembleDebug

# Menjalankan seluruh pengujian unit lokal (JVM & Robolectric)
./gradlew :app:testDebugUnitTest
```

> **Catatan:** Aplikasi ini adalah utilitas independen dan tidak berafiliasi dengan, disponsori oleh, atau didukung oleh TikTok maupun ByteDance Ltd.
