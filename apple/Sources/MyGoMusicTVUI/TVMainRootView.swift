// TVMainRootView.swift
// Apple TV 顶层原生 TabView 根视图（自动呈现 tvOS 26/27 顶部悬浮 Liquid Glass 导航栏）
// 统一承载手机伴侣后台服务、大屏扫码登录、伴侣网页 Cookie 接管弹窗、插件权限增量审批与悬浮 Toast

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

/// Apple TV 屏幕防休眠策略纯函数：
/// 仅在前台活跃、正在播放且停留在正在播放主视觉面（封面/歌词/律动）时常亮，暂停/切离/退后台立即释放以保护 OLED 屏
public enum TVIdleTimerPolicy {
    public static func shouldDisableIdleTimer(
        isPlaying: Bool,
        isOnNowPlayingSurface: Bool,
        activePane: TVNowPlayingView.Pane,
        isSceneActive: Bool
    ) -> Bool {
        guard isSceneActive && isPlaying && isOnNowPlayingSurface else { return false }
        switch activePane {
        case .cover, .lyrics, .stage:
            return true
        case .queue, .comments:
            return false
        }
    }
}

public struct TVMainRootView: View {
    public enum RootTab: Int, Hashable {
        case home = 0
        case search = 1
        case library = 2
        case nowPlaying = 3
        case settings = 4
    }

    @EnvironmentObject private var app: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var companionHolder = CompanionHolder()

    @State private var selectedTab: RootTab
    @State private var showFullScreenNowPlaying: Bool
    @State private var nowPlayingPane: TVNowPlayingView.Pane
    @State private var initialSettingsSection: TVSettingsView.SectionTab
    @State private var hasAppliedLaunchArgs: Bool = false
    @State private var hasPrewarmedSearchTab: Bool = false

    public init() {
        let args = ProcessInfo.processInfo.arguments
        var tab: RootTab = .home
        var pane: TVNowPlayingView.Pane = .cover
        var section: TVSettingsView.SectionTab = .plugins
        var openNP = false
        for arg in args {
            if arg.hasPrefix("-MyGoTVTab:"),
               let raw = Int(arg.dropFirst("-MyGoTVTab:".count)),
               let parsed = RootTab(rawValue: raw) {
                tab = parsed
            } else if arg.hasPrefix("-MyGoTVPane:"),
                      let parsed = TVNowPlayingView.Pane(rawValue: String(arg.dropFirst("-MyGoTVPane:".count))) {
                pane = parsed
            } else if arg.hasPrefix("-MyGoTVSettingsSection:"),
                      let parsed = TVSettingsView.SectionTab(rawValue: String(arg.dropFirst("-MyGoTVSettingsSection:".count))) {
                section = parsed
            } else if arg == "-MyGoTVOpenNowPlaying" {
                openNP = true
            }
        }
        _selectedTab = State(initialValue: tab)
        _nowPlayingPane = State(initialValue: pane)
        _initialSettingsSection = State(initialValue: section)
        _showFullScreenNowPlaying = State(initialValue: openNP)
    }

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        let companion = companionHolder.ensureServer(app: app)

        ZStack(alignment: .top) {
            // 最底层 100% 不透明纯深色防透穿幕布：彻底阻断 tvOS TabView 交叉淡入淡出瞬间透出系统背景/边缘闪色
            Color(red: 0.045, green: 0.05, blue: 0.07)
                .ignoresSafeArea()

            TabView(selection: $selectedTab) {
                TVHomeView(showNowPlaying: $showFullScreenNowPlaying)
                    .tabItem {
                        Label(I18n.t("Home"), systemImage: "house.fill")
                    }
                    .tag(RootTab.home)

                TVSearchView(showNowPlaying: $showFullScreenNowPlaying)
                    .tabItem {
                        Label(I18n.t("Search"), systemImage: "magnifyingglass")
                    }
                    .tag(RootTab.search)

                TVLibraryView(showNowPlaying: $showFullScreenNowPlaying)
                    .tabItem {
                        Label(I18n.t("Library"), systemImage: "music.note.list")
                    }
                    .tag(RootTab.library)

                TVNowPlayingView(
                    player: app.player,
                    selectedPane: $nowPlayingPane,
                    isFullScreenModal: false,
                    isSurfaceVisible: selectedTab == .nowPlaying && !showFullScreenNowPlaying,
                    onDismiss: nil,
                    onRequestFullScreen: { showFullScreenNowPlaying = true },
                    onGoHome: { selectedTab = .home }
                )
                .tabItem {
                    Label(I18n.t("Now Playing"), systemImage: "waveform")
                }
                .tag(RootTab.nowPlaying)

                TVSettingsView(companion: companion, initialSection: initialSettingsSection)
                    .tabItem {
                        Label(I18n.t("Settings"), systemImage: "gearshape.fill")
                    }
                    .tag(RootTab.settings)
            }
            .tint(accent)
            #if os(tvOS)
            .onPlayPauseCommand {
                handleGlobalPlayPause()
            }
            #endif

            // 底部居中液态玻璃 Toast 提示：避让顶部悬浮 TabBar 与右上角系统通知条，100% 零遮挡
            VStack {
                Spacer(minLength: 0)
                if let toast = app.toastMessage, !toast.isEmpty {
                    HStack(spacing: 14) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 24))
                            .foregroundStyle(accent)
                        Text(toast)
                            .font(.system(size: 24, weight: .semibold))
                            .foregroundStyle(.white)
                            .lineLimit(2)
                    }
                    .padding(.horizontal, 34)
                    .padding(.vertical, 18)
                    .tvGlassSurface(cornerRadius: 30, strokeOpacity: 0.24)
                    .shadow(color: .black.opacity(0.45), radius: 26, y: 12)
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.bottom, 44)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
            .allowsHitTesting(false)
            .animation(.spring(response: 0.32, dampingFraction: 0.84), value: app.toastMessage)
        }
        .preferredColorScheme(.dark)
        .tvFullScreenNowPlaying(isPresented: $showFullScreenNowPlaying) {
            TVNowPlayingView(
                player: app.player,
                selectedPane: $nowPlayingPane,
                isFullScreenModal: true,
                isSurfaceVisible: showFullScreenNowPlaying,
                onDismiss: { showFullScreenNowPlaying = false }
            )
            .environmentObject(app)
        }
        // 大屏原生扫码登录弹窗（酷狗概念版 / 网易云等 host.signInPrompt 扫码直连）
        .sheet(isPresented: Binding(
            get: { app.isSignInSheetPresented && app.activeWebSignInRequest == nil && app.activeExternalAuthURL == nil },
            set: { if !$0 { app.dismissSignInSheet() } }
        )) {
            TVSignInQRModal(accent: accent)
                .environmentObject(app)
        }
        // 手机伴侣网页 Cookie / 外部 OAuth 接管弹窗（攻克 tvOS 无 WKWebView 限制）
        .sheet(isPresented: Binding(
            get: { app.activeWebSignInRequest != nil || app.activeExternalAuthURL != nil },
            set: {
                if !$0 {
                    if let req = app.activeWebSignInRequest {
                        app.cancelWebSignIn(requestID: req.id)
                    }
                    if app.activeExternalAuthURL != nil {
                        app.activeExternalAuthURL = nil
                        app.dismissSignInSheet()
                    }
                }
            }
        )) {
            TVCompanionAuthModal(companion: companion, accent: accent)
                .environmentObject(app)
        }
        // 插件更新敏感权限增量审批弹窗
        .sheet(item: $app.pendingPluginUpdateApproval) { approval in
            TVPluginPermissionApprovalModal(approval: approval, accent: accent)
                .environmentObject(app)
        }
        .task {
            #if canImport(UIKit)
            lockOpaqueDarkWindowBackdrop()
            app.cachedArtworkImageProvider = { rawURL in
                TVArtworkCache.shared.cachedImage(rawURLString: rawURL, pixelSize: 512)
            }
            #endif
            _ = companion.start(preferredPort: 8790)
            await app.waitUntilStartupReady()
            await applyLaunchArgumentsIfNeeded()
            #if os(tvOS)
            // 首页渲染稳定后静默预热搜索 Tab 的原生 UISearchController 与系统横排字母键盘，避免首次滑入搜索页时冷启黑屏卡顿
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: 1_200_000_000)
                prewarmSearchTabIfNeeded()
            }
            #endif
        }
        .onOpenURL { url in
            app.handleDeepLink(url)
        }
        .onChange(of: selectedTab) { _, _ in
            #if canImport(UIKit)
            lockOpaqueDarkWindowBackdrop()
            #endif
            updateIdleTimerPolicy()
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                // Apple TV 从屏保/后台恢复时自动巡检伴侣监听健康态与局域网 IP，杜绝假绿灯死端口
                _ = companion.ensureHealthy(preferredPort: 8790)
            }
            updateIdleTimerPolicy()
        }
        .onChange(of: app.player.isPlaying) { _, _ in
            updateIdleTimerPolicy()
        }
        .onChange(of: showFullScreenNowPlaying) { _, _ in
            updateIdleTimerPolicy()
        }
        .onChange(of: nowPlayingPane) { _, _ in
            updateIdleTimerPolicy()
        }
        .onDisappear {
            #if os(tvOS)
            UIApplication.shared.isIdleTimerDisabled = false
            #endif
        }
        .onChange(of: app.isNowPlayingPresented) { _, presented in
            if presented {
                showFullScreenNowPlaying = true
                app.isNowPlayingPresented = false
            }
        }
        .onChange(of: app.pendingTVTopShelfRoute) { _, route in
            guard let route else { return }
            switch route {
            case .playTrack, .resumePlayback:
                break
            case .dailyMix(let autoplay):
                selectedTab = .home
                if !autoplay {
                    showFullScreenNowPlaying = false
                }
            case .openLibrary:
                selectedTab = .library
                showFullScreenNowPlaying = false
            case .openTab(let tab, let section):
                showFullScreenNowPlaying = false
                switch tab.lowercased() {
                case "search": selectedTab = .search
                case "library": selectedTab = .library
                case "nowplaying", "now-playing": selectedTab = .nowPlaying
                case "settings":
                    if let sec = section, let parsed = TVSettingsView.SectionTab(rawValue: sec) {
                        initialSettingsSection = parsed
                    }
                    selectedTab = .settings
                default:
                    selectedTab = .home
                }
            case .openPlaylist, .openAlbum:
                break
            }
        }
    }

    // MARK: - 自动化测试与模拟器截图调试启动参数支持

    private func applyLaunchArgumentsIfNeeded() async {
        guard !hasAppliedLaunchArgs else { return }
        hasAppliedLaunchArgs = true

        let args = ProcessInfo.processInfo.arguments
        var requestedTab: RootTab?
        var requestedPane: TVNowPlayingView.Pane?
        var openNowPlaying = false
        var autoPlay = false
        var seekSeconds: TimeInterval?

        for arg in args {
            if arg.hasPrefix("-MyGoTVTab:"),
               let raw = Int(arg.dropFirst("-MyGoTVTab:".count)),
               let tab = RootTab(rawValue: raw) {
                requestedTab = tab
            } else if arg.hasPrefix("-MyGoTVPane:"),
                      let pane = TVNowPlayingView.Pane(rawValue: String(arg.dropFirst("-MyGoTVPane:".count))) {
                requestedPane = pane
            } else if arg.hasPrefix("-MyGoTVSettingsSection:"),
                      let sec = TVSettingsView.SectionTab(rawValue: String(arg.dropFirst("-MyGoTVSettingsSection:".count))) {
                initialSettingsSection = sec
            } else if arg == "-MyGoTVOpenNowPlaying" {
                openNowPlaying = true
            } else if arg == "-MyGoTVAutoPlay" {
                autoPlay = true
            } else if arg.hasPrefix("-MyGoTVSeek:"),
                      let sec = Double(arg.dropFirst("-MyGoTVSeek:".count)) {
                seekSeconds = sec
            }
        }

        if let requestedPane {
            nowPlayingPane = requestedPane
        }

        if autoPlay {
            var candidates: [Track] = []
            if let sections = app.homeBrowse?.sections {
                for s in sections {
                    if let tracks = s.tracks, !tracks.isEmpty {
                        candidates.append(contentsOf: tracks)
                    }
                }
            }
            if candidates.isEmpty {
                candidates = app.recentTracks + app.likedTracks
            }
            if candidates.isEmpty {
                // 若当前音源尚未返回歌曲，尝试切到本地音乐源并加载全部本地曲目
                if app.localSource.trackCount() > 0 {
                    app.switchSource(to: LocalMusicSource.sourceID)
                    try? await Task.sleep(nanoseconds: 350_000_000)
                    if let localHome = try? await app.localSource.home(),
                       let localTracks = localHome.sections?.compactMap(\.tracks).flatMap({ $0 }),
                       !localTracks.isEmpty {
                        candidates = localTracks
                    }
                }
            }
            if !candidates.isEmpty {
                app.player.playTrack(candidates, at: 0)
                if let seekSeconds, seekSeconds > 0 {
                    try? await Task.sleep(nanoseconds: 700_000_000)
                    app.player.seek(to: seekSeconds)
                }
            }
        }

        if let requestedTab {
            selectedTab = requestedTab
        }
        if openNowPlaying {
            showFullScreenNowPlaying = true
        }
    }

    #if canImport(UIKit)
    /// 锁定 UIWindow 及 UITabBarController 宿主视图为不透明深邃黑底，消除 tvOS Tab 切换过渡期左右边缘漏出系统灰绿底色
    private func lockOpaqueDarkWindowBackdrop() {
        let darkBG = UIColor(red: 0.045, green: 0.05, blue: 0.07, alpha: 1.0)
        for scene in UIApplication.shared.connectedScenes {
            guard let winScene = scene as? UIWindowScene else { continue }
            for window in winScene.windows {
                window.backgroundColor = darkBG
                window.rootViewController?.view.backgroundColor = darkBG
                applyDarkContainerBackground(window.rootViewController, color: darkBG)
            }
        }
    }

    #if os(tvOS)
    /// 在首页空闲时提前触达搜索 Tab 的 UISearchContainerViewController / 键盘子系统，兼顾原生字母键盘颜值与首次切换流畅度
    private func prewarmSearchTabIfNeeded() {
        guard !hasPrewarmedSearchTab, selectedTab != .search else { return }
        hasPrewarmedSearchTab = true
        let darkBG = UIColor(red: 0.045, green: 0.05, blue: 0.07, alpha: 1.0)
        for scene in UIApplication.shared.connectedScenes {
            guard let winScene = scene as? UIWindowScene else { continue }
            for window in winScene.windows {
                if let tabVC = findTabBarController(from: window.rootViewController),
                   let controllers = tabVC.viewControllers,
                   controllers.indices.contains(RootTab.search.rawValue) {
                    let searchVC = controllers[RootTab.search.rawValue]
                    searchVC.loadViewIfNeeded()
                    searchVC.view.backgroundColor = darkBG
                    applyDarkContainerBackground(searchVC, color: darkBG)
                }
            }
        }
    }

    private func findTabBarController(from vc: UIViewController?) -> UITabBarController? {
        guard let vc else { return nil }
        if let tab = vc as? UITabBarController { return tab }
        for child in vc.children {
            if let found = findTabBarController(from: child) { return found }
        }
        return nil
    }
    #endif

    private func applyDarkContainerBackground(_ vc: UIViewController?, color: UIColor, depth: Int = 0) {
        guard let vc else { return }
        #if os(tvOS)
        let isSearchContainer = vc is UISearchContainerViewController
        #else
        let isSearchContainer = false
        #endif
        if depth <= 2 || vc is UITabBarController || vc is UINavigationController || isSearchContainer {
            vc.view.backgroundColor = color
        }
        for child in vc.children {
            applyDarkContainerBackground(child, color: color, depth: depth + 1)
        }
    }
    #endif

    private func handleGlobalPlayPause() {
        if app.player.currentTrack != nil {
            app.player.togglePlay()
            return
        }
        var candidates: [Track] = []
        if let sections = app.homeBrowse?.sections {
            for section in sections {
                if let tracks = section.tracks, !tracks.isEmpty {
                    candidates = tracks
                    break
                }
            }
        }
        if candidates.isEmpty { candidates = app.recentTracks }
        if candidates.isEmpty { candidates = app.likedTracks }
        if !candidates.isEmpty {
            _ = TVPlaybackHelper.playAll(candidates, app: app)
        }
    }

    private func updateIdleTimerPolicy() {
        #if os(tvOS)
        let shouldKeepAwake = TVIdleTimerPolicy.shouldDisableIdleTimer(
            isPlaying: app.player.isPlaying,
            isOnNowPlayingSurface: showFullScreenNowPlaying || selectedTab == .nowPlaying,
            activePane: nowPlayingPane,
            isSceneActive: scenePhase == .active
        )
        if UIApplication.shared.isIdleTimerDisabled != shouldKeepAwake {
            UIApplication.shared.isIdleTimerDisabled = shouldKeepAwake
        }
        #endif
    }
}

@MainActor
private final class CompanionHolder: ObservableObject {
    private var server: TVCompanionServer?

    func ensureServer(app: AppModel) -> TVCompanionServer {
        if let server { return server }
        let created = TVCompanionServer(app: app)
        server = created
        return created
    }
}

// MARK: - 全局弹窗 1：大屏高清二维码扫码登录（支持酷狗概念版 / 网易云等插件）

private struct TVSignInQRModal: View {
    @EnvironmentObject private var app: AppModel
    let accent: Color

    var body: some View {
        let sourceName: String = {
            if let sid = app.signInTargetSourceID, let src = app.source(forID: sid) {
                return src.info().name
            }
            return app.activeSource.info().name
        }()

        ZStack {
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.78)

            HStack(spacing: 72) {
                if let qr = app.activeSignInPrompt?.qr, !qr.isEmpty {
                    TVQRCodeView(content: qr, size: 390)
                } else {
                    ZStack {
                        RoundedRectangle(cornerRadius: 30, style: .continuous)
                            .fill(Color.white.opacity(0.08))
                            .frame(width: 390, height: 390)
                        if app.isSigningIn {
                            ProgressView()
                                .scaleEffect(1.8)
                        } else {
                            Image(systemName: "qrcode.viewfinder")
                                .font(.system(size: 110))
                                .foregroundStyle(.white.opacity(0.45))
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 24) {
                    Text(sourceName)
                        .font(.system(size: 46, weight: .bold))
                        .foregroundStyle(.white)

                    Text(app.activeSignInPrompt?.text ?? I18n.t("Preparing sign-in…"))
                        .font(.system(size: 28, weight: .medium))
                        .foregroundStyle(.white.opacity(0.84))
                        .lineSpacing(8)
                        .frame(maxWidth: 680, alignment: .leading)

                    if let err = app.signInError, !err.isEmpty {
                        Text(err)
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundStyle(.orange)
                            .padding(20)
                            .background(
                                RoundedRectangle(cornerRadius: 18, style: .continuous)
                                    .fill(Color.orange.opacity(0.16))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                                            .strokeBorder(Color.orange.opacity(0.35), lineWidth: 1)
                                    )
                            )
                    }

                    HStack(spacing: 20) {
                        TVActionPillButton(title: I18n.t("Cancel"), systemImage: "xmark", prominent: false, accent: accent) {
                            app.dismissSignInSheet()
                        }
                    }
                    .padding(.top, 12)
                }
            }
            .padding(72)
            .tvGlassSurface(cornerRadius: 36, strokeOpacity: 0.18)
            .padding(.horizontal, TVDesign.horizontalInset)
        }
    }
}

// MARK: - 全局弹窗 2：手机伴侣网页登录 / 外部 OAuth 接管弹窗

private struct TVCompanionAuthModal: View {
    @EnvironmentObject private var app: AppModel
    @ObservedObject var companion: TVCompanionServer
    let accent: Color

    var body: some View {
        let companionURL = companion.status.baseURLString
        let targetURL = app.activeWebSignInRequest?.url ?? app.activeExternalAuthURL?.absoluteString ?? ""
        let pluginName = app.activeWebSignInRequest?.pluginName ?? app.activeSource.info().name

        ZStack {
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.8)

            HStack(spacing: 64) {
                VStack(spacing: 18) {
                    TVQRCodeView(content: companionURL.isEmpty ? targetURL : companionURL, size: 360)
                    Text(I18n.t("Scan with iPhone on Same Wi-Fi"))
                        .font(.system(size: 22, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.76))
                }

                VStack(alignment: .leading, spacing: 22) {
                    HStack(spacing: 12) {
                        Image(systemName: "iphone.and.arrow.forward")
                            .font(.system(size: 32, weight: .bold))
                            .foregroundStyle(accent)
                        Text(I18n.t("Complete Sign-In on iPhone"))
                            .font(.system(size: 40, weight: .bold))
                            .foregroundStyle(.white)
                    }

                    Text("\(pluginName) · \(I18n.t("Web Sign-In Relay"))")
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundStyle(accent)

                    Text(I18n.t("Scan the QR code to open MyGo Phone Companion. Sign in on your phone and submit the session cookie or OAuth redirect back to Apple TV."))
                        .font(.system(size: 23))
                        .lineSpacing(6)
                        .foregroundStyle(.white.opacity(0.80))
                        .frame(maxWidth: 680, alignment: .leading)

                    if !companionURL.isEmpty {
                        Text(companionURL)
                            .font(.system(size: 24, weight: .bold, design: .monospaced))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 22)
                            .padding(.vertical, 12)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(Color.white.opacity(0.09))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                                            .strokeBorder(Color.white.opacity(0.16), lineWidth: 1)
                                    )
                            )
                    }

                    if let until = app.activeWebSignInRequest?.until, !until.isEmpty {
                        Text("Required cookies: \(until.joined(separator: ", "))")
                            .font(.system(size: 20, design: .monospaced))
                            .foregroundStyle(.white.opacity(0.62))
                    }

                    TVActionPillButton(title: I18n.t("Cancel"), systemImage: "xmark", prominent: false, accent: accent) {
                        if let req = app.activeWebSignInRequest {
                            app.cancelWebSignIn(requestID: req.id)
                        }
                        app.activeExternalAuthURL = nil
                    }
                    .padding(.top, 8)
                }
            }
            .padding(64)
            .tvGlassSurface(cornerRadius: 36, strokeOpacity: 0.18)
            .padding(.horizontal, TVDesign.horizontalInset)
        }
    }
}

// MARK: - 全局弹窗 3：插件更新敏感权限增量审批

private struct TVPluginPermissionApprovalModal: View {
    @EnvironmentObject private var app: AppModel
    let approval: PendingPluginUpdateApproval
    let accent: Color

    var body: some View {
        ZStack {
            TVAmbientBackdropView(artworkURL: nil, intensity: 0.65)

            VStack(alignment: .leading, spacing: 26) {
                HStack(spacing: 16) {
                    Image(systemName: "exclamationmark.shield.fill")
                        .font(.system(size: 42))
                        .foregroundStyle(.orange)
                    Text("\(approval.pluginName) v\(approval.targetVersion)")
                        .font(.system(size: 40, weight: .bold))
                        .foregroundStyle(.white)
                }

                Text(I18n.t("This plugin update requests additional permissions:"))
                    .font(.system(size: 25, weight: .medium))
                    .foregroundStyle(.white.opacity(0.82))

                VStack(alignment: .leading, spacing: 12) {
                    if let network = approval.addedPermissions.network, !network.isEmpty {
                        Text("• Network: \(network.joined(separator: ", "))")
                    }
                    if let process = approval.addedPermissions.process, !process.isEmpty {
                        Text("• Process: \(process.joined(separator: ", "))")
                    }
                }
                .font(.system(size: 22, design: .monospaced))
                .foregroundStyle(.white.opacity(0.88))
                .padding(24)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .fill(Color.orange.opacity(0.16))
                        .overlay(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .strokeBorder(Color.orange.opacity(0.35), lineWidth: 1)
                        )
                )

                HStack(spacing: 24) {
                    TVActionPillButton(title: I18n.t("Approve & Update"), systemImage: "checkmark.shield.fill", prominent: true, accent: accent) {
                        _ = app.approvePendingPluginUpdate(approval)
                    }
                    TVActionPillButton(title: I18n.t("Cancel"), systemImage: "xmark", prominent: false, accent: accent) {
                        app.cancelPendingPluginUpdate(approval)
                    }
                }
            }
            .padding(56)
            .frame(maxWidth: 960)
            .tvGlassSurface(cornerRadius: 34, strokeOpacity: 0.18)
        }
    }
}

private extension View {
    @ViewBuilder
    func tvFullScreenNowPlaying<Content: View>(
        isPresented: Binding<Bool>,
        @ViewBuilder content: @escaping () -> Content
    ) -> some View {
        #if os(macOS)
        self.sheet(isPresented: isPresented, content: content)
        #else
        self.fullScreenCover(isPresented: isPresented, content: content)
        #endif
    }
}
