// TVNowPlayingView.swift
// Apple TV 客厅正在播放页面（严格对标 Apple Music on Apple TV 4K HIG）：
// - 顶部仅保留唯一的系统原生导航栏（全屏模态下仅左上角轻盈返回微钮，彻底杜绝双顶栏叠罗汉）
// - 底部居中悬浮液态玻璃模式栏（封面 | 歌词 | 律动 | 待播清单 | 评论），形成上全局导航 / 中核心播控 / 下视角切换的黄金分层
// - 大封面模式：5 键镜像对称主控 + 曲名右侧收藏 + 可聚焦遥控快进/快退进度条 + 进度条正下方居中无损音质徽标
// - 歌词 / 待播清单 / 评论三双栏共用固定 440pt 左侧锚点，切换零横跳/零上下跳
// - 60fps 全屏律动舞台：整屏无缝极光渲染，译文精准悬停在底栏之上，底栏右侧单枚纯中文风格胶囊

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI

/// 全屏沉浸播放外围控制条自动隐退策略纯函数（仅对全屏「律动」舞台播放中生效）
public enum TVNowPlayingChromePolicy {
    public static func shouldAutoHideChrome(
        isFullScreenModal: Bool,
        pane: TVNowPlayingView.Pane,
        isPlaying: Bool,
        hasOverlayOrDetail: Bool = false
    ) -> Bool {
        isFullScreenModal && pane == .stage && isPlaying && !hasOverlayOrDetail
    }
}

public enum TVNowPlayingFocusUpTarget: Equatable, Sendable {
    case coverPrimaryPlay
    case compactPrimaryPlay
    case systemDefault
}

public enum TVNowPlayingFocusPolicy {
    /// 防止从播放页底栏按 ↑ 时因上方左/右区域非聚焦空白而直接射穿至顶部系统 TabBar
    public static func resolveUpTargetFromBottomBar(
        isFullScreenToggle: Bool,
        pane: TVNowPlayingView.Pane,
        rightPaneHasFocusableContent: Bool
    ) -> TVNowPlayingFocusUpTarget {
        switch pane {
        case .cover:
            return .coverPrimaryPlay
        case .lyrics, .queue, .comments:
            return (isFullScreenToggle || !rightPaneHasFocusableContent) ? .compactPrimaryPlay : .systemDefault
        case .stage:
            return .systemDefault
        }
    }
}

public struct TVNowPlayingView: View {
    public enum Pane: String, CaseIterable, Identifiable {
        case cover
        case lyrics
        case stage
        case queue
        case comments

        public var id: String { rawValue }

        var title: String {
            switch self {
            case .cover: return I18n.t("Cover")
            case .lyrics: return I18n.t("Lyrics")
            case .stage: return I18n.t("Stage")
            case .queue: return I18n.t("Up Next")
            case .comments: return I18n.t("Comments")
            }
        }

        var icon: String {
            switch self {
            case .cover: return "square.fill"
            case .lyrics: return "quote.bubble.fill"
            case .stage: return "sparkles"
            case .queue: return "list.bullet"
            case .comments: return "text.bubble.fill"
            }
        }
    }

    @EnvironmentObject private var app: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject public var player: PlayerEngine
    @Binding public var selectedPane: Pane
    public let isFullScreenModal: Bool
    public let isSurfaceVisible: Bool
    public let onDismiss: (() -> Void)?
    public let onRequestFullScreen: (() -> Void)?
    public let onGoHome: (() -> Void)?

    private var activeSurfaceVisible: Bool {
        isSurfaceVisible && navPath.isEmpty && scenePhase == .active
    }

    private enum NowPlayingFocus: Hashable {
        case pane(Pane)
        case coverPrimaryPlay
        case coverLike
        case compactPrimaryPlay
        case compactLike
        case stageStyle
        case dismiss
        case fullScreenToggle
    }

    @State private var scrubbingPosition: TimeInterval? = nil
    @State private var navPath = NavigationPath()
    @State private var artistPickerCandidates: [Artist] = []
    @State private var artistPickerSourceID: String? = nil
    @State private var showArtistPicker: Bool = false
    @State private var showSignalPathSheet: Bool = false
    @State private var showClearQueueConfirm: Bool = false
    @State private var hasAppliedRouteLaunchArg: Bool = false
    @State private var chromeHidden: Bool = false
    @State private var chromeIdleTask: Task<Void, Never>? = nil
    @FocusState private var focusedControl: NowPlayingFocus?
    @Namespace private var compactColumnFocusScope
    @Namespace private var coverControlsFocusScope
    @Namespace private var bottomBarFocusScope

    private var canAutoHideChrome: Bool {
        TVNowPlayingChromePolicy.shouldAutoHideChrome(
            isFullScreenModal: isFullScreenModal,
            pane: selectedPane,
            isPlaying: player.isPlaying,
            hasOverlayOrDetail: !navPath.isEmpty || showArtistPicker || showSignalPathSheet
        )
    }

    private var rightPaneHasFocusableContent: Bool {
        switch selectedPane {
        case .lyrics:
            return !player.lyrics.isEmpty
        case .queue:
            return !player.orderedQueue.isEmpty
        case .comments:
            return !app.currentTrackComments.isEmpty
        case .cover, .stage:
            return false
        }
    }

    private func resetChromeAutoHideTimer(reveal: Bool = true) {
        chromeIdleTask?.cancel()
        chromeIdleTask = nil
        if reveal && chromeHidden {
            withAnimation(.easeOut(duration: 0.25)) {
                chromeHidden = false
            }
        }
        guard canAutoHideChrome else {
            if chromeHidden {
                withAnimation(.easeOut(duration: 0.25)) {
                    chromeHidden = false
                }
            }
            return
        }
        chromeIdleTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 6_000_000_000)
            guard !Task.isCancelled else { return }
            if canAutoHideChrome {
                withAnimation(.easeInOut(duration: 0.48)) {
                    chromeHidden = true
                }
            }
        }
    }

    private func isBottomBarFocus(_ target: NowPlayingFocus?) -> Bool {
        switch target {
        case .pane, .stageStyle, .fullScreenToggle:
            return true
        default:
            return false
        }
    }

    private func selectPaneKeepingFocus(_ pane: Pane) {
        withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
            selectedPane = pane
        }
        resetChromeAutoHideTimer(reveal: true)
        focusedControl = .pane(pane)
        DispatchQueue.main.async {
            if selectedPane == pane && !isBottomBarFocus(focusedControl) {
                focusedControl = .pane(pane)
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) {
            if selectedPane == pane && !isBottomBarFocus(focusedControl) {
                focusedControl = .pane(pane)
            }
        }
    }

    public init(
        player: PlayerEngine,
        selectedPane: Binding<Pane>,
        isFullScreenModal: Bool = false,
        isSurfaceVisible: Bool = true,
        onDismiss: (() -> Void)? = nil,
        onRequestFullScreen: (() -> Void)? = nil,
        onGoHome: (() -> Void)? = nil
    ) {
        self.player = player
        self._selectedPane = selectedPane
        self.isFullScreenModal = isFullScreenModal
        self.isSurfaceVisible = isSurfaceVisible
        self.onDismiss = onDismiss
        self.onRequestFullScreen = onRequestFullScreen
        self.onGoHome = onGoHome
    }

    /// 供内嵌 NavigationStack 内部详情页使用：点播新歌时自动退回播放主画面
    private var returnToNowPlayingBinding: Binding<Bool> {
        Binding(
            get: { false },
            set: { shouldReturn in
                if shouldReturn {
                    navPath = NavigationPath()
                }
            }
        )
    }

    private func openArtists(for track: Track) {
        let artists = track.resolvedArtistsForNavigation
        if artists.count > 1 {
            artistPickerCandidates = artists
            artistPickerSourceID = track.source
            showArtistPicker = true
        } else if let first = artists.first {
            navPath.append(TVRoute.artist(first, sourceID: track.source))
        }
    }

    private func openAlbum(for track: Track) {
        guard !track.album.id.isEmpty else { return }
        navPath.append(TVRoute.album(track.album, sourceID: track.source))
    }

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        let current = player.currentTrack

        NavigationStack(path: $navPath) {
            ZStack {
                // 最底层 100% 不透明深色防透穿幕布：彻底消除 fullScreenCover 弹出/收起过渡帧背后的半透明叠影
                Color(red: 0.045, green: 0.05, blue: 0.07)
                    .ignoresSafeArea()

                TVAmbientBackdropView(
                    artworkURL: current?.album.imageUrl,
                    intensity: selectedPane == .stage ? 1.15 : 1.0
                )

                if let track = current {
                    // 单一恒定视图树架构：律动舞台独立铺满底层安全区之外，底部模式栏与全屏返回钮永远保持唯一结构身份、绝不随模式切换销毁重建
                    ZStack {
                        if selectedPane == .stage {
                            stageFullPane(track: track)
                                .ignoresSafeArea()
                                .zIndex(0)
                        }

                        VStack(spacing: 0) {
                            // 主内容槽（Tab 模式下顶部完全让位给系统原生 TabView 导航栏，绝不叠第二条顶栏）
                            ZStack {
                                switch selectedPane {
                                case .cover:
                                    coverHeroPane(track: track, accent: accent)
                                case .lyrics:
                                    lyricsSplitPane(track: track, accent: accent)
                                case .stage:
                                    Color.clear
                                        .allowsHitTesting(false)
                                case .queue:
                                    queueSplitPane(track: track, accent: accent)
                                case .comments:
                                    commentsSplitPane(track: track, accent: accent)
                                }
                            }
                            .frame(maxWidth: .infinity, maxHeight: .infinity)

                            // 底部严格居中悬浮液态玻璃模式切换栏（全 5 种模式共享同一稳定节点，焦点零丢失零乱跳）
                            bottomModeBar(accent: accent)
                                .padding(.horizontal, TVDesign.horizontalInset)
                                .padding(.top, 10)
                                .padding(.bottom, isFullScreenModal ? 8 : 4)
                                .opacity(chromeHidden ? 0 : 1)
                                .allowsHitTesting(!chromeHidden)
                                #if os(tvOS)
                                .focusScope(bottomBarFocusScope)
                                .onMoveCommand { dir in
                                    if chromeHidden {
                                        resetChromeAutoHideTimer(reveal: true)
                                        return
                                    }
                                    guard dir == .up, isBottomBarFocus(focusedControl) else { return }
                                    switch TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                                        isFullScreenToggle: focusedControl == .fullScreenToggle,
                                        pane: selectedPane,
                                        rightPaneHasFocusableContent: rightPaneHasFocusableContent
                                    ) {
                                    case .coverPrimaryPlay:
                                        focusedControl = .coverPrimaryPlay
                                    case .compactPrimaryPlay:
                                        focusedControl = .compactPrimaryPlay
                                    case .systemDefault:
                                        break
                                    }
                                }
                                #endif
                                .tvFocusSection()
                        }
                        .zIndex(1)

                        // 全屏模态下左上角仅保留一枚极简返回微钮（右上角清空避让 tvOS 系统媒体通知条）
                        if isFullScreenModal, let onDismiss {
                            VStack {
                                fullScreenTopDismissRow(accent: accent, onDismiss: onDismiss)
                                Spacer(minLength: 0)
                            }
                            .opacity(chromeHidden ? 0 : 1)
                            .allowsHitTesting(!chromeHidden)
                            .zIndex(2)
                        }
                    }
                    #if os(tvOS)
                    .defaultFocus($focusedControl, selectedPane == .cover ? .coverPrimaryPlay : .pane(selectedPane))
                    #endif
                } else {
                    ZStack(alignment: .topLeading) {
                        emptyNowPlayingView(accent: accent)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)

                        if isFullScreenModal, let onDismiss {
                            fullScreenTopDismissRow(accent: accent, onDismiss: onDismiss)
                        }
                    }
                }
            }
            .navigationDestination(for: TVRoute.self) { route in
                Group {
                    switch route {
                    case .album(let album, let sid):
                        TVAlbumDetailView(album: album, sourceID: sid, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    case .playlist(let pl):
                        TVPlaylistDetailView(playlist: pl, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    case .artist(let artist, let sid):
                        TVArtistDetailView(artist: artist, sourceID: sid, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    case .show(let show):
                        TVShowDetailView(show: show, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    case .browse(let page, let title):
                        TVBrowsePageDetailView(page: page, fallbackTitle: title, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    case .sectionTracks(let title, let sub, let trs):
                        TVSectionTracksDetailView(title: title, subtitle: sub, tracks: trs, showNowPlaying: returnToNowPlayingBinding, navPath: $navPath)
                    }
                }
                .tvHideTabBarInDetail()
            }
            #if os(tvOS)
            .onPlayPauseCommand {
                resetChromeAutoHideTimer(reveal: true)
                if player.currentTrack != nil {
                    player.togglePlay()
                } else {
                    onGoHome?()
                }
            }
            .onMoveCommand { _ in
                if chromeHidden {
                    resetChromeAutoHideTimer(reveal: true)
                } else if canAutoHideChrome {
                    resetChromeAutoHideTimer(reveal: false)
                }
            }
            #endif
        }
        #if os(tvOS)
        .interactiveDismissDisabled(isFullScreenModal && !navPath.isEmpty)
        .modifier(TVConditionalExitCommandModifier(enabled: isFullScreenModal || !navPath.isEmpty) {
            if !navPath.isEmpty {
                navPath.removeLast()
            } else if isFullScreenModal, let onDismiss {
                onDismiss()
            }
        })
        #endif
        .onAppear {
            resetChromeAutoHideTimer(reveal: true)
            if isFullScreenModal && player.currentTrack != nil {
                DispatchQueue.main.async {
                    if focusedControl == nil || focusedControl == .dismiss {
                        focusedControl = (selectedPane == .cover) ? .coverPrimaryPlay : .pane(selectedPane)
                    }
                }
            }
        }
        .onDisappear {
            chromeIdleTask?.cancel()
            chromeIdleTask = nil
            chromeHidden = false
        }
        .onChange(of: player.isPlaying) { _, _ in
            resetChromeAutoHideTimer(reveal: true)
        }
        .onChange(of: focusedControl) { _, _ in
            if canAutoHideChrome {
                resetChromeAutoHideTimer(reveal: true)
            }
        }
        .onChange(of: navPath.count) { _, _ in
            resetChromeAutoHideTimer(reveal: true)
        }
        .onChange(of: showArtistPicker) { _, _ in
            resetChromeAutoHideTimer(reveal: true)
        }
        .onChange(of: showSignalPathSheet) { _, _ in
            resetChromeAutoHideTimer(reveal: true)
        }
        .sheet(isPresented: $showArtistPicker) {
            TVMultiArtistPickerSheet(
                artists: artistPickerCandidates,
                accent: accent
            ) { picked in
                showArtistPicker = false
                navPath.append(TVRoute.artist(picked, sourceID: artistPickerSourceID))
            }
            .environmentObject(app)
        }
        .sheet(isPresented: $showSignalPathSheet) {
            let sourceName = player.currentTrack
                .flatMap { $0.source }
                .flatMap { app.source(forID: $0)?.info().name }
                ?? app.activeSource.info().name
            TVAudioSignalPathSheet(
                info: player.currentAudioSignalPath(sourceDisplayName: sourceName),
                stream: player.currentStream,
                track: player.currentTrack,
                accent: accent
            ) {
                showSignalPathSheet = false
            }
        }
        .alert(I18n.t("Confirm Clear Queue"), isPresented: $showClearQueueConfirm) {
            Button(I18n.t("Clear Queue"), role: .destructive) {
                player.clearQueueKeepingCurrent()
                app.showToast(I18n.t("Queue Cleared"))
            }
            Button(I18n.t("Cancel"), role: .cancel) {}
        } message: {
            Text(I18n.t("Clear queue confirmation message"))
        }
        .onChange(of: selectedPane) { _, newPane in
            resetChromeAutoHideTimer(reveal: true)
            if newPane == .comments, let track = player.currentTrack, app.currentTrackComments.isEmpty {
                Task { await app.loadComments(for: track) }
            }
        }
        .task(id: player.currentTrack?.compositeKey ?? "") {
            if let track = player.currentTrack {
                await app.loadComments(for: track)
                if !hasAppliedRouteLaunchArg {
                    let args = ProcessInfo.processInfo.arguments
                    if args.contains("-MyGoTVOpenArtist"), let first = track.resolvedArtistsForNavigation.first {
                        hasAppliedRouteLaunchArg = true
                        try? await Task.sleep(nanoseconds: 450_000_000)
                        navPath.append(TVRoute.artist(first, sourceID: track.source))
                    } else if args.contains("-MyGoTVOpenAlbum"), !track.album.id.isEmpty {
                        hasAppliedRouteLaunchArg = true
                        try? await Task.sleep(nanoseconds: 450_000_000)
                        navPath.append(TVRoute.album(track.album, sourceID: track.source))
                    }
                }
            }
        }
    }

    // MARK: - 全屏模态左上角极简返回微钮（右上角完全留空避开 tvOS 系统媒体通知条）

    private func fullScreenTopDismissRow(accent: Color, onDismiss: @escaping () -> Void) -> some View {
        HStack {
            TVIconPillButton(
                systemImage: "chevron.down",
                active: false,
                accent: accent,
                compact: true,
                focusBinding: $focusedControl,
                focusTarget: .dismiss
            ) {
                onDismiss()
            }
            Spacer()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.top, 8)
        .tvFocusSection()
    }

    // MARK: - 底部严格居中对称悬浮液态玻璃模式栏（遵循 Apple TV 上导航/中内容/下视角分层规范）

    private func bottomModeBar(accent: Color) -> some View {
        ZStack {
            // 中央绝对居中：5 模式液态玻璃分段胶囊（直绑外层 FocusState，切任意模式焦点稳停原位）
            HStack(spacing: 8) {
                ForEach(Pane.allCases) { pane in
                    TVModeChipButton(
                        title: pane.title,
                        systemImage: pane.icon,
                        selected: selectedPane == pane,
                        accent: accent,
                        focusBinding: $focusedControl,
                        focusTarget: .pane(pane)
                    ) {
                        selectPaneKeepingFocus(pane)
                    }
                    #if os(tvOS)
                    .prefersDefaultFocus(selectedPane == pane, in: bottomBarFocusScope)
                    #endif
                }
            }
            .padding(7)
            .tvGlassSurface(cornerRadius: 34, strokeOpacity: 0.16)

            // 左右对称辅控位：Tab 态左侧一键进入纯净全屏；律动模式右侧单枚纯中文风格切换胶囊
            HStack {
                if !isFullScreenModal, let onRequestFullScreen {
                    TVIconPillButton(
                        systemImage: "arrow.up.left.and.arrow.down.right",
                        active: false,
                        accent: accent,
                        compact: true,
                        focusBinding: $focusedControl,
                        focusTarget: .fullScreenToggle
                    ) {
                        onRequestFullScreen()
                    }
                }
                Spacer()
                if selectedPane == .stage {
                    TVModeChipButton(
                        title: I18n.t(app.settings.stageStyle.labelKey),
                        systemImage: "wand.and.stars",
                        selected: false,
                        accent: accent,
                        focusBinding: $focusedControl,
                        focusTarget: .stageStyle
                    ) {
                        cycleStageStyle()
                        focusedControl = .stageStyle
                    }
                    .padding(4)
                    .tvGlassSurface(cornerRadius: 30, strokeOpacity: 0.16)
                }
            }
        }
    }

    private func cycleStageStyle() {
        let all = StageStyle.allCases
        guard let idx = all.firstIndex(of: app.settings.stageStyle) else { return }
        app.settings.stageStyle = all[(idx + 1) % all.count]
    }

    // MARK: - 面板 1：Apple Music 参考级对称大封面模式

    private func coverHeroPane(track: Track, accent: Color) -> some View {
        let coverSize: CGFloat = isFullScreenModal ? 490 : 450
        return HStack(alignment: .center, spacing: 84) {
            // 左侧呼吸专辑封面
            ZStack {
                RoundedRectangle(cornerRadius: 36, style: .continuous)
                    .fill(accent.opacity(0.24))
                    .frame(width: coverSize - 10, height: coverSize - 10)
                    .blur(radius: 52)
                    .opacity(player.isPlaying ? 0.90 : 0.32)

                TVArtworkView(urlString: track.album.imageUrl, size: coverSize, cornerRadius: 34)
                    .shadow(color: .black.opacity(0.55), radius: 44, y: 26)
                    .scaleEffect(player.isPlaying ? 1.0 : 0.92)
                    .animation(.spring(response: 0.45, dampingFraction: 0.78), value: player.isPlaying)
            }

            // 右侧 700pt 对称控台：曲名独占全宽 -> 同水平基线[歌手/专辑胶囊 + 爱心按钮] -> 进度条+居中官方无损标 -> 严格 5 键镜像对称播控
            VStack(alignment: .leading, spacing: 26) {
                VStack(alignment: .leading, spacing: 14) {
                    Text(track.name)
                        .font(.system(size: isFullScreenModal ? 50 : 46, weight: .bold))
                        .foregroundStyle(.white)
                        .lineLimit(2)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    // 同一水平焦点轴线：歌手胶囊、专辑胶囊与右侧爱心按钮严格对齐中心线，消除垂直错位导致的焦点孤岛
                    HStack(alignment: .center, spacing: 14) {
                        let artists = track.resolvedArtistsForNavigation
                        let artistTitle = track.artistNames.isEmpty ? app.activeSource.info().name : track.artistNames
                        if !artists.isEmpty {
                            TVMetadataLinkPill(
                                title: artistTitle,
                                systemImage: "person.wave.2",
                                fontSize: 24,
                                fontWeight: .semibold,
                                foregroundColor: accent
                            ) {
                                openArtists(for: track)
                            }
                        } else {
                            Text(artistTitle)
                                .font(.system(size: 26, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.76))
                                .lineLimit(1)
                        }

                        if !track.album.name.isEmpty {
                            if !track.album.id.isEmpty {
                                TVMetadataLinkPill(
                                    title: track.album.name,
                                    systemImage: "opticaldisc",
                                    fontSize: 22,
                                    fontWeight: .medium,
                                    foregroundColor: .white.opacity(0.76)
                                ) {
                                    openAlbum(for: track)
                                }
                            } else {
                                Text(track.album.name)
                                    .font(.system(size: 22, weight: .regular))
                                    .foregroundStyle(.white.opacity(0.52))
                                    .lineLimit(1)
                            }
                        }

                        Spacer(minLength: 12)

                        TVIconPillButton(
                            systemImage: app.isTrackLiked(track) ? "heart.fill" : "heart",
                            active: app.isTrackLiked(track),
                            accent: accent,
                            compact: true,
                            focusBinding: $focusedControl,
                            focusTarget: .coverLike
                        ) {
                            Task { await app.toggleLike(track) }
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .tvFocusSection()
                }

                // 播放失败 / 网络错误 / VIP 受限即时反馈横幅 + 重试/下一首
                if let errMsg = player.errorMessage, !errMsg.isEmpty {
                    TVPlaybackErrorBanner(
                        message: errMsg,
                        canSkipNext: player.orderedQueue.count > 1,
                        compact: false,
                        accent: accent,
                        onRetry: { player.retryCurrentTrack() },
                        onNext: { player.next() }
                    )
                    .tvFocusSection()
                }

                // 可聚焦遥控快进/快退进度条 + 正下方居中 Apple Music 官方无损矢量徽标（可点开音频信号链路详情）
                let resolvedSourceName = track.source.flatMap { app.source(forID: $0)?.info().name } ?? app.activeSource.info().name
                TVInteractiveProgressBar(
                    player: player,
                    track: track,
                    sourceName: resolvedSourceName,
                    accent: accent,
                    showAudioBadge: true,
                    compactBadge: false,
                    isSurfaceVisible: activeSurfaceVisible,
                    onTapAudioBadge: {
                        showSignalPathSheet = true
                    }
                )
                .tvFocusSection()

                // 核心播控：严格 5 键镜像对称（随机 | 上一首 | 主播放暂停 | 下一首 | 循环）
                HStack {
                    Spacer(minLength: 0)
                    HStack(spacing: 28) {
                        TVIconPillButton(
                            systemImage: "shuffle",
                            active: player.shuffle,
                            accent: accent
                        ) {
                            player.toggleShuffle()
                        }

                        TVIconPillButton(systemImage: "backward.fill", active: false, accent: accent) {
                            player.previous()
                        }

                        TVPrimaryPlayButton(
                            isPlaying: player.isPlaying,
                            isLoading: player.isLoading,
                            accent: accent,
                            focusBinding: $focusedControl,
                            focusTarget: .coverPrimaryPlay
                        ) {
                            player.togglePlay()
                        }
                        #if os(tvOS)
                        .prefersDefaultFocus(true, in: coverControlsFocusScope)
                        #endif

                        TVIconPillButton(systemImage: "forward.fill", active: false, accent: accent) {
                            player.next()
                        }

                        TVIconPillButton(
                            systemImage: repeatIconName(player.repeatMode),
                            active: player.repeatMode != .off,
                            accent: accent
                        ) {
                            player.cycleRepeat()
                        }
                    }
                    Spacer(minLength: 0)
                }
                .tvFocusSection()

                // 仅播客单集展示快退/快进章节微调键；音乐模式绝不放重复的「歌词/律动」按钮
                if track.isEpisode {
                    HStack {
                        Spacer(minLength: 0)
                        HStack(spacing: 22) {
                            TVMiniTransportButton(title: "-15s", systemImage: "gobackward.15") {
                                player.seek(to: max(0, player.livePlaybackPosition() - 15))
                            }
                            TVMiniTransportButton(title: "+30s", systemImage: "goforward.30") {
                                let dur = player.duration > 0 ? player.duration : track.durationSeconds
                                player.seek(to: min(dur, player.livePlaybackPosition() + 30))
                            }
                        }
                        Spacer(minLength: 0)
                    }
                    .tvFocusSection()
                }
            }
            .frame(width: 700, alignment: .leading)
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.top, isFullScreenModal ? 32 : 8)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity)
        #if os(tvOS)
        .focusScope(coverControlsFocusScope)
        #endif
        .tvFocusSection()
    }

    // MARK: - 面板 2：38%:62% 双栏大字逐字擦除双语歌词（与队列/评论共用 440pt 零跳动左锚点）

    private func lyricsSplitPane(track: Track, accent: Color) -> some View {
        let topPad: CGFloat = isFullScreenModal ? 76 : 16
        return HStack(alignment: .top, spacing: 64) {
            leftCompactTrackColumn(track: track, accent: accent)
                .frame(width: 440)
                .padding(.top, 18)

            TVSynchronizedLyricsView(
                player: player,
                accent: accent,
                isSurfaceVisible: activeSurfaceVisible,
                onSeekToLine: { sec in
                    player.seek(to: sec)
                }
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .tvFocusSection()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.top, topPad)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity)
        .tvFocusSection()
    }

    // MARK: - 面板 3：1920×1080 纯净全屏 60fps 律动舞台

    private func stageFullPane(track: Track) -> some View {
        TVStageVisualizerHostView(
            player: player,
            track: track,
            scrubbingPosition: scrubbingPosition,
            topChromeInset: isFullScreenModal ? 96 : 152,
            bottomChromeInset: isFullScreenModal ? 156 : 162,
            isSurfaceVisible: activeSurfaceVisible,
            onOpenComments: {
                selectPaneKeepingFocus(.comments)
            }
        )
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    // MARK: - 面板 4：双栏待播清单（与歌词/评论严格同左锚点）

    private func queueSplitPane(track: Track, accent: Color) -> some View {
        let queue = player.orderedQueue
        let topPad: CGFloat = isFullScreenModal ? 76 : 16
        return HStack(alignment: .top, spacing: 64) {
            leftCompactTrackColumn(track: track, accent: accent)
                .frame(width: 440)
                .padding(.top, 18)

            VStack(alignment: .leading, spacing: 20) {
                HStack {
                    Text(I18n.t("Up Next"))
                        .font(.system(size: 38, weight: .bold))
                        .foregroundStyle(.white)
                    Text("· \(queue.count)")
                        .font(.system(size: 26, weight: .medium))
                        .foregroundStyle(.white.opacity(0.5))
                    Spacer()
                    if queue.count > 1 {
                        TVActionPillButton(title: I18n.t("Clear Queue"), systemImage: "trash", prominent: false, accent: accent) {
                            showClearQueueConfirm = true
                        }
                    }
                }
                .tvFocusSection()

                ScrollView {
                    LazyVStack(spacing: 14) {
                        ForEach(Array(queue.enumerated()), id: \.offset) { idx, item in
                            let isCurrentQueueItem = idx == player.currentOrderIndex
                            TVTrackRowView(
                                track: item,
                                index: idx,
                                showArtwork: true,
                                onPlay: {
                                    player.jumpToOrderIndex(idx)
                                },
                                onOpenAlbum: { navPath.append(TVRoute.album($0, sourceID: item.source)) },
                                onOpenArtist: { navPath.append(TVRoute.artist($0, sourceID: item.source)) },
                                onRemoveFromQueue: isCurrentQueueItem ? nil : {
                                    player.removeFromQueue(atOrderIndex: idx)
                                    app.showToast(I18n.t("Removed from Up Next"))
                                }
                            )
                        }
                    }
                    .padding(.horizontal, 36)
                    .padding(.top, 24)
                    .padding(.bottom, 96)
                }
                .tvUnclippedScroll()
                .mask(
                    LinearGradient(
                        stops: [
                            .init(color: .clear, location: 0.0),
                            .init(color: .black, location: 0.025),
                            .init(color: .black, location: 0.90),
                            .init(color: .clear, location: 1.0)
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .padding(.horizontal, -36)
                .padding(.top, -14)
                .tvFocusSection()
            }
            .padding(.top, 16)
            .frame(maxWidth: .infinity)
            .tvFocusSection()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.top, topPad)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity)
        .tvFocusSection()
    }

    // MARK: - 面板 5：双栏歌曲热评（与歌词/队列严格同左锚点）

    private func commentsSplitPane(track: Track, accent: Color) -> some View {
        let topPad: CGFloat = isFullScreenModal ? 76 : 16
        return HStack(alignment: .top, spacing: 64) {
            leftCompactTrackColumn(track: track, accent: accent)
                .frame(width: 440)
                .padding(.top, 18)

            VStack(alignment: .leading, spacing: 20) {
                HStack {
                    Text(I18n.t("Comments"))
                        .font(.system(size: 38, weight: .bold))
                        .foregroundStyle(.white)
                    if app.currentTrackCommentTotal > 0 {
                        Text("· \(app.currentTrackCommentTotal)")
                            .font(.system(size: 26, weight: .medium))
                            .foregroundStyle(.white.opacity(0.5))
                    }
                    Spacer()
                }

                if app.isLoadingComments && app.currentTrackComments.isEmpty {
                    HStack(spacing: 16) {
                        ProgressView()
                        Text(I18n.t("Loading…"))
                            .font(.system(size: 24))
                            .foregroundStyle(.white.opacity(0.65))
                    }
                    .padding(.top, 40)
                } else if app.currentTrackComments.isEmpty {
                    Text(I18n.t("No comments yet"))
                        .font(.system(size: 26, weight: .medium))
                        .foregroundStyle(.white.opacity(0.52))
                        .padding(.top, 40)
                } else {
                    ScrollView {
                        LazyVStack(spacing: 18) {
                            ForEach(app.currentTrackComments) { comment in
                                TVCommentCardView(comment: comment, accent: accent) {
                                    Task { await app.toggleLikeComment(comment) }
                                }
                            }
                            if app.commentsHasMore {
                                TVActionPillButton(title: I18n.t("Load More"), systemImage: "arrow.down.circle", prominent: false, accent: accent) {
                                    Task { await app.loadMoreComments() }
                                }
                                .padding(.top, 10)
                            }
                        }
                        .padding(.horizontal, 36)
                        .padding(.top, 24)
                        .padding(.bottom, 96)
                    }
                    .tvUnclippedScroll()
                    .mask(
                        LinearGradient(
                            stops: [
                                .init(color: .clear, location: 0.0),
                                .init(color: .black, location: 0.025),
                                .init(color: .black, location: 0.90),
                                .init(color: .clear, location: 1.0)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                    .padding(.horizontal, -36)
                    .padding(.top, -14)
                    .tvFocusSection()
                }
            }
            .padding(.top, 16)
            .frame(maxWidth: .infinity)
            .tvFocusSection()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.top, topPad)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity)
        .tvFocusSection()
    }

    // MARK: - 固定 440pt 左侧播控锚定柱（三双栏页完全一致，内部严格居中对称，绝不挤压底栏）

    private func leftCompactTrackColumn(track: Track, accent: Color) -> some View {
        let coverSize: CGFloat = isFullScreenModal ? 390 : 350
        return VStack(alignment: .center, spacing: 18) {
            TVArtworkView(urlString: track.album.imageUrl, size: coverSize, cornerRadius: 26)
                .shadow(color: .black.opacity(0.5), radius: 32, y: 16)
                .scaleEffect(player.isPlaying ? 1.0 : 0.95)
                .animation(.spring(response: 0.4, dampingFraction: 0.8), value: player.isPlaying)

            VStack(alignment: .leading, spacing: 8) {
                Text(track.name)
                    .font(.system(size: 30, weight: .bold))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)

                HStack(alignment: .center, spacing: 12) {
                    let artists = track.resolvedArtistsForNavigation
                    let artistLabel = track.artistNames.isEmpty ? app.activeSource.info().name : track.artistNames
                    if !artists.isEmpty {
                        TVMetadataLinkPill(
                            title: artistLabel,
                            systemImage: nil,
                            fontSize: 20,
                            fontWeight: .semibold,
                            foregroundColor: .white.opacity(0.80),
                            compact: true
                        ) {
                            openArtists(for: track)
                        }
                    } else {
                        Text(artistLabel)
                            .font(.system(size: 22, weight: .medium))
                            .foregroundStyle(.white.opacity(0.68))
                            .lineLimit(1)
                    }
                    Spacer(minLength: 8)
                    TVIconPillButton(
                        systemImage: app.isTrackLiked(track) ? "heart.fill" : "heart",
                        active: app.isTrackLiked(track),
                        accent: accent,
                        compact: true,
                        focusBinding: $focusedControl,
                        focusTarget: .compactLike
                    ) {
                        Task { await app.toggleLike(track) }
                    }
                }
                .tvFocusSection()
            }
            .frame(width: coverSize)

            if let errMsg = player.errorMessage, !errMsg.isEmpty {
                TVPlaybackErrorBanner(
                    message: errMsg,
                    canSkipNext: player.orderedQueue.count > 1,
                    compact: true,
                    accent: accent,
                    onRetry: { player.retryCurrentTrack() },
                    onNext: { player.next() }
                )
                .frame(width: coverSize)
                .tvFocusSection()
            }

            let compactSourceName = track.source.flatMap { app.source(forID: $0)?.info().name } ?? app.activeSource.info().name
            TVInteractiveProgressBar(
                player: player,
                track: track,
                sourceName: compactSourceName,
                accent: accent,
                showAudioBadge: true,
                compactBadge: true,
                isSurfaceVisible: activeSurfaceVisible,
                onTapAudioBadge: {
                    showSignalPathSheet = true
                }
            )
            .frame(width: coverSize)

            // 严格 3 键居中对称播控（上一首 | 主播放/暂停 | 下一首）；进入左栏默认优先聚焦主播放键而非歌手胶囊
            HStack(spacing: 30) {
                TVIconPillButton(systemImage: "backward.fill", active: false, accent: accent, compact: true) {
                    player.previous()
                }
                TVPrimaryPlayButton(
                    isPlaying: player.isPlaying,
                    isLoading: player.isLoading,
                    accent: accent,
                    compact: true,
                    focusBinding: $focusedControl,
                    focusTarget: .compactPrimaryPlay
                ) {
                    player.togglePlay()
                }
                #if os(tvOS)
                .prefersDefaultFocus(true, in: compactColumnFocusScope)
                #endif
                TVIconPillButton(systemImage: "forward.fill", active: false, accent: accent, compact: true) {
                    player.next()
                }
            }
            .padding(.top, 2)
            .frame(width: coverSize)
            .tvFocusSection()
        }
        #if os(tvOS)
        .focusScope(compactColumnFocusScope)
        #endif
        .tvFocusSection()
    }

    /// 供「正在播放」空态一键开播的候选曲目列表（按每日推荐 -> 最近播放 -> 我喜欢的音乐依次选取）
    private var quickStartTracks: [Track] {
        if let sections = app.homeBrowse?.sections {
            for section in sections {
                if let tracks = section.tracks, !tracks.isEmpty {
                    return tracks
                }
            }
        }
        if !app.recentTracks.isEmpty { return app.recentTracks }
        if !app.likedTracks.isEmpty { return app.likedTracks }
        return []
    }

    private func emptyNowPlayingView(accent: Color) -> some View {
        let candidates = quickStartTracks
        return VStack(spacing: 24) {
            ZStack {
                Circle()
                    .fill(accent.opacity(0.16))
                    .frame(width: 156, height: 156)
                    .blur(radius: 26)
                Image(systemName: "music.note.tv")
                    .font(.system(size: 88, weight: .semibold))
                    .foregroundStyle(accent.opacity(0.92))
            }

            Text(I18n.t("Nothing Playing"))
                .font(.system(size: 46, weight: .bold))
                .foregroundStyle(.white)

            Text(I18n.t("Pick a song from Home, Search or Library to start listening on Apple TV"))
                .font(.system(size: 24, weight: .medium))
                .foregroundStyle(.white.opacity(0.64))
                .multilineTextAlignment(.center)
                .frame(maxWidth: 760)

            HStack(spacing: 22) {
                if !candidates.isEmpty {
                    TVActionPillButton(
                        title: I18n.t("Start Listening"),
                        systemImage: "play.fill",
                        prominent: true,
                        accent: accent
                    ) {
                        _ = TVPlaybackHelper.playAll(candidates, app: app)
                    }
                }
                if let onGoHome, !isFullScreenModal {
                    TVActionPillButton(
                        title: I18n.t("Home"),
                        systemImage: "house.fill",
                        prominent: candidates.isEmpty,
                        accent: accent
                    ) {
                        onGoHome()
                    }
                }
            }
            .padding(.top, 12)
            .tvFocusSection()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .padding(.bottom, 40)
    }

    private func repeatIconName(_ mode: RepeatMode) -> String {
        switch mode {
        case .off: return "repeat"
        case .all: return "repeat"
        case .one: return "repeat.1"
        }
    }
}

// MARK: - Apple Music 级 60fps 逐字流式多行擦除 + 景深虚化双语歌词滚动视图

/// 标记词条结尾是否自带空白间隔，用于在单词边界精确换行且不因尾随空格误折行
private struct TVLyricWordTrailingSpaceKey: LayoutValueKey {
    static let defaultValue: CGFloat = 0
}

/// tvOS 10-Foot Apple Music 风格自适应词流布局：
/// 按真实字形宽度自然折行，第 1 行、第 2 行、第 3 行绝对独立排版与遮罩，彻底杜绝多行同时被点亮
private struct TVAppleMusicWordFlowLayout: Layout {
    var lineSpacing: CGFloat = 10

    func makeCache(subviews: Subviews) -> () { () }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = (proposal.width ?? .greatestFiniteMagnitude).isFinite
            ? max(120, proposal.width ?? 900)
            : CGFloat.greatestFiniteMagnitude
        let rows = computeRows(maxWidth: maxWidth, subviews: subviews)
        guard !rows.isEmpty else { return .zero }

        var totalHeight: CGFloat = 0
        var widest: CGFloat = 0
        for (idx, row) in rows.enumerated() {
            totalHeight += row.height
            if idx + 1 < rows.count {
                totalHeight += lineSpacing
            }
            widest = max(widest, row.width)
        }
        return CGSize(width: maxWidth.isFinite ? maxWidth : widest, height: totalHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let maxWidth = max(120, bounds.width)
        let rows = computeRows(maxWidth: maxWidth, subviews: subviews)
        var y = bounds.minY
        for row in rows {
            var x = bounds.minX
            for item in row.items {
                let yOffset = (row.height - item.size.height) * 0.5
                let itemProposal = item.clampedToContainer
                    ? ProposedViewSize(width: maxWidth, height: nil)
                    : ProposedViewSize(width: item.size.width, height: item.size.height)
                subviews[item.index].place(
                    at: CGPoint(x: x, y: y + yOffset),
                    anchor: .topLeading,
                    proposal: itemProposal
                )
                x += item.size.width
            }
            y += row.height + lineSpacing
        }
    }

    private struct RowItem {
        let index: Int
        let size: CGSize
        let clampedToContainer: Bool
    }

    private struct ComputedRow {
        var items: [RowItem] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    private func computeRows(maxWidth: CGFloat, subviews: Subviews) -> [ComputedRow] {
        var rows: [ComputedRow] = []
        var current = ComputedRow()

        for index in subviews.indices {
            let subview = subviews[index]
            let natural = subview.sizeThatFits(.unspecified)
            let trailingTolerance = subview[TVLyricWordTrailingSpaceKey.self]
            let visibleAdvance = max(0, natural.width - trailingTolerance)

            if !current.items.isEmpty && current.width + visibleAdvance > maxWidth {
                rows.append(current)
                current = ComputedRow()
            }

            let needsClamp = current.items.isEmpty && natural.width > maxWidth && maxWidth.isFinite
            let measuredSize = needsClamp
                ? subview.sizeThatFits(ProposedViewSize(width: maxWidth, height: nil))
                : natural

            current.items.append(RowItem(index: index, size: measuredSize, clampedToContainer: needsClamp))
            current.width += measuredSize.width
            current.height = max(current.height, measuredSize.height)
        }
        if !current.items.isEmpty {
            rows.append(current)
        }
        return rows
    }
}

/// 单个原子歌词词元视图：独立按 `[word.start, word.end]` 毫秒窗口羽化擦亮、轻抬与微光
private struct TVAppleMusicWordItemView: View {
    let parts: (core: String, trailing: String)
    let motion: LyricWordMotion
    let isActiveHighlight: Bool
    let fontSize: CGFloat
    let fontWeight: Font.Weight
    let staticTintOpacity: Double
    let accent: Color

    private var glyphFont: Font {
        .system(size: fontSize, weight: fontWeight)
    }

    var body: some View {
        HStack(spacing: 0) {
            if !parts.core.isEmpty {
                coreGlyphView
            }
            if !parts.trailing.isEmpty {
                Text(parts.trailing)
                    .font(glyphFont)
                    .foregroundStyle(.clear)
            }
        }
        .layoutValue(
            key: TVLyricWordTrailingSpaceKey.self,
            value: parts.trailing.isEmpty ? 0 : fontSize * 0.25
        )
    }

    @ViewBuilder
    private var coreGlyphView: some View {
        if !isActiveHighlight {
            Text(parts.core)
                .font(glyphFont)
                .foregroundStyle(Color.white.opacity(staticTintOpacity))
        } else {
            ZStack(alignment: .leading) {
                Text(parts.core)
                    .font(glyphFont)
                    .foregroundStyle(Color.white.opacity(0.36))

                if motion.wipeProgress >= 0.999 {
                    Text(parts.core)
                        .font(glyphFont)
                        .foregroundStyle(.white)
                        .shadow(
                            color: .white.opacity(0.28 * motion.glowIntensity),
                            radius: 7,
                            x: 0,
                            y: 0
                        )
                } else if motion.wipeProgress > 0.001 {
                    let feather = 0.24
                    let lead = motion.wipeProgress * (1.0 + feather) - feather
                    let tail = lead + feather
                    Text(parts.core)
                        .font(glyphFont)
                        .foregroundStyle(.white)
                        .shadow(
                            color: accent.opacity(0.36 * motion.glowIntensity),
                            radius: 10,
                            x: 0,
                            y: 0
                        )
                        .shadow(
                            color: .white.opacity(0.35 * motion.glowIntensity),
                            radius: 5,
                            x: 0,
                            y: 0
                        )
                        .mask {
                            LinearGradient(
                                stops: [
                                    .init(color: .black, location: 0.0),
                                    .init(color: .black, location: min(max(lead, 0.0), 1.0)),
                                    .init(color: .clear, location: min(max(tail, 0.0), 1.0)),
                                    .init(color: .clear, location: 1.0)
                                ],
                                startPoint: .leading,
                                endPoint: .trailing
                            )
                        }
                }
            }
            .scaleEffect(motion.scale, anchor: .center)
            .offset(y: motion.liftY * 1.4)
        }
    }
}

/// 滚动歌词流中的 Apple Music 风格前奏/长间奏三圆点呼吸引导
private struct TVAppleMusicInterludeDotsRowView: View {
    let window: LyricInterludeWindow?
    let isVisible: Bool
    let position: TimeInterval
    let now: TimeInterval

    var body: some View {
        let progress: Double = {
            guard let window else { return 0 }
            let span = max(0.1, window.to - window.from)
            return min(1.0, max(0.0, (position - window.from) / span))
        }()
        let tailScale: CGFloat = {
            guard let window else { return 1.0 }
            let rem = max(0.0, window.to - position)
            return rem < 0.45 ? max(0.65, CGFloat(rem / 0.45)) : 1.0
        }()

        HStack(spacing: 14) {
            ForEach(0..<3, id: \.self) { idx in
                let dotLit = min(1.0, max(0.0, progress * 3.0 - Double(idx)))
                let pulse: CGFloat = 0.90 + 0.22 * CGFloat(0.5 + 0.5 * sin(now * 3.6 - Double(idx) * 0.85))
                Circle()
                    .fill(Color.white.opacity(0.28 + 0.68 * dotLit))
                    .frame(width: 14, height: 14)
                    .scaleEffect(pulse * tailScale)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 22)
        .frame(height: isVisible ? 42 : 0)
        .opacity(isVisible ? 1.0 : 0.0)
        .clipped()
        .animation(.easeOut(duration: 0.18), value: isVisible)
    }
}

private struct TVConditionalExitCommandModifier: ViewModifier {
    let enabled: Bool
    let action: () -> Void

    func body(content: Content) -> some View {
        #if os(tvOS)
        if enabled {
            content.onExitCommand(perform: action)
        } else {
            content
        }
        #else
        content
        #endif
    }
}

private struct TVSynchronizedLyricsView: View {
    @ObservedObject var player: PlayerEngine
    let accent: Color
    var isSurfaceVisible: Bool = true
    let onSeekToLine: (TimeInterval) -> Void

    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let lines = player.lyrics
        let loaded = player.lyricsLoaded

        if lines.isEmpty {
            VStack(spacing: 20) {
                Spacer()
                if !loaded {
                    ProgressView()
                    Text(I18n.t("Loading lyrics…"))
                        .font(.system(size: 26))
                        .foregroundStyle(.white.opacity(0.6))
                } else {
                    Text(I18n.t("No lyrics. Enjoy the music."))
                        .font(.system(size: 34, weight: .bold))
                        .foregroundStyle(.white.opacity(0.48))
                }
                Spacer()
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            let isPaused = !isSurfaceVisible || (scenePhase != .active) || !player.isPlaying
            // 监听 player.position 与 seekSettledRevision，保证暂停态或遥控快进/点选跳转时同样毫秒级立即重绘
            let _ = player.position
            let _ = player.seekSettledRevision

            TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: isPaused)) { timeline in
                let now = timeline.date.timeIntervalSince1970
                // 行切分与逐字扫光严格共享同一个硬件声学时钟，零偏移误差
                let pos = player.acousticLyricPosition()
                let curIdx = LyricsEngine.index(in: lines, at: pos)
                let interlude = LyricsEngine.activeInterlude(in: lines, at: pos, currentIndex: curIdx)

                ScrollViewReader { proxy in
                    ScrollView(.vertical, showsIndicators: false) {
                        LazyVStack(alignment: .leading, spacing: 30) {
                            Spacer().frame(height: 88)

                            if let firstAt = lines.first?.at, firstAt >= 2.2 {
                                let showIntro = (interlude?.insertAfterLineIndex == -1)
                                TVAppleMusicInterludeDotsRowView(
                                    window: showIntro ? interlude : nil,
                                    isVisible: showIntro,
                                    position: pos,
                                    now: now
                                )
                                .id("tv-interlude-intro")
                            }

                            ForEach(lines.indices, id: \.self) { idx in
                                let line = lines[idx]
                                let isCredit = LyricsEngine.isCredit(line.text)
                                let pres = LyricsEngine.linePresentation(
                                    index: idx,
                                    currentIndex: curIdx,
                                    isUserScrolling: false,
                                    isCredit: isCredit,
                                    reduceMotion: reduceMotion
                                )

                                VStack(alignment: .leading, spacing: 20) {
                                    TVLyricLineRow(
                                        line: line,
                                        presentation: pres,
                                        allowsBlur: abs(idx - max(0, curIdx)) <= 4,
                                        isCredit: isCredit,
                                        position: pos,
                                        accent: accent,
                                        reduceMotion: reduceMotion
                                    ) {
                                        onSeekToLine(line.at)
                                    }
                                    .id(idx)

                                    if idx + 1 < lines.count, lines[idx + 1].at - line.end >= 4.0 {
                                        let showGapDots = (interlude?.insertAfterLineIndex == idx)
                                        TVAppleMusicInterludeDotsRowView(
                                            window: showGapDots ? interlude : nil,
                                            isVisible: showGapDots,
                                            position: pos,
                                            now: now
                                        )
                                    }
                                }
                            }

                            Spacer().frame(height: 300)
                        }
                        .padding(.horizontal, 36)
                    }
                    .tvUnclippedScroll()
                    .mask(
                        LinearGradient(
                            stops: [
                                .init(color: .clear, location: 0.0),
                                .init(color: .black, location: 0.10),
                                .init(color: .black, location: 0.85),
                                .init(color: .clear, location: 1.0)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
                    .padding(.horizontal, -36)
                    .onChange(of: curIdx) { _, target in
                        scrollToLyric(target: target, count: lines.count, firstAt: lines.first?.at ?? 0, proxy: proxy, animated: true)
                    }
                    .onChange(of: player.seekSettledRevision) { _, _ in
                        let syncedPos = player.acousticLyricPosition()
                        let syncedIdx = LyricsEngine.index(in: lines, at: syncedPos)
                        scrollToLyric(target: syncedIdx, count: lines.count, firstAt: lines.first?.at ?? 0, proxy: proxy, animated: true)
                    }
                    .onChange(of: player.lyricsSignature) { _, _ in
                        let syncedPos = player.acousticLyricPosition()
                        let syncedIdx = LyricsEngine.index(in: lines, at: syncedPos)
                        scrollToLyric(target: syncedIdx, count: lines.count, firstAt: lines.first?.at ?? 0, proxy: proxy, animated: false)
                    }
                    .onAppear {
                        scrollToLyric(target: curIdx, count: lines.count, firstAt: lines.first?.at ?? 0, proxy: proxy, animated: false)
                    }
                }
            }
        }
    }

    private func scrollToLyric(target: Int, count: Int, firstAt: TimeInterval, proxy: ScrollViewProxy, animated: Bool) {
        guard count > 0 else { return }
        let apply = {
            if target >= 0 && target < count {
                proxy.scrollTo(target, anchor: UnitPoint(x: 0.5, y: 0.34))
            } else if firstAt >= 2.2 {
                proxy.scrollTo("tv-interlude-intro", anchor: UnitPoint(x: 0.5, y: 0.34))
            } else {
                proxy.scrollTo(0, anchor: UnitPoint(x: 0.5, y: 0.34))
            }
        }
        if animated {
            withAnimation(.spring(response: 0.54, dampingFraction: 0.85)) {
                apply()
            }
        } else {
            apply()
        }
    }
}

private struct TVLyricLineRow: View {
    let line: LyricLine
    let presentation: LyricLinePresentation
    let allowsBlur: Bool
    let isCredit: Bool
    let position: TimeInterval
    let accent: Color
    let reduceMotion: Bool
    let onTap: () -> Void

    @FocusState private var isFocused: Bool

    var body: some View {
        let isActive = (presentation.tier == .current)
        let usesWordFlow = (presentation.tier == .current || presentation.tier == .near1)
        let primarySize: CGFloat = 46
        let translationSize: CGFloat = isActive ? 28 : 24
        let blurRadius: CGFloat = isFocused ? 0 : (allowsBlur ? CGFloat(presentation.blurRadius * 1.15) : 0)
        let scale: CGFloat = isFocused ? 1.03 : CGFloat(presentation.scale)
        let primaryOpacity: Double = isFocused ? 1.0 : presentation.primaryOpacity
        let transOpacity: Double = isFocused ? 0.86 : presentation.translationOpacity

        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 10) {
                if usesWordFlow {
                    let words = LyricsEngine.displayWords(for: line)
                    if words.count > 140 {
                        fallbackConcatenatedText(words: words, isActive: isActive, fontSize: primarySize, staticOpacity: primaryOpacity)
                    } else {
                        TVAppleMusicWordFlowLayout(lineSpacing: 10) {
                            ForEach(Array(words.enumerated()), id: \.offset) { _, word in
                                let parts = LyricsEngine.splitWordTrailingWhitespace(word.text)
                                let motion = isActive
                                    ? LyricsEngine.wordMotion(for: word, at: position, reduceMotion: reduceMotion)
                                    : LyricWordMotion(wipeProgress: 0, liftY: 0, scale: 1.0, glowIntensity: 0, isActive: false)
                                TVAppleMusicWordItemView(
                                    parts: parts,
                                    motion: motion,
                                    isActiveHighlight: isActive,
                                    fontSize: primarySize,
                                    fontWeight: isCredit ? .semibold : .heavy,
                                    staticTintOpacity: primaryOpacity,
                                    accent: accent
                                )
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                } else {
                    Text(line.text)
                        .font(.system(size: primarySize, weight: isCredit ? .semibold : .bold))
                        .foregroundStyle(.white.opacity(primaryOpacity))
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }

                if !line.translation.isEmpty {
                    Text(line.translation)
                        .font(.system(size: translationSize, weight: .semibold))
                        .foregroundStyle(.white.opacity(transOpacity))
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 22)
            .padding(.vertical, 14)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(Color.white.opacity(isFocused ? 0.14 : 0.0))
            )
            .scaleEffect(scale, anchor: .leading)
            .blur(radius: blurRadius)
            .animation(.easeOut(duration: 0.22), value: isFocused)
            .animation(.spring(response: 0.50, dampingFraction: 0.84), value: presentation.tier)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }

    private func fallbackConcatenatedText(
        words: [LyricWord],
        isActive: Bool,
        fontSize: CGFloat,
        staticOpacity: Double
    ) -> some View {
        var combined = Text("")
        if isActive {
            for word in words {
                let motion = LyricsEngine.wordMotion(for: word, at: position, reduceMotion: reduceMotion)
                let opacity = 0.36 + 0.64 * motion.wipeProgress
                combined = combined + Text(word.text).foregroundColor(.white.opacity(opacity))
            }
        } else {
            combined = Text(line.text).foregroundColor(.white.opacity(staticOpacity))
        }
        return combined
            .font(.system(size: fontSize, weight: isCredit ? .semibold : .heavy))
            .multilineTextAlignment(.leading)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Apple TV 原生可聚焦遥控快进/快退进度条（含居中无损音质徽标）

private struct TVInteractiveProgressBar: View {
    @ObservedObject var player: PlayerEngine
    let track: Track
    let sourceName: String
    let accent: Color
    let showAudioBadge: Bool
    var compactBadge: Bool = false
    var isSurfaceVisible: Bool = true
    var onTapAudioBadge: (() -> Void)? = nil

    @Environment(\.scenePhase) private var scenePhase
    @FocusState private var isFocused: Bool

    var body: some View {
        let _ = player.position
        let _ = player.seekSettledRevision
        let _ = player.activeSignalCodec
        let _ = player.signalPathRevision
        let signalPath = player.currentAudioSignalPath(sourceDisplayName: sourceName)
        let isPaused = !isSurfaceVisible || scenePhase != .active || !player.isPlaying
        TimelineView(.animation(minimumInterval: 0.10, paused: isPaused)) { _ in
            let dur = max(1.0, player.duration > 0 ? player.duration : track.durationSeconds)
            let cur = min(dur, max(0.0, player.acousticLyricPosition()))
            let ratio = cur / dur

            VStack(spacing: 12) {
                Button {
                    player.togglePlay()
                } label: {
                    GeometryReader { geo in
                        let trackH: CGFloat = isFocused ? 16 : 10
                        let fillW = max(trackH, geo.size.width * CGFloat(ratio))
                        ZStack(alignment: .leading) {
                            Capsule()
                                .fill(Color.white.opacity(isFocused ? 0.28 : 0.18))
                                .frame(height: trackH)
                            Capsule()
                                .fill(
                                    LinearGradient(
                                        colors: isFocused ? [.white, .white] : [.white.opacity(0.95), accent.opacity(0.92)],
                                        startPoint: .leading,
                                        endPoint: .trailing
                                    )
                                )
                                .frame(width: fillW, height: trackH)
                                .shadow(color: isFocused ? .white.opacity(0.55) : .clear, radius: 10)
                        }
                        .frame(maxHeight: .infinity, alignment: .center)
                    }
                    .frame(height: 24)
                    .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
                }
                .tvCleanFocusButton()
                .focused($isFocused)
                .overlay(alignment: .top) {
                    if isFocused {
                        Text(I18n.t("Seek Hint"))
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.92))
                            .padding(.horizontal, 18)
                            .padding(.vertical, 6)
                            .background(Capsule().fill(Color.black.opacity(0.62)))
                            .offset(y: -40)
                            .transition(.opacity)
                    }
                }
                #if os(tvOS)
                .onMoveCommand { dir in
                    guard isFocused else { return }
                    switch dir {
                    case .left:
                        player.seek(to: max(0, player.livePlaybackPosition() - 10))
                    case .right:
                        player.seek(to: min(dur, player.livePlaybackPosition() + 10))
                    default:
                        break
                    }
                }
                #endif
                .tvFocusSection()

                if compactBadge {
                    VStack(spacing: 10) {
                        HStack {
                            Text(TVDesign.formatDuration(cur))
                            Spacer()
                            Text("-\(TVDesign.formatDuration(max(0, dur - cur)))")
                        }
                        .font(.system(size: 20, weight: .medium, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(isFocused ? .white : .white.opacity(0.62))

                        if showAudioBadge {
                            TVAudioFormatBadge(
                                signalPath: signalPath,
                                stream: player.currentStream,
                                track: track,
                                compact: true,
                                onTap: onTapAudioBadge
                            )
                        }
                    }
                    .tvFocusSection()
                } else {
                    ZStack {
                        HStack {
                            Text(TVDesign.formatDuration(cur))
                            Spacer()
                            Text("-\(TVDesign.formatDuration(max(0, dur - cur)))")
                        }
                        .font(.system(size: 20, weight: .medium, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(isFocused ? .white : .white.opacity(0.62))

                        if showAudioBadge {
                            TVAudioFormatBadge(
                                signalPath: signalPath,
                                stream: player.currentStream,
                                track: track,
                                compact: false,
                                onTap: onTapAudioBadge
                            )
                        }
                    }
                    .tvFocusSection()
                }
            }
        }
    }
}

// MARK: - 播放页独立控件与评论卡片

private struct TVModeChipButton<FocusValue: Hashable>: View {
    let title: String
    let systemImage: String
    let selected: Bool
    let accent: Color
    var focusBinding: FocusState<FocusValue?>.Binding
    let focusTarget: FocusValue
    let action: () -> Void

    private var isFocused: Bool {
        focusBinding.wrappedValue == focusTarget
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: systemImage)
                    .font(.system(size: 20, weight: .semibold))
                Text(title)
                    .font(.system(size: 22, weight: .semibold))
                    .lineLimit(1)
            }
            .fixedSize(horizontal: true, vertical: false)
            .foregroundStyle(isFocused ? .black : (selected ? .white : .white.opacity(0.76)))
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
            .background(
                Capsule()
                    .fill(isFocused ? Color.white : (selected ? accent : Color.clear))
            )
            .scaleEffect(isFocused ? 1.06 : 1.0)
            .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused(focusBinding, equals: focusTarget)
    }
}

private struct TVPrimaryPlayButton<FocusValue: Hashable>: View {
    let isPlaying: Bool
    var isLoading: Bool = false
    let accent: Color
    var compact: Bool = false
    var focusBinding: FocusState<FocusValue?>.Binding?
    let focusTarget: FocusValue?
    let action: () -> Void
    @FocusState private var localFocused: Bool

    init(
        isPlaying: Bool,
        isLoading: Bool = false,
        accent: Color,
        compact: Bool = false,
        focusBinding: FocusState<FocusValue?>.Binding,
        focusTarget: FocusValue,
        action: @escaping () -> Void
    ) {
        self.isPlaying = isPlaying
        self.isLoading = isLoading
        self.accent = accent
        self.compact = compact
        self.focusBinding = focusBinding
        self.focusTarget = focusTarget
        self.action = action
    }

    private var isFocused: Bool {
        if let focusBinding, let focusTarget {
            return focusBinding.wrappedValue == focusTarget
        }
        return localFocused
    }

    var body: some View {
        let dim: CGFloat = compact ? 78 : 96
        let btn = Button(action: action) {
            ZStack {
                if isLoading {
                    ProgressView()
                        .tint(isFocused ? .black : .white)
                        .scaleEffect(compact ? 1.15 : 1.35)
                } else {
                    Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: compact ? 30 : 38, weight: .bold))
                        .foregroundStyle(isFocused ? .black : .white)
                }
            }
            .frame(width: dim, height: dim)
            .background(Circle().fill(isFocused ? Color.white : accent))
            .scaleEffect(isFocused ? 1.10 : 1.0)
            .shadow(color: accent.opacity(isFocused ? 0.55 : 0.32), radius: isFocused ? 24 : 14, y: 8)
            .animation(.spring(response: 0.24, dampingFraction: 0.76), value: isFocused)
        }
        .tvCleanFocusButton()

        if let focusBinding, let focusTarget {
            btn.focused(focusBinding, equals: focusTarget)
        } else {
            btn.focused($localFocused)
        }
    }
}

/// 播放页缓冲/版权/网络报错反馈条：提供高对比视觉警示与一键重试 / 下一首恢复按钮
private struct TVPlaybackErrorBanner: View {
    let message: String
    let canSkipNext: Bool
    let compact: Bool
    let accent: Color
    let onRetry: () -> Void
    let onNext: () -> Void

    var body: some View {
        HStack(spacing: compact ? 10 : 16) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(.system(size: compact ? 20 : 24, weight: .bold))
                .foregroundStyle(Color(red: 1.0, green: 0.74, blue: 0.30))

            Text(message)
                .font(.system(size: compact ? 18 : 21, weight: .semibold))
                .foregroundStyle(.white.opacity(0.94))
                .lineLimit(2)
                .multilineTextAlignment(.leading)

            Spacer(minLength: 8)

            TVErrorMiniActionButton(title: I18n.t("Retry"), prominent: true, accent: accent, compact: compact, action: onRetry)

            if canSkipNext && !compact {
                TVErrorMiniActionButton(title: I18n.t("Next"), prominent: false, accent: accent, compact: compact, action: onNext)
            }
        }
        .padding(.horizontal, compact ? 16 : 22)
        .padding(.vertical, compact ? 12 : 14)
        .tvGlassSurface(cornerRadius: 20, tint: Color(red: 0.95, green: 0.36, blue: 0.24), strokeOpacity: 0.28)
    }
}

private struct TVErrorMiniActionButton: View {
    let title: String
    let prominent: Bool
    let accent: Color
    let compact: Bool
    let action: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: compact ? 17 : 19, weight: .bold))
                .foregroundStyle(isFocused ? .black : .white)
                .padding(.horizontal, compact ? 16 : 20)
                .padding(.vertical, compact ? 8 : 10)
                .background(
                    Capsule()
                        .fill(isFocused ? Color.white : (prominent ? accent : Color.white.opacity(0.16)))
                )
                .scaleEffect(isFocused ? 1.06 : 1.0)
                .animation(.spring(response: 0.22, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

private struct TVIconPillButton<FocusValue: Hashable>: View {
    let systemImage: String
    let active: Bool
    let accent: Color
    var compact: Bool = false
    var focusBinding: FocusState<FocusValue?>.Binding?
    let focusTarget: FocusValue?
    let action: () -> Void
    @FocusState private var localFocused: Bool

    init(
        systemImage: String,
        active: Bool,
        accent: Color,
        compact: Bool = false,
        focusBinding: FocusState<FocusValue?>.Binding,
        focusTarget: FocusValue,
        action: @escaping () -> Void
    ) {
        self.systemImage = systemImage
        self.active = active
        self.accent = accent
        self.compact = compact
        self.focusBinding = focusBinding
        self.focusTarget = focusTarget
        self.action = action
    }

    init(
        systemImage: String,
        active: Bool,
        accent: Color,
        compact: Bool = false,
        action: @escaping () -> Void
    ) where FocusValue == Int {
        self.systemImage = systemImage
        self.active = active
        self.accent = accent
        self.compact = compact
        self.focusBinding = nil
        self.focusTarget = nil
        self.action = action
    }

    private var isFocused: Bool {
        if let focusBinding, let focusTarget {
            return focusBinding.wrappedValue == focusTarget
        }
        return localFocused
    }

    var body: some View {
        let dim: CGFloat = compact ? 62 : 74
        let btn = Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: compact ? 24 : 28, weight: .semibold))
                .foregroundStyle(isFocused ? .black : (active ? accent : .white.opacity(0.90)))
                .frame(width: dim, height: dim)
                .background(
                    Circle()
                        .fill(isFocused ? Color.white : (active ? accent.opacity(0.24) : Color.white.opacity(0.13)))
                )
                .scaleEffect(isFocused ? 1.09 : 1.0)
                .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()

        if let focusBinding, let focusTarget {
            btn.focused(focusBinding, equals: focusTarget)
        } else {
            btn.focused($localFocused)
        }
    }
}

private struct TVMiniTransportButton: View {
    let title: String
    let systemImage: String
    let action: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: systemImage)
                    .font(.system(size: 20, weight: .semibold))
                Text(title)
                    .font(.system(size: 20, weight: .semibold))
            }
            .foregroundStyle(isFocused ? .black : .white.opacity(0.82))
            .padding(.horizontal, 20)
            .padding(.vertical, 10)
            .background(Capsule().fill(isFocused ? Color.white : Color.white.opacity(0.10)))
            .scaleEffect(isFocused ? 1.06 : 1.0)
            .animation(.spring(response: 0.22, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

private struct TVCommentCardView: View {
    let comment: Comment
    let accent: Color
    let onLike: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: onLike) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 14) {
                    TVArtworkView(urlString: comment.avatarUrl, size: 44, cornerRadius: 22, circular: true)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(comment.author)
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundStyle(isFocused ? .black : .white)
                        if let ts = comment.time, ts > 0 {
                            let sec = ts > 10_000_000_000 ? TimeInterval(ts) / 1000.0 : TimeInterval(ts)
                            Text(Date(timeIntervalSince1970: sec).formatted(date: .abbreviated, time: .omitted))
                                .font(.system(size: 20))
                                .foregroundStyle(isFocused ? .black.opacity(0.55) : .white.opacity(0.45))
                        }
                    }
                    Spacer()
                    if let likes = comment.likes {
                        HStack(spacing: 6) {
                            Image(systemName: (comment.liked == true) ? "hand.thumbsup.fill" : "hand.thumbsup")
                            Text("\(likes)")
                                .monospacedDigit()
                        }
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundStyle((comment.liked == true) ? accent : (isFocused ? .black.opacity(0.75) : .white.opacity(0.65)))
                    }
                }

                Text(comment.text.trimmingCharacters(in: .whitespacesAndNewlines))
                    .font(.system(size: 24, weight: .regular))
                    .lineSpacing(6)
                    .foregroundStyle(isFocused ? .black.opacity(0.90) : .white.opacity(0.88))
                    .multilineTextAlignment(.leading)
            }
            .padding(24)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(isFocused ? Color.white : Color.white.opacity(0.08))
            )
            .scaleEffect(isFocused ? 1.02 : 1.0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// 多位合唱歌手大屏快捷选择弹窗
private struct TVMultiArtistPickerSheet: View {
    @EnvironmentObject private var app: AppModel
    let artists: [Artist]
    let accent: Color
    let onSelect: (Artist) -> Void

    var body: some View {
        ZStack {
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.78)
            VStack(alignment: .leading, spacing: 28) {
                Text(I18n.t("Go to Artist"))
                    .font(.system(size: 46, weight: .bold))
                    .foregroundStyle(.white)

                ScrollView {
                    VStack(spacing: 16) {
                        ForEach(Array(artists.enumerated()), id: \.offset) { _, artist in
                            TVArtistChoiceRow(artist: artist, accent: accent) {
                                onSelect(artist)
                            }
                        }
                    }
                    .padding(.vertical, 10)
                }
                .tvUnclippedScroll()
            }
            .padding(TVDesign.horizontalInset)
        }
    }
}

private struct TVArtistChoiceRow: View {
    let artist: Artist
    let accent: Color
    let action: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: action) {
            HStack(spacing: 22) {
                TVArtworkView(urlString: artist.imageUrl, size: 68, circular: true)
                Text(artist.name)
                    .font(.system(size: 28, weight: .semibold))
                    .foregroundStyle(isFocused ? .black : .white)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 22, weight: .bold))
                    .foregroundStyle(isFocused ? .black.opacity(0.65) : .white.opacity(0.45))
            }
            .padding(.horizontal, 28)
            .padding(.vertical, 18)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(isFocused ? Color.white : Color.white.opacity(0.08))
            )
            .scaleEffect(isFocused ? 1.025 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.36 : 0), radius: isFocused ? 18 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}
