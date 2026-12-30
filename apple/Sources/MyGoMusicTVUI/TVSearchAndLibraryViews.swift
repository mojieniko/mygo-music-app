// TVSearchAndLibraryViews.swift
// Apple TV 原生搜索（Siri 语音 / iPhone 联动键盘 + 建议胶囊 + 分类结果）与双栏音乐库视图

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI

// MARK: - tvOS 原生搜索视图（保留 Apple TV 原生横排字母键盘，配合启动空闲预热避免首次切换卡顿）

public struct TVSearchView: View {
    @EnvironmentObject private var app: AppModel
    @Binding public var showNowPlaying: Bool
    @State private var navPath = NavigationPath()
    @State private var searchDebounceTask: Task<Void, Never>? = nil
    @State private var showClearHistoryConfirm: Bool = false

    public init(showNowPlaying: Binding<Bool>) {
        self._showNowPlaying = showNowPlaying
    }

    private var searchHorizontalInset: CGFloat {
        #if os(tvOS)
        return 0
        #else
        return TVDesign.horizontalInset
        #endif
    }

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        NavigationStack(path: $navPath) {
            ZStack {
                TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.72)

                ScrollView {
                    VStack(alignment: .leading, spacing: 36) {
                        // 搜索类别分段胶囊条 + 右侧正在播放微胶囊（对称均衡）
                        HStack(spacing: 24) {
                            TVSegmentedControl(
                                options: SearchKind.allCases,
                                selection: $app.searchKind,
                                accent: accent,
                                systemImage: { icon(for: $0) },
                                title: { label(for: $0) }
                            ) { _ in
                                if !app.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                    Task { await app.performSearch() }
                                }
                            }
                            Spacer()
                            if let cur = app.player.currentTrack {
                                TVNowPlayingMiniPill(track: cur, isPlaying: app.player.isPlaying, accent: accent) {
                                    showNowPlaying = true
                                }
                            }
                        }
                        .padding(.horizontal, searchHorizontalInset)
                        .padding(.top, 18)
                        .tvFocusSection()

                        if app.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            // 搜索历史胶囊或优雅空态引导
                            if !app.settings.searchHistory.isEmpty {
                                VStack(alignment: .leading, spacing: 20) {
                                    HStack(spacing: 18) {
                                        Text(I18n.t("Recent Searches"))
                                            .font(.system(size: 34, weight: .bold))
                                            .foregroundStyle(.white)
                                        Spacer()
                                        TVActionPillButton(title: I18n.t("Clear History"), systemImage: "trash", prominent: false, accent: accent) {
                                            showClearHistoryConfirm = true
                                        }
                                    }
                                    .padding(.horizontal, searchHorizontalInset)
                                    .tvFocusSection()

                                    ScrollView(.horizontal, showsIndicators: false) {
                                        HStack(spacing: 18) {
                                            ForEach(app.settings.searchHistory.prefix(10), id: \.self) { keyword in
                                                TVActionPillButton(title: keyword, systemImage: "clock", prominent: false, accent: accent) {
                                                    app.searchQuery = keyword
                                                    Task { await app.performSearch() }
                                                }
                                            }
                                        }
                                        .padding(.horizontal, searchHorizontalInset)
                                        .padding(.vertical, 10)
                                    }
                                    .tvUnclippedScroll()
                                    .tvFocusSection()
                                }
                            } else {
                                VStack(spacing: 18) {
                                    Image(systemName: "magnifyingglass")
                                        .font(.system(size: 64, weight: .medium))
                                        .foregroundStyle(accent.opacity(0.85))
                                    Text(I18n.t("Search Music"))
                                        .font(.system(size: 32, weight: .bold))
                                        .foregroundStyle(.white)
                                    Text(I18n.t("Use Siri Remote or iPhone keyboard to search"))
                                        .font(.system(size: 22))
                                        .foregroundStyle(.white.opacity(0.60))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 84)
                                .tvGlassSurface(cornerRadius: 28, strokeOpacity: 0.14)
                                .padding(.horizontal, searchHorizontalInset)
                            }
                        } else {
                            // 实时建议胶囊
                            if !app.searchSuggestions.isEmpty && app.searchPhase == .idle {
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 18) {
                                        ForEach(app.searchSuggestions.prefix(8), id: \.self) { sug in
                                            TVActionPillButton(title: sug, systemImage: "magnifyingglass", prominent: false, accent: accent) {
                                                app.searchQuery = sug
                                                Task { await app.performSearch() }
                                            }
                                        }
                                    }
                                    .padding(.horizontal, searchHorizontalInset)
                                    .padding(.vertical, 8)
                                }
                                .tvUnclippedScroll()
                                .tvFocusSection()
                            }

                            if app.isSearching {
                                HStack(spacing: 16) {
                                    ProgressView()
                                    Text(I18n.t("Searching…"))
                                        .font(.system(size: 26))
                                        .foregroundStyle(.white.opacity(0.7))
                                }
                                .padding(.horizontal, searchHorizontalInset)
                            } else {
                                searchResultsBody
                            }
                        }
                    }
                    .padding(.bottom, TVDesign.bottomInset)
                }
                .tvUnclippedScroll()
            }
            .searchable(text: $app.searchQuery, prompt: Text(I18n.t("Songs, albums, artists, playlists")))
            .onSubmit(of: .search) {
                searchDebounceTask?.cancel()
                Task { await app.performSearch() }
            }
            .onChange(of: app.searchQuery) { _, newVal in
                searchDebounceTask?.cancel()
                let q = newVal.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !q.isEmpty else { return }
                // 输入防抖仅刷新实时建议，避免半成品关键词顶掉建议胶囊并污染搜索历史
                searchDebounceTask = Task {
                    try? await Task.sleep(nanoseconds: 280_000_000)
                    guard !Task.isCancelled else { return }
                    await app.updateSuggestions(for: q)
                }
            }
            .navigationDestination(for: TVRoute.self) { route in
                routeDestination(route)
            }
            .alert(I18n.t("Confirm Clear Search History"), isPresented: $showClearHistoryConfirm) {
                Button(I18n.t("Clear History"), role: .destructive) {
                    app.settings.searchHistory = []
                }
                Button(I18n.t("Cancel"), role: .cancel) {}
            } message: {
                Text(I18n.t("Clear search history confirmation message"))
            }
        }
    }

    @ViewBuilder
    private var searchResultsBody: some View {
        let res = app.searchResult
        if res.count == 0 && app.searchPhase == .results {
            Text(I18n.t("Nothing found"))
                .font(.system(size: 30, weight: .semibold))
                .foregroundStyle(.white.opacity(0.60))
                .padding(.horizontal, searchHorizontalInset)
        } else {
            VStack(alignment: .leading, spacing: 40) {
                if let tracks = res.tracks, !tracks.isEmpty {
                    LazyVGrid(
                        columns: [GridItem(.flexible(), spacing: 28), GridItem(.flexible(), spacing: 28)],
                        spacing: 14
                    ) {
                        ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                            TVTrackRowView(
                                track: tr,
                                onPlay: {
                                    if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                        showNowPlaying = true
                                    }
                                },
                                onOpenAlbum: { navPath.append(TVRoute.album($0, sourceID: tr.source)) },
                                onOpenArtist: { navPath.append(TVRoute.artist($0, sourceID: tr.source)) }
                            )
                        }
                    }
                    .padding(.horizontal, searchHorizontalInset)
                }

                if let albums = res.albums, !albums.isEmpty {
                    LazyVGrid(
                        columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 5),
                        spacing: 42
                    ) {
                        ForEach(albums) { alb in
                            TVPosterCardButton(title: alb.name, subtitle: alb.artistNames, imageURL: alb.imageUrl) {
                                navPath.append(TVRoute.album(alb))
                            }
                        }
                    }
                    .padding(.horizontal, searchHorizontalInset)
                }

                if let artists = res.artists, !artists.isEmpty {
                    LazyVGrid(
                        columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 5),
                        spacing: 42
                    ) {
                        ForEach(artists) { art in
                            TVPosterCardButton(
                                title: art.name,
                                imageURL: art.imageUrl,
                                size: TVDesign.artistCardSize,
                                circular: true
                            ) {
                                navPath.append(TVRoute.artist(art))
                            }
                        }
                    }
                    .padding(.horizontal, searchHorizontalInset)
                }

                if let playlists = res.playlists, !playlists.isEmpty {
                    LazyVGrid(
                        columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 5),
                        spacing: 42
                    ) {
                        ForEach(playlists) { pl in
                            TVPosterCardButton(title: pl.name, subtitle: pl.owner, imageURL: pl.imageUrl) {
                                navPath.append(TVRoute.playlist(pl))
                            }
                        }
                    }
                    .padding(.horizontal, searchHorizontalInset)
                }

                if let shows = res.shows, !shows.isEmpty {
                    LazyVGrid(
                        columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 5),
                        spacing: 42
                    ) {
                        ForEach(shows) { sh in
                            TVPosterCardButton(title: sh.name, subtitle: sh.publisher, imageURL: sh.imageUrl) {
                                navPath.append(TVRoute.show(sh))
                            }
                        }
                    }
                    .padding(.horizontal, searchHorizontalInset)
                }
            }
        }
    }

    @ViewBuilder
    private func routeDestination(_ route: TVRoute) -> some View {
        Group {
            switch route {
            case .album(let a, let sid): TVAlbumDetailView(album: a, sourceID: sid, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .playlist(let p): TVPlaylistDetailView(playlist: p, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .artist(let ar, let sid): TVArtistDetailView(artist: ar, sourceID: sid, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .show(let s): TVShowDetailView(show: s, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .browse(let p, let t): TVBrowsePageDetailView(page: p, fallbackTitle: t, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .sectionTracks(let title, let sub, let trs): TVSectionTracksDetailView(title: title, subtitle: sub, tracks: trs, showNowPlaying: $showNowPlaying, navPath: $navPath)
            }
        }
        .tvHideTabBarInDetail()
    }

    private func label(for kind: SearchKind) -> String {
        switch kind {
        case .tracks: return I18n.t("Songs")
        case .albums: return I18n.t("Albums")
        case .artists: return I18n.t("Artists")
        case .playlists: return I18n.t("Playlists")
        case .shows: return I18n.t("Podcasts")
        }
    }

    private func icon(for kind: SearchKind) -> String {
        switch kind {
        case .tracks: return "music.note"
        case .albums: return "square.stack.fill"
        case .artists: return "person.fill"
        case .playlists: return "music.note.list"
        case .shows: return "mic.fill"
        }
    }
}

// MARK: - tvOS 双栏音乐库视图（左侧分类边栏 + 右侧大屏内容网格）

public struct TVLibraryView: View {
    public enum Category: String, CaseIterable, Identifiable {
        case liked
        case playlists
        case albums
        case recent
        case shows
        case local

        public var id: String { rawValue }

        var title: String {
            switch self {
            case .liked: return I18n.t("Liked Songs")
            case .playlists: return I18n.t("Playlists")
            case .albums: return I18n.t("Albums")
            case .recent: return I18n.t("Recently Played")
            case .shows: return I18n.t("Podcasts")
            case .local: return I18n.t("Local Files")
            }
        }

        var icon: String {
            switch self {
            case .liked: return "heart.fill"
            case .playlists: return "music.note.list"
            case .albums: return "square.stack.fill"
            case .recent: return "clock.fill"
            case .shows: return "mic.fill"
            case .local: return "internaldrive.fill"
            }
        }
    }

    @EnvironmentObject private var app: AppModel
    @Binding public var showNowPlaying: Bool
    @State private var selectedCategory: Category = .liked
    @State private var navPath = NavigationPath()
    @State private var localTracksCache: [Track] = []
    @FocusState private var focusedCategory: Category?
    @Namespace private var librarySidebarFocusScope

    public init(showNowPlaying: Binding<Bool>) {
        self._showNowPlaying = showNowPlaying
    }

    private var searchHorizontalInset: CGFloat {
        #if os(tvOS)
        return 0
        #else
        return TVDesign.horizontalInset
        #endif
    }

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        NavigationStack(path: $navPath) {
            ZStack {
                TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.78)

                HStack(alignment: .top, spacing: TVDesign.sidebarSpacing) {
                    // 左侧分类边栏（与设置页严格同宽 350pt、同内边距、同顶边基线）
                    VStack(alignment: .leading, spacing: 12) {
                        Text(I18n.t("Library"))
                            .font(.system(size: 40, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.bottom, 12)
                            .padding(.leading, 12)

                        ForEach(Category.allCases) { cat in
                            TVLibrarySidebarItem(
                                category: cat,
                                title: cat.title,
                                icon: cat.icon,
                                isSelected: selectedCategory == cat,
                                accent: accent,
                                focusedCategory: $focusedCategory
                            ) {
                                selectedCategory = cat
                                focusedCategory = cat
                                DispatchQueue.main.async {
                                    if selectedCategory == cat && focusedCategory == nil {
                                        focusedCategory = cat
                                    }
                                }
                                if cat == .local {
                                    Task { await loadLocalTracks() }
                                }
                            }
                            #if os(tvOS)
                            .prefersDefaultFocus(selectedCategory == cat, in: librarySidebarFocusScope)
                            #endif
                        }

                        Spacer()

                        VStack(alignment: .leading, spacing: 4) {
                            Text(app.activeSource.info().name)
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.72))
                                .lineLimit(1)
                            if let acc = app.currentAccount {
                                Text(acc.name)
                                    .font(.system(size: 20))
                                    .foregroundStyle(.white.opacity(0.48))
                                    .lineLimit(1)
                            }
                        }
                        .padding(.leading, 12)
                    }
                    .frame(width: TVDesign.sidebarWidth)
                    .padding(24)
                    .tvGlassSurface(cornerRadius: 28, strokeOpacity: 0.14)
                    #if os(tvOS)
                    .focusScope(librarySidebarFocusScope)
                    #endif
                    .tvFocusSection()

                    // 右侧详情内容区（与左侧边栏顶部基线精确对齐）
                    ScrollView {
                        VStack(alignment: .leading, spacing: 28) {
                            libraryDetailContent(accent: accent)
                        }
                        .padding(.top, 24)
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
            .navigationDestination(for: TVRoute.self) { route in
                Group {
                    switch route {
                    case .album(let a, let sid): TVAlbumDetailView(album: a, sourceID: sid, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    case .playlist(let p): TVPlaylistDetailView(playlist: p, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    case .artist(let ar, let sid): TVArtistDetailView(artist: ar, sourceID: sid, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    case .show(let s): TVShowDetailView(show: s, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    case .browse(let p, let t): TVBrowsePageDetailView(page: p, fallbackTitle: t, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    case .sectionTracks(let title, let sub, let trs): TVSectionTracksDetailView(title: title, subtitle: sub, tracks: trs, showNowPlaying: $showNowPlaying, navPath: $navPath)
                    }
                }
                .tvHideTabBarInDetail()
            }
            .task {
                if case .openLibrary(let catRaw) = app.pendingTVTopShelfRoute,
                   let cat = Category(rawValue: catRaw) {
                    selectedCategory = cat
                }
                await loadLocalTracks()
            }
            .onChange(of: app.pendingTVTopShelfRoute) { _, route in
                if case .openLibrary(let catRaw) = route,
                   let cat = Category(rawValue: catRaw) {
                    selectedCategory = cat
                    if cat == .local {
                        Task { await loadLocalTracks() }
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func libraryDetailContent(accent: Color) -> some View {
        switch selectedCategory {
        case .liked:
            trackListPane(
                title: I18n.t("Liked Songs"),
                tracks: app.likedTracks,
                accent: accent,
                emptyIcon: "heart.fill",
                emptyTitle: I18n.t("No liked songs yet"),
                emptySubtitle: I18n.t("Tap the heart on any song to save it here")
            )
        case .recent:
            trackListPane(
                title: I18n.t("Recently Played"),
                tracks: app.recentTracks,
                accent: accent,
                emptyIcon: "clock.fill",
                emptyTitle: I18n.t("No recent tracks yet"),
                emptySubtitle: I18n.t("Songs you play on Apple TV will appear here")
            )
        case .local:
            trackListPane(
                title: I18n.t("Local Files"),
                tracks: localTracksCache,
                accent: accent,
                emptyIcon: "internaldrive.fill",
                emptyTitle: I18n.t("No local audio files found"),
                emptySubtitle: I18n.t("Upload songs via Phone Companion to play offline"),
                isLocal: true
            )
        case .playlists:
            let all = app.myPlaylists + app.savedPlaylists
            Text(I18n.t("Playlists"))
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            if all.isEmpty {
                emptyStateView(
                    icon: "music.note.list",
                    title: I18n.t("No playlists yet"),
                    subtitle: I18n.t("Save playlists in your music source or sync from iPhone"),
                    accent: accent,
                    actionTitle: I18n.t("Refresh"),
                    action: { Task { await app.refreshActiveSource() } }
                )
            } else {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 4), spacing: 38) {
                    ForEach(all) { pl in
                        TVPosterCardButton(
                            title: pl.name,
                            subtitle: pl.owner,
                            imageURL: pl.imageUrl,
                            size: TVDesign.libraryGridCardSize,
                            onPlayNow: {
                                Task {
                                    if let full = try? await app.activeSource.playlist(id: pl.id),
                                       let tracks = full.tracks, !tracks.isEmpty,
                                       TVPlaybackHelper.playAll(tracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                            },
                            onShuffleNow: {
                                Task {
                                    if let full = try? await app.activeSource.playlist(id: pl.id),
                                       let tracks = full.tracks, !tracks.isEmpty,
                                       TVPlaybackHelper.playShuffled(tracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                            }
                        ) {
                            navPath.append(TVRoute.playlist(pl))
                        }
                    }
                }
                .tvFocusSection()
            }
        case .albums:
            Text(I18n.t("Albums"))
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            if app.savedAlbums.isEmpty {
                emptyStateView(
                    icon: "opticaldisc.fill",
                    title: I18n.t("No saved albums yet"),
                    subtitle: I18n.t("Save albums from Home, Search or Artist pages"),
                    accent: accent,
                    actionTitle: I18n.t("Refresh"),
                    action: { Task { await app.refreshActiveSource() } }
                )
            } else {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 4), spacing: 38) {
                    ForEach(app.savedAlbums) { alb in
                        TVPosterCardButton(
                            title: alb.name,
                            subtitle: alb.artistNames,
                            imageURL: alb.imageUrl,
                            size: TVDesign.libraryGridCardSize,
                            onPlayNow: {
                                Task {
                                    if let outcome = await app.loadAlbumPage(albumID: alb.id, sourceID: nil),
                                       let tracks = outcome.page.tracks, !tracks.isEmpty,
                                       TVPlaybackHelper.playAll(tracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                            },
                            onShuffleNow: {
                                Task {
                                    if let outcome = await app.loadAlbumPage(albumID: alb.id, sourceID: nil),
                                       let tracks = outcome.page.tracks, !tracks.isEmpty,
                                       TVPlaybackHelper.playShuffled(tracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                            }
                        ) {
                            navPath.append(TVRoute.album(alb))
                        }
                    }
                }
                .tvFocusSection()
            }
        case .shows:
            Text(I18n.t("Podcasts"))
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            if app.subscribedShows.isEmpty {
                emptyStateView(
                    icon: "mic.fill",
                    title: I18n.t("No subscribed podcasts yet"),
                    subtitle: I18n.t("Subscribe to shows in your active source to listen here"),
                    accent: accent,
                    actionTitle: I18n.t("Refresh"),
                    action: { Task { await app.refreshActiveSource() } }
                )
            } else {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 36), count: 4), spacing: 38) {
                    ForEach(app.subscribedShows) { sh in
                        TVPosterCardButton(title: sh.name, subtitle: sh.publisher, imageURL: sh.imageUrl, size: TVDesign.libraryGridCardSize) {
                            navPath.append(TVRoute.show(sh))
                        }
                    }
                }
                .tvFocusSection()
            }
        }
    }

    @ViewBuilder
    private func trackListPane(
        title: String,
        tracks: [Track],
        accent: Color,
        emptyIcon: String,
        emptyTitle: String,
        emptySubtitle: String,
        isLocal: Bool = false
    ) -> some View {
        HStack(spacing: 24) {
            Text(title)
                .font(.system(size: 42, weight: .bold))
                .foregroundStyle(.white)
            Spacer()
            if !tracks.isEmpty {
                TVActionPillButton(title: I18n.t("Play All"), systemImage: "play.fill", prominent: true, accent: accent) {
                    if TVPlaybackHelper.playAll(tracks, app: app) {
                        showNowPlaying = true
                    }
                }
                TVActionPillButton(title: I18n.t("Shuffle"), systemImage: "shuffle", prominent: false, accent: accent) {
                    if TVPlaybackHelper.playShuffled(tracks, app: app) {
                        showNowPlaying = true
                    }
                }
            }
        }
        .tvFocusSection()

        if tracks.isEmpty {
            emptyStateView(
                icon: emptyIcon,
                title: emptyTitle,
                subtitle: emptySubtitle,
                accent: accent,
                actionTitle: I18n.t("Refresh"),
                action: {
                    Task {
                        if isLocal {
                            await loadLocalTracks()
                        } else {
                            await app.refreshActiveSource()
                        }
                    }
                }
            )
        } else {
            LazyVStack(spacing: 14) {
                ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                    TVTrackRowView(
                        track: tr,
                        index: idx,
                        onPlay: {
                            if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                showNowPlaying = true
                            }
                        },
                        onOpenAlbum: { navPath.append(TVRoute.album($0)) },
                        onOpenArtist: { navPath.append(TVRoute.artist($0)) }
                    )
                }
            }
        }
    }

    private func emptyStateView(
        icon: String,
        title: String,
        subtitle: String,
        accent: Color,
        actionTitle: String? = nil,
        action: (() -> Void)? = nil
    ) -> some View {
        VStack(spacing: 18) {
            ZStack {
                Circle()
                    .fill(accent.opacity(0.16))
                    .frame(width: 120, height: 120)
                    .blur(radius: 18)
                Image(systemName: icon)
                    .font(.system(size: 56, weight: .semibold))
                    .foregroundStyle(accent.opacity(0.90))
            }
            Text(title)
                .font(.system(size: 32, weight: .bold))
                .foregroundStyle(.white)
            Text(subtitle)
                .font(.system(size: 22, weight: .medium))
                .foregroundStyle(.white.opacity(0.60))
                .multilineTextAlignment(.center)
                .frame(maxWidth: 640)
            if let actionTitle, let action {
                TVActionPillButton(
                    title: actionTitle,
                    systemImage: "arrow.clockwise",
                    prominent: false,
                    accent: accent,
                    action: action
                )
                .padding(.top, 12)
                .tvFocusSection()
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 88)
    }

    private func loadLocalTracks() async {
        if let res = try? await app.localSource.search(query: "", kind: .tracks, offset: 0),
           let list = res.tracks {
            localTracksCache = list
        } else if let recent = try? await app.localSource.recent() {
            localTracksCache = recent
        }
    }
}

private struct TVLibrarySidebarItem: View {
    let category: TVLibraryView.Category
    let title: String
    let icon: String
    let isSelected: Bool
    let accent: Color
    var focusedCategory: FocusState<TVLibraryView.Category?>.Binding
    let action: () -> Void

    private var isFocused: Bool {
        focusedCategory.wrappedValue == category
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
        .focused(focusedCategory, equals: category)
    }
}
