# PaperSnap

**Kamera thermal retro-modern & darkroom 1-bit untuk Android dan printer thermal Bluetooth 58mm, 80mm, serta 100mm (ESC/POS, TSPL & BLE Cat).**

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](https://github.com/mayday112/PaperSnap/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Latest Release](https://img.shields.io/github/v/release/mayday112/PaperSnap?include_prereleases&label=Release)](https://github.com/mayday112/PaperSnap/releases)
[![Build & Release](https://github.com/mayday112/PaperSnap/actions/workflows/android-build.yml/badge.svg)](https://github.com/mayday112/PaperSnap/actions/workflows/android-build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

🌐 **Bahasa:** [English](README.md) | **Bahasa Indonesia**

PaperSnap mengubah HP Android dan printer struk/thermal Bluetooth murah menjadi kamera instan yang taktil—**terinspirasi dari Fujifilm Instax Mini Evo**. Ambil foto langsung atau pilih dari galeri, lihat pratinjau titik hitam-putih 1-bit secara real-time, putar dua dial efek dithering dan film, lalu tarik tuas mekanis untuk mencetak foto di kertas thermal yang super terjangkau.

- **[Konsep & Inspirasi](#-konsep--inspirasi)**
- **[Alur Kerja & Cara Kerja](#-alur-kerja--cara-kerja)**
- **[Untuk Pengguna Awam: Download & Cara Pakai](#-untuk-pengguna-awam-download--cara-pakai)**
- **[Fitur Utama](#-fitur-utama)**
- **[Pemecahan Masalah (Troubleshooting)](#-pemecahan-masalah-troubleshooting)**
- **[Panduan Developer & Komunitas](#-untuk-developer--kontributor)**

---

## 💡 Konsep & Inspirasi

PaperSnap **terinspirasi dari kamera instan hybrid [Fujifilm Instax Mini Evo](https://instax.com/mini_evo/)**—terutama pengalaman fisik yang menggabungkan sentuhan analog dengan fleksibilitas digital:
- **Dua Rotary Dial Taktil:** Seperti dial *Lens* dan *Film* di Instax Mini Evo, PaperSnap menghadirkan dial **DITHER** (4 algoritma halftone thermal) dan dial **FILM** (5 efek kreatif) lengkap dengan getaran haptik di setiap putaran.
- **Tuas Print Mekanis & Animasi Ejeksi:** Alih-alih sekadar menekan tombol "Print" biasa, kamu **menarik tuas cetak mekanis** sambil melihat animasi foto keluar ke atas ala Instax yang sinkron dengan progres pengiriman Bluetooth.
- **Foto Digital, Cetak Selektif di Kertas Hemat:** Isi ulang film instan mahal, sedangkan gulungan kertas thermal 58mm/80mm/100mm harganya sangat terjangkau. PaperSnap membawa keseruan kamera instan ke printer thermal mini, struk, dan label Bluetooth sehari-hari, dibalut desain rangefinder minimalis **Graphite & Brass**.

---

## 🔄 Alur Kerja & Cara Kerja

### Alur Kerja Pengguna

```mermaid
flowchart LR
    A["1. Jepret atau Pilih Foto<br/>(Kamera Multi-Lensa / Galeri)"] --> B["2. Thermal Darkroom<br/>(Pratinjau 1-Bit WYSIWYG)"]
    B --> C["3. Putar Dial & Bingkai<br/>(Dial Dither + Film, Tone, Bingkai Polaroid)"]
    C --> D["4. Tarik Tuas Print<br/>(Animasi Ejeksi ala Instax)"]
    D --> E["5. Cetak Thermal<br/>(ESC/POS · TSPL · BLE Cat · 58 / 80 / 100mm)"]
```

1. **Jepret atau Impor (`CameraScreen`)**: Bidik foto dalam pratinjau langsung **MONO** atau **CLR** dengan panduan rasio `3:4` (Instax), `1:1` (Persegi), atau `FREE` menggunakan lensa fisik HP (*Ultrawide*, *Wide*, *Telephoto*, *Front*), atur **Exposure (`EV`)**, lalu jepret dengan tombol shutter layar atau tombol fisik **Volume Atas / Bawah** — atau pilih foto dari galeri lewat Android Photo Picker tanpa perlu izin akses seluruh penyimpanan.
2. **Pratinjau & Edit (`EditorScreen` — Thermal Darkroom)**: **Cubut dua jari (*pinch-to-zoom* hingga `3.0×`)** dan **geser** langsung di pratinjau untuk mengatur bingkai foto. Hasil dirender real-time sebagai **pratinjau 1-bit hitam-putih** (`384px`, `576px`, atau `800px`) dengan **Thermal Gamma Lift** dan kalibrasi kegelapan agar hasil cetak sesuai dengan layar.
3. **Cetak (`ThermalPrintEngine`)**: Menarik tuas mekanis akan meng-encode raster 1-bit sesuai protokol yang dipilih (**ESC/POS SPP**, **TSPL SPP**, atau **BLE Cat GATT**) dan mengirimnya sambil menampilkan animasi foto keluar ke atas.

### Cara Kerja di Balik Layar (Pipeline Gambar & Cetak)

Setiap foto melewati pipeline pemrosesan gambar dan ESC/POS murni Kotlin sebelum dikirim ke printer:

```mermaid
flowchart TD
    S["Foto Sumber<br/>(CameraX / Photo Picker, maks 1280px)"] --> T["1. Transformasi & Crop<br/>(Rotasi, Mirror Flip, 3:4 / 1:1 / Free, Pinch-Zoom 3.0× & Geser)"]
    T --> R["2. Resize Lebar Dot Presisi<br/>(384px / 58mm · 576px / 80mm · 800px / 100mm)"]
    R --> G["3. Grayscale Perseptual & Tone<br/>(Luma BT.601, Gamma Lift, Auto Contrast, Sharpness/Soft Focus, Efek Film)"]
    G --> D["4. Dithering Thermal 1-Bit<br/>(Floyd-Steinberg · Atkinson · 8×8 Bayer · Pure B&W + Bias Kegelapan)"]
    D --> O["5. Overlay Vektor Pasca-Dither<br/>(Bingkai Polaroid Tajam, Caption & Stempel Tanggal Analog)"]
    O --> P["6. Pratinjau WYSIWYG Langsung<br/>(MonochromeRaster → Preview Bitmap)"]
    O --> E["7. Encoding Multi-Protokol<br/>(ESC/POS GS v 0 · TSPL BITMAP · BLE Cat 0x51 0x78 + CRC-8)"]
    E --> B["8. Transport Bluetooth Bertahap<br/>(Classic SPP RFCOMM atau BLE GATT ae30/ae01, chunk 32–1024B + jeda)"]
```

- **Deteksi Lensa Fisik & Shutter Fisik (`PhysicalLensDiscovery`, `MainActivity`)**: Membaca ukuran sensor dan panjang fokus lewat `CameraManager` untuk menghitung ekuivalen 35mm dan mengelompokkan lensa ke *Ultrawide*, *Wide*, dan *Telephoto* (dengan fallback zoom logis di Android 11+). Tombol fisik **Volume Atas / Bawah** berfungsi sebagai shutter kamera via `LocalVolumeShutterController`.
- **Kalibrasi Thermal Dot-Gain (`ThermalImagePipeline`, `UserSettings`)**: Menerapkan **Thermal Gamma Lift** (default `1.35`) dan bias **Kalibrasi Kegelapan** (`-3` sampai `+3`, default `-1`) agar hasil cetak di head thermal 203 DPI tidak terlalu gelap dibanding pratinjau layar.
- **Tipografi Tajam Pasca-Dither (`ThermalImagePipeline`)**: Bingkai Polaroid, teks caption, dan stempel tanggal analog (`'yy MM dd`) digambar **setelah** proses dithering agar teks tetap tajam dan terbaca jelas di kertas thermal, bukan ikut berubah menjadi bintik-bintik.
- **Cetak Multi-Protokol Aman Buffer (`ThermalPrintEngine`, `BluetoothPrinterManager`, `BlePrinterManager`)**:
  - **ESC/POS (`EscPosEncoder`)**: Memotong gambar tinggi menjadi band `GS v 0` maksimal `255` baris lewat Classic Bluetooth SPP (dengan fallback RFCOMM secure → insecure).
  - **TSPL / TSPL2 (`TsplEncoder`)**: Menghasilkan perintah `SIZE`/`DENSITY`/`BITMAP`/`PRINT` untuk printer label/resi 100mm/80mm/58mm, lengkap dengan opsi balik polaritas bit untuk firmware kloning.
  - **BLE Cat Printer (`CatPrinterEncoder`)**: Membungkus baris piksel 384px LSB-first ke paket `0x51 0x78` dengan CRC-8 (`0x07`) dan mengirimnya via BLE GATT (`ae30` / `ae01`) dengan negosiasi MTU otomatis.

---

## 📱 Untuk Pengguna Awam: Download & Cara Pakai

Kamu **tidak perlu** mengerti coding untuk memakai PaperSnap.

### Yang Dibutuhkan
1. **HP Android** minimal **Android 8.0 (Oreo)** atau lebih baru.
2. Salah satu **printer thermal Bluetooth** yang didukung:
   - **ESC/POS Classic Bluetooth (SPP):** Printer struk / POS mini 58mm, 80mm, atau 100mm (MPT, RPP, GP, XP, dll.).
   - **TSPL / TSPL2 Label (SPP):** Printer label/resi 58mm, 80mm, atau 100mm (Xprinter, TSC, Munbyn, Blueprint, dll.).
   - **BLE Cat Printer (Bluetooth Low Energy):** Printer saku mini seperti **MX06, MX05, MX08, MX10, GB01, GB02, dan GT01** *(tidak perlu pairing manual di Pengaturan Android — cukup scan langsung di dalam PaperSnap!)*.

### Langkah 1 — Download & Install Aplikasi
1. Buka halaman **[Releases](https://github.com/mayday112/PaperSnap/releases)**.
2. Di rilis paling atas (terbaru), buka bagian **Assets** lalu download file `.apk` (misalnya `PaperSnap-v0.0.1-release.apk` atau `PaperSnap-v0.0.1-debug.apk`).
3. Buka file `.apk` yang sudah di-download di HP Android kamu untuk menginstall.
4. Jika muncul peringatan Android, izinkan **Install aplikasi tidak dikenal** (*Install unknown apps*) untuk browser/file manager yang kamu pakai.

### Langkah 2 — Hubungkan Printer Thermal
- **Untuk Classic Bluetooth (ESC/POS atau TSPL):** Nyalakan printer, buka **Pengaturan Android → Bluetooth**, lalu pairing printer kamu (PIN default umumnya `0000` atau `1234`).
- **Untuk BLE Cat Printer (MX06 / GB01 / GT01):** Cukup nyalakan printer dan aktifkan Bluetooth di HP — tidak perlu pairing manual.

### Langkah 3 — Pilih Protokol, Printer & Coba Test Print
1. Buka **PaperSnap** lalu ketuk ikon **Pengaturan (gerigi)**.
2. Pilih **Printer Protocol & Transport**: `ESC/POS (SPP)`, `TSPL Label (SPP)`, atau `BLE Cat (MX06)`.
3. Berikan izin **Perangkat di Sekitar / Bluetooth** saat diminta (di Android 10–11, pemindaian BLE juga membutuhkan izin Lokasi).
4. Pilih printer ter-pairing dari daftar — atau ketuk **Scan BLE** jika memakai BLE Cat Printer.
5. Pilih lebar kertas: **58mm (384px)**, **80mm (576px)**, atau **100mm (800px)** *(BLE Cat Printer otomatis terkunci di 58mm / 384px)*.
6. Ketuk **Test Print** — printer akan mencetak strip kalibrasi PaperSnap.

### Langkah 4 — Jepret, Edit & Cetak!
1. Ambil foto lewat viewfinder (atur mode **MONO / CLR**, kompensasi exposure **EV**, jepret lewat tombol layar atau **Volume Atas / Bawah**), atau ketuk ikon **Galeri** untuk memilih foto yang sudah ada.
2. Di **Thermal Darkroom**, atur tampilan foto sebelum dicetak:
   - **Cubit dua jari** (hingga `3.0×`) dan **geser** langsung di pratinjau untuk crop/atur framing.
   - Putar dial **DITHER** untuk memilih pola titik (*Atkinson* sangat bagus untuk detail terang di kertas thermal).
   - Putar dial **FILM** untuk efek kreatif (*Vignette*, *Film Grain*, *Soft Focus*, *Negative Invert*).
   - Atur **Gamma Lift**, **Auto Contrast**, **Brightness / Contrast / Sharpness**, **Putar / Mirror Flip**, atau aktifkan **Polaroid White Frame** lengkap dengan caption dan **Analog Date Stamp**.
3. **Tarik tuas Print** dan lihat fotomu tercetak!

---

## ✨ Fitur Utama

- **Viewfinder Multi-Lensa CameraX**
  - Deteksi otomatis lensa fisik (**Ultrawide**, **Wide**, **Telephoto**, **Front**) via `Camera2Interop`.
  - **Shutter Tombol Volume Fisik** (`Volume Atas / Bawah` langsung memotret tanpa memunculkan slider volume sistem).
  - Toggle pratinjau langsung **MONO / CLR**, kontrol **Exposure Compensation (`EV`)** dengan ketuk-untuk-reset, ketuk untuk fokus, flash, dan bingkai panduan `3:4` / `1:1` / `FREE`.
  - Impor foto galeri via **Android Photo Picker** (ramah privasi, tanpa izin baca seluruh penyimpanan).
- **Thermal Darkroom Taktil**
  - Pratinjau **1-bit hitam-putih real-time** pada lebar titik printer sebenarnya (`384px` / `576px` / `800px`).
  - **Pinch-to-zoom (hingga `3.0×`) & geser** langsung di atas pratinjau untuk framing.
  - Dua rotary dial dengan feedback haptik:
    - **Dithering:** *Floyd-Steinberg*, *Atkinson*, *8×8 Ordered Halftone*, *Pure B&W*.
    - **Efek Film:** *Standard*, *Vignette*, *Film Grain*, *Soft Focus*, *Negative Invert*.
  - **Thermal Gamma Lift**, **Auto Contrast**, kalibrasi brightness/contrast/sharpness, rotasi/mirror flip, tombol bandingkan dengan foto asli, bingkai Polaroid dengan caption, dan stempel tanggal analog.
- **Tuas Tarik Cetak & Animasi Ejeksi**
  - Tuas mekanis dengan progres animasi ejeksi foto yang tersinkronisasi ke pengiriman Bluetooth.
- **Pengaturan Perangkat Keras Multi-Protokol (Jetpack DataStore)**
  - **3 Protokol Printer:** **ESC/POS (SPP)**, **TSPL Label (SPP)** dengan opsi balik polaritas bit, dan **BLE Cat Printer (`MX06 / GB01 / GT01`)** dengan pemindaian **Scan BLE** bawaan.
  - **Test Print** kalibrasi sesuai protokol printer yang aktif.
  - Pilihan kertas **58mm / 80mm / 100mm**, **Kalibrasi Kegelapan Thermal (`-3` sampai `+3`)**, pengaturan **Chunk Size (`32–1024 B`)** & **Inter-Chunk Delay (`0–200 ms`)**, serta pilihan lensa kamera default.

---

## 🔧 Pemecahan Masalah (Troubleshooting)

| Masalah | Solusi |
| :--- | :--- |
| **Hasil cetak berantakan, terpotong, atau berhenti di tengah** | Printer thermal mini murah biasanya punya buffer kecil. Buka **Settings → Paper & Buffer Tuning**, turunkan **Chunk Size** (misal `128 B` atau `64 B`) dan naikkan **Inter-Chunk Delay** (misal `40–80 ms`), lalu coba **Test Print** lagi. |
| **Printer tidak muncul di PaperSnap** | Pastikan printer sudah di-pair terlebih dahulu di **Pengaturan Bluetooth Android** dan Bluetooth menyala, lalu tekan tombol **Refresh** di Settings PaperSnap. |
| **Hasil cetak terlalu gelap atau terlalu pudar** | Atur **Kalibrasi Kegelapan Thermal** (`-3` sampai `+3`) di Settings, sesuaikan **Gamma Lift / Brightness / Contrast** di Thermal Darkroom, atau ubah dial **DITHER** ke **Atkinson**. |
| **Printer label TSPL 100mm mencetak terbalik (negatif)** | Buka **Settings → Paper, Darkness & Buffer** lalu aktifkan **Invert TSPL Bit Polarity**. |
| **Printer BLE Cat tidak muncul saat Scan BLE** | Nyalakan printer, pastikan Bluetooth aktif (dan izin Lokasi aktif untuk Android 10–11), lalu ketuk **Scan BLE** di Settings PaperSnap dengan protokol **BLE Cat (MX06)** terpilih. |
| **Tidak bisa menginstall APK** | Pastikan HP menjalankan **Android 8.0+** dan opsi *Install unknown apps* sudah diizinkan untuk aplikasi pembuka APK. |

---

## 🛠️ Untuk Developer & Kontributor

Kontribusi dari komunitas sangat terbuka! Baik kamu ingin menambah dukungan protokol printer baru, menyempurnakan pemrosesan gambar, menambah bahasa, atau memperbaiki bug, berikut panduan memulainya.

### Tech Stack
- **Bahasa:** Kotlin (`2.4.21`)
- **UI:** Jetpack Compose + Material 3
- **Kamera:** AndroidX CameraX (`1.5.0`) + `Camera2Interop`
- **Navigasi & State:** Navigation Compose, Lifecycle ViewModel, Kotlin Coroutines & Flow
- **Penyimpanan Pengaturan:** Jetpack DataStore Preferences
- **Image Loading:** Coil Compose
- **Print Engine:** 1-bit Dithering Kotlin murni + Encoder Multi-Protokol (**ESC/POS `GS v 0`**, **TSPL2 `BITMAP`**, **BLE Cat `0x51 0x78` + CRC-8**) via Classic Bluetooth SPP (`RFCOMM`) & BLE GATT (`ae30` / `ae01`)
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Robolectric

### Struktur Proyek

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Entry point aplikasi & controller shutter tombol volume fisik
├── camera/                          # Viewfinder CameraX, kontrol EV/MONO, deteksi lensa Camera2Interop
├── core/model/ThermalModels.kt      # PaperWidth, PrinterProtocol, DitherMode, CreativeEffect, UserSettings
├── data/settings/                   # Penyimpanan preferensi Jetpack DataStore
├── editor/                          # UI Thermal Darkroom, pinch/pan crop, dial/tuas taktil, pipeline gambar
├── printer/                         # Dithering, encoder ESC/POS/TSPL/Cat Printer, manajer SPP & BLE GATT
├── settings/                        # UI & ViewModel pengaturan perangkat keras & pemilih protokol printer
└── ui/                              # Navigasi & tema Material 3 Graphite/Brass
```

### Prasyarat
- **JDK 21** (Temurin / OpenJDK 21)
- **Android Studio** yang mendukung **AGP `9.1.1`** dan **Gradle `9.3.1`**
- **Android SDK 36** (Min SDK `26` / Target SDK `36`)

### Setup Lokal & Build

1. **Clone repositori**
   ```bash
   git clone https://github.com/mayday112/PaperSnap.git
   cd PaperSnap
   ```

2. **Generate `debug.keystore` lokal**
   `app/build.gradle.kts` menandatangani build debug dengan `${rootDir}/debug.keystore` (yang masuk `.gitignore`). Jalankan sekali di folder root proyek:
   ```bash
   keytool -genkeypair -v \
     -keystore debug.keystore \
     -storepass android \
     -alias androiddebugkey \
     -keypass android \
     -keyalg RSA \
     -keysize 2048 \
     -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   ```

3. **Jalankan unit test**
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

4. **Build Debug APK**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Hasil APK akan tersedia di `app/build/outputs/apk/debug/app-debug.apk`.

### Rilis Otomatis (GitHub Actions)
Rilis dikelola otomatis melalui [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml):
- Berjalan otomatis saat push tag versi (`v*`, misalnya `v1.0.0`) atau secara manual lewat **Actions → Workflow Dispatch**.
- Menjalankan `./gradlew :app:testDebugUnitTest` sebelum mem-build APK.
- Jika secret repositori `KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD` dikonfigurasi, workflow akan menghasilkan **Release APK & AAB bertanda tangan**; jika tidak, workflow otomatis menghasilkan **Debug APK** yang siap diinstall beserta `SHA256SUMS.txt`.

### Cara Berkontribusi
1. **Fork** repositori ini lalu buat branch baru dari `main` (misal `feat/ble-cat-printer` atau `fix/bluetooth-reconnect`).
2. Jaga perubahan tetap fokus dan ikuti gaya penulisan resmi Kotlin (`kotlin.code.style=official`).
3. Tambahkan atau perbarui unit test (lihat `app/src/test/java/com/example/printer/ThermalPrintEngineTest.kt`) dan pastikan `./gradlew :app:testDebugUnitTest` lulus.
4. Buka **Pull Request** dengan penjelasan perubahan—untuk perubahan UI atau cetak, lampirkan screenshot atau foto hasil cetaknya bila memungkinkan.

### Ide Kontribusi Komunitas
- **Dukungan Protokol Printer Lain:** Protokol printer thermal BLE/Wi-Fi tambahan (misal PeriPage, Phomemo, Niimbot) selain ESC/POS, TSPL, dan BLE Cat.
- **Lokalisasi (i18n):** Terjemahan `strings.xml` ke Bahasa Indonesia, Jepang, Spanyol, dll.
- **Daftar Kompatibilitas Printer:** Daftar model printer yang sudah dites komunitas beserta rekomendasi *chunk size* & *delay*.
- **Fitur Darkroom Tambahan:** Algoritma dithering baru, template bingkai/stiker, atau cetak kolase strip.
- **Riwayat Cetak:** Galeri lokal opsional untuk menyimpan riwayat foto thermal yang pernah dicetak.

---

## 📄 Lisensi

Proyek ini dilisensikan di bawah **MIT License** — lihat file [LICENSE](LICENSE) untuk detail lengkapnya. Kamu bebas menggunakan, memodifikasi, mendistribusikan, dan mengembangkan PaperSnap untuk keperluan pribadi maupun komersial.
