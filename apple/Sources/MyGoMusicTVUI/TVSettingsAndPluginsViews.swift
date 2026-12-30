// TVSettingsAndPluginsViews.swift
// Apple TV 左右分栏设置中心：已安装插件管理（含酷狗概念版等扫码/伴侣登录、配置、更新审批）、
// 社区插件商店一键安装、手机伴侣二维码控制台、播放音质与主题外观设置

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

public struct TVSettingsView: View {
    public enum SectionTab: String, CaseIterable, Identifiable {
        case plugins
        case store
        case companion
        case playback
        case appearance

        public var id: String { rawValue }

        var title: String {
            switch self {
            case .plugins: return I18n.t("Plugins")
            case .store: return I18n.t("Plugin Store")
            case .companion: return I18n.t("Phone Companion")
            case .playback: return I18n.t("Audio Quality")
            case .appearance: return I18n.t("Appearance")
            }
        }

        var icon: String {
            switch self {
            case .plugins: return "puzzlepiece.extension.fill"
            case .store: return "square.grid.2x2.fill"
            case .companion: return "qrcode"
            case .playback: return "hifispeaker.2.fill"
            case .appearance: return "paintpalette.fill"
            }
        }
    }

    @EnvironmentObject private var app: AppModel
    @ObservedObject public var companion: TVCompanionServer
    @State private var selectedSection: SectionTab
    @State private var githubRepoInput: String = ""
    @State private var editingPluginID: String? = nil
    @State private var pendingRemovePlugin: (id: String, name: String)? = nil
    @State private var showRemovePluginConfirm: Bool = false
    @State private var pendingSignOutPlugin: (id: String, name: String)? = nil
    @State private var showSignOutPluginConfirm: Bool = false
    @State private var showClearCacheConfirm: Bool = false
    @FocusState private var focusedSection: SectionTab?
    @Namespace private var settingsSidebarFocusScope

    public init(companion: TVCompanionServer, initialSection: SectionTab = .plugins) {
        self.companion = companion
        self._selectedSection = State(initialValue: initialSection)
    }

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        ZStack {
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.70)

            HStack(alignment: .top, spacing: TVDesign.sidebarSpacing) {
                // 左侧设置分组栏（与音乐库严格同宽 350pt、同内边距、同顶边基线）
                VStack(alignment: .leading, spacing: 12) {
                    Text(I18n.t("Settings"))
                        .font(.system(size: 40, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.bottom, 12)
                        .padding(.leading, 12)

                    ForEach(SectionTab.allCases) { tab in
                        TVSettingsNavRow(
                            tab: tab,
                            title: tab.title,
                            icon: tab.icon,
                            badgeCount: tab == .plugins ? app.availablePluginUpdateCount : 0,
                            isSelected: selectedSection == tab,
                            accent: accent,
                            focusedSection: $focusedSection
                        ) {
                            selectedSection = tab
                            focusedSection = tab
                            DispatchQueue.main.async {
                                if selectedSection == tab && focusedSection == nil {
                                    focusedSection = tab
                                }
                            }
                            if tab == .store && app.communityPlugins.isEmpty {
                                Task { await app.loadCommunityPlugins() }
                            }
                        }
                        #if os(tvOS)
                        .prefersDefaultFocus(selectedSection == tab, in: settingsSidebarFocusScope)
                        #endif
                    }

                    Spacer()

                    VStack(alignment: .leading, spacing: 4) {
                        Text("MyGo Music · Apple TV")
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.68))
                        Text("v\(JSPluginSource.appVersion)")
                            .font(.system(size: 20, weight: .medium, design: .rounded))
                            .foregroundStyle(.white.opacity(0.45))
                    }
                    .padding(.leading, 12)
                }
                .frame(width: TVDesign.sidebarWidth)
                .padding(24)
                .tvGlassSurface(cornerRadius: 28, strokeOpacity: 0.14)
                #if os(tvOS)
                .focusScope(settingsSidebarFocusScope)
                #endif
                .tvFocusSection()

                // 右侧详情面板（与左侧栏顶边精确基线对齐）
                ScrollView {
                    VStack(alignment: .leading, spacing: selectedSection == .appearance ? 22 : 28) {
                        switch selectedSection {
                        case .plugins:
                            installedPluginsPane(accent: accent)
                        case .store:
                            pluginStorePane(accent: accent)
                        case .companion:
                            companionPane(accent: accent)
                        case .playback:
                            playbackPane(accent: accent)
                        case .appearance:
                            appearancePane(accent: accent)
                        }
                    }
                    .padding(.top, selectedSection == .appearance ? 16 : 24)
                    .padding(.bottom, TVDesign.bottomInset)
                }
                .tvUnclippedScroll()
                .frame(maxWidth: .infinity)
                .tvFocusSection()
            }
            .padding(.horizontal, TVDesign.horizontalInset)
            .padding(.top, 20)
            .padding(.bottom, 32)
        }
        .sheet(isPresented: Binding(
            get: { editingPluginID != nil },
            set: { if !$0 { editingPluginID = nil } }
        )) {
            if let pid = editingPluginID, let plugin = app.pluginSources.first(where: { $0.manifest.id == pid }) {
                TVPluginConfigSheet(plugin: plugin, companion: companion)
                    .environmentObject(app)
            }
        }
        .alert(I18n.t("Confirm Remove Plugin"), isPresented: $showRemovePluginConfirm) {
            Button(I18n.t("Remove"), role: .destructive) {
                if let target = pendingRemovePlugin {
                    app.removePlugin(id: target.id)
                }
                pendingRemovePlugin = nil
            }
            Button(I18n.t("Cancel"), role: .cancel) {
                pendingRemovePlugin = nil
            }
        } message: {
            Text(I18n.tf("Remove plugin confirmation message %s", pendingRemovePlugin?.name ?? ""))
        }
        .alert(I18n.t("Confirm Sign Out"), isPresented: $showSignOutPluginConfirm) {
            Button(I18n.t("Sign Out"), role: .destructive) {
                if let target = pendingSignOutPlugin {
                    Task { await app.signOut(ofSourceID: target.id) }
                }
                pendingSignOutPlugin = nil
            }
            Button(I18n.t("Cancel"), role: .cancel) {
                pendingSignOutPlugin = nil
            }
        } message: {
            Text(I18n.tf("Sign out confirmation message %s", pendingSignOutPlugin?.name ?? ""))
        }
        .alert(I18n.t("Confirm Clear Audio Cache"), isPresented: $showClearCacheConfirm) {
            Button(I18n.t("Clear Audio Cache"), role: .destructive) {
                app.player.diskCache.clear()
                TVArtworkCache.shared.clearDiskCache()
                app.showToast(I18n.t("Cache cleared"))
            }
            Button(I18n.t("Cancel"), role: .cancel) {}
        } message: {
            Text(I18n.tf("Clear audio cache confirmation message %s", formattedCacheSize))
        }
        .onAppear {
            if case .openTab(let tab, let secRaw) = app.pendingTVTopShelfRoute,
               tab.lowercased() == "settings",
               let secRaw,
               let parsed = SectionTab(rawValue: secRaw) {
                selectedSection = parsed
            }
        }
        .onChange(of: app.pendingTVTopShelfRoute) { _, route in
            if case .openTab(let tab, let secRaw) = route,
               tab.lowercased() == "settings",
               let secRaw,
               let parsed = SectionTab(rawValue: secRaw) {
                selectedSection = parsed
            }
        }
        .task(id: selectedSection) {
            if selectedSection == .store && app.communityPlugins.isEmpty && !app.isLoadingCommunityPlugins {
                await app.loadCommunityPlugins()
            }
        }
    }

    // MARK: - 1. 已安装插件管理面板

    @ViewBuilder
    private func installedPluginsPane(accent: Color) -> some View {
        HStack(spacing: 18) {
            Text(I18n.t("Plugins"))
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            Spacer()
            if app.availablePluginUpdateCount > 0 {
                TVActionPillButton(
                    title: I18n.t("Update All"),
                    systemImage: "arrow.down.circle.fill",
                    prominent: true,
                    accent: accent
                ) {
                    Task { await app.updateAllPlugins() }
                }
            }
            TVActionPillButton(
                title: I18n.t("Check for Updates"),
                systemImage: "arrow.clockwise",
                prominent: false,
                accent: accent
            ) {
                Task { await app.checkForPluginUpdates(manual: true) }
            }
        }
        .tvFocusSection()

        if app.pluginSources.isEmpty {
            VStack(alignment: .leading, spacing: 20) {
                Text(I18n.t("No plugins installed"))
                    .font(.system(size: 30, weight: .semibold))
                    .foregroundStyle(.white)
                Text(I18n.t("Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in"))
                    .font(.system(size: 22))
                    .foregroundStyle(.white.opacity(0.68))
                HStack(spacing: 20) {
                    TVActionPillButton(title: I18n.t("Plugin Store"), systemImage: "square.grid.2x2.fill", prominent: true, accent: accent) {
                        selectedSection = .store
                        Task { await app.loadCommunityPlugins() }
                    }
                    TVActionPillButton(title: I18n.t("Phone Companion"), systemImage: "qrcode", prominent: false, accent: accent) {
                        selectedSection = .companion
                    }
                }
            }
            .padding(34)
            .tvGlassSurface(cornerRadius: 24)
            .tvFocusSection()
        } else {
            VStack(spacing: 20) {
                ForEach(app.pluginSources, id: \.manifest.id) { plugin in
                    pluginCard(plugin, accent: accent)
                }
                localSourceCard(accent: accent)
            }
        }

        if !app.pluginLoadFailures.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                Text(I18n.t("Load Warnings"))
                    .font(.system(size: 24, weight: .bold))
                    .foregroundStyle(.orange)
                ForEach(app.pluginLoadFailures) { fail in
                    Text("• \(fail.folderName): \(fail.reason)")
                        .font(.system(size: 20))
                        .foregroundStyle(.white.opacity(0.75))
                }
            }
            .padding(24)
            .tvGlassSurface(cornerRadius: 20, tint: .orange)
        }
    }

    private func pluginCard(_ plugin: JSPluginSource, accent: Color) -> some View {
        let info = plugin.info()
        let pid = info.id
        let isEnabled = app.isSourceEnabled(pid)
        let isActive = app.activeSourceID == pid
        let account = app.accountsBySource[pid]
        let pendingUpdate = app.settings.pluginUpdates[pid]

        return VStack(alignment: .leading, spacing: 18) {
            HStack(spacing: 18) {
                Image(systemName: "puzzlepiece.extension.fill")
                    .font(.system(size: 30))
                    .foregroundStyle(isActive ? accent : .white.opacity(0.85))
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 12) {
                        Text(info.name)
                            .font(.system(size: 30, weight: .bold))
                            .foregroundStyle(.white)
                        if let ver = info.version, !ver.isEmpty {
                            Text("v\(ver)")
                                .font(.system(size: 20, weight: .medium))
                                .foregroundStyle(.white.opacity(0.55))
                        }
                        if isActive {
                            Text(I18n.t("Active"))
                                .font(.system(size: 19, weight: .bold))
                                .padding(.horizontal, 14)
                                .padding(.vertical, 5)
                                .background(Capsule().fill(accent.opacity(0.28)))
                                .foregroundStyle(accent)
                        }
                    }
                    HStack(spacing: 12) {
                        if let account {
                            Circle()
                                .fill(Color(red: 0.25, green: 0.85, blue: 0.48))
                                .frame(width: 9, height: 9)
                            Text("\(I18n.t("Signed in")) · \(account.name)")
                                .foregroundStyle(Color(red: 0.34, green: 0.88, blue: 0.56))
                        } else {
                            Text(isEnabled ? I18n.t("Enabled") : I18n.t("Disabled"))
                                .foregroundStyle(.white.opacity(0.55))
                        }
                        if let pendingUpdate {
                            Text("·")
                            Text(I18n.tf("Update to %s", pendingUpdate))
                                .foregroundStyle(accent)
                        }
                    }
                    .font(.system(size: 20, weight: .medium))
                    .foregroundStyle(.white.opacity(0.62))
                }
                Spacer()
            }

            HStack(spacing: 16) {
                if !isActive && isEnabled {
                    TVActionPillButton(title: I18n.t("Switch Source"), systemImage: "checkmark.circle", prominent: true, accent: accent) {
                        app.switchSource(to: pid)
                    }
                }
                if plugin.can("signIn") {
                    TVActionPillButton(
                        title: account == nil ? I18n.t("Sign In") : I18n.t("Sign Out"),
                        systemImage: account == nil ? "qrcode.viewfinder" : "rectangle.portrait.and.arrow.right",
                        prominent: account == nil,
                        accent: accent
                    ) {
                        if account == nil {
                            Task { await app.signIn(toSourceID: pid) }
                        } else {
                            pendingSignOutPlugin = (id: pid, name: info.name)
                            showSignOutPluginConfirm = true
                        }
                    }
                }
                if !(info.settings?.isEmpty ?? true) {
                    TVActionPillButton(title: I18n.t("Settings"), systemImage: "slider.horizontal.3", prominent: false, accent: accent) {
                        editingPluginID = pid
                    }
                }
                if pendingUpdate != nil {
                    TVActionPillButton(title: I18n.t("Update"), systemImage: "arrow.down.circle", prominent: true, accent: accent) {
                        Task { await app.updatePlugin(id: pid) }
                    }
                }
                TVActionPillButton(
                    title: isEnabled ? I18n.t("Disable") : I18n.t("Enable"),
                    systemImage: isEnabled ? "pause.circle" : "play.circle",
                    prominent: false,
                    accent: accent
                ) {
                    app.setSourceEnabled(pid, enabled: !isEnabled)
                }
                TVActionPillButton(title: I18n.t("Remove"), systemImage: "trash", prominent: false, accent: .red) {
                    pendingRemovePlugin = (id: pid, name: info.name)
                    showRemovePluginConfirm = true
                }
            }
        }
        .padding(28)
        .tvGlassSurface(cornerRadius: 24, tint: isActive ? accent : nil)
        .tvFocusSection()
    }

    /// 内置「本地文件」音源卡：在插件管理页内提供完整数据源切换闭环（首页顶部大卡保持纯净不放音源切换）
    private func localSourceCard(accent: Color) -> some View {
        let isActive = app.activeSourceID == LocalMusicSource.sourceID
        let count = app.localSource.trackCount()
        return HStack(spacing: 18) {
            Image(systemName: "internaldrive.fill")
                .font(.system(size: 30))
                .foregroundStyle(isActive ? accent : .white.opacity(0.80))
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 12) {
                    Text(I18n.t("Local Files"))
                        .font(.system(size: 28, weight: .bold))
                        .foregroundStyle(.white)
                    if isActive {
                        Text(I18n.t("Active"))
                            .font(.system(size: 17, weight: .bold))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 5)
                            .background(Capsule().fill(accent.opacity(0.28)))
                            .foregroundStyle(accent)
                    }
                }
                Text(I18n.tf("%d Tracks", count))
                    .font(.system(size: 20, weight: .medium))
                    .foregroundStyle(.white.opacity(0.58))
            }
            Spacer()
            if !isActive {
                TVActionPillButton(title: I18n.t("Switch Source"), systemImage: "checkmark.circle", prominent: false, accent: accent) {
                    app.switchSource(to: LocalMusicSource.sourceID)
                }
            }
        }
        .padding(28)
        .tvGlassSurface(cornerRadius: 24, tint: isActive ? accent : nil)
        .tvFocusSection()
    }

    // MARK: - 2. 社区插件商店与 GitHub 手动安装

    @ViewBuilder
    private func pluginStorePane(accent: Color) -> some View {
        HStack(spacing: 18) {
            Text(I18n.t("Plugin Store"))
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            Spacer()
            TVActionPillButton(title: I18n.t("Refresh"), systemImage: "arrow.clockwise", prominent: false, accent: accent) {
                Task { await app.loadCommunityPlugins(force: true) }
            }
        }
        .tvFocusSection()

        // 手动输入 GitHub 仓库安装
        VStack(alignment: .leading, spacing: 18) {
            Text(I18n.t("Install from GitHub"))
                .font(.system(size: 28, weight: .bold))
                .foregroundStyle(.white)
            HStack(spacing: 18) {
                TextField(I18n.t("GitHub Repo Placeholder"), text: $githubRepoInput)
                    .font(.system(size: 24))
                    .frame(maxWidth: .infinity)
                TVActionPillButton(
                    title: app.isInstallingPlugin ? I18n.t("Installing…") : I18n.t("Install"),
                    systemImage: "arrow.down.circle.fill",
                    prominent: true,
                    accent: accent
                ) {
                    let repo = githubRepoInput.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !repo.isEmpty else { return }
                    Task {
                        await app.installPluginFromGitHub(repoInput: repo)
                        if app.installErrorMessage == nil {
                            githubRepoInput = ""
                        }
                    }
                }
            }
            if let err = app.installErrorMessage, !err.isEmpty {
                Text(err)
                    .font(.system(size: 20))
                    .foregroundStyle(.red)
            }
        }
        .padding(28)
        .tvGlassSurface(cornerRadius: 24)
        .tvFocusSection()

        // 社区插件发现列表（直接可搜装酷狗概念版、网易云、YouTube Music、B 站等）
        if app.isLoadingCommunityPlugins && app.communityPlugins.isEmpty {
            HStack(spacing: 16) {
                ProgressView()
                Text(I18n.t("Loading…"))
                    .font(.system(size: 24))
                    .foregroundStyle(.white.opacity(0.7))
            }
        } else if let err = app.communityPluginsError, app.communityPlugins.isEmpty {
            Text(err)
                .font(.system(size: 22))
                .foregroundStyle(.orange)
        } else if app.communityPlugins.isEmpty {
            VStack(alignment: .leading, spacing: 18) {
                Text(I18n.t("No community plugins available"))
                    .font(.system(size: 24, weight: .medium))
                    .foregroundStyle(.white.opacity(0.72))
                TVActionPillButton(title: I18n.t("Refresh"), systemImage: "arrow.clockwise", prominent: false, accent: accent) {
                    Task { await app.loadCommunityPlugins(force: true) }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(28)
            .tvGlassSurface(cornerRadius: 24)
            .tvFocusSection()
        } else {
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 24), GridItem(.flexible(), spacing: 24)], spacing: 22) {
                ForEach(app.communityPlugins) { entry in
                    let installed = app.pluginOrigins.values.contains {
                        $0.repo.caseInsensitiveCompare(entry.repo) == .orderedSame
                    }
                    VStack(alignment: .leading, spacing: 14) {
                        HStack(spacing: 14) {
                            Text(entry.shortName)
                                .font(.system(size: 26, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Spacer()
                            Label("\(entry.stars)", systemImage: "star.fill")
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundStyle(.yellow)
                        }
                        Text(entry.repo)
                            .font(.system(size: 20, design: .monospaced))
                            .foregroundStyle(.white.opacity(0.55))
                            .lineLimit(1)
                        if !entry.description.isEmpty {
                            Text(entry.description)
                                .font(.system(size: 20))
                                .foregroundStyle(.white.opacity(0.75))
                                .lineLimit(2)
                        }
                        Spacer(minLength: 4)
                        TVActionPillButton(
                            title: installed ? I18n.t("Installed") : I18n.t("Install"),
                            systemImage: installed ? "checkmark.circle.fill" : "plus.circle.fill",
                            prominent: !installed,
                            accent: accent
                        ) {
                            Task { await app.installPluginFromGitHub(repoInput: entry.repo) }
                        }
                    }
                    .padding(24)
                    .tvGlassSurface(cornerRadius: 22)
                    .tvFocusSection()
                }
            }
        }
    }

    // MARK: - 3. 手机伴侣二维码控制台（tvOS 插件 100% 可用的终极保障）

    @ViewBuilder
    private func companionPane(accent: Color) -> some View {
        Text(I18n.t("Phone Companion"))
            .font(.system(size: 42, weight: .bold))
            .foregroundStyle(.white)

        HStack(alignment: .center, spacing: 48) {
            if companion.status.isRunning {
                TVQRCodeView(content: companion.status.baseURLString, size: 320)
            } else {
                RoundedRectangle(cornerRadius: 26, style: .continuous)
                    .fill(Color.white.opacity(0.08))
                    .frame(width: 320, height: 320)
                    .overlay(
                        Image(systemName: "qrcode")
                            .font(.system(size: 96))
                            .foregroundStyle(.white.opacity(0.28))
                    )
            }

            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 14) {
                    Circle()
                        .fill(companion.status.isRunning ? Color.green : Color.orange)
                        .frame(width: 14, height: 14)
                    Text(companion.status.isRunning ? I18n.t("Companion Running") : I18n.t("Companion Stopped"))
                        .font(.system(size: 30, weight: .bold))
                        .foregroundStyle(.white)
                    if companion.status.isRunning && !companion.status.token.isEmpty {
                        Text("\(I18n.t("Pairing Code")): \(companion.status.token)")
                            .font(.system(size: 20, weight: .semibold, design: .monospaced))
                            .foregroundStyle(.white.opacity(0.84))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 6)
                            .background(Capsule().fill(Color.white.opacity(0.11)))
                    }
                }

                if companion.status.isRunning {
                    Text(companion.status.baseURLString)
                        .font(.system(size: 24, weight: .semibold, design: .monospaced))
                        .foregroundStyle(accent)
                        .lineLimit(1)
                        .minimumScaleFactor(0.78)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 10)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.black.opacity(0.35)))
                } else if let err = companion.status.lastError, !err.isEmpty {
                    Text("\(I18n.t("Companion Error"))：\(err)")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(.orange)
                        .padding(.horizontal, 18)
                        .padding(.vertical, 12)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.orange.opacity(0.16)))
                }

                VStack(alignment: .leading, spacing: 10) {
                    Label(I18n.t("TV Companion Sync Tip"), systemImage: "iphone.and.arrow.forward")
                        .foregroundStyle(.white.opacity(0.92))
                    Label(I18n.t("Companion Step 1"), systemImage: "wifi")
                    Label(I18n.t("Companion Step 2"), systemImage: "qrcode.viewfinder")
                    Label(I18n.t("Companion Step 3"), systemImage: "checkmark.shield.fill")
                }
                .font(.system(size: 20, weight: .medium))
                .foregroundStyle(.white.opacity(0.76))

                if !companion.lastEventMessage.isEmpty {
                    Text(companion.lastEventMessage)
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(Color(red: 0.34, green: 0.88, blue: 0.56))
                }

                HStack(spacing: 18) {
                    TVActionPillButton(
                        title: companion.status.isRunning ? I18n.t("Stop Companion") : I18n.t("Start Companion"),
                        systemImage: companion.status.isRunning ? "stop.circle.fill" : "play.circle.fill",
                        prominent: !companion.status.isRunning,
                        accent: accent
                    ) {
                        if companion.status.isRunning {
                            companion.stop()
                        } else {
                            _ = companion.start()
                        }
                    }

                    TVActionPillButton(
                        title: I18n.t("Refresh QR Code"),
                        systemImage: "arrow.clockwise",
                        prominent: false,
                        accent: accent
                    ) {
                        _ = companion.restartWithFreshToken()
                    }
                }
                .padding(.top, 4)
            }
            Spacer(minLength: 0)
        }
        .padding(36)
        .tvGlassSurface(cornerRadius: 28)
        .tvFocusSection()
        .onAppear {
            // 打开手机伴侣面板时自动巡检端口与最新局域网 IP，失效即原地恢复
            _ = companion.ensureHealthy()
        }
    }

    // MARK: - 4. 播放与音质设置

    @ViewBuilder
    private func playbackPane(accent: Color) -> some View {
        Text(I18n.t("Audio Quality"))
            .font(.system(size: 42, weight: .bold))
            .foregroundStyle(.white)

        VStack(alignment: .leading, spacing: 24) {
            Text(I18n.t("Streaming Quality"))
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(.white)

            TVSegmentedControl(
                options: AudioQuality.allCases,
                selection: Binding(
                    get: { app.settings.wifiQuality },
                    set: {
                        app.settings.wifiQuality = $0
                        app.settings.quality = $0
                        app.player.invalidatePrefetchedMediaForQualityChange()
                    }
                ),
                accent: accent,
                embeddedInGlass: true,
                systemImage: {
                    switch $0 {
                    case .standard: return "waveform"
                    case .high: return "speaker.wave.2.fill"
                    case .lossless: return "hifispeaker.fill"
                    }
                },
                title: { I18n.t($0.labelKey) }
            )

            Divider().overlay(Color.white.opacity(0.12))

            VStack(spacing: 14) {
                TVSettingsToggleRow(
                    title: I18n.t("Gapless Playback"),
                    subtitle: I18n.t("Gapless Playback Description"),
                    systemImage: "infinity",
                    isOn: app.settings.gaplessPlayback,
                    accent: accent
                ) {
                    app.settings.gaplessPlayback.toggle()
                }

                TVSettingsActionRow(
                    title: I18n.t("Clear Audio Cache"),
                    subtitle: I18n.t("Clear Audio Cache Description"),
                    systemImage: "trash",
                    valueText: formattedCacheSize,
                    accent: accent,
                    destructive: true
                ) {
                    showClearCacheConfirm = true
                }
            }
            .tvFocusSection()
        }
        .padding(32)
        .tvGlassSurface(cornerRadius: 26)
        .tvFocusSection()
    }

    private var formattedCacheSize: String {
        let mb = Double(app.player.diskCache.usedBytes()) / (1024 * 1024)
        return String(format: "%.1f MB", mb)
    }

    // MARK: - 5. 外观、应用图标、主题与律动舞台风格

    @ViewBuilder
    private func appearancePane(accent: Color) -> some View {
        Text(I18n.t("Appearance"))
            .font(.system(size: 42, weight: .bold))
            .foregroundStyle(.white)

        // 应用图标切换（MyGo Music 全铺满黑胶视差图标 <-> 新版 Liquid Glass Apple Music 视差图标）
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 16) {
                Text(I18n.t("App Icon"))
                    .font(.system(size: 26, weight: .semibold))
                    .foregroundStyle(.white)
                Spacer()
                Text(I18n.t(app.settings.appIconPreset.labelKey))
                    .font(.system(size: 21, weight: .medium))
                    .foregroundStyle(.white.opacity(0.60))
            }

            HStack(spacing: 28) {
                ForEach(AppIconPreset.allCases) { preset in
                    TVAppIconOptionCard(
                        preset: preset,
                        isSelected: app.settings.appIconPreset == preset,
                        accent: accent
                    ) {
                        TVAppIconSwitcher.apply(preset: preset, app: app)
                    }
                }
                Spacer()
            }
        }
        .padding(22)
        .tvGlassSurface(cornerRadius: 24)
        .tvFocusSection()
        .onAppear {
            TVAppIconSwitcher.syncCurrentPreset(into: app)
        }

        // 主题强调色与律动舞台风格
        VStack(alignment: .leading, spacing: 16) {
            Text(I18n.t("Accent Color"))
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(.white)

            HStack(spacing: 16) {
                ForEach(AccentColorPreset.allCases) { item in
                    TVColorSwatchButton(
                        title: I18n.t(item.labelKey),
                        swatchColor: TVDesign.accentColor(for: item),
                        isSelected: app.settings.accentPreset == item
                    ) {
                        app.settings.accentPreset = item
                    }
                }
            }
            .tvFocusSection()

            Divider().overlay(Color.white.opacity(0.12))

            Text(I18n.t("Stage Style"))
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(.white)

            TVSegmentedControl(
                options: StageStyle.allCases,
                selection: $app.settings.stageStyle,
                accent: accent,
                embeddedInGlass: true,
                systemImage: { _ in "sparkles" },
                title: { I18n.t($0.labelKey) }
            )

            Divider().overlay(Color.white.opacity(0.12))

            VStack(spacing: 12) {
                TVSettingsToggleRow(
                    title: I18n.t("Stage Sparks"),
                    subtitle: I18n.t("Stage Sparks Description"),
                    systemImage: "sparkle",
                    isOn: app.settings.stageSparks,
                    accent: accent
                ) {
                    app.settings.stageSparks.toggle()
                }

                TVSettingsActionRow(
                    title: I18n.t("Language"),
                    subtitle: I18n.t("Language Description"),
                    systemImage: "globe",
                    valueText: app.settings.language.displayName,
                    accent: accent
                ) {
                    let all = AppLanguage.allCases
                    if let idx = all.firstIndex(of: app.settings.language) {
                        app.settings.language = all[(idx + 1) % all.count]
                    } else {
                        app.settings.language = .chinese
                    }
                }
            }
            .tvFocusSection()
        }
        .padding(22)
        .tvGlassSurface(cornerRadius: 24)
        .tvFocusSection()
    }
}

private struct TVSettingsNavRow: View {
    let tab: TVSettingsView.SectionTab
    let title: String
    let icon: String
    let badgeCount: Int
    let isSelected: Bool
    let accent: Color
    var focusedSection: FocusState<TVSettingsView.SectionTab?>.Binding
    let action: () -> Void

    private var isFocused: Bool {
        focusedSection.wrappedValue == tab
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 16) {
                Image(systemName: icon)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(isFocused ? .black : (isSelected ? accent : .white.opacity(0.75)))
                    .frame(width: 34)
                Text(title)
                    .font(.system(size: 25, weight: isSelected || isFocused ? .bold : .medium))
                    .foregroundStyle(isFocused ? .black : .white)
                Spacer()
                if badgeCount > 0 {
                    Text("\(badgeCount)")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 3)
                        .background(Capsule().fill(accent))
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(isFocused ? Color.white : (isSelected ? accent.opacity(0.24) : Color.clear))
            )
            .scaleEffect(isFocused ? 1.04 : 1.0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused(focusedSection, equals: tab)
    }
}

// MARK: - 插件参数配置弹窗（支持遥控器编辑 + 手机伴侣扫码快速填表）

public struct TVPluginConfigSheet: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    public let plugin: JSPluginSource
    @ObservedObject public var companion: TVCompanionServer

    @State private var draftValues: [String: String] = [:]

    public var body: some View {
        let info = plugin.info()
        let specs = info.settings ?? []
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)

        ZStack {
            Color(red: 0.045, green: 0.05, blue: 0.07)
                .ignoresSafeArea()
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.65)
            HStack(alignment: .top, spacing: 56) {
                VStack(alignment: .leading, spacing: 26) {
                    Text("\(info.name) · \(I18n.t("Settings"))")
                        .font(.system(size: 42, weight: .bold))
                        .foregroundStyle(.white)

                    ScrollView {
                        VStack(alignment: .leading, spacing: 22) {
                            ForEach(specs) { spec in
                                let fieldKind = (spec.type ?? "text")
                                    .trimmingCharacters(in: .whitespacesAndNewlines)
                                    .lowercased()
                                let currentValue = draftValues[spec.key] ?? plugin.setting(spec.key)
                                VStack(alignment: .leading, spacing: 12) {
                                    Text(plugin.translate(spec.label))
                                        .font(.system(size: 25, weight: .bold))
                                        .foregroundStyle(.white)
                                    if let help = spec.help, !help.isEmpty {
                                        Text(plugin.translate(help))
                                            .font(.system(size: 20))
                                            .foregroundStyle(.white.opacity(0.64))
                                            .fixedSize(horizontal: false, vertical: true)
                                    }
                                    if fieldKind == "boolean" {
                                        let isOn = currentValue.lowercased() == "true" || currentValue == "1"
                                        TVActionPillButton(
                                            title: isOn ? I18n.t("Enabled") : I18n.t("Disabled"),
                                            systemImage: isOn ? "checkmark.circle.fill" : "circle",
                                            prominent: isOn,
                                            accent: accent
                                        ) {
                                            draftValues[spec.key] = isOn ? "false" : "true"
                                        }
                                        .padding(.top, 4)
                                    } else if fieldKind == "select", let options = spec.options, !options.isEmpty {
                                        let hasUnknownValue = !currentValue.isEmpty
                                            && !options.contains(where: { $0.value == currentValue })
                                        ScrollView(.horizontal, showsIndicators: false) {
                                            HStack(spacing: 16) {
                                                ForEach(options, id: \.value) { opt in
                                                    let isSelected = currentValue == opt.value
                                                    TVActionPillButton(
                                                        title: plugin.translate(opt.label),
                                                        systemImage: isSelected ? "checkmark.circle.fill" : "circle",
                                                        prominent: isSelected,
                                                        accent: accent
                                                    ) {
                                                        draftValues[spec.key] = opt.value
                                                    }
                                                }
                                                if hasUnknownValue {
                                                    TVActionPillButton(
                                                        title: "\(I18n.t("Current value")): \(currentValue)",
                                                        systemImage: "checkmark.circle.fill",
                                                        prominent: true,
                                                        accent: accent
                                                    ) {
                                                        draftValues[spec.key] = currentValue
                                                    }
                                                }
                                            }
                                            .padding(.vertical, 8)
                                        }
                                        .tvUnclippedScroll()
                                    } else if fieldKind == "password" {
                                        SecureField(
                                            plugin.translate(spec.label),
                                            text: Binding(
                                                get: { draftValues[spec.key] ?? plugin.setting(spec.key) },
                                                set: { draftValues[spec.key] = $0 }
                                            )
                                        )
                                        .font(.system(size: 23))
                                    } else {
                                        TextField(
                                            plugin.translate(spec.label),
                                            text: Binding(
                                                get: { draftValues[spec.key] ?? plugin.setting(spec.key) },
                                                set: { draftValues[spec.key] = $0 }
                                            )
                                        )
                                        .font(.system(size: 23))
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(22)
                                .tvGlassSurface(cornerRadius: 20, strokeOpacity: 0.14)
                                .tvFocusSection()
                            }
                        }
                        .padding(.vertical, 8)
                    }
                    .tvUnclippedScroll()

                    HStack(spacing: 20) {
                        TVActionPillButton(title: I18n.t("Save"), systemImage: "checkmark.circle.fill", prominent: true, accent: accent) {
                            for (k, v) in draftValues {
                                try? plugin.setSetting(k, value: v)
                            }
                            app.persistTVBackupSnapshot()
                            if app.activeSourceID == info.id {
                                Task { await app.refreshActiveSource() }
                            }
                            dismiss()
                        }
                        TVActionPillButton(title: I18n.t("Cancel"), systemImage: "xmark", prominent: false, accent: accent) {
                            dismiss()
                        }
                    }
                    .tvFocusSection()
                }
                .frame(maxWidth: .infinity)

                if companion.status.isRunning {
                    VStack(spacing: 18) {
                        TVQRCodeView(content: companion.status.baseURLString, size: 280)
                        Text(I18n.t("Phone Companion"))
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(.white)
                        Text(companion.status.baseURLString)
                            .font(.system(size: 20, design: .monospaced))
                            .foregroundStyle(accent)
                    }
                    .padding(28)
                    .tvGlassSurface(cornerRadius: 26)
                }
            }
            .padding(TVDesign.horizontalInset)
        }
        .onAppear {
            var initMap: [String: String] = [:]
            for s in specs { initMap[s.key] = plugin.setting(s.key) }
            draftValues = initMap
        }
    }
}

// MARK: - Apple TV 应用图标热切换器（MyGo Music <-> Apple Music 官方参考级视差图标）

@MainActor
private enum TVAppIconSwitcher {
    private static var isAppleMusicPrimaryBrand: Bool {
        let brand = (Bundle.main.infoDictionary?["MyGoTVPrimaryBrand"] as? String) ?? ""
        return brand == "AppIconAppleMusicBrand"
    }

    static func currentPreset() -> AppIconPreset {
        #if os(tvOS) && canImport(UIKit)
        let alt = UIApplication.shared.alternateIconName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !alt.isEmpty {
            return alt == "AppIconAppleMusic" ? .appleMusic : .primary
        }
        #endif
        return isAppleMusicPrimaryBrand ? .appleMusic : .primary
    }

    static func targetAlternateIconName(for preset: AppIconPreset) -> String? {
        if isAppleMusicPrimaryBrand {
            return preset == .appleMusic ? nil : "AppIconPrimaryAlt"
        } else {
            return preset == .primary ? nil : "AppIconAppleMusic"
        }
    }

    static func syncCurrentPreset(into app: AppModel) {
        let actual = currentPreset()
        if app.settings.appIconPreset != actual {
            app.settings.appIconPreset = actual
        }
    }

    static func apply(preset: AppIconPreset, app: AppModel) {
        #if os(tvOS) && canImport(UIKit)
        if currentPreset() == preset {
            app.settings.appIconPreset = preset
            return
        }
        guard UIApplication.shared.supportsAlternateIcons else {
            app.showToast("\(I18n.t("Failed to change app icon")): supportsAlternateIcons=false")
            return
        }
        let targetName = targetAlternateIconName(for: preset)
        UIApplication.shared.setAlternateIconName(targetName) { error in
            Task { @MainActor in
                if let error {
                    let nsErr = error as NSError
                    print("[MyGoTVIcon] setAlternateIconName(\(String(describing: targetName))) failed: \(nsErr.domain) (\(nsErr.code)) \(nsErr.localizedDescription)")
                    syncCurrentPreset(into: app)
                    app.showToast("\(I18n.t("Failed to change app icon")): \(nsErr.localizedDescription)")
                } else {
                    app.settings.appIconPreset = preset
                    app.persistTVBackupSnapshot()
                    app.showToast(I18n.t("Alternate icon updated"))
                }
            }
        }
        #else
        app.settings.appIconPreset = preset
        #endif
    }
}

private struct TVAppIconOptionCard: View {
    let preset: AppIconPreset
    let isSelected: Bool
    let accent: Color
    let action: () -> Void

    @FocusState private var isFocused: Bool

    private var tvPreviewAssetName: String {
        switch preset {
        case .primary: return "TVIconPreviewPrimary"
        case .appleMusic: return "TVIconPreviewAppleMusic"
        }
    }

    var body: some View {
        Button(action: action) {
            VStack(spacing: 12) {
                ZStack(alignment: .topTrailing) {
                    Image(tvPreviewAssetName)
                        .resizable()
                        .aspectRatio(contentMode: .fill)
                        .frame(width: 228, height: 136)
                        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .strokeBorder(
                                    isFocused ? Color.white : (isSelected ? Color.white.opacity(0.85) : Color.white.opacity(0.22)),
                                    lineWidth: isFocused ? 4 : (isSelected ? 2 : 1)
                                )
                        )
                        .shadow(color: .black.opacity(isFocused ? 0.55 : 0.25), radius: isFocused ? 24 : 10, y: isFocused ? 12 : 5)

                    if isSelected {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 26, weight: .bold))
                            .foregroundStyle(.white, accent)
                            .background(Circle().fill(Color.black.opacity(0.22)))
                            .shadow(color: .black.opacity(0.42), radius: 6)
                            .padding(10)
                    }
                }

                Text(I18n.t(preset.labelKey))
                    .font(.system(size: 22, weight: isFocused || isSelected ? .bold : .semibold))
                    .foregroundStyle(isFocused ? .white : .white.opacity(isSelected ? 0.95 : 0.72))
            }
            .scaleEffect(isFocused ? 1.07 : 1.0)
            .animation(.spring(response: 0.25, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}
