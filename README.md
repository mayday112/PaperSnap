# PaperSnap

**Retro-modern Android thermal camera & 1-bit darkroom for 58mm, 80mm, and 100mm Bluetooth thermal printers (ESC/POS, TSPL & BLE Cat).**

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](https://github.com/mayday112/PaperSnap/releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Latest Release](https://img.shields.io/github/v/release/mayday112/PaperSnap?include_prereleases&label=Release)](https://github.com/mayday112/PaperSnap/releases)
[![Build & Release](https://github.com/mayday112/PaperSnap/actions/workflows/android-build.yml/badge.svg)](https://github.com/mayday112/PaperSnap/actions/workflows/android-build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

🌐 **Language:** **English** | [Bahasa Indonesia](README.id.md)

PaperSnap turns your Android phone and an inexpensive Bluetooth receipt/thermal printer into a tactile instant camera—**inspired by the Fujifilm Instax Mini Evo**. Snap a photo or pick one from your gallery, preview the exact 1-bit monochrome dot output in real time, twist dual rotary dials for dithering and film effects, and pull the mechanical lever to eject a physical print on cheap thermal paper.

- **[Concept & Inspiration](#-concept--inspiration)**
- **[Workflow & How It Works](#-workflow--how-it-works)**
- **[Download & How to Use (For Users)](#-for-users-download--quick-start)**
- **[Features](#-features)**
- **[Troubleshooting](#-troubleshooting)**
- **[Developer & Community Guide](#-for-developers--contributors)**

---

## 💡 Concept & Inspiration

PaperSnap is **inspired by the [Fujifilm Instax Mini Evo](https://instax.com/mini_evo/)** hybrid instant camera—specifically its tactile, analog-meets-digital ritual:
- **Dual Rotary Dials:** Just like the Instax Mini Evo's physical Lens and Film dials, PaperSnap pairs a **DITHER** dial (4 thermal halftone algorithms) with a **FILM** dial (5 creative effects) with tactile haptic clicks.
- **Mechanical Print Lever & Ejection:** Instead of tapping a generic "Print" button, you **pull a mechanical print lever** and watch an upward Instax-style print ejection animation synced to real-time Bluetooth progress.
- **Shoot Digital, Print Selectively—on Affordable Paper:** Instant film cartridges are expensive, while 58mm/80mm/100mm thermal rolls cost pennies per roll. PaperSnap brings that joyful instant-camera experience to everyday Bluetooth mini, receipt, and label thermal printers, paired with a minimal **Graphite & Brass** rangefinder aesthetic.

---

## 🔄 Workflow & How It Works

### User Workflow

```mermaid
flowchart LR
    A["1. Capture or Pick<br/>(CameraX Multi-Lens / Photo Picker)"] --> B["2. Thermal Darkroom<br/>(Live 1-Bit WYSIWYG Preview)"]
    B --> C["3. Dial & Frame<br/>(Dither + Film Dials, Tone, Polaroid Caption)"]
    C --> D["4. Pull Print Lever<br/>(Instax-Style Ejection Animation)"]
    D --> E["5. Thermal Print<br/>(ESC/POS · TSPL · BLE Cat · 58 / 80 / 100mm)"]
```

1. **Capture or Import (`CameraScreen`)**: Frame your shot in **MONO** or **CLR** live preview with `3:4` (Instax), `1:1` (Square), or `FREE` guides across discovered physical lenses (*Ultrawide*, *Wide*, *Telephoto*, *Front*), adjust **Exposure (`EV`)**, and snap with the on-screen shutter or physical **Volume Up / Down** buttons — or pick an existing photo via Android's zero-permission Photo Picker.
2. **Preview & Style (`EditorScreen` — Thermal Darkroom)**: Pinch-to-zoom (up to `3.0×`) and drag directly on the preview to frame your shot. It renders in real time as an **exact 1-bit monochrome preview** (`384px`, `576px`, or `800px` wide) with **Thermal Gamma Lift** and global darkness calibration so what you see matches every dot burned onto thermal paper.
3. **Print (`ThermalPrintEngine`)**: Pulling the mechanical lever encodes the already-rendered 1-bit raster for your selected protocol (**ESC/POS SPP**, **TSPL SPP**, or **BLE Cat GATT**) and streams it while animating the print ejecting upward.

### Under the Hood (Image & Print Pipeline)

Every photo passes through a pure-Kotlin image and ESC/POS pipeline before hitting the printer:

```mermaid
flowchart TD
    S["Source Photo<br/>(CameraX / Photo Picker, max 1280px)"] --> T["1. Transform & Crop<br/>(Rotate, Mirror Flip, 3:4 / 1:1 / Free, Pinch-Zoom up to 3.0× & Pan)"]
    T --> R["2. Exact Dot-Width Resize<br/>(384px / 58mm · 576px / 80mm · 800px / 100mm)"]
    R --> G["3. Perceptual Grayscale & Tone<br/>(BT.601 Luma, Gamma Lift, Auto Contrast, Sharpness/Soft Focus, Film Effect)"]
    G --> D["4. 1-Bit Thermal Dithering<br/>(Floyd-Steinberg · Atkinson · 8×8 Bayer · Pure B&W + Darkness Bias)"]
    D --> O["5. Post-Dither Vector Overlays<br/>(Crisp Polaroid Border, Caption & Analog Date Stamp)"]
    O --> P["6. Live WYSIWYG Preview<br/>(MonochromeRaster → Preview Bitmap)"]
    O --> E["7. Multi-Protocol Encoding<br/>(ESC/POS GS v 0 · TSPL BITMAP · BLE Cat 0x51 0x78 + CRC-8)"]
    E --> B["8. Chunked Bluetooth Transport<br/>(Classic SPP RFCOMM or BLE GATT ae30/ae01, 32–1024B chunks + pacing)"]
```

- **Physical Lens Discovery & Hardware Controls (`PhysicalLensDiscovery`, `MainActivity`)**: Queries `CameraManager` sensor sizes and focal lengths to compute 35mm-equivalent focal lengths, classifying rear lenses into *Ultrawide*, *Wide*, and *Telephoto* (with logical zoom-ratio fallback on Android 11+ devices). Hardware **Volume Up / Down** keys act as a physical shutter via `LocalVolumeShutterController`.
- **Thermal Dot-Gain Calibration (`ThermalImagePipeline`, `UserSettings`)**: Applies **Thermal Gamma Lift** (default `1.35`) and a global **Darkness Calibration** bias (`-3` to `+3`, default `-1`) to keep prints faithful to the bright on-screen preview instead of over-darkening on 203 DPI thermal heads.
- **Post-Dither Crisp Typography (`ThermalImagePipeline`)**: The Polaroid frame, caption text, and analog date stamp (`'yy MM dd`) are composited **after** dithering so typography stays razor-sharp instead of turning into grainy dots.
- **Multi-Protocol Buffer-Safe Printing (`ThermalPrintEngine`, `BluetoothPrinterManager`, `BlePrinterManager`)**:
  - **ESC/POS (`EscPosEncoder`)**: Slices tall prints into `≤ 255`-row `GS v 0` raster bands over Classic Bluetooth SPP (with secure → insecure RFCOMM fallback).
  - **TSPL / TSPL2 (`TsplEncoder`)**: Generates `SIZE`/`DENSITY`/`BITMAP`/`PRINT` commands for 100mm/80mm/58mm shipping & label printers, with an optional bit-polarity inversion toggle for clone firmware.
  - **BLE Cat Printer (`CatPrinterEncoder`)**: Frames 384px LSB-first scanlines in `0x51 0x78` packets with CRC-8 (`0x07`) and streams over BLE GATT (`ae30` / `ae01`) with automatic MTU negotiation.

---

## 📱 For Users: Download & Quick Start

You do **not** need any coding knowledge to use PaperSnap.

### What You Need
1. An **Android phone** running **Android 8.0 (Oreo)** or newer.
2. Any supported **Bluetooth thermal printer**:
   - **ESC/POS Classic Bluetooth (SPP):** 58mm, 80mm, or 100mm receipt / mini POS printers (MPT, RPP, GP, XP, etc.).
   - **TSPL / TSPL2 Label (SPP):** 58mm, 80mm, or 100mm shipping/label printers (Xprinter, TSC, Munbyn, Blueprint, etc.).
   - **BLE Cat Printers (Bluetooth Low Energy):** Pocket mini printers such as **MX06, MX05, MX08, MX10, GB01, GB02, and GT01** *(no Android system pairing needed — scan directly inside PaperSnap!)*.

### Step 1 — Download & Install the App
1. Open the **[Releases page](https://github.com/mayday112/PaperSnap/releases)**.
2. Under the latest release, expand **Assets** and download the `.apk` file (for example, `PaperSnap-v0.0.1-release.apk` or `PaperSnap-v0.0.1-debug.apk`).
3. Tap the downloaded `.apk` file on your Android phone to install it.
4. If Android prompts you, enable **Allow from this source** (*Install unknown apps*) for your browser or file manager.

### Step 2 — Connect Your Thermal Printer
- **For Classic Bluetooth (ESC/POS or TSPL):** Turn on your printer, open **Android Settings → Bluetooth**, and pair it (default PIN is usually `0000` or `1234`).
- **For BLE Cat Printers (MX06 / GB01 / GT01):** Just power on the printer and turn on Bluetooth on your phone — no manual pairing required.

### Step 3 — Select Protocol, Printer & Run a Test Print
1. Open **PaperSnap** and tap the **Settings (gear)** icon.
2. Choose your **Printer Protocol & Transport**: `ESC/POS (SPP)`, `TSPL Label (SPP)`, or `BLE Cat (MX06)`.
3. Grant **Nearby Devices / Bluetooth** permission when asked (on Android 10–11, BLE scanning also requires Location permission).
4. Pick your paired printer from the list — or tap **Scan BLE** if using a BLE Cat Printer.
5. Choose your paper width: **58mm (384px)**, **80mm (576px)**, or **100mm (800px)** *(BLE Cat Printers are locked to 58mm / 384px)*.
6. Tap **Test Print** — your printer should print a PaperSnap calibration strip.

### Step 4 — Snap, Edit & Print
1. Frame a shot in the viewfinder (toggle **MONO / CLR**, adjust **EV** exposure, snap with the on-screen button or **Volume Up / Down**), or tap the **Gallery** icon to import any existing photo.
2. In the **Thermal Darkroom**, preview the exact 1-bit print before using paper:
   - **Pinch with two fingers** (up to `3.0×`) and **drag** directly on the preview to crop/reframe.
   - Turn the **DITHER** dial to pick a dot pattern (*Atkinson* is great for crisp thermal highlights).
   - Turn the **FILM** dial for creative looks (*Vignette*, *Film Grain*, *Soft Focus*, *Negative Invert*).
   - Adjust **Gamma Lift**, **Auto Contrast**, **Brightness / Contrast / Sharpness**, **Rotate / Flip**, or toggle a **Polaroid White Frame** with a custom caption and **Analog Date Stamp**.
3. **Pull the Print lever** and watch your photo eject!

---

## ✨ Features

- **Multi-Lens CameraX Viewfinder**
  - Automatic physical lens discovery (**Ultrawide**, **Wide**, **Telephoto**, **Front**) via `Camera2Interop`.
  - **Hardware Volume Shutter** (`Volume Up / Down` triggers capture without showing the system volume bar).
  - Live **MONO / CLR** viewfinder toggle, **Exposure Compensation (`EV`)** control with tap-to-reset, tap-to-focus, flash toggle, and `3:4` / `1:1` / `FREE` framing guides.
  - Zero-permission **Android Photo Picker** for importing gallery photos (no broad storage access required).
- **Tactile Thermal Darkroom**
  - Live **1-bit monochrome preview** rendered at exact printer dot width (`384px` / `576px` / `800px`).
  - **Pinch-to-zoom (up to `3.0×`) & drag** framing directly on the preview.
  - Dual rotary dials with haptic feedback:
    - **Dithering:** *Floyd-Steinberg*, *Atkinson*, *8×8 Ordered Halftone*, *Pure B&W*.
    - **Film Effects:** *Standard*, *Vignette*, *Film Grain*, *Soft Focus*, *Negative Invert*.
  - **Thermal Gamma Lift**, **Auto Contrast**, brightness/contrast/sharpness calibration, rotate/mirror flip, compare-with-original toggle, Polaroid frame with custom caption, and analog date stamp.
- **Pull-to-Print Lever & Ejection Animation**
  - Mechanical pull-to-print lever synced to live Bluetooth transmission progress.
- **Multi-Protocol Hardware Settings (Jetpack DataStore)**
  - **3 Printer Protocols:** **ESC/POS (SPP)**, **TSPL Label (SPP)** with bit-polarity invert toggle, and **BLE Cat Printer (`MX06 / GB01 / GT01`)** with built-in **Scan BLE** discovery.
  - Protocol-specific calibration **Test Print**.
  - **58mm / 80mm / 100mm** paper roll selector, **Thermal Darkness Calibration (`-3` to `+3`)**, **chunk size (`32–1024 B`)** and **inter-chunk delay (`0–200 ms`)** buffer tuning, and default camera lens preference.

---

## 🔧 Troubleshooting

| Problem | How to Fix |
| :--- | :--- |
| **Print comes out garbled, cut off, or stops halfway** | Budget mini thermal printers have small internal buffers. Go to **Settings → Paper & Buffer Tuning**, lower **Chunk Size** (e.g., `128 B` or `64 B`), and increase **Inter-Chunk Delay** (e.g., `40–80 ms`), then try **Test Print** again. |
| **Printer does not appear in PaperSnap** | Pair the printer in **Android Settings → Bluetooth** first, make sure Bluetooth is enabled, then tap the **Refresh** button in PaperSnap Settings. |
| **Print looks too dark or washed out** | Adjust **Thermal Darkness Calibration** (`-3` to `+3`) in Settings, tweak **Gamma Lift / Brightness / Contrast** in the Thermal Darkroom, or switch **DITHER** to **Atkinson**. |
| **100mm TSPL label printer prints inverted negative** | Go to **Settings → Paper, Darkness & Buffer** and toggle **Invert TSPL Bit Polarity** ON. |
| **BLE Cat Printer does not show up during Scan BLE** | Power on the printer, make sure Bluetooth is enabled (and Location permission is granted on Android 10–11), then tap **Scan BLE** in PaperSnap Settings with **BLE Cat (MX06)** selected. |
| **Cannot install the APK** | Make sure your device runs **Android 8.0+** and that *Install unknown apps* is enabled for the app you used to open the APK. |

---

## 🛠️ For Developers & Contributors

Contributions from the community are very welcome! Whether you want to add support for more printer protocols, improve image processing, localize the UI, or fix bugs, here is everything you need to get started.

### Tech Stack
- **Language:** Kotlin (`2.4.21`)
- **UI:** Jetpack Compose + Material 3
- **Camera:** AndroidX CameraX (`1.5.0`) with `Camera2Interop`
- **Navigation & State:** Navigation Compose, Lifecycle ViewModel, Kotlin Coroutines & Flow
- **Persistence:** Jetpack DataStore Preferences
- **Image Loading:** Coil Compose
- **Printing Engine:** Pure-Kotlin 1-bit Dithering + Multi-Protocol Encoders (**ESC/POS `GS v 0`**, **TSPL2 `BITMAP`**, **BLE Cat `0x51 0x78` + CRC-8**) over Classic Bluetooth SPP (`RFCOMM`) & BLE GATT (`ae30` / `ae01`)
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Robolectric

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # App entry point & hardware volume shutter controller
├── camera/                          # CameraX viewfinder, EV/MONO controls, Camera2Interop lens discovery
├── core/model/ThermalModels.kt      # PaperWidth, PrinterProtocol, DitherMode, CreativeEffect, UserSettings
├── data/settings/                   # Jetpack DataStore persistence
├── editor/                          # Thermal Darkroom UI, pinch/pan crop, tactile dials/lever, image pipeline
├── printer/                         # Dithering, ESC/POS, TSPL, Cat Printer encoders, SPP & BLE GATT managers
├── settings/                        # Hardware settings UI, printer protocol picker & ViewModel
└── ui/                              # Navigation graph & Graphite/Brass Material 3 theme
```

### Prerequisites
- **JDK 21** (Temurin / OpenJDK 21)
- **Android Studio** supporting **AGP `9.1.1`** and **Gradle `9.3.1`**
- **Android SDK 36** (Min SDK `26` / Target SDK `36`)

### Local Setup & Build

1. **Clone the repository**
   ```bash
   git clone https://github.com/mayday112/PaperSnap.git
   cd PaperSnap
   ```

2. **Generate a local `debug.keystore`**
   `app/build.gradle.kts` configures debug builds to sign with `${rootDir}/debug.keystore` (which is gitignored). Run this once in the project root:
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

3. **Run unit tests**
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

4. **Build a Debug APK**
   ```bash
   ./gradlew :app:assembleDebug
   ```
   The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Automated Releases (GitHub Actions)
Releases are automated via [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml):
- Triggered automatically when pushing a version tag (`v*`, e.g., `v1.0.0`) or manually via **Actions → Workflow Dispatch**.
- Runs `./gradlew :app:testDebugUnitTest` before packaging.
- If repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` are configured, it builds a **signed Release APK & AAB**; otherwise, it falls back to an installable **Debug APK** and publishes a GitHub Release with `SHA256SUMS.txt`.

### How to Contribute
1. **Fork** this repository and create a new branch from `main` (e.g., `feat/ble-cat-printer` or `fix/bluetooth-reconnect`).
2. Keep changes focused and follow Kotlin official code style (`kotlin.code.style=official`).
3. Add or update unit tests (see `app/src/test/java/com/example/printer/ThermalPrintEngineTest.kt`) and verify `./gradlew :app:testDebugUnitTest` passes.
4. Open a **Pull Request** describing what changed and—for UI or printing changes—include screenshots or test-print photos if possible.

### Ideas for Community Contributions
- **More Printer Protocols:** Additional BLE/Wi-Fi thermal printer protocols (e.g., PeriPage, Phomemo, Niimbot) alongside ESC/POS, TSPL, and BLE Cat.
- **Localization (i18n):** Translations for `strings.xml` (e.g., Bahasa Indonesia, Japanese, Spanish, etc.).
- **Printer Compatibility Matrix:** Community-tested printer models and recommended chunk size / delay settings.
- **Creative Darkroom Additions:** New halftone/dithering kernels, custom sticker/frame templates, or batch/collage strip printing.
- **Print History:** Optional local gallery of previously printed thermal snaps.

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details. You are free to use, modify, distribute, and build upon PaperSnap for personal or commercial projects.
