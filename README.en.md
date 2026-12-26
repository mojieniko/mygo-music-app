<p align="center">
  <img src="./App/Assets.xcassets/AppIcon.appiconset/icon_1024.png" width="112" alt="MyGo Music for Apple App Icon">
</p>

<h1 align="center">MyGo Music for Apple</h1>

<p align="center">Let music and lyrics flow seamlessly in the palm of your hand.</p>

<p align="center">
  <a href="https://github.com/mojieniko/mygo-music-apple/releases/latest"><img src="https://img.shields.io/github/v/release/mojieniko/mygo-music-apple?style=flat-square&label=Release" alt="Latest release"></a>
  <a href="https://github.com/mojieniko/mygo-music-apple/blob/main/LICENSE"><img src="https://img.shields.io/github/license/mojieniko/mygo-music-apple?style=flat-square" alt="License"></a>
  <img src="https://img.shields.io/badge/iOS%20%2F%20iPadOS-16.0%2B-8a72d6?style=flat-square" alt="iOS / iPadOS 16.0+">
  <img src="https://img.shields.io/badge/tvOS-17.0%2B-1c1c1e?style=flat-square" alt="tvOS 17.0+">
  <img src="https://img.shields.io/badge/Swift-5.10-F05138?style=flat-square" alt="Swift 5.10">
</p>

<p align="center">
  <a href="./README.md">简体中文</a> | <b>English</b>
</p>

<p align="center">
  An unofficial iOS / iPadOS and Apple tvOS port of MyGo Music. Bringing the plugin ecosystem, local music library, Apple Music-style Now Playing experience, and live lyrics to Apple mobile and living-room devices, independently maintained by the community.
</p>

## Screenshots

### iPhone (iOS 16 – 18)

<p align="center">
  <img src="./docs/screenshots/ios18-home.jpg" width="205" alt="iPhone iOS 16–18 Home">
  <img src="./docs/screenshots/ios18-player.jpg" width="205" alt="iPhone iOS 16–18 Now Playing">
  <img src="./docs/screenshots/ios18-lyrics.jpg" width="205" alt="iPhone iOS 16–18 Synced Lyrics">
  <img src="./docs/screenshots/ios18-stage.jpg" width="205" alt="iPhone iOS 16–18 Flow Stage">
</p>
<p align="center"><sub>iPhone (iOS 16 – 18) · Classic native tab bar, Home & album wall, Now Playing artwork view, bilingual synced lyrics, and Flow rhythmic lyric stage</sub></p>

### iPhone (iOS 26+ · Liquid Glass)

<p align="center">
  <img src="./docs/screenshots/ios26-home.jpg" width="205" alt="iPhone iOS 26+ Liquid Glass Home">
  <img src="./docs/screenshots/ios26-player.jpg" width="205" alt="iPhone iOS 26+ Now Playing">
  <img src="./docs/screenshots/ios26-lyrics.jpg" width="205" alt="iPhone iOS 26+ Synced Lyrics">
  <img src="./docs/screenshots/ios26-stage.jpg" width="205" alt="iPhone iOS 26+ Flow Stage">
</p>
<p align="center"><sub>iPhone (iOS 26+) · Native Liquid Glass floating tab bar, floating mini player bar, Now Playing artwork view, bilingual lyrics, and Flow rhythmic lyric stage</sub></p>

### iPadOS (iPadOS 26+ · Widescreen Split & Liquid Glass)

<p align="center">
  <img src="./docs/screenshots/ipados-home.jpg" width="410" alt="iPadOS Landscape Dual-Card Home">
  <img src="./docs/screenshots/ipados-player.jpg" width="410" alt="iPadOS Landscape Centered Now Playing">
</p>
<p align="center">
  <img src="./docs/screenshots/ipados-lyrics.jpg" width="410" alt="iPadOS Landscape Split Synced Lyrics">
  <img src="./docs/screenshots/ipados-stage.jpg" width="410" alt="iPadOS Landscape Split Flow Stage">
</p>
<p align="center"><sub>iPadOS (iPadOS 26+) · Native Liquid Glass sidebar, widescreen vinyl Hero, full-width 4-column albums & multi-column tracks, 3-control floating mini bar, 516pt artwork view, and 41%:59% split lyrics / 60pt Flow stage</sub></p>

### Apple TV (tvOS 17+ · Living-Room Native Experience)

<p align="center">
  <img src="./docs/screenshots/tvos-topshelf.jpg" width="410" alt="Apple TV Static 4K Top Shelf Wallpaper">
  <img src="./docs/screenshots/tvos-artist.jpg" width="410" alt="Apple TV Seamless Artist Hero">
</p>
<p align="center">
  <img src="./docs/screenshots/tvos-player.jpg" width="410" alt="Apple TV Now Playing with Lossless Signal Path">
  <img src="./docs/screenshots/tvos-album.jpg" width="410" alt="Apple TV Borderless Album Detail">
</p>
<p align="center"><sub>Apple TV (tvOS 17+) · Static 4K Top Shelf wallpaper, seamless edge-blended artist hero, Lossless / Hi-Res Lossless signal path badge, and borderless album detail layout</sub></p>

## Key Features

### Dual-Generation Native UI & Apple Music-Style Motion
- **System-Native Adaptation**: Built on native `UITabBarController` and `LNPopupController`, seamlessly supporting **iOS 16 – 18 classic tab bars**, **iOS 26+ Liquid Glass floating tab bars & mini player bars**, and **iPadOS 18/26 native `.tabSidebar`, aligned widescreen Home & details, 3-control mini player bar, and 41%:59% dual-pane split layouts**.
- **1:1 Shared Artwork Transitions**: Full-screen album artwork view, soft adaptive artwork-tinted gradient backdrop, pure UIKit high-stiffness spring physics for 1:1 cover expand and interactive pull-to-dismiss transitions, and fluid cover-to-lyrics switching.
- **Thoughtful Gestures & Smoothness**: Swipe horizontally on the mini player bar to skip directly to the next or previous track (preserving button/headphone 3-second rewind behavior), marquee scrolling for long titles, memory-only instant artwork rendering with async disk fallback, pull-to-refresh across browse pages, swipe actions, and multi-select batch operations.
- **Bilingual Synced Lyrics & Rhythmic Stage**: High-refresh `LazyVStack` line-by-line and word-by-word lyrics synchronization with translation alignment, a built-in multi-style **60fps rhythmic lyric stage (Flow, etc.)**, instant scrub-to-seek calibration, real-time Lock Screen lyrics, and standalone `.translation.lrc` persistence for offline downloads.

### High-Resolution Audio & Reliable Streaming Cache
- **Local Streaming Proxy Cache**: Built-in `AudioStreamProxy` supports simultaneous playback and caching with full HTTP 206 partial range resumption, EOF 416 handling, and strict write validation to prevent cache corruption.
- **Transparent Audio Signal Path**: Dynamic lossless format badges (FLAC, MP3, WAV, AAC, M4A, etc.), real-time audio signal path inspection, and independent audio quality settings for Wi-Fi and Cellular networks.
- **Complete Listening Capabilities**: Gapless playback, single-track and full-album offline downloads with background keep-alive, sleep timer, `.spokenAudio` podcast mode with resume-position memory, track-isolated hot comments, and saving the current queue as a playlist.

### Deep iOS / iPadOS Integration
- **System Media Integration**: Full support for Dynamic Island, Lock Screen, and Control Center controls with tap-to-open app routing.
- **Local Library & Files Integration**: Automatically scans shared folders in the iOS Files app and supports opening audio files or `.zip` plugin archives directly from other apps.
- **System Shortcuts**: Spotlight search playback recovery, Home Screen Quick Actions, global external keyboard shortcuts (`⌘P`, `⌘←`, `⌘→`, `⌘F`), portrait lock on iPhone, and full multi-orientation support on iPad.

### Native Apple tvOS Experience & Companion Sync
- **10-Foot Living-Room Interaction**: Full Siri Remote global ⏯ Play/Pause support, focus-driven navigation, context menus, OLED-friendly idle-timer control, and 6-second auto-hiding chrome in full-screen Flow stage.
- **High-Res Artwork & Visual Polish**: Whitelisted CDN high-res upgrades (`800` / `1080`) with concurrent caching, seamless 1:1 edge-blended artist heroes, Lossless / Hi-Res Lossless signal path sheets, and a single-app static 4K Top Shelf wallpaper compatible with free 7-day signing.
- **iPhone Companion Sync**: Scan a QR code or auto-discover over Bonjour via **Settings → Sync to Apple TV** on iPhone to push installed plugins, signed-in sessions, and preferences straight to your Apple TV.

### Modern Plugin Ecosystem & Personalization
- **Native & TypeScript Plugin Engine**: Powered by JavaScriptCore with automatic TypeScript transpilation (supporting ESM default and aliased imports) and isolated web sign-in sessions for custom sources; available content depends entirely on user-installed plugins.
- **Appearance Customization**: Light, Dark, and System appearance modes, 5 accent color presets, and one-tap alternate app icon switching (**MyGo Music / Apple Music**) inside **Settings → Appearance**.

## Download & Sideloading

Download the latest packages from [Releases](https://github.com/mojieniko/mygo-music-apple/releases/latest):
- **iOS / iPadOS**: `MyGoMusic.ipa` (requires **iOS 16.0 / iPadOS 16.0** or later)
- **Apple tvOS**: `MyGoMusic-tvOS.ipa` (requires **tvOS 17.0** or later; install via Sideloadly, AltStore, or Xcode wireless deployment — ships with a static 4K Top Shelf wallpaper using a single App ID for reliable 7-day free signing)

Since the app is not distributed on the App Store, install it via any of the sideloading methods below:

### Option 1: TrollStore (Recommended, Permanent Signing)
For devices supporting [TrollStore](https://github.com/opa334/TrollStore) (iOS 16.0 – 16.6.1 / 17.0 or jailbroken devices):
1. Download the latest `MyGoMusic.ipa` on your iPhone or iPad.
2. Open the system Share sheet and install directly with **TrollStore** — no 7-day re-signing required.
3. If app icon or Dynamic Island tap caching occurs after an update, open **TrollStore → Settings → Refresh App Registrations**.

### Option 2: Desktop Sideloading Tools (Non-Jailbroken, iOS 16+)
For stock iOS / iPadOS devices (free Apple IDs require refreshing every 7 days; paid Apple Developer accounts last 1 year):

- **Sideloadly (Windows / macOS, Easiest Setup)**
  1. Install [Sideloadly](https://sideloadly.io/) on your computer and connect your iPhone / iPad via USB.
  2. Drag `MyGoMusic.ipa` into Sideloadly, enter your Apple ID, and click **Start**.
  3. Before the first launch, trust your certificate in **Settings → General → VPN & Device Management**, and enable **Settings → Privacy & Security → Developer Mode** if prompted.
- **AltStore / SideStore (Automated Refresh)**
  1. Set up [AltStore](https://altstore.io/) or [SideStore](https://sidestore.io/) on your device following their official guides.
  2. Save `MyGoMusic.ipa` to the Files app, open AltStore / SideStore → **My Apps**, and tap `+` to install (SideStore supports on-device refreshes without a computer).
- **Other Signers (Feather, ESign, etc.)**
  - Import `MyGoMusic.ipa` and sign with your own certificate.

> [!TIP]
> When re-signing with a sideloading tool, keep the default Bundle ID (`com.egoist.mygomusic.ios`) or allow the tool to preserve entitlements so Dynamic Island tap-to-open, in-app icon switching, and file opening associations work properly.

## Build from Source

Requires macOS with Xcode installed:

```bash
git clone https://github.com/mojieniko/mygo-music-apple.git
cd mygo-music-apple
```

- **Run in Xcode**: Open `MyGoMusic.xcodeproj`, select your Signing Team under **Signing & Capabilities**, and run on a device or simulator.
- **Build IPA via CLI**:
  ```bash
  ./build-ipa.sh       # iOS / iPadOS -> MyGoMusic.ipa
  ./build-tvos-ipa.sh  # Apple tvOS   -> MyGoMusic-tvOS.ipa
  ```
- **Run Core Verifier & Unit Tests**:
  ```bash
  swift run MyGoMusicVerifier && swift test
  ```

## Disclaimer

This project is a community-maintained iOS / iPadOS port of [MyGo Music](https://github.com/egoist/mygo-music) and is not affiliated with the upstream author or any music streaming service. All playable content is provided by user-configured plugins or local audio files.

## License

Licensed under [AGPL-3.0](./LICENSE).
