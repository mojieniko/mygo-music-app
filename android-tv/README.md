# MyGo Music Android TV

以 [MyGo Music Apple 端](https://github.com/mojieniko/mygo-music-apple) 为架构与视觉蓝本的 Android TV 原生客户端。

## 核心特性
- **Kotlin + Jetpack Compose for TV**（10-Foot 深色液态玻璃大屏体验，完整适配 D-Pad 遥控器与媒体键）
- **内嵌独立 QuickJS 插件引擎**（`quickjs-kt`，零 WebView 依赖，支持 ES2020 + `MyGoTypeScript.js` 自动转译 + `fetch` / `AbortController` / `MD5` / `AES-128-ECB/CBC` / `TextDecoder(gbk)` / `host.storage`）
- **AndroidX Media3 (ExoPlayer)**：FLAC / WAV / MP3 / AAC / M4A / M4S / HLS、`SimpleCache` HTTP Range 边下边播、Gapless 无缝衔接、真实采样率/位深信号路径、零权限 PCM FFT 律动采集
- **手机伴侣 100% 互通 Apple 版**：内置 Ktor CIO 局域网服务（默认端口 `8790`），支持 iPhone 版 MyGo Music 扫码一键直传插件源码、会员 Cookie 与偏好
- **双机兼容**：`minSdk = 24` + `arm64-v8a` / `armeabi-v7a` 双架构通用包，覆盖小米 Redmi X55（Android 9 / API 28）与斐讯 N1（Android 7.1.2 / API 25）

## 构建
```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest assembleDebug
```
