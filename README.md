<p align="center">
  <img src="./apple/App/Assets.xcassets/AppIcon.appiconset/icon_1024.png" width="112" alt="MyGo Music App 图标">
</p>

<h1 align="center">MyGo Music App</h1>

<p align="center">让音乐与歌词，在掌心与客厅大屏间自然流动。</p>

<p align="center">
  <a href="https://github.com/mojieniko/mygo-music-app/releases/latest"><img src="https://img.shields.io/github/v/release/mojieniko/mygo-music-app?style=flat-square&label=Release" alt="Latest release"></a>
  <a href="https://github.com/mojieniko/mygo-music-app/blob/main/LICENSE"><img src="https://img.shields.io/github/license/mojieniko/mygo-music-app?style=flat-square&label=License" alt="License"></a>
  <img src="https://img.shields.io/badge/iOS%20%2F%20iPadOS-16.0%2B-8a72d6?style=flat-square" alt="iOS / iPadOS 16.0+">
  <img src="https://img.shields.io/badge/tvOS-17.0%2B-1c1c1e?style=flat-square" alt="tvOS 17.0+">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Android%20TV-7.0%2B-3DDC84?style=flat-square" alt="Android TV 7.0+">
</p>

<p align="center">
  <b>简体中文</b> | <a href="./README.en.md">English</a>
</p>

<p align="center">
  <a href="#界面预览">界面预览</a> ·
  <a href="#核心特性">核心特性</a> ·
  <a href="#下载与安装">下载与安装</a> ·
  <a href="#从源码构建">从源码构建</a>
</p>

<p align="center">
  <a href="https://github.com/egoist/mygo-music">MyGo Music</a> 的社区多端原生客户端，覆盖 <b>iPhone</b>、<b>iPad</b>、<b>Apple TV</b>、<b>Android 手机</b> 与 <b>Android TV</b>。<br>
  将开放插件生态、本地曲库与 Apple Music 级大封面及同步歌词体验，带到移动与客厅设备。
</p>

## 支持平台一览

| 平台 | 最低系统 | 安装包 | 适配亮点 |
| :--- | :--- | :--- | :--- |
| **iPhone** | iOS 16.0+ | `MyGoMusic.ipa` | 兼顾经典原生底栏与 iOS 26+ Liquid Glass、灵动岛联动、共享封面转场 |
| **iPad** | iPadOS 16.0+ | `MyGoMusic.ipa` | 原生悬浮侧边栏、宽屏专辑墙、横屏左右双栏歌词与律动舞台 |
| **Apple TV** | tvOS 17.0+ | `MyGoMusic-tvOS.ipa` | 10-Foot 客厅大屏界面、Siri Remote 实体键支持、4K Top Shelf、手机一键同步 |
| **Android 手机** | Android 8.0+ (API 26+) | `MyGoMusic-Android.apk` | 对标 iOS 26 悬浮交互、无损流播与输出设备切换、60fps 律动舞台、一键同步电视 |
| **Android TV** | Android 7.0+ (API 24+) | `MyGoMusic-AndroidTV.apk` | 10-Foot 客厅大屏、内嵌独立 QuickJS 插件引擎、Media3 无损流播、D-Pad 遥控器与手机一键同步 |

## 界面预览

### iPhone（iOS 16 – 18）

<p align="center">
  <img src="./docs/screenshots/ios18-home.jpg" width="205" alt="iPhone iOS 16–18 首页">
  <img src="./docs/screenshots/ios18-player.jpg" width="205" alt="iPhone iOS 16–18 大封面播放页">
  <img src="./docs/screenshots/ios18-lyrics.jpg" width="205" alt="iPhone iOS 16–18 双语同步歌词页">
  <img src="./docs/screenshots/ios18-stage.jpg" width="205" alt="iPhone iOS 16–18 流光律动舞台">
</p>
<p align="center"><sub>iPhone（iOS 16 – 18）· 原生经典底栏、大封面播放页、双语同步歌词与流光律动舞台</sub></p>

### iPhone（iOS 26+ · Liquid Glass）

<p align="center">
  <img src="./docs/screenshots/ios26-home.jpg" width="205" alt="iPhone iOS 26+ Liquid Glass 首页">
  <img src="./docs/screenshots/ios26-player.jpg" width="205" alt="iPhone iOS 26+ 大封面播放页">
  <img src="./docs/screenshots/ios26-lyrics.jpg" width="205" alt="iPhone iOS 26+ 双语同步歌词页">
  <img src="./docs/screenshots/ios26-stage.jpg" width="205" alt="iPhone iOS 26+ 流光律动舞台">
</p>
<p align="center"><sub>iPhone（iOS 26+）· 原生 Liquid Glass 悬浮底栏与浮空迷你播放条</sub></p>

### iPadOS（横屏分屏 · Liquid Glass）

<p align="center">
  <img src="./docs/screenshots/ipados-home.jpg" width="410" alt="iPadOS 横屏双联首页">
  <img src="./docs/screenshots/ipados-player.jpg" width="410" alt="iPadOS 横屏居中大封面播放页">
</p>
<p align="center">
  <img src="./docs/screenshots/ipados-lyrics.jpg" width="410" alt="iPadOS 横屏双栏同步歌词页">
  <img src="./docs/screenshots/ipados-stage.jpg" width="410" alt="iPadOS 横屏双栏流光律动舞台">
</p>
<p align="center"><sub>iPadOS · 悬浮侧边栏、宽屏四列专辑墙、居中大封面与横屏双栏歌词 / 流光舞台</sub></p>

### Apple TV（tvOS 17+ · 客厅大屏）

<p align="center">
  <img src="./docs/screenshots/tvos-home.jpg" width="410" alt="Apple TV 客厅大屏首页">
  <img src="./docs/screenshots/tvos-player.jpg" width="410" alt="Apple TV 大封面播放页">
</p>
<p align="center">
  <img src="./docs/screenshots/tvos-lyrics.jpg" width="410" alt="Apple TV 双语同步歌词页">
  <img src="./docs/screenshots/tvos-stage.jpg" width="410" alt="Apple TV 全屏流光律动舞台">
</p>
<p align="center"><sub>Apple TV · 原生 10-Foot 客厅首页、大封面播控、双语歌词与全屏流光律动舞台</sub></p>

### Android 手机（Android 8.0+）

<p align="center">
  <img src="./docs/screenshots/android-home.jpg" width="205" alt="Android 手机首页">
  <img src="./docs/screenshots/android-player.jpg" width="205" alt="Android 手机大封面播放页">
  <img src="./docs/screenshots/android-lyrics.jpg" width="205" alt="Android 手机双语同步歌词页">
  <img src="./docs/screenshots/android-stage.jpg" width="205" alt="Android 手机流光律动舞台">
</p>
<p align="center"><sub>Android 手机 · 悬浮导航栏与浮空迷你播放条、大封面播放页、双语同步歌词与流光律动舞台</sub></p>

### Android TV（Android 7.0+ · 客厅大屏）

<p align="center">
  <img src="./docs/screenshots/androidtv-home.jpg" width="410" alt="Android TV 客厅大屏首页">
  <img src="./docs/screenshots/androidtv-player.jpg" width="410" alt="Android TV 大封面播放页">
</p>
<p align="center">
  <img src="./docs/screenshots/androidtv-lyrics.jpg" width="410" alt="Android TV 双语同步歌词页">
  <img src="./docs/screenshots/androidtv-stage.jpg" width="410" alt="Android TV 全屏流光律动舞台">
</p>
<p align="center"><sub>Android TV · Jetpack Compose for TV、D-Pad 遥控器焦点体系、双语歌词与全屏流光律动舞台</sub></p>

## 核心特性

### 原生界面与流畅动效
- **全形态原生适配**：同时适配 iOS 16 – 18 经典底栏、iOS 26+ Liquid Glass 悬浮交互、iPadOS 悬浮侧边栏与横屏双栏分屏、Android 手机悬浮底栏与迷你播放条（含独立音频输出设备切换与物理音量键双向联动），以及 Apple TV / Android TV 客厅大屏布局。
- **丝滑播控体验**：专辑主色柔和渐变背景、1:1 共享封面弹性展开与跟手下拉收起；迷你播放条支持左右横滑切歌与长标题滚动，列表支持下拉刷新、左滑快捷操作与批量管理。
- **双语歌词与律动舞台**：支持逐行 / 逐字双语同步歌词、拖动进度即时校准、锁屏实时歌词，以及多风格 60fps 律动歌词舞台；离线下载同步保存译文。

### 高规格音质与可靠播放
- **音质透明可控**：支持无损直出与高采样率输出协商，基于真实音轨准确展示编码、位深、采样率与 `Hi-Res Lossless` 等格式徽标（蓝牙播放如实提示无线传输状态）；可为 Wi-Fi 与蜂窝网络分别设置音质偏好。
- **本地无损解析**：支持读取本地 FLAC 封面、元信息与内嵌歌词，内置中文标签乱码自动纠错，并扩展支持 `MP4 / AIFF / CAF` 等本地音频格式。
- **稳健流式与完整播放能力**：内置边下边播流式缓存、无缝切歌、单曲与整张专辑离线下载、睡眠定时、播客断点续播、热评浏览以及待播清单存为歌单。

### 跨端生态与大屏深度集成
- **iPhone / iPad 系统联动**：完整支持灵动岛、锁屏与控制中心控制及点击直达；自动扫描系统「文件」App 共享目录，支持外部音频与插件包直开；支持 Spotlight 恢复播放、桌面长按快捷方式及外接键盘快捷键（`⌘P` / `⌘←` / `⌘→` / `⌘F`）。
- **双端手机一键同步客厅电视**：Apple TV 支持 Siri Remote 全局播放/暂停键与 OLED 友好防休眠；Android 端（手机 / TV）采用独立 **QuickJS** 插件引擎（零 WebView 依赖）、**Media3 (ExoPlayer)** 无损流式缓存与真实信号路径，均提供 `arm64-v8a` / `armeabi-v7a` 双架构通用包。**iPhone**（**设置 → 同步到 Apple TV**）与 **Android 手机**（**设置 → 同步到客厅电视**）均可扫码或局域网自动发现，一键将插件、登录态与偏好同步至 Apple TV / Android TV。

### 开放插件与个性外观
- **开放插件生态**：内置插件引擎支持主流社区插件与独立网页登录会话；可播放内容完全由用户自行配置的插件或本地音频提供。
- **外观与图标定制**：全端支持浅色 / 深色 / 跟随系统外观与 5 套主题强调色；Apple 端额外支持在 **设置 → 外观** 中一键切换 **MyGo Music / Apple Music** 桌面图标。

## 下载与安装

前往 [Releases](https://github.com/mojieniko/mygo-music-app/releases) 下载对应安装包：
- **iPhone / iPad**：`MyGoMusic.ipa`（iOS 16.0 / iPadOS 16.0+）
- **Apple TV**：`MyGoMusic-tvOS.ipa`（tvOS 17.0+，默认纯静态 4K Top Shelf 壁纸，兼容免费 7 天签名）
- **Android 手机**：`MyGoMusic-Android.apk`（Android 8.0+ / API 26+，含 `arm64-v8a` 与 `armeabi-v7a` 双架构）
- **Android TV**：`MyGoMusic-AndroidTV.apk`（Android 7.0+ / API 24+，含 `arm64-v8a` 与 `armeabi-v7a` 双架构）

<details>
<summary><b>iPhone / iPad 侧载安装指南（TrollStore / Sideloadly / AltStore 等）</b></summary>

#### 方式一：TrollStore（推荐，永久免重签）
适用于支持 [TrollStore](https://github.com/opa334/TrollStore) 的设备（iOS 16.0 – 16.6.1 / 17.0 或已越狱设备）：
1. 在设备上下载最新 `MyGoMusic.ipa`。
2. 通过系统「分享」菜单选择 **TrollStore** 直接安装。
3. 覆盖升级后若遇到图标或灵动岛跳转异常，前往 **TrollStore → Settings → Refresh App Registrations** 刷新即可。

#### 方式二：电脑侧载工具（免越狱，通用 iOS 16+）
免费 Apple ID 签名需每 7 天续签一次，付费开发者账号有效期为 1 年：
- **Sideloadly（Windows / macOS，上手最简单）**：安装 [Sideloadly](https://sideloadly.io/) 并连接设备，拖入 `MyGoMusic.ipa` 输入 Apple ID 点击 **Start**；首次打开前前往 **设置 → 通用 → VPN 与设备管理** 信任证书，如提示需开启开发者模式则在 **设置 → 隐私与安全性 → 开发者模式** 中开启并重启。
- **AltStore / SideStore（支持自动续签）**：按 [AltStore](https://altstore.io/) 或 [SideStore](https://sidestore.io/) 指南装好商店端后，将 `MyGoMusic.ipa` 存至「文件」App，在 **My Apps** 点左上角 `+` 导入安装（SideStore 配置后可脱离电脑续签）。
- **其他签名工具（Feather / 爱思助手 / 轻松签等）**：直接导入 `MyGoMusic.ipa` 用自有证书签名安装。

</details>

<details>
<summary><b>Apple TV 侧载安装与同步指南</b></summary>

1. 使用 [Sideloadly](https://sideloadly.io/)（通过局域网无线配对）或 macOS 上的 **Xcode**，将 `MyGoMusic-tvOS.ipa` 签名并安装到 Apple TV。
2. 首次启动后无需在电视上手动输入插件链接或账号密码：在 iPhone 打开 **设置 → 同步到 Apple TV**（或在 Android 手机打开 **设置 → 同步到客厅电视**），扫码或在局域网列表中点选设备，即可一键同步已装插件、登录态与主题偏好。
3. 安装包默认内置纯静态 4K Top Shelf 首页壁纸，单应用结构兼容免费 7 天签名，无需额外配置应用组权限。

</details>

<details>
<summary><b>Android 手机 / Android TV 安装与同步指南</b></summary>

1. 下载对应安装包（手机选 `MyGoMusic-Android.apk`，电视/盒子选 `MyGoMusic-AndroidTV.apk`），直接安装或通过 `adb` 安装：
   ```bash
   adb install -r MyGoMusic-Android.apk
   # 或电视端
   adb install -r MyGoMusic-AndroidTV.apk
   ```
2. 手机端支持 **Android 8.0+ (API 26+)**，电视端支持 **Android 7.0+ (API 24+)**，均内置 `arm64-v8a` 与 `armeabi-v7a` 双架构与独立 QuickJS 插件引擎。
3. 在 iPhone 打开 **设置 → 同步到 Apple TV**，或在 Android 手机打开 **设置 → 同步到客厅电视**，通过扫码或局域网自动发现即可一键同步插件、会员 Cookie 与偏好至 Apple TV / Android TV。

</details>

> [!TIP]
> 侧载重签 iPhone / iPad 版时，建议保留默认 Bundle ID（`com.egoist.mygomusic.ios`），避免灵动岛点击直达、应用内切换桌面图标及外部文件直开失效。

## 仓库结构

```text
mygo-music-app/
├── apple/                 # iOS / iPadOS / tvOS 原生工程（SwiftUI + Swift Package）
├── android/               # Android 多模块原生工程（Kotlin + Jetpack Compose）
│   ├── core/              # 共享核心（QuickJS 插件引擎、Media3 播控、歌词与同步）
│   ├── mobile/            # Android 手机端（Android 8.0+）
│   └── tv/                # Android TV 端（Android 7.0+）
├── docs/screenshots/      # 界面预览截图
├── README.md              # 简体中文说明
├── README.en.md           # 英文说明
└── LICENSE                # AGPL-3.0 协议
```

## 从源码构建

```bash
git clone https://github.com/mojieniko/mygo-music-app.git
cd mygo-music-app
```

### Apple 端（iPhone / iPad / Apple TV）

需要安装了 **Xcode 26+** 的 macOS 环境：

- **Xcode 运行**：打开 `apple/MyGoMusic.xcodeproj`，在 **Signing & Capabilities** 选择你的开发团队后连接设备或模拟器运行。
- **命令行一键打 IPA**：
  ```bash
  cd apple
  ./build-ipa.sh       # iOS / iPadOS -> MyGoMusic.ipa
  ./build-tvos-ipa.sh  # Apple tvOS   -> MyGoMusic-tvOS.ipa
  ```
- **核心验证与单元测试**：
  ```bash
  cd apple
  swift run MyGoMusicVerifier && swift test
  ```

### Android 端（手机 + TV）

需要 **JDK 17** 与 **Android SDK (API 35)**：

```bash
cd android
# macOS Homebrew 用户如需指定 JDK 17，可先执行：
# export JAVA_HOME=$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home
./gradlew :core:testDebugUnitTest :tv:testDebugUnitTest :mobile:testDebugUnitTest :mobile:assembleRelease :tv:assembleRelease
```

## 项目关系

本项目是 [egoist/mygo-music](https://github.com/egoist/mygo-music) 的社区多端原生客户端（灵感与插件规范源自上游桌面端项目），覆盖 **iOS / iPadOS / tvOS / Android / Android TV**，与上游作者及任何音乐服务平台均无隶属或官方合作关系。音频内容完全由用户自行配置的插件或本地文件提供。

## 许可

本项目以 [AGPL-3.0](./LICENSE) 许可发布。
