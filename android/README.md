# MyGo Music Android（手机端 + TV 端）

[MyGo Music App](https://github.com/mojieniko/mygo-music-app) 的 Android 多模块原生工程，以同仓库 [`../apple`](../apple) Apple 端为架构与视觉蓝本构建。

## 模块结构
- **`:core`**：共享核心库（QuickJS 插件引擎、Media3 ExoPlayer 播控与无损流式缓存、LyricsEngine 双语逐字歌词、18 色相桶主色提取、OfflineDownloadStore、局域网伴侣同步服务与客户端、统一 SF Symbols 风格矢量图标）
- **`:mobile`**：Android 手机端（`minSdk = 26`，Android 8.0+，对标 iOS 26 界面、音频输出设备选择与信号路径、60fps 无边框律动舞台、物理音量双向联动与同步到客厅电视）
- **`:tv`**：Android TV 端（`minSdk = 24`，Android 7.0+，10-Foot 深色液态玻璃大屏体验、完整 D-Pad 遥控器焦点体系、手机一键同步）

## 构建与测试
```bash
# macOS Homebrew 用户如需指定 JDK 17，可先执行：
# export JAVA_HOME=$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home
./gradlew :core:testDebugUnitTest :tv:testDebugUnitTest :mobile:testDebugUnitTest :mobile:assembleRelease :tv:assembleRelease
```
