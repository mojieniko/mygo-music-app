<p align="center">
  <img src="./apple/App/Assets.xcassets/AppIcon.appiconset/icon_1024.png" width="112" alt="MyGo Music App Icon">
</p>

<h1 align="center">MyGo Music App</h1>

<p align="center">Let music and lyrics flow seamlessly from your hand to the living room.</p>

<p align="center">
  <a href="https://github.com/mojieniko/mygo-music-app/releases/latest"><img src="https://img.shields.io/github/v/release/mojieniko/mygo-music-app?style=flat-square&label=Release" alt="Latest release"></a>
  <a href="https://github.com/mojieniko/mygo-music-app/blob/main/LICENSE"><img src="https://img.shields.io/github/license/mojieniko/mygo-music-app?style=flat-square&label=License" alt="License"></a>
  <img src="https://img.shields.io/badge/iOS%20%2F%20iPadOS-16.0%2B-8a72d6?style=flat-square" alt="iOS / iPadOS 16.0+">
  <img src="https://img.shields.io/badge/tvOS-17.0%2B-1c1c1e?style=flat-square" alt="tvOS 17.0+">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Android%20TV-7.0%2B-0F9D58?style=flat-square" alt="Android TV 7.0+">
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <b>English</b>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#key-features">Key Features</a> ·
  <a href="#installation">Installation</a> ·
  <a href="#build-from-source">Build from Source</a>
</p>

<p align="center">
  Community native multi-platform clients inspired by <a href="https://github.com/egoist/mygo-music">MyGo Music</a>, covering <b>iPhone</b>, <b>iPad</b>, <b>Apple TV</b>, <b>Android</b>, and <b>Android TV</b>.<br>
  Bringing the open plugin ecosystem, local music library, and Apple Music-grade Now Playing & live lyrics experience to mobile and living-room devices.
</p>

## Screenshots

### iPhone (iOS 16 – 18)

<p align="center">
  <img src="./docs/screenshots/ios18-home.jpg" width="205" alt="iPhone iOS 16–18 Home">
  <img src="./docs/screenshots/ios18-player.jpg" width="205" alt="iPhone iOS 16–18 Now Playing">
  <img src="./docs/screenshots/ios18-lyrics.jpg" width="205" alt="iPhone iOS 16–18 Synced Lyrics">
  <img src="./docs/screenshots/ios18-stage.jpg" width="205" alt="iPhone iOS 16–18 Flow Stage">
</p>
<p align="center"><sub>iPhone (iOS 16 – 18) · Classic native tab bar, Now Playing view, bilingual synced lyrics, and Flow stage</sub></p>

### iPhone (iOS 26+ · Liquid Glass)

<p align="center">
  <img src="./docs/screenshots/ios26-home.jpg" width="205" alt="iPhone iOS 26+ Liquid Glass Home">
  <img src="./docs/screenshots/ios26-player.jpg" width="205" alt="iPhone iOS 26+ Now Playing">
  <img src="./docs/screenshots/ios26-lyrics.jpg" width="205" alt="iPhone iOS 26+ Synced Lyrics">
  <img src="./docs/screenshots/ios26-stage.jpg" width="205" alt="iPhone iOS 26+ Flow Stage">
</p>
<p align="center"><sub>iPhone (iOS 26+) · Native Liquid Glass floating tab bar and floating mini player bar</sub></p>

### iPad (iPadOS 16+ · Landscape Split)

<p align="center">
  <img src="./docs/screenshots/ipados-home.jpg" width="410" alt="iPadOS Landscape Dual-Card Home">
  <img src="./docs/screenshots/ipados-player.jpg" width="410" alt="iPadOS Landscape Centered Now Playing">
</p>
<p align="center">
  <img src="./docs/screenshots/ipados-lyrics.jpg" width="410" alt="iPadOS Landscape Split Synced Lyrics">
  <img src="./docs/screenshots/ipados-stage.jpg" width="410" alt="iPadOS Landscape Split Flow Stage">
</p>
<p align="center"><sub>iPadOS · Floating sidebar, widescreen 4-column album wall, centered Now Playing, and split lyrics / Flow stage</sub></p>

### Apple TV (tvOS 17+ · Living Room)

<p align="center">
  <img src="./docs/screenshots/tvos-home.jpg" width="410" alt="Apple TV Living-Room Home">
  <img src="./docs/screenshots/tvos-player.jpg" width="410" alt="Apple TV Now Playing">
</p>
<p align="center">
  <img src="./docs/screenshots/tvos-lyrics.jpg" width="410" alt="Apple TV Bilingual Synced Lyrics">
  <img src="./docs/screenshots/tvos-stage.jpg" width="410" alt="Apple TV Full-Screen Flow Stage">
</p>
<p align="center"><sub>Apple TV · Native 10-foot Home, Now Playing controls, bilingual lyrics, and full-screen Flow stage</sub></p>

### Android (Android 8.0+)

<p align="center">
  <img src="./docs/screenshots/android-home.jpg" width="205" alt="Android Mobile Home">
  <img src="./docs/screenshots/android-player.jpg" width="205" alt="Android Mobile Now Playing">
  <img src="./docs/screenshots/android-lyrics.jpg" width="205" alt="Android Mobile Bilingual Synced Lyrics">
  <img src="./docs/screenshots/android-stage.jpg" width="205" alt="Android Mobile Flow Stage">
</p>
<p align="center"><sub>Android · Floating tab bar & mini player, Now Playing view, bilingual synced lyrics, and Flow stage</sub></p>

### Android TV (Android 7.0+ · Living Room)

<p align="center">
  <img src="./docs/screenshots/androidtv-home.jpg" width="410" alt="Android TV Living-Room Home">
  <img src="./docs/screenshots/androidtv-player.jpg" width="410" alt="Android TV Now Playing">
</p>
<p align="center">
  <img src="./docs/screenshots/androidtv-lyrics.jpg" width="410" alt="Android TV Bilingual Synced Lyrics">
  <img src="./docs/screenshots/androidtv-stage.jpg" width="410" alt="Android TV Full-Screen Flow Stage">
</p>
<p align="center"><sub>Android TV · Jetpack Compose for TV, D-Pad remote focus system, bilingual lyrics, and full-screen Flow stage</sub></p>

## Key Features

### Native UI & Fluid Motion
- **Full-System Native Design**: Adapts across iOS 16 – 18 classic tab bars, iOS 26+ Liquid Glass, iPad landscape split view, Android floating bars (with output switching and hardware volume sync), and Apple TV / Android TV living-room layouts.
- **Effortless Playback Interaction**: Artwork-tinted backdrops, 1:1 spring-driven cover transitions and pull-to-dismiss; swipe the mini player to skip tracks, plus swipe actions and batch selection in lists.
- **Bilingual Lyrics & Rhythmic Stage**: Word- and line-by-line bilingual synced lyrics, instant scrub calibration, Lock Screen lyrics, and a multi-style 60fps Flow stage; offline downloads keep translations intact.

### High-Resolution Audio & Reliable Playback
- **Transparent Audio Quality**: Lossless direct output and high-sample-rate negotiation, showing true codec, bit depth, sample rate, and Bluetooth status, with separate Wi-Fi and Cellular quality settings.
- **Enhanced Local Lossless Parsing**: Reads embedded FLAC artwork, metadata, and lyrics, fixes Chinese encoding mojibake automatically, and supports `MP4 / AIFF / CAF` local files.
- **Dependable Streaming**: Simultaneous streaming and caching, gapless playback, single-track and album downloads, sleep timer, podcast resume memory, hot comments, and saving queues as playlists.

### Cross-Platform Ecosystem & Living-Room Integration
- **Apple System Integration**: Dynamic Island, Lock Screen, and Control Center controls with tap-to-open routing; scans shared Files folders, opens external audio and plugin archives, and supports Spotlight and keyboard shortcuts (`⌘P` / `⌘←` / `⌘→` / `⌘F`).
- **Living-Room Control**: Apple TV supports global Siri Remote Play/Pause and OLED idle protection; Android TV offers full D-Pad focus navigation and on-TV QR sign-in.
- **One-Tap Phone-to-TV Sync**: Both **iPhone** (**Settings → Sync to Apple TV**) and **Android** (**Settings → Sync to Living Room TV**) push plugins, sign-in sessions, and preferences over QR or LAN discovery.

### Open Plugins & Personalization
- **Open Plugin Ecosystem**: Built-in plugin engine supports community plugins and isolated web sign-in; all playable content comes strictly from user-configured plugins or local files.
- **Appearance & Alternate Icons**: Light, Dark, and System themes with 5 accent colors across all platforms, plus **MyGo Music / Apple Music** app icon switching under **Settings → Appearance** on Apple devices.

## Installation

Download packages from [Releases](https://github.com/mojieniko/mygo-music-app/releases):
- **iPhone / iPad**: `MyGoMusic.ipa` (iOS 16.0 / iPadOS 16.0+)
- **Apple TV**: `MyGoMusic-tvOS.ipa` (tvOS 17.0+, ships with a static 4K Top Shelf wallpaper compatible with free 7-day signing)
- **Android**: `MyGoMusic-Android.apk` (Android 8.0+ / API 26+, universal `arm64-v8a` & `armeabi-v7a`)
- **Android TV**: `MyGoMusic-AndroidTV.apk` (Android 7.0+ / API 24+, universal `arm64-v8a` & `armeabi-v7a`)

<details>
<summary><b>iPhone / iPad Sideloading Guide (TrollStore / Sideloadly / AltStore)</b></summary>

#### Option 1: TrollStore (Recommended, Permanent Signing)
For devices supporting [TrollStore](https://github.com/opa334/TrollStore) (iOS 16.0 – 16.6.1 / 17.0 or jailbroken devices):
1. Download the latest `MyGoMusic.ipa` on your device.
2. Open the system Share sheet and install directly with **TrollStore**.
3. If app icon or Dynamic Island caching occurs after an update, go to **TrollStore → Settings → Refresh App Registrations**.

#### Option 2: Desktop Sideloading Tools (Non-Jailbroken, iOS 16+)
Free Apple IDs require refreshing every 7 days; paid Apple Developer accounts last 1 year:
- **Sideloadly (Windows / macOS, Easiest Setup)**: Install [Sideloadly](https://sideloadly.io/), connect your device, drag `MyGoMusic.ipa` in, enter your Apple ID, and click **Start**. Before launching, trust the certificate in **Settings → General → VPN & Device Management** and enable **Developer Mode** under **Privacy & Security** if prompted.
- **AltStore / SideStore (Automated Refresh)**: Set up [AltStore](https://altstore.io/) or [SideStore](https://sidestore.io/) following their official guides, save `MyGoMusic.ipa` to the Files app, and tap `+` in **My Apps** to install (SideStore supports on-device refresh without a computer).
- **Other Signers (Feather, ESign, etc.)**: Import `MyGoMusic.ipa` and sign with your own certificate.

</details>

<details>
<summary><b>Apple TV Sideloading & Sync Guide</b></summary>

1. Install `MyGoMusic-tvOS.ipa` onto your Apple TV wirelessly using [Sideloadly](https://sideloadly.io/) or **Xcode** on macOS.
2. No tedious TV keyboard entry required: open **Settings → Sync to Apple TV** on iPhone (or **Settings → Sync to Living Room TV** on Android), scan the QR code or select your Apple TV on the local network to transfer plugins, sign-in sessions, and appearance preferences in one tap.
3. The package uses a single-app static 4K Top Shelf wallpaper so free 7-day signing works reliably without App Group extensions.

</details>

<details>
<summary><b>Android / Android TV Installation & Sync Guide</b></summary>

1. Download `MyGoMusic-Android.apk` (phones) or `MyGoMusic-AndroidTV.apk` (TV / boxes) and install directly or via `adb`:
   ```bash
   adb install -r MyGoMusic-Android.apk
   # or for TV
   adb install -r MyGoMusic-AndroidTV.apk
   ```
2. Supports **Android 8.0+ (API 26+)** on phones and **Android 7.0+ (API 24+)** on TV, both with universal `arm64-v8a` / `armeabi-v7a` binaries and an embedded QuickJS plugin engine.
3. Open **Settings → Sync to Apple TV** on iPhone, or **Settings → Sync to Living Room TV** on Android, to push plugins, cookies, and preferences to Apple TV / Android TV over LAN in one tap.

</details>

> [!TIP]
> When re-signing the iPhone / iPad app, keep the default Bundle ID (`com.egoist.mygomusic.ios`) so Dynamic Island tap-to-open, alternate app icons, and external file associations continue working properly.

### Quick Start

1. **Play Local Music Out of the Box**: iPhone / iPad reads the shared Files app folder directly; Android scans local audio automatically.
2. **Extend with Plugins**: Open **Settings → Plugins** to add a community plugin repository or import a `.zip` plugin archive for online catalogs.
3. **Zero-Typing TV Setup**: After launching Apple TV / Android TV for the first time, push plugins, accounts, and preferences from your phone in one tap.

## Repository Structure

```text
mygo-music-app/
├── apple/                 # iOS / iPadOS / tvOS native project (SwiftUI + Swift Package)
├── android/               # Android multi-module native project (Kotlin + Jetpack Compose)
│   ├── core/              # Shared core (QuickJS plugin engine, Media3 playback, lyrics & sync)
│   ├── mobile/            # Android phone client (Android 8.0+)
│   └── tv/                # Android TV client (Android 7.0+)
├── docs/screenshots/      # Preview screenshots
├── README.md              # Simplified Chinese documentation
├── README.en.md           # English documentation
└── LICENSE                # AGPL-3.0
```

## Build from Source

```bash
git clone https://github.com/mojieniko/mygo-music-app.git
cd mygo-music-app
```

### Apple Clients (iPhone / iPad / Apple TV)

Requires macOS with **Xcode 26+** installed:

- **Run in Xcode**: Open `apple/MyGoMusic.xcodeproj`, select your Signing Team under **Signing & Capabilities**, and run on a device or simulator.
- **Build IPA via CLI**:
  ```bash
  cd apple
  ./build-ipa.sh       # iOS / iPadOS -> MyGoMusic.ipa
  ./build-tvos-ipa.sh  # Apple tvOS   -> MyGoMusic-tvOS.ipa
  ```
- **Run Core Verifier & Unit Tests**:
  ```bash
  cd apple
  swift run MyGoMusicVerifier && swift test
  ```

### Android Clients (Mobile & TV)

Requires **JDK 17** and **Android SDK (API 35)**:

```bash
cd android
# Optional on macOS with Homebrew JDK 17:
# export JAVA_HOME=$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home
./gradlew :core:testDebugUnitTest :tv:testDebugUnitTest :mobile:testDebugUnitTest :mobile:assembleRelease :tv:assembleRelease
```

## Disclaimer

This project is a community-maintained multi-platform native client inspired by [egoist/mygo-music](https://github.com/egoist/mygo-music), covering **iOS / iPadOS / tvOS / Android / Android TV**, and is not affiliated with the upstream author or any music streaming service. All playable content is provided solely by user-configured plugins or local audio files.

This project is completely free and open source. Official builds are published exclusively via [GitHub Releases](https://github.com/mojieniko/mygo-music-app/releases) — watch out for unauthorized paid resales. Bug reports and feature suggestions are welcome in [Issues](https://github.com/mojieniko/mygo-music-app/issues).

## License

Licensed under [AGPL-3.0](./LICENSE).
