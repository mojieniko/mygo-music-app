// TVHomeAndBrowseViews.swift
// Apple TV 原生 10-Foot 首页（沉浸 Hero + 音源切换 + 多排视差画廊）与专辑/歌单/歌手/播客/插件自定义详情页

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI

/// tvOS 导航路径路由枚举（支持跨音源 sourceID 透传）
public enum TVRoute: Hashable {
    case album(Album, sourceID: String? = nil)
    case playlist(Playlist)
    case artist(Artist, sourceID: String? = nil)
    case show(Show)
    case browse(page: String, title: String)
    case sectionTracks(title: String, subtitle: String?, tracks: [Track])
}

public struct TVHomeView: View {
    @EnvironmentObject private var app: AppModel
    @Binding public var showNowPlaying: Bool
    @State private var navPath = NavigationPath()

    public init(showNowPlaying: Binding<Bool>) {
        self._showNowPlaying = showNowPlaying
    }

    /// 参考原版 MyGo Music `BrowseSectionsStack(isHome: true)`：
    /// 选取首页第一个含歌曲的推荐分区作为顶部「每日推荐」3 封面错落黑胶 Hero 大卡，若无则降级为最近播放或我喜欢的音乐
    private var leadFeatureTarget: (section: MusicSection, homeSectionOffset: Int?)? {
        if let sections = app.homeBrowse?.sections,
           let idx = sections.firstIndex(where: { !($0.tracks ?? []).isEmpty }) {
            return (sections[idx], idx)
        }
        if !app.recentTracks.isEmpty {
            return (MusicSection(title: I18n.t("Recently Played"), tracks: app.recentTracks), nil)
        }
        if !app.likedTracks.isEmpty {
            return (MusicSection(title: I18n.t("Liked Songs"), tracks: app.likedTracks), nil)
        }
        return nil
    }

    public var body: some View {
        let lead = leadFeatureTarget
        NavigationStack(path: $navPath) {
            ZStack {
                TVAmbientBackdropView(
                    artworkURL: heroArtworkURL,
                    intensity: 0.92
                )

                ScrollView(.vertical, showsIndicators: false) {
                    LazyVStack(alignment: .leading, spacing: TVDesign.sectionSpacing) {
                        // 1. 顶部 MyGo Music 标志性「每日推荐」3 封面错落黑胶 Hero 大卡（不放正在播放，不放切换音源）
                        if let lead {
                            TVDailyFeatureCardView(
                                player: app.player,
                                section: lead.section,
                                accent: TVDesign.accentColor(for: app.settings.accentPreset),
                                onPlay: {
                                    let tracks = lead.section.tracks ?? []
                                    let isQueueActive = DailyFeatureCardMath.isQueueActive(
                                        queue: app.player.queue,
                                        currentTrack: app.player.currentTrack,
                                        sectionTracks: tracks
                                    )
                                    if isQueueActive {
                                        app.player.togglePlay()
                                    } else if TVPlaybackHelper.playAll(tracks, app: app) {
                                        showNowPlaying = true
                                    }
                                },
                                onOpen: {
                                    let tracks = lead.section.tracks ?? []
                                    let pageTitle = lead.section.pageTitle ?? lead.section.title ?? I18n.t("Daily Picks")
                                    if let morePage = lead.section.morePage, !morePage.isEmpty {
                                        navPath.append(TVRoute.browse(page: morePage, title: pageTitle))
                                    } else {
                                        navPath.append(TVRoute.sectionTracks(
                                            title: pageTitle,
                                            subtitle: lead.section.subtitle,
                                            tracks: tracks
                                        ))
                                    }
                                }
                            )
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.top, 18)
                            .tvFocusSection()
                        }

                        // 2. 插件自定义导航入口横排（每日推荐、榜单、电台等）
                        if !customPluginNavItems.isEmpty {
                            pluginNavigationShelf
                        }

                        // 3. 加载态 / 错误提示 / 空态引导
                        if app.isLoadingHome && isHomeDataEmpty {
                            HStack(spacing: 18) {
                                ProgressView()
                                Text(I18n.t("Loading…"))
                                    .font(.system(size: 26, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.70))
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 40)
                        } else if let err = app.homeError, !err.isEmpty, isHomeDataEmpty {
                            homeErrorBanner(err)
                        } else if isHomeDataEmpty {
                            homeEmptyBanner
                        }

                        // 4. 插件 Home Browse 其余分区（已作为顶部 Hero 大卡展示的歌曲分区自动去重，不重复渲染）
                        if let sections = app.homeBrowse?.sections, !sections.isEmpty {
                            ForEach(Array(sections.enumerated()), id: \.offset) { offset, section in
                                if offset == lead?.homeSectionOffset {
                                    // 若该分区除 tracks 外还附带专辑/歌单等其他集合，仅渲染非 tracks 部分
                                    let trimmed: MusicSection = {
                                        var copy = section
                                        copy.tracks = nil
                                        return copy
                                    }()
                                    TVBrowseSectionView(
                                        section: trimmed,
                                        onPlayTracks: { tracks, idx in
                                            if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                                showNowPlaying = true
                                            }
                                        },
                                        onRoute: { route in navPath.append(route) },
                                        onStartStation: { st in
                                            Task {
                                                await app.startStation(st)
                                                showNowPlaying = true
                                            }
                                        }
                                    )
                                } else {
                                    TVBrowseSectionView(
                                        section: section,
                                        onPlayTracks: { tracks, idx in
                                            if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                                showNowPlaying = true
                                            }
                                        },
                                        onRoute: { route in navPath.append(route) },
                                        onStartStation: { st in
                                            Task {
                                                await app.startStation(st)
                                                showNowPlaying = true
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // 5. 若首页未含最近播放/歌单/收藏专辑，则补充展示标准货架（若最近播放已当顶部大卡则不重复）
                        if !app.recentTracks.isEmpty && !homeAlreadyContainsTracks && lead?.section.title != I18n.t("Recently Played") {
                            recentTracksSection
                        }
                        if !app.myPlaylists.isEmpty && !homeAlreadyContainsPlaylists {
                            playlistsShelf(title: I18n.t("Playlists"), items: app.myPlaylists)
                        }
                        if !app.savedAlbums.isEmpty && !homeAlreadyContainsAlbums {
                            albumsShelf(title: I18n.t("Albums"), items: app.savedAlbums)
                        }
                        if !app.stations.isEmpty {
                            stationsShelf
                        }
                        if !app.subscribedShows.isEmpty {
                            showsShelf
                        }
                    }
                    .padding(.bottom, TVDesign.bottomInset)
                }
                .tvUnclippedScroll()
            }
            .navigationDestination(for: TVRoute.self) { route in
                routeDestination(route)
            }
        }
    }

    // MARK: - 氛围底图封面选取（与其余 3 个主 Tab 统一对齐当前播放曲目，切 Tab 零背景色跳变）

    private var heroArtworkURL: String? {
        app.player.currentTrack?.album.imageUrl
            ?? leadFeatureTarget?.section.tracks?.first?.album.imageUrl
            ?? app.homeBrowse?.sections?.compactMap { $0.albums?.first?.imageUrl ?? $0.playlists?.first?.imageUrl }.first
            ?? app.savedAlbums.first?.imageUrl
    }

    // MARK: - 插件扩展导航货架

    private var customPluginNavItems: [NavItem] {
        (app.activeSource.info().navigation ?? []).filter { item in
            if let p = item.page, !p.isEmpty { return true }
            return false
        }
    }

    private var pluginNavigationShelf: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        return VStack(alignment: .leading, spacing: 20) {
            TVSectionHeader(title: I18n.t("Explore"))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 26) {
                    ForEach(Array(customPluginNavItems.enumerated()), id: \.offset) { _, item in
                        let title = item.title ?? item.page ?? ""
                        if let page = item.page {
                            TVActionPillButton(
                                title: title,
                                systemImage: sfSymbol(for: item.icon),
                                prominent: false,
                                accent: accent
                            ) {
                                navPath.append(TVRoute.browse(page: page, title: title))
                            }
                        }
                    }
                }
                .padding(.horizontal, TVDesign.horizontalInset)
                .padding(.vertical, 12)
            }
            .tvUnclippedScroll()
            .tvFocusSection()
        }
    }

    // MARK: - 标准货架与空态

    private var isHomeDataEmpty: Bool {
        let secEmpty = (app.homeBrowse?.sections ?? []).allSatisfy { sec in
            (sec.tracks?.isEmpty ?? true) && (sec.albums?.isEmpty ?? true) &&
            (sec.artists?.isEmpty ?? true) && (sec.playlists?.isEmpty ?? true) &&
            (sec.shows?.isEmpty ?? true) && (sec.stations?.isEmpty ?? true) &&
            (sec.links?.isEmpty ?? true)
        }
        return secEmpty && app.recentTracks.isEmpty && app.myPlaylists.isEmpty && app.savedAlbums.isEmpty && app.stations.isEmpty
    }

    private var homeAlreadyContainsTracks: Bool {
        (app.homeBrowse?.sections ?? []).contains { !($0.tracks?.isEmpty ?? true) }
    }

    private var homeAlreadyContainsPlaylists: Bool {
        (app.homeBrowse?.sections ?? []).contains { !($0.playlists?.isEmpty ?? true) }
    }

    private var homeAlreadyContainsAlbums: Bool {
        (app.homeBrowse?.sections ?? []).contains { !($0.albums?.isEmpty ?? true) }
    }

    private var recentTracksSection: some View {
        VStack(alignment: .leading, spacing: 22) {
            TVSectionHeader(title: I18n.t("Recently Played"))
            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 28), GridItem(.flexible(), spacing: 28)],
                spacing: 16
            ) {
                ForEach(Array(app.recentTracks.prefix(8).enumerated()), id: \.element.compositeKey) { idx, track in
                    TVTrackRowView(
                        track: track,
                        onPlay: {
                            if TVPlaybackHelper.playSingle(app.recentTracks, at: idx, app: app) {
                                showNowPlaying = true
                            }
                        },
                        onOpenAlbum: { navPath.append(TVRoute.album($0)) },
                        onOpenArtist: { navPath.append(TVRoute.artist($0)) }
                    )
                }
            }
            .padding(.horizontal, TVDesign.horizontalInset)
        }
    }

    private func playlistsShelf(title: String, items: [Playlist]) -> some View {
        VStack(alignment: .leading, spacing: 22) {
            TVSectionHeader(title: title)
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                    ForEach(items) { pl in
                        TVPosterCardButton(
                            title: pl.name,
                            subtitle: pl.owner ?? pl.trackCount.map { I18n.tf("%d Tracks", $0) },
                            imageURL: pl.imageUrl
                        ) {
                            navPath.append(TVRoute.playlist(pl))
                        }
                    }
                }
                .padding(.horizontal, TVDesign.horizontalInset)
                .padding(.vertical, 22)
            }
            .tvUnclippedScroll()
            .tvFocusSection()
        }
    }

    private func albumsShelf(title: String, items: [Album]) -> some View {
        VStack(alignment: .leading, spacing: 22) {
            TVSectionHeader(title: title)
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                    ForEach(items) { album in
                        TVPosterCardButton(
                            title: album.name,
                            subtitle: album.artistNames,
                            imageURL: album.imageUrl
                        ) {
                            navPath.append(TVRoute.album(album))
                        }
                    }
                }
                .padding(.horizontal, TVDesign.horizontalInset)
                .padding(.vertical, 22)
            }
            .tvUnclippedScroll()
            .tvFocusSection()
        }
    }

    private var stationsShelf: some View {
        VStack(alignment: .leading, spacing: 22) {
            TVSectionHeader(title: I18n.t("Stations"))
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                    ForEach(Array(app.stations.enumerated()), id: \.element.id) { idx, st in
                        TVStationCardButton(station: st, paletteIndex: idx) {
                            Task {
                                await app.startStation(st)
                                showNowPlaying = true
                            }
                        }
                    }
                }
                .padding(.horizontal, TVDesign.horizontalInset)
                .padding(.vertical, 22)
            }
            .tvUnclippedScroll()
            .tvFocusSection()
        }
    }

    private var showsShelf: some View {
        VStack(alignment: .leading, spacing: 22) {
            TVSectionHeader(title: I18n.t("Podcasts"))
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                    ForEach(app.subscribedShows) { show in
                        TVPosterCardButton(
                            title: show.name,
                            subtitle: show.publisher,
                            imageURL: show.imageUrl
                        ) {
                            navPath.append(TVRoute.show(show))
                        }
                    }
                }
                .padding(.horizontal, TVDesign.horizontalInset)
                .padding(.vertical, 22)
            }
            .tvUnclippedScroll()
            .tvFocusSection()
        }
    }

    private func homeErrorBanner(_ err: String) -> some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        return VStack(alignment: .leading, spacing: 18) {
            Text(err)
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(.white)
            HStack(spacing: 20) {
                if app.activeSource.can("signIn") && app.currentAccount == nil {
                    TVActionPillButton(title: I18n.t("Sign In"), systemImage: "person.crop.circle.badge.checkmark", prominent: true, accent: accent) {
                        Task { await app.signInToActiveSource() }
                    }
                }
                TVActionPillButton(title: I18n.t("Retry"), systemImage: "arrow.clockwise", prominent: false, accent: accent) {
                    Task { await app.refreshActiveSource() }
                }
            }
        }
        .padding(36)
        .tvGlassSurface(cornerRadius: 24)
        .padding(.horizontal, TVDesign.horizontalInset)
    }

    private var homeEmptyBanner: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(I18n.t("Nothing here yet"))
                .font(.system(size: 32, weight: .bold))
                .foregroundStyle(.white)
            Text(I18n.t("Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in"))
                .font(.system(size: 23))
                .foregroundStyle(.white.opacity(0.68))
        }
        .padding(36)
        .tvGlassSurface(cornerRadius: 24)
        .padding(.horizontal, TVDesign.horizontalInset)
    }

    @ViewBuilder
    private func routeDestination(_ route: TVRoute) -> some View {
        Group {
            switch route {
            case .album(let album, let sourceID):
                TVAlbumDetailView(album: album, sourceID: sourceID, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .playlist(let playlist):
                TVPlaylistDetailView(playlist: playlist, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .artist(let artist, let sourceID):
                TVArtistDetailView(artist: artist, sourceID: sourceID, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .show(let show):
                TVShowDetailView(show: show, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .browse(let page, let title):
                TVBrowsePageDetailView(page: page, fallbackTitle: title, showNowPlaying: $showNowPlaying, navPath: $navPath)
            case .sectionTracks(let title, let subtitle, let tracks):
                TVSectionTracksDetailView(title: title, subtitle: subtitle, tracks: tracks, showNowPlaying: $showNowPlaying, navPath: $navPath)
            }
        }
        .tvHideTabBarInDetail()
    }

    private func sfSymbol(for icon: String?) -> String {
        switch icon?.lowercased() {
        case "chart": return "chart.bar.fill"
        case "radio": return "dot.radiowaves.left.and.right"
        case "podcast": return "mic.fill"
        case "calendar": return "calendar"
        case "heart": return "heart.fill"
        case "album": return "square.stack.fill"
        case "artist": return "person.2.fill"
        case "playlist": return "music.note.list"
        case "star": return "star.fill"
        default: return "sparkles"
        }
    }
}

// MARK: - 通用 Browse 分区渲染器（首页默认横排画廊，独立排行榜/专题详情页自动 5 列大屏多行网格）

public struct TVBrowseSectionView: View {
    @EnvironmentObject private var app: AppModel
    public let section: MusicSection
    public let preferGridLayout: Bool
    public let onPlayTracks: ([Track], Int) -> Void
    public let onRoute: (TVRoute) -> Void
    public let onStartStation: ((Station) -> Void)?

    public init(
        section: MusicSection,
        preferGridLayout: Bool = false,
        onPlayTracks: @escaping ([Track], Int) -> Void,
        onRoute: @escaping (TVRoute) -> Void,
        onStartStation: ((Station) -> Void)? = nil
    ) {
        self.section = section
        self.preferGridLayout = preferGridLayout
        self.onPlayTracks = onPlayTracks
        self.onRoute = onRoute
        self.onStartStation = onStartStation
    }

    private var posterGridColumns: [GridItem] {
        Array(repeating: GridItem(.flexible(), spacing: 36, alignment: .top), count: 5)
    }

    public var body: some View {
        let hasContent = !(section.tracks?.isEmpty ?? true)
            || !(section.albums?.isEmpty ?? true)
            || !(section.artists?.isEmpty ?? true)
            || !(section.playlists?.isEmpty ?? true)
            || !(section.shows?.isEmpty ?? true)
            || !(section.stations?.isEmpty ?? true)
            || !(section.links?.isEmpty ?? true)

        if hasContent {
            VStack(alignment: .leading, spacing: 22) {
                if let title = section.title, !title.isEmpty {
                    TVSectionHeader(
                        title: title,
                        subtitle: section.subtitle,
                        actionTitle: section.morePage != nil ? I18n.t("See All") : nil,
                        action: section.morePage.map { page in
                            { onRoute(.browse(page: page, title: section.pageTitle ?? title)) }
                        }
                    )
                }

                if let playlists = section.playlists, !playlists.isEmpty {
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(playlists) { pl in
                                TVPosterCardButton(
                                    title: pl.name,
                                    subtitle: pl.owner ?? pl.trackCount.map { I18n.tf("%d Tracks", $0) },
                                    imageURL: pl.imageUrl,
                                    size: TVDesign.gridCardSize
                                ) {
                                    onRoute(.playlist(pl))
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(playlists) { pl in
                                    TVPosterCardButton(
                                        title: pl.name,
                                        subtitle: pl.owner ?? pl.trackCount.map { I18n.tf("%d Tracks", $0) },
                                        imageURL: pl.imageUrl,
                                        onPlayNow: {
                                            Task {
                                                if let full = try? await app.activeSource.playlist(id: pl.id),
                                                   let tracks = full.tracks, !tracks.isEmpty {
                                                    _ = TVPlaybackHelper.playAll(tracks, app: app)
                                                }
                                            }
                                        },
                                        onShuffleNow: {
                                            Task {
                                                if let full = try? await app.activeSource.playlist(id: pl.id),
                                                   let tracks = full.tracks, !tracks.isEmpty {
                                                    _ = TVPlaybackHelper.playShuffled(tracks, app: app)
                                                }
                                            }
                                        }
                                    ) {
                                        onRoute(.playlist(pl))
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let albums = section.albums, !albums.isEmpty {
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(albums) { album in
                                TVPosterCardButton(
                                    title: album.name,
                                    subtitle: album.artistNames,
                                    imageURL: album.imageUrl,
                                    size: TVDesign.gridCardSize
                                ) {
                                    onRoute(.album(album))
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(albums) { album in
                                    TVPosterCardButton(
                                        title: album.name,
                                        subtitle: album.artistNames,
                                        imageURL: album.imageUrl,
                                        onPlayNow: {
                                            Task {
                                                if let outcome = await app.loadAlbumPage(albumID: album.id, sourceID: nil),
                                                   let tracks = outcome.page.tracks, !tracks.isEmpty {
                                                    _ = TVPlaybackHelper.playAll(tracks, app: app)
                                                }
                                            }
                                        },
                                        onShuffleNow: {
                                            Task {
                                                if let outcome = await app.loadAlbumPage(albumID: album.id, sourceID: nil),
                                                   let tracks = outcome.page.tracks, !tracks.isEmpty {
                                                    _ = TVPlaybackHelper.playShuffled(tracks, app: app)
                                                }
                                            }
                                        }
                                    ) {
                                        onRoute(.album(album))
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let artists = section.artists, !artists.isEmpty {
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(artists) { artist in
                                TVPosterCardButton(
                                    title: artist.name,
                                    imageURL: artist.imageUrl,
                                    size: TVDesign.gridArtistCardSize,
                                    circular: true
                                ) {
                                    onRoute(.artist(artist))
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(artists) { artist in
                                    TVPosterCardButton(
                                        title: artist.name,
                                        imageURL: artist.imageUrl,
                                        size: TVDesign.artistCardSize,
                                        circular: true
                                    ) {
                                        onRoute(.artist(artist))
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let shows = section.shows, !shows.isEmpty {
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(shows) { show in
                                TVPosterCardButton(
                                    title: show.name,
                                    subtitle: show.publisher,
                                    imageURL: show.imageUrl,
                                    size: TVDesign.gridCardSize
                                ) {
                                    onRoute(.show(show))
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(shows) { show in
                                    TVPosterCardButton(
                                        title: show.name,
                                        subtitle: show.publisher,
                                        imageURL: show.imageUrl
                                    ) {
                                        onRoute(.show(show))
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let stations = section.stations, !stations.isEmpty {
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(Array(stations.enumerated()), id: \.element.id) { idx, st in
                                TVStationCardButton(station: st, paletteIndex: idx, size: TVDesign.gridCardSize) {
                                    if let onStartStation {
                                        onStartStation(st)
                                    } else {
                                        Task { await app.startStation(st) }
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(Array(stations.enumerated()), id: \.element.id) { idx, st in
                                    TVStationCardButton(station: st, paletteIndex: idx) {
                                        if let onStartStation {
                                            onStartStation(st)
                                        } else {
                                            Task { await app.startStation(st) }
                                        }
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let links = section.links, !links.isEmpty {
                    let navItems = app.activeSource.info().navigation ?? []
                    if preferGridLayout {
                        LazyVGrid(columns: posterGridColumns, spacing: 42) {
                            ForEach(Array(links.enumerated()), id: \.offset) { _, link in
                                let navIcon = navItems.first(where: { $0.page == link.page })?.icon
                                TVBrowseLinkCardButton(
                                    title: link.title,
                                    subtitle: link.subtitle,
                                    page: link.page,
                                    imageURL: link.imageUrl,
                                    navigationIcon: navIcon,
                                    size: TVDesign.gridCardSize
                                ) {
                                    onRoute(.browse(page: link.page, title: link.title))
                                }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .padding(.vertical, 20)
                        .tvFocusSection()
                    } else {
                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                ForEach(Array(links.enumerated()), id: \.offset) { _, link in
                                    let navIcon = navItems.first(where: { $0.page == link.page })?.icon
                                    TVBrowseLinkCardButton(
                                        title: link.title,
                                        subtitle: link.subtitle,
                                        page: link.page,
                                        imageURL: link.imageUrl,
                                        navigationIcon: navIcon
                                    ) {
                                        onRoute(.browse(page: link.page, title: link.title))
                                    }
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .padding(.vertical, 20)
                        }
                        .tvUnclippedScroll()
                        .tvFocusSection()
                    }
                }

                if let tracks = section.tracks, !tracks.isEmpty {
                    LazyVGrid(
                        columns: [GridItem(.flexible(), spacing: 28), GridItem(.flexible(), spacing: 28)],
                        spacing: 16
                    ) {
                        ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                            TVTrackRowView(
                                track: tr,
                                onPlay: { onPlayTracks(tracks, idx) },
                                onOpenAlbum: { onRoute(.album($0)) },
                                onOpenArtist: { onRoute(.artist($0)) }
                            )
                        }
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                }
            }
        }
    }
}

// MARK: - 音源快速切换弹窗

public struct TVSourcePickerSheet: View {
    @EnvironmentObject private var app: AppModel
    @Binding public var isPresented: Bool

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        ZStack {
            TVAmbientBackdropView(artworkURL: app.player.currentTrack?.album.imageUrl, intensity: 0.7)
            VStack(alignment: .leading, spacing: 32) {
                Text(I18n.t("Switch Source"))
                    .font(.system(size: 46, weight: .bold))
                    .foregroundStyle(.white)

                ScrollView {
                    VStack(spacing: 16) {
                        ForEach(Array(app.enabledSources.enumerated()), id: \.offset) { _, src in
                            let info = src.info()
                            let isActive = app.activeSourceID == info.id
                            let acc = app.accountsBySource[info.id]
                            TVSourceOptionRow(
                                name: info.name,
                                subtitle: acc?.name ?? info.version.map { "v\($0)" },
                                isLocal: info.id == LocalMusicSource.sourceID,
                                isActive: isActive,
                                accent: accent
                            ) {
                                app.switchSource(to: info.id)
                                isPresented = false
                            }
                        }
                    }
                    .padding(.vertical, 12)
                }
                .tvUnclippedScroll()
            }
            .padding(TVDesign.horizontalInset)
        }
    }
}

private struct TVSourceOptionRow: View {
    let name: String
    let subtitle: String?
    let isLocal: Bool
    let isActive: Bool
    let accent: Color
    let action: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: action) {
            HStack(spacing: 20) {
                Image(systemName: isLocal ? "internaldrive.fill" : "puzzlepiece.extension.fill")
                    .font(.system(size: 28, weight: .semibold))
                    .foregroundStyle(isFocused ? .black : (isActive ? accent : .white.opacity(0.82)))
                    .frame(width: 48)
                VStack(alignment: .leading, spacing: 4) {
                    Text(name)
                        .font(.system(size: 28, weight: .semibold))
                        .foregroundStyle(isFocused ? .black : .white)
                    if let subtitle, !subtitle.isEmpty {
                        Text(subtitle)
                            .font(.system(size: 20))
                            .foregroundStyle(isFocused ? .black.opacity(0.65) : .white.opacity(0.58))
                    }
                }
                Spacer()
                if isActive {
                    Text(I18n.t("Active"))
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(isFocused ? accent : .white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(isFocused ? accent.opacity(0.16) : accent))
                }
            }
            .padding(.horizontal, 28)
            .padding(.vertical, 22)
            .background(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(isFocused ? Color.white : (isActive ? accent.opacity(0.18) : Color.white.opacity(0.08)))
            )
            .scaleEffect(isFocused ? 1.025 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.35 : 0), radius: isFocused ? 18 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

// MARK: - 专辑 / 歌单 / 歌手 / 播客 / 自定义页详情视图

// MARK: - 专辑详情页（对标 iOS AlbumDetailView / WidePadDetailHeaderView，支持直达歌手与收藏专辑）

public struct TVAlbumDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let album: Album
    public let sourceID: String?
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    @State private var page: AlbumPage? = nil
    @State private var resolvedSourceID: String? = nil
    @State private var isLoading = true
    @State private var isSaved = false

    public init(
        album: Album,
        sourceID: String? = nil,
        showNowPlaying: Binding<Bool>,
        navPath: Binding<NavigationPath>
    ) {
        self.album = album
        self.sourceID = sourceID
        self._showNowPlaying = showNowPlaying
        self._navPath = navPath
    }

    private func albumMetaLine(album: Album, tracks: [Track]) -> String {
        var parts: [String] = []
        if let released = album.released, !released.isEmpty {
            parts.append(released)
        }
        if !tracks.isEmpty {
            parts.append(I18n.songs(tracks.count))
            let totalSeconds = tracks.reduce(0.0) { $0 + $1.durationSeconds }
            let minutes = Int((totalSeconds / 60.0).rounded())
            if minutes > 0 {
                parts.append(I18n.languageCode() == "zh-CN" ? "\(minutes) 分钟" : "\(minutes) min")
            }
        }
        return parts.joined(separator: " · ")
    }

    public var body: some View {
        let displayAlbum = page?.album ?? album
        let tracks = page?.tracks ?? []
        let targetSourceID = resolvedSourceID ?? sourceID ?? app.activeSourceID
        let targetSource = app.source(forID: targetSourceID) ?? app.activeSource
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        let primaryArtist: Artist? = {
            if let a = displayAlbum.artists?.first(where: { !$0.id.isEmpty || !$0.name.isEmpty }) {
                return a
            }
            if let a = tracks.first?.resolvedArtistsForNavigation.first {
                return a
            }
            if !displayAlbum.artistNames.isEmpty {
                return Artist(id: "", name: displayAlbum.artistNames)
            }
            return nil
        }()
        let metaText = albumMetaLine(album: displayAlbum, tracks: tracks)

        ZStack {
            TVAmbientBackdropView(artworkURL: displayAlbum.imageUrl ?? tracks.first?.album.imageUrl, intensity: 0.94)

            ScrollView {
                VStack(alignment: .leading, spacing: 44) {
                    // 电影级双栏专辑头图舞台（左大封套 + 右标题 / 可点击直达歌手 / 元信息 / 播放与收藏）
                    HStack(alignment: .center, spacing: 56) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 30, style: .continuous)
                                .fill(accent.opacity(0.22))
                                .frame(width: 376, height: 376)
                                .blur(radius: 42)
                            TVArtworkView(urlString: displayAlbum.imageUrl ?? tracks.first?.album.imageUrl, size: 390, cornerRadius: 28)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 28, style: .continuous)
                                        .strokeBorder(.white.opacity(0.18), lineWidth: 1.2)
                                )
                                .shadow(color: .black.opacity(0.50), radius: 34, y: 18)
                        }

                        VStack(alignment: .leading, spacing: 18) {
                            Text(I18n.t("Album"))
                                .font(.system(size: 20, weight: .bold))
                                .tracking(1.0)
                                .foregroundStyle(accent)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 6)
                                .background(Capsule().fill(accent.opacity(0.16)))

                            Text(displayAlbum.name)
                                .font(.system(size: 50, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(2)

                            if let artist = primaryArtist, !artist.name.isEmpty {
                                TVMetadataLinkPill(
                                    title: displayAlbum.artistNames.isEmpty ? artist.name : displayAlbum.artistNames,
                                    systemImage: "person.wave.2",
                                    fontSize: 28,
                                    fontWeight: .semibold,
                                    foregroundColor: accent
                                ) {
                                    navPath.append(TVRoute.artist(artist, sourceID: targetSourceID))
                                }
                            }

                            if !metaText.isEmpty {
                                Text(metaText)
                                    .font(.system(size: 22, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.62))
                            }

                            HStack(spacing: 20) {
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
                                if targetSource.can("saveAlbum") && page != nil {
                                    TVActionPillButton(
                                        title: isSaved ? I18n.t("Saved") : I18n.tc("Save", "library"),
                                        systemImage: isSaved ? "heart.fill" : "heart",
                                        prominent: false,
                                        accent: accent
                                    ) {
                                        Task {
                                            isSaved = await app.toggleSaveAlbum(
                                                sourceID: targetSourceID,
                                                albumID: displayAlbum.id,
                                                currentlySaved: isSaved
                                            )
                                        }
                                    }
                                }
                            }
                            .padding(.top, 10)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.top, 28)
                    .tvFocusSection()

                    if isLoading && tracks.isEmpty {
                        HStack(spacing: 16) {
                            ProgressView()
                            Text(I18n.t("Loading…"))
                                .font(.system(size: 25))
                                .foregroundStyle(.white.opacity(0.66))
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                    } else if tracks.isEmpty {
                        Text(I18n.t("Nothing here yet"))
                            .font(.system(size: 26))
                            .foregroundStyle(.white.opacity(0.56))
                            .padding(.horizontal, TVDesign.horizontalInset)
                    } else {
                        VStack(alignment: .leading, spacing: 20) {
                            HStack(alignment: .firstTextBaseline, spacing: 14) {
                                Text(I18n.t("Songs"))
                                    .font(.system(size: 36, weight: .bold))
                                    .foregroundStyle(.white)
                                Text("· \(tracks.count)")
                                    .font(.system(size: 25, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.52))
                                Spacer()
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)

                            LazyVStack(spacing: 14) {
                                ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                                    TVTrackRowView(
                                        track: tr,
                                        index: idx,
                                        showArtwork: false,
                                        onPlay: {
                                            if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                                showNowPlaying = true
                                            }
                                        },
                                        onOpenArtist: { navPath.append(TVRoute.artist($0, sourceID: targetSourceID)) }
                                    )
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .tvFocusSection()
                        }
                    }
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
        }
        .task(id: "\(album.id)-\(sourceID ?? "")") {
            isLoading = true
            if let outcome = await app.loadAlbumPage(albumID: album.id, sourceID: sourceID) {
                page = outcome.page
                resolvedSourceID = outcome.resolvedSourceID
                isSaved = outcome.page.album.saved ?? app.savedAlbums.contains(where: { $0.id == album.id })
                if let loadedTracks = outcome.page.tracks, !loadedTracks.isEmpty {
                    await app.checkLikes(for: loadedTracks)
                }
            }
            isLoading = false
        }
        #if os(tvOS)
        .onPlayPauseCommand {
            let tracks = page?.tracks ?? []
            if !app.player.isPlaying && !tracks.isEmpty {
                if TVPlaybackHelper.playAll(tracks, app: app) {
                    showNowPlaying = true
                }
            } else {
                app.player.togglePlay()
            }
        }
        #endif
    }
}

public struct TVPlaylistDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let playlist: Playlist
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    @State private var loaded: Playlist? = nil
    @State private var isLoading = true
    @State private var isSaved = false

    private func playlistMetaLine(playlist: Playlist, tracks: [Track]) -> String {
        var parts: [String] = []
        if let owner = playlist.owner, !owner.isEmpty {
            parts.append(owner)
        }
        let count = !tracks.isEmpty ? tracks.count : (playlist.trackCount ?? 0)
        if count > 0 {
            parts.append(I18n.songs(count))
        }
        if !tracks.isEmpty {
            let totalSeconds = tracks.reduce(0.0) { $0 + $1.durationSeconds }
            let minutes = Int((totalSeconds / 60.0).rounded())
            if minutes > 0 {
                parts.append(I18n.languageCode() == "zh-CN" ? "\(minutes) 分钟" : "\(minutes) min")
            }
        }
        return parts.joined(separator: " · ")
    }

    public var body: some View {
        let display = loaded ?? playlist
        let tracks = display.tracks ?? []
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        let metaText = playlistMetaLine(playlist: display, tracks: tracks)

        ZStack {
            TVAmbientBackdropView(artworkURL: display.imageUrl ?? tracks.first?.album.imageUrl, intensity: 0.92)
            ScrollView {
                VStack(alignment: .leading, spacing: 44) {
                    HStack(alignment: .center, spacing: 56) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 30, style: .continuous)
                                .fill(accent.opacity(0.22))
                                .frame(width: 376, height: 376)
                                .blur(radius: 42)
                            TVArtworkView(urlString: display.imageUrl ?? tracks.first?.album.imageUrl, size: 390, cornerRadius: 28)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 28, style: .continuous)
                                        .strokeBorder(.white.opacity(0.18), lineWidth: 1.2)
                                )
                                .shadow(color: .black.opacity(0.50), radius: 34, y: 18)
                        }

                        VStack(alignment: .leading, spacing: 18) {
                            Text(I18n.t("Playlist"))
                                .font(.system(size: 20, weight: .bold))
                                .tracking(1.0)
                                .foregroundStyle(accent)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 6)
                                .background(Capsule().fill(accent.opacity(0.16)))

                            Text(display.name)
                                .font(.system(size: 50, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(2)

                            if !metaText.isEmpty {
                                Text(metaText)
                                    .font(.system(size: 22, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.68))
                            }

                            if let desc = display.description, !desc.isEmpty {
                                Text(desc)
                                    .font(.system(size: 22))
                                    .foregroundStyle(.white.opacity(0.62))
                                    .lineLimit(3)
                            }

                            HStack(spacing: 20) {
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
                                if app.activeSource.can("savePlaylist") && loaded != nil {
                                    TVActionPillButton(
                                        title: isSaved ? I18n.t("Saved") : I18n.tc("Save", "library"),
                                        systemImage: isSaved ? "heart.fill" : "heart",
                                        prominent: false,
                                        accent: accent
                                    ) {
                                        Task {
                                            isSaved = await app.toggleSavePlaylist(
                                                sourceID: app.activeSourceID,
                                                playlistID: display.id,
                                                currentlySaved: isSaved
                                            )
                                        }
                                    }
                                }
                            }
                            .padding(.top, 10)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.top, 28)
                    .tvFocusSection()

                    if isLoading && tracks.isEmpty {
                        ProgressView().padding(.horizontal, TVDesign.horizontalInset)
                    } else {
                        LazyVStack(spacing: 14) {
                            ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                                TVTrackRowView(
                                    track: tr,
                                    index: idx,
                                    showArtwork: true,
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
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .tvFocusSection()
                    }
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
        }
        .task(id: playlist.id) {
            isLoading = true
            if let full = try? await app.activeSource.playlist(id: playlist.id) {
                loaded = full
                isSaved = full.saved ?? app.savedPlaylists.contains(where: { $0.id == playlist.id })
                if let loadedTracks = full.tracks, !loadedTracks.isEmpty {
                    await app.checkLikes(for: loadedTracks)
                }
            }
            isLoading = false
        }
        #if os(tvOS)
        .onPlayPauseCommand {
            let tracks = loaded?.tracks ?? []
            if !app.player.isPlaying && !tracks.isEmpty {
                if TVPlaybackHelper.playAll(tracks, app: app) {
                    showNowPlaying = true
                }
            } else {
                app.player.togglePlay()
            }
        }
        #endif
    }
}

// MARK: - 歌手详情页（1:1 汲取 iOS AppleMusicArtistHeroHeader + 最新发行 Spotlight + 热门歌曲展开/分页 + 专辑画廊）

public struct TVArtistDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let artist: Artist
    public let sourceID: String?
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    @State private var page: ArtistPage? = nil
    @State private var resolvedSourceID: String? = nil
    @State private var isLoading = true
    @State private var isFollowing = false
    @State private var showAllTracks = false
    @State private var searchOffset = 0
    @State private var hasMoreSearchTracks = false
    @State private var isLoadingMoreTracks = false
    @FocusState private var isToggleAllTracksFocused: Bool

    public init(
        artist: Artist,
        sourceID: String? = nil,
        showNowPlaying: Binding<Bool>,
        navPath: Binding<NavigationPath>
    ) {
        self.artist = artist
        self.sourceID = sourceID
        self._showNowPlaying = showNowPlaying
        self._navPath = navPath
    }

    private func loadDetails() async {
        isLoading = true
        if let outcome = await app.loadArtistPage(artistID: artist.id, fallbackName: artist.name, sourceID: sourceID) {
            page = outcome.page
            resolvedSourceID = outcome.resolvedSourceID
            isFollowing = outcome.page.artist.following ?? false
            searchOffset = outcome.searchMoreOffset
            hasMoreSearchTracks = outcome.hasMoreSearchTracks
            if let tracks = outcome.page.tracks, !tracks.isEmpty {
                await app.checkLikes(for: tracks)
            }
        } else {
            page = nil
        }
        isLoading = false
    }

    private func loadMoreSongs() async {
        guard !isLoadingMoreTracks, hasMoreSearchTracks, let current = page else { return }
        let sid = resolvedSourceID ?? sourceID ?? app.activeSourceID
        let targetName = current.artist.name.isEmpty ? artist.name : current.artist.name
        isLoadingMoreTracks = true
        let more = await app.loadMoreArtistTracks(artistName: targetName, sourceID: sid, offset: searchOffset)
        var existing = current.tracks ?? []
        var seenKeys = Set(existing.map(\.compositeKey))
        let appended = more.tracks.filter { seenKeys.insert($0.compositeKey).inserted }
        if !appended.isEmpty {
            existing.append(contentsOf: appended)
            page?.tracks = existing
            await app.checkLikes(for: appended)
        }
        searchOffset = more.nextOffset
        hasMoreSearchTracks = more.hasMore
        isLoadingMoreTracks = false
    }

    public var body: some View {
        let display = page?.artist ?? artist
        let tracks = page?.tracks ?? []
        let albums = page?.albums ?? []
        let targetSourceID = resolvedSourceID ?? sourceID ?? app.activeSourceID
        let targetSource = app.source(forID: targetSourceID) ?? app.activeSource
        let effectiveArtistID = display.id.isEmpty ? artist.id : display.id
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        let fallbackHeroURL = albums.first?.imageUrl ?? tracks.first?.album.imageUrl
        let visibleTracks: [Track] = showAllTracks ? tracks : Array(tracks.prefix(6))
        let statsSubtitle: String = {
            var parts: [String] = []
            if !tracks.isEmpty {
                let songPart = hasMoreSearchTracks
                    ? (I18n.languageCode() == "zh-CN" ? "\(tracks.count)+ 首" : "\(tracks.count)+ songs")
                    : I18n.songs(tracks.count)
                parts.append(songPart)
            }
            if !albums.isEmpty {
                parts.append(I18n.albums(albums.count))
            }
            return parts.joined(separator: " · ")
        }()

        ZStack {
            TVAmbientBackdropView(artworkURL: display.imageUrl ?? fallbackHeroURL, intensity: 0.94)

            ScrollView {
                VStack(alignment: .leading, spacing: 46) {
                    // 1. 1920pt 全出血影院级歌手头图舞台（1080px 超清 1:1 右翼零裁切出血 + 三段左边缘色无痕渐变融景 + 亮/暗棚拍自适应光效）
                    TVArtistHeroBannerView(
                        artistName: display.name,
                        sourceName: targetSource.info().name,
                        subtitle: statsSubtitle,
                        latestAlbumTitle: nil,
                        imageURL: display.imageUrl,
                        albumArtworkURLs: Array(albums.prefix(3).compactMap(\.imageUrl)),
                        fallbackArtworkURL: fallbackHeroURL,
                        hasTracks: !tracks.isEmpty,
                        canFollow: targetSource.can("followArtist") && !effectiveArtistID.isEmpty && page != nil,
                        isFollowing: isFollowing,
                        accent: accent,
                        onPlay: {
                            if TVPlaybackHelper.playAll(tracks, app: app) {
                                showNowPlaying = true
                            }
                        },
                        onShuffle: {
                            if TVPlaybackHelper.playShuffled(tracks, app: app) {
                                showNowPlaying = true
                            }
                        },
                        onToggleFollow: {
                            Task {
                                isFollowing = await app.toggleFollowArtist(
                                    sourceID: targetSourceID,
                                    artistID: effectiveArtistID,
                                    currentlyFollowing: isFollowing
                                )
                            }
                        }
                    )
                    .tvFocusSection()

                    if isLoading && tracks.isEmpty && albums.isEmpty {
                        HStack(spacing: 16) {
                            ProgressView()
                            Text(I18n.t("Loading…"))
                                .font(.system(size: 25))
                                .foregroundStyle(.white.opacity(0.66))
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                    } else if page == nil && tracks.isEmpty && albums.isEmpty {
                        VStack(alignment: .leading, spacing: 18) {
                            Text(I18n.t("Nothing found"))
                                .font(.system(size: 30, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.75))
                            TVActionPillButton(title: I18n.t("Retry"), systemImage: "arrow.clockwise", prominent: true, accent: accent) {
                                Task { await loadDetails() }
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                    }

                    // 2. 「最新发行 / 主打专辑」高光 Spotlight 卡片（对标 iOS Apple Music Spotlight Card）
                    if let latestAlbum = albums.first {
                        TVArtistLatestReleaseCard(album: latestAlbum, accent: accent) {
                            navPath.append(TVRoute.album(latestAlbum, sourceID: targetSourceID))
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                        .tvFocusSection()
                    }

                    // 3. 热门歌曲双列精选 + 一键「查看全部 / 收起」+ 分页加载更多
                    if !tracks.isEmpty {
                        VStack(alignment: .leading, spacing: 22) {
                            HStack(alignment: .center, spacing: 16) {
                                Text(I18n.t("Top Songs"))
                                    .font(.system(size: 36, weight: .bold))
                                    .foregroundStyle(.white)
                                Text("· \(tracks.count)\(hasMoreSearchTracks ? "+" : "")")
                                    .font(.system(size: 25, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.52))
                                Spacer()
                                if tracks.count > 6 {
                                    Button {
                                        withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
                                            showAllTracks.toggle()
                                        }
                                        isToggleAllTracksFocused = true
                                        DispatchQueue.main.async {
                                            isToggleAllTracksFocused = true
                                        }
                                    } label: {
                                        HStack(spacing: 12) {
                                            Image(systemName: showAllTracks ? "chevron.up" : "chevron.down")
                                                .font(.system(size: 23, weight: .semibold))
                                            Text(showAllTracks ? I18n.t("Show Less") : I18n.t("See All"))
                                                .font(.system(size: 24, weight: .semibold))
                                                .lineLimit(1)
                                        }
                                        .foregroundStyle(isToggleAllTracksFocused ? .black : .white.opacity(0.92))
                                        .padding(.horizontal, 30)
                                        .padding(.vertical, 16)
                                        .background(
                                            Capsule()
                                                .fill(isToggleAllTracksFocused ? Color.white : Color.white.opacity(0.14))
                                        )
                                        .overlay(
                                            Capsule()
                                                .strokeBorder(Color.white.opacity(isToggleAllTracksFocused ? 0 : 0.20), lineWidth: 1)
                                        )
                                        .scaleEffect(isToggleAllTracksFocused ? 1.06 : 1.0)
                                        .shadow(color: .black.opacity(isToggleAllTracksFocused ? 0.42 : 0.16), radius: isToggleAllTracksFocused ? 20 : 8, y: isToggleAllTracksFocused ? 10 : 4)
                                        .animation(.spring(response: 0.25, dampingFraction: 0.78), value: isToggleAllTracksFocused)
                                    }
                                    .tvCleanFocusButton()
                                    .focused($isToggleAllTracksFocused)
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .tvFocusSection()

                            LazyVGrid(
                                columns: [GridItem(.flexible(), spacing: 28), GridItem(.flexible(), spacing: 28)],
                                spacing: 16
                            ) {
                                ForEach(Array(visibleTracks.enumerated()), id: \.offset) { idx, tr in
                                    TVTrackRowView(
                                        track: tr,
                                        index: idx,
                                        showArtwork: true,
                                        onPlay: {
                                            if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                                showNowPlaying = true
                                            }
                                        },
                                        onOpenAlbum: { navPath.append(TVRoute.album($0, sourceID: targetSourceID)) }
                                    )
                                }
                            }
                            .padding(.horizontal, TVDesign.horizontalInset)
                            .tvFocusSection()

                            if showAllTracks && hasMoreSearchTracks {
                                HStack {
                                    Spacer()
                                    TVActionPillButton(
                                        title: isLoadingMoreTracks ? I18n.t("Loading…") : I18n.t("Load More"),
                                        systemImage: "arrow.down.circle",
                                        prominent: false,
                                        accent: accent
                                    ) {
                                        Task { await loadMoreSongs() }
                                    }
                                    Spacer()
                                }
                                .padding(.top, 8)
                            }
                        }
                    }

                    // 4. 专辑与唱片集横向大尺寸视差画廊
                    if !albums.isEmpty {
                        VStack(alignment: .leading, spacing: 22) {
                            TVSectionHeader(title: I18n.t("Albums"), subtitle: I18n.albums(albums.count))
                            ScrollView(.horizontal, showsIndicators: false) {
                                LazyHStack(spacing: TVDesign.shelfItemSpacing) {
                                    ForEach(albums) { alb in
                                        TVPosterCardButton(
                                            title: alb.name,
                                            subtitle: alb.released,
                                            imageURL: alb.imageUrl,
                                            onPlayNow: {
                                                Task {
                                                    if let outcome = await app.loadAlbumPage(albumID: alb.id, sourceID: targetSourceID),
                                                       let tracks = outcome.page.tracks, !tracks.isEmpty,
                                                       TVPlaybackHelper.playAll(tracks, app: app) {
                                                        showNowPlaying = true
                                                    }
                                                }
                                            },
                                            onShuffleNow: {
                                                Task {
                                                    if let outcome = await app.loadAlbumPage(albumID: alb.id, sourceID: targetSourceID),
                                                       let tracks = outcome.page.tracks, !tracks.isEmpty,
                                                       TVPlaybackHelper.playShuffled(tracks, app: app) {
                                                        showNowPlaying = true
                                                    }
                                                }
                                            }
                                        ) {
                                            navPath.append(TVRoute.album(alb, sourceID: targetSourceID))
                                        }
                                    }
                                }
                                .padding(.horizontal, TVDesign.horizontalInset)
                                .padding(.vertical, 22)
                            }
                            .tvUnclippedScroll()
                            .tvFocusSection()
                        }
                    }
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
            .ignoresSafeArea(edges: [.top, .horizontal])
        }
        .task(id: "\(artist.id)-\(artist.name)-\(sourceID ?? "")") {
            await loadDetails()
        }
        #if os(tvOS)
        .onPlayPauseCommand {
            if !app.player.isPlaying && !tracks.isEmpty {
                if TVPlaybackHelper.playAll(tracks, app: app) {
                    showNowPlaying = true
                }
            } else {
                app.player.togglePlay()
            }
        }
        #endif
    }
}

/// Apple TV 旗舰级全出血影院歌手舞台（1080px 超清 + 零裁切无缝渐变融景）：
/// - 形态 A（真宽幅横图 >= 1.50）：全出血 1920pt 铺陈 + Vision 人脸眼部精准锚定
/// - 形态 B（1:1 / 竖版写真，主流平台 95% 歌手）：1:1 全高右翼零裁切自然出血 + 三段左边缘色无痕渐变融景 + 亮/暗棚拍光影精调
/// - 形态 C（无写真但有专辑）：右侧黑胶典藏叠影画廊（主打大封 + 半抽出精密黑胶唱盘 + 错落次级封面）
/// - 形态 D（纯无图）：金属浮雕首字母声波光影舞台
private struct TVArtistHeroBannerView: View {
    @EnvironmentObject private var app: AppModel
    let artistName: String
    let sourceName: String
    let subtitle: String
    let latestAlbumTitle: String?
    let imageURL: String?
    let albumArtworkURLs: [String]
    let fallbackArtworkURL: String?
    let hasTracks: Bool
    let canFollow: Bool
    let isFollowing: Bool
    let accent: Color
    let onPlay: () -> Void
    let onShuffle: () -> Void
    let onToggleFollow: () -> Void

    @State private var heroImage: Image? = nil
    @State private var heroAnalysis: TVArtistHeroAnalysis? = nil
    @State private var heroRGB: BackdropRGBColor? = nil
    @State private var fallbackImage: Image? = nil
    @State private var fallbackRGB: BackdropRGBColor? = nil

    private var stageHeight: CGFloat { 580 }

    private var layoutMode: TVArtistHeroLayoutMode {
        TVArtistHeroAnalysis.resolveLayoutMode(
            hasArtistPortrait: heroImage != nil,
            artistAspectRatio: heroAnalysis?.aspectRatio,
            albumArtworkCount: albumArtworkURLs.isEmpty ? (fallbackImage != nil ? 1 : 0) : albumArtworkURLs.count
        )
    }

    /// 舞台主色光晕：当歌手写真为极暗或纯黑白棚拍时自动混入最新专辑亮色或主题微光，杜绝黑屏与脏灰
    private var primaryGlowColor: Color {
        let isLowSat = heroAnalysis?.isLowSaturationPortrait ?? false
        let candidate: BackdropRGBColor? = {
            if !isLowSat, let rgb = heroRGB, max(rgb.r, max(rgb.g, rgb.b)) >= 0.20 {
                return rgb
            }
            if let fb = fallbackRGB, max(fb.r, max(fb.g, fb.b)) >= 0.18 {
                return fb
            }
            return heroRGB ?? fallbackRGB
        }()
        return TVDesign.brightenedStageAccent(candidate, fallback: accent)
    }

    private var secondaryGlowColor: Color {
        if let fb = fallbackRGB, max(fb.r, max(fb.g, fb.b)) >= 0.16 {
            return TVDesign.brightenedStageAccent(fb, fallback: accent)
        }
        return accent
    }

    private func colorFromRGB(_ rgb: BackdropRGBColor?, fallback: Color) -> Color {
        guard let rgb else { return fallback }
        return Color(red: rgb.r, green: rgb.g, blue: rgb.b)
    }

    var body: some View {
        let trimmedPrimary = imageURL?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let trimmedFallback = fallbackArtworkURL?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let glow1 = primaryGlowColor
        let glow2 = secondaryGlowColor
        let focusAnchor = heroAnalysis?.focusUnitPoint ?? UnitPoint(x: 0.5, y: 0.26)
        let isDarkStudio = heroAnalysis?.isDarkStudioPortrait ?? false
        let isBrightStudio = heroAnalysis?.isBrightStudioPortrait ?? false
        let isLowSaturation = heroAnalysis?.isLowSaturationPortrait ?? false

        ZStack(alignment: .bottomLeading) {
            // 1. 全出血底层氛围光幕（三段左边缘色无缝延展 + 压阶弥散光晕，彻底消除画面接缝）
            ambientStageBackdrop(
                glow1: glow1,
                glow2: glow2,
                isBrightStudio: isBrightStudio,
                isLowSaturation: isLowSaturation
            )

            // 2. 右翼/全幅电影主角视觉层（四种自适应形态）
            switch layoutMode {
            case .cinematicWide:
                if let heroImage {
                    cinematicWideVisualLayer(image: heroImage, focusAnchor: focusAnchor)
                }

            case .editorialPortrait:
                if let heroImage {
                    editorialPortraitVisualLayer(
                        image: heroImage,
                        aspectRatio: heroAnalysis?.aspectRatio ?? 1.0,
                        focusAnchor: focusAnchor,
                        isDarkStudio: isDarkStudio,
                        isBrightStudio: isBrightStudio,
                        glow1: glow1,
                        glow2: glow2
                    )
                }

            case .vinylCollage:
                vinylCollageVisualLayer(glow1: glow1, glow2: glow2)

            case .monogramStage:
                monogramVisualLayer(glow1: glow1)
            }

            // 3. 全幅底部超柔和非线性融景渐隐（消除头图与下方内容流之间的硬切割线）
            LinearGradient(
                stops: [
                    .init(color: .clear, location: 0.0),
                    .init(color: .clear, location: 0.62),
                    .init(color: Color(red: 0.045, green: 0.048, blue: 0.068).opacity(0.46), location: 0.84),
                    .init(color: Color(red: 0.045, green: 0.048, blue: 0.068).opacity(0.98), location: 1.0)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
            .allowsHitTesting(false)

            // 4. 左侧 60% 黄金呼吸排印与控制层
            VStack(alignment: .leading, spacing: 26) {
                artistIdentityTextBlock
                artistActionButtonsRow
            }
            .frame(maxWidth: 1020, alignment: .leading)
            .padding(.horizontal, TVDesign.horizontalInset)
            .padding(.bottom, 56)
        }
        .frame(maxWidth: .infinity)
        .frame(height: stageHeight)
        .clipped()
        .animation(.easeInOut(duration: 0.42), value: layoutMode)
        .task(id: "\(trimmedPrimary)|\(trimmedFallback)") {
            async let primaryTask: (TVArtworkCache.PlatformImage?, BackdropRGBColor?) = {
                guard !trimmedPrimary.isEmpty else { return (nil, nil) }
                return await TVArtworkCache.shared.load(
                    rawURLString: trimmedPrimary,
                    pixelSize: 1080,
                    extractColor: true,
                    headersProvider: { u in app.imageHeaders(for: u) }
                )
            }()
            async let fallbackTask: (TVArtworkCache.PlatformImage?, BackdropRGBColor?) = {
                guard !trimmedFallback.isEmpty else { return (nil, nil) }
                return await TVArtworkCache.shared.load(
                    rawURLString: trimmedFallback,
                    pixelSize: 640,
                    extractColor: true,
                    headersProvider: { u in app.imageHeaders(for: u) }
                )
            }()

            let (primaryRes, fallbackRes) = await (primaryTask, fallbackTask)
            heroRGB = primaryRes.1
            fallbackRGB = fallbackRes.1

            if let fb = fallbackRes.0 {
                #if canImport(UIKit)
                fallbackImage = Image(uiImage: fb)
                #else
                fallbackImage = Image(nsImage: fb)
                #endif
            } else {
                fallbackImage = nil
            }

            if let img = primaryRes.0 {
                let analysis = await TVArtistArtworkAnalyzer.shared.analyze(image: img, cacheKey: trimmedPrimary)
                heroAnalysis = analysis
                #if canImport(UIKit)
                heroImage = Image(uiImage: img)
                #else
                heroImage = Image(nsImage: img)
                #endif
            } else {
                heroImage = nil
                heroAnalysis = nil
            }
        }
    }

    // MARK: - 影院舞台底层多点氛围光幕 + 三段左边缘色无缝延展桥

    private func ambientStageBackdrop(
        glow1: Color,
        glow2: Color,
        isBrightStudio: Bool,
        isLowSaturation: Bool
    ) -> some View {
        let baseDark = Color(red: 0.045, green: 0.048, blue: 0.068)
        let edgeTop = colorFromRGB(heroAnalysis?.leftEdgeTopRGB, fallback: glow1.opacity(0.45))
        let edgeMid = colorFromRGB(heroAnalysis?.leftEdgeMidRGB, fallback: glow1.opacity(0.38))
        let edgeBot = colorFromRGB(heroAnalysis?.leftEdgeBottomRGB, fallback: baseDark)

        return ZStack {
            baseDark

            // 1. 优先用歌手 1080px 原图自身做压阶 GPU 弥散氛围底幕，色相天然一致
            if let ambient = heroImage ?? fallbackImage {
                GeometryReader { geo in
                    ambient
                        .resizable()
                        .scaledToFill()
                        .frame(width: geo.size.width, height: geo.size.height)
                        .blur(radius: 82)
                        .scaleEffect(1.24)
                        .opacity(isBrightStudio ? 0.24 : 0.44)
                        .clipped()
                }
            }

            // 2. 三段左边缘色无缝延展桥：在右翼肖像交界处（x ≈ 0.68）精准接住原图左缘上/中/下三段色彩，平滑向左延展进暗调影院幕
            LinearGradient(
                colors: [edgeTop, edgeMid, edgeBot],
                startPoint: .top,
                endPoint: .bottom
            )
            .opacity(isBrightStudio ? 0.52 : 0.78)
            .mask(
                LinearGradient(
                    stops: [
                        .init(color: .black.opacity(0.18), location: 0.0),
                        .init(color: .black.opacity(0.56), location: 0.36),
                        .init(color: .black.opacity(0.96), location: 0.68),
                        .init(color: .black.opacity(0.75), location: 1.0)
                    ],
                    startPoint: .leading,
                    endPoint: .trailing
                )
            )

            // 3. 当为纯黑白/极低饱和度棚拍（如李荣浩、林俊杰、赵雷）时，在左上方极轻柔混入一缕专辑/主题微光赋予电影温度
            if isLowSaturation {
                RadialGradient(
                    colors: [glow2.opacity(0.22), glow1.opacity(0.10), .clear],
                    center: UnitPoint(x: 0.20, y: 0.22),
                    startRadius: 24,
                    endRadius: 640
                )
            } else {
                RadialGradient(
                    colors: [glow1.opacity(0.28), .clear],
                    center: UnitPoint(x: 0.56, y: 0.38),
                    startRadius: 30,
                    endRadius: 680
                )
            }

            // 4. 左侧文字阅读保护深色渐隐（确保 74pt 白色大字在任意颜色歌手图上都保持超高对比度）
            LinearGradient(
                stops: [
                    .init(color: baseDark.opacity(0.84), location: 0.0),
                    .init(color: baseDark.opacity(0.56), location: 0.30),
                    .init(color: baseDark.opacity(0.20), location: 0.56),
                    .init(color: .clear, location: 0.78)
                ],
                startPoint: .leading,
                endPoint: .trailing
            )
        }
        .allowsHitTesting(false)
    }

    // MARK: - 形态 A：全出血高清横幅电影静帧（Vision 人脸锚定防削头）

    private func cinematicWideVisualLayer(image: Image, focusAnchor: UnitPoint) -> some View {
        GeometryReader { geo in
            // 按 Vision 人脸 Y 锚点在顶部/中部/下部之间平滑映射对齐
            let verticalAlignment: Alignment = {
                if focusAnchor.y < 0.36 { return .top }
                if focusAnchor.y > 0.64 { return .bottom }
                return .center
            }()

            image
                .resizable()
                .scaledToFill()
                .frame(width: geo.size.width, height: geo.size.height, alignment: verticalAlignment)
                .clipped()
                .overlay(
                    LinearGradient(
                        stops: [
                            .init(color: .black.opacity(0.72), location: 0.0),
                            .init(color: .black.opacity(0.42), location: 0.36),
                            .init(color: .black.opacity(0.08), location: 0.68),
                            .init(color: .clear, location: 1.0)
                        ],
                        startPoint: .leading,
                        endPoint: .trailing
                    )
                )
        }
        .allowsHitTesting(false)
    }

    // MARK: - 形态 B：1:1 全高右翼零裁切自然出血 + 丝滑左/底无缝渐变融景

    private func editorialPortraitVisualLayer(
        image: Image,
        aspectRatio: CGFloat,
        focusAnchor: UnitPoint,
        isDarkStudio: Bool,
        isBrightStudio: Bool,
        glow1: Color,
        glow2: Color
    ) -> some View {
        GeometryReader { geo in
            // 关键几何修正：宽度按真实原图宽高比锁定为与舞台等高（1:1 即 580×580pt），彻底杜绝 1:1 强填宽框导致的 42% 暴力裁切！
            let clampedRatio = min(max(aspectRatio, 0.75), 1.45)
            let portraitWidth = min(geo.size.width * 0.46, geo.size.height * clampedRatio)
            let verticalAlignment: Alignment = {
                if aspectRatio >= 0.90 && aspectRatio <= 1.15 { return .center }
                return focusAnchor.y < 0.42 ? .top : .center
            }()

            ZStack(alignment: .trailing) {
                // 暗黑棚拍图（如李荣浩、陈奕迅）专属轮廓背光 Rim Light，把人物立体托出黑幕
                if isDarkStudio {
                    RadialGradient(
                        colors: [
                            Color.white.opacity(0.22),
                            glow1.opacity(0.32),
                            glow2.opacity(0.14),
                            .clear
                        ],
                        center: UnitPoint(x: 0.84, y: 0.44),
                        startRadius: 32,
                        endRadius: 420
                    )
                    .blendMode(.screen)
                }

                image
                    .resizable()
                    .scaledToFill()
                    .frame(width: portraitWidth, height: geo.size.height, alignment: verticalAlignment)
                    .clipped()
                    // 亮底棚拍（如林俊杰纯白底、陶喆、赵雷）施加克制影院柔压阶，防暗客厅高光刺眼
                    .brightness(isBrightStudio ? -0.065 : 0.0)
                    .contrast(isDarkStudio ? 1.05 : 1.02)
                    .saturation(isBrightStudio ? 0.98 : 1.05)
                    .overlay(
                        Group {
                            if isBrightStudio {
                                // 亮底顶部与最右边缘极轻微影院柔收，不生硬撞击电视黑框
                                ZStack {
                                    LinearGradient(
                                        colors: [Color.black.opacity(0.14), .clear],
                                        startPoint: .top,
                                        endPoint: UnitPoint(x: 0.5, y: 0.18)
                                    )
                                    LinearGradient(
                                        colors: [.clear, Color.black.opacity(0.18)],
                                        startPoint: UnitPoint(x: 0.84, y: 0.5),
                                        endPoint: .trailing
                                    )
                                }
                            }
                        }
                    )
                    // 水平方向非线性 S 曲线融景遮罩：左缘丝滑融入三段左边缘色桥，中央主体 100% 锐利完整，最右微柔收边
                    .mask(
                        LinearGradient(
                            stops: isBrightStudio
                                ? [
                                    .init(color: .clear, location: 0.00),
                                    .init(color: .black.opacity(0.08), location: 0.08),
                                    .init(color: .black.opacity(0.34), location: 0.18),
                                    .init(color: .black.opacity(0.76), location: 0.28),
                                    .init(color: .black, location: 0.36),
                                    .init(color: .black, location: 0.88),
                                    .init(color: .black.opacity(0.72), location: 1.00)
                                ]
                                : [
                                    .init(color: .clear, location: 0.00),
                                    .init(color: .black.opacity(0.10), location: 0.06),
                                    .init(color: .black.opacity(0.38), location: 0.14),
                                    .init(color: .black.opacity(0.78), location: 0.22),
                                    .init(color: .black, location: 0.29),
                                    .init(color: .black, location: 0.91),
                                    .init(color: .black.opacity(0.84), location: 1.00)
                                ],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    // 垂直方向底部融景渐隐（与整屏底部渐变协同，零生硬水平底边）
                    .mask(
                        LinearGradient(
                            stops: [
                                .init(color: .black, location: 0.00),
                                .init(color: .black, location: 0.72),
                                .init(color: .black.opacity(0.56), location: 0.87),
                                .init(color: .black.opacity(0.14), location: 0.96),
                                .init(color: .clear, location: 1.00)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .trailing)
        }
        .allowsHitTesting(false)
    }

    // MARK: - 形态 C：无歌手写真专属「黑胶典藏叠影画廊」

    private func vinylCollageVisualLayer(glow1: Color, glow2: Color) -> some View {
        let covers: [String] = {
            if !albumArtworkURLs.isEmpty { return albumArtworkURLs }
            if let fb = fallbackArtworkURL, !fb.isEmpty { return [fb] }
            return []
        }()

        return HStack {
            Spacer(minLength: 0)
            ZStack {
                // 柔和唱片舞台聚光
                RadialGradient(
                    colors: [glow1.opacity(0.45), glow2.opacity(0.16), .clear],
                    center: .center,
                    startRadius: 24,
                    endRadius: 340
                )
                .frame(width: 680, height: 480)

                // 后景左右错落退后的次级专辑封面
                if covers.count >= 2 {
                    TVArtworkView(urlString: covers[1], size: 248, cornerRadius: 24)
                        .opacity(0.76)
                        .rotationEffect(.degrees(-8))
                        .offset(x: -175, y: 18)
                        .shadow(color: .black.opacity(0.52), radius: 26, y: 14)
                }
                if covers.count >= 3 {
                    TVArtworkView(urlString: covers[2], size: 236, cornerRadius: 24)
                        .opacity(0.70)
                        .rotationEffect(.degrees(9))
                        .offset(x: 185, y: 24)
                        .shadow(color: .black.opacity(0.50), radius: 24, y: 14)
                }

                // 半抽出的精密实体黑胶唱盘（带微光同心沟槽与绯红唱片标）
                ZStack {
                    Circle()
                        .fill(
                            AngularGradient(
                                colors: [
                                    Color(white: 0.08),
                                    Color(white: 0.22),
                                    Color(white: 0.07),
                                    Color(white: 0.19),
                                    Color(white: 0.08)
                                ],
                                center: .center
                            )
                        )
                        .frame(width: 300, height: 300)
                        .overlay(Circle().strokeBorder(.white.opacity(0.14), lineWidth: 1.5))
                    ForEach([252.0, 214.0, 176.0], id: \.self) { d in
                        Circle()
                            .strokeBorder(.white.opacity(0.08), lineWidth: 1)
                            .frame(width: d, height: d)
                    }
                    Circle()
                        .fill(accent.opacity(0.88))
                        .frame(width: 96, height: 96)
                        .overlay(Circle().fill(Color.black.opacity(0.85)).frame(width: 18, height: 18))
                }
                .offset(x: 112, y: 4)
                .shadow(color: .black.opacity(0.55), radius: 28, y: 14)

                // 正中主打高清专辑封套
                if let lead = covers.first {
                    TVArtworkView(urlString: lead, size: 326, cornerRadius: 28)
                        .overlay(
                            RoundedRectangle(cornerRadius: 28, style: .continuous)
                                .strokeBorder(.white.opacity(0.24), lineWidth: 1.5)
                        )
                        .shadow(color: .black.opacity(0.62), radius: 36, y: 18)
                }
            }
            .frame(width: 720, height: 420)
            .padding(.trailing, 72)
            .padding(.bottom, 16)
        }
        .allowsHitTesting(false)
    }

    // MARK: - 形态 D：纯无图金属浮雕首字母舞台

    private func monogramVisualLayer(glow1: Color) -> some View {
        let initial = artistName.trimmingCharacters(in: .whitespacesAndNewlines).first.map { String($0).uppercased() } ?? "♪"
        return HStack {
            Spacer(minLength: 0)
            ZStack {
                Circle()
                    .fill(glow1.opacity(0.28))
                    .frame(width: 380, height: 380)
                    .blur(radius: 56)
                Circle()
                    .strokeBorder(.white.opacity(0.12), lineWidth: 1.5)
                    .frame(width: 340, height: 340)
                Circle()
                    .strokeBorder(.white.opacity(0.07), lineWidth: 1)
                    .frame(width: 440, height: 440)
                Text(initial)
                    .font(.system(size: 188, weight: .black, design: .rounded))
                    .foregroundStyle(
                        LinearGradient(
                            colors: [.white.opacity(0.36), .white.opacity(0.10)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                    )
            }
            .padding(.trailing, 130)
            .padding(.bottom, 22)
        }
        .allowsHitTesting(false)
    }

    // MARK: - 左侧杂志级排印与主控按钮

    private var artistIdentityTextBlock: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                Text(I18n.t("Artist"))
                    .font(.system(size: 19, weight: .bold))
                    .tracking(1.4)
                    .foregroundStyle(.white.opacity(0.92))
                if !sourceName.isEmpty {
                    Circle()
                        .fill(.white.opacity(0.42))
                        .frame(width: 5, height: 5)
                    Text(sourceName)
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.74))
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 6)
            .background(
                Capsule()
                    .fill(.white.opacity(0.14))
                    .overlay(Capsule().strokeBorder(.white.opacity(0.18), lineWidth: 1))
            )

            Text(artistName)
                .font(.system(size: 74, weight: .heavy))
                .tracking(-1.2)
                .foregroundStyle(.white)
                .shadow(color: .black.opacity(0.50), radius: 18, y: 6)
                .lineLimit(2)
                .minimumScaleFactor(0.64)

            HStack(spacing: 12) {
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.84))
                }
                if let latest = latestAlbumTitle, !latest.isEmpty {
                    if !subtitle.isEmpty {
                        Text("·")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(.white.opacity(0.45))
                    }
                    Text("\(I18n.t("Latest Album"))《\(latest)》")
                        .font(.system(size: 22, weight: .medium))
                        .foregroundStyle(.white.opacity(0.68))
                        .lineLimit(1)
                }
            }
        }
    }

    private var artistActionButtonsRow: some View {
        HStack(spacing: 20) {
            if hasTracks {
                TVActionPillButton(title: I18n.t("Play All"), systemImage: "play.fill", prominent: true, accent: accent, action: onPlay)
                TVActionPillButton(title: I18n.t("Shuffle"), systemImage: "shuffle", prominent: false, accent: accent, action: onShuffle)
            }
            if canFollow {
                TVActionPillButton(
                    title: I18n.t(isFollowing ? "Following" : "Follow"),
                    systemImage: isFollowing ? "checkmark" : "plus",
                    prominent: false,
                    accent: accent,
                    action: onToggleFollow
                )
            }
        }
    }
}

/// 歌手页「最新发行」高光 Spotlight 卡片（1:1 对标 iOS artistLatestReleaseSection）
private struct TVArtistLatestReleaseCard: View {
    let album: Album
    let accent: Color
    let action: () -> Void

    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: action) {
            HStack(spacing: 32) {
                TVArtworkView(urlString: album.imageUrl, size: 152, cornerRadius: 20)
                    .shadow(color: .black.opacity(0.36), radius: 18, y: 8)

                VStack(alignment: .leading, spacing: 10) {
                    Text(I18n.t("Latest Release"))
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(isFocused ? .white : accent)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(isFocused ? accent : accent.opacity(0.18)))

                    Text(album.name)
                        .font(.system(size: 34, weight: .bold))
                        .foregroundStyle(isFocused ? .black : .white)
                        .lineLimit(1)

                    HStack(spacing: 12) {
                        if let released = album.released, !released.isEmpty {
                            Text(released)
                        }
                        if !album.artistNames.isEmpty {
                            if album.released?.isEmpty == false { Text("·") }
                            Text(album.artistNames)
                        }
                    }
                    .font(.system(size: 22, weight: .medium))
                    .foregroundStyle(isFocused ? .black.opacity(0.65) : .white.opacity(0.64))
                    .lineLimit(1)
                }

                Spacer(minLength: 16)

                Image(systemName: "chevron.right")
                    .font(.system(size: 26, weight: .bold))
                    .foregroundStyle(isFocused ? .black.opacity(0.75) : .white.opacity(0.45))
                    .padding(.trailing, 8)
            }
            .padding(24)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .fill(isFocused ? Color.white : Color.white.opacity(0.08))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .strokeBorder(Color.white.opacity(isFocused ? 0 : 0.14), lineWidth: 1)
            )
            .scaleEffect(isFocused ? 1.022 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.38 : 0.16), radius: isFocused ? 24 : 12, y: isFocused ? 10 : 6)
            .animation(.spring(response: 0.24, dampingFraction: 0.80), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

public struct TVShowDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let show: Show
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    @State private var page: ShowPage? = nil
    @State private var isLoading = true

    public var body: some View {
        let display = page?.show ?? show
        let episodes = page?.episodes ?? []
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)

        ZStack {
            TVAmbientBackdropView(artworkURL: display.imageUrl, intensity: 0.9)
            ScrollView {
                VStack(alignment: .leading, spacing: 40) {
                    HStack(spacing: 48) {
                        TVArtworkView(urlString: display.imageUrl, size: 340, cornerRadius: 28)
                        VStack(alignment: .leading, spacing: 16) {
                            Text(display.name)
                                .font(.system(size: 46, weight: .bold))
                                .foregroundStyle(.white)
                            if let pub = display.publisher, !pub.isEmpty {
                                Text(pub)
                                    .font(.system(size: 26, weight: .medium))
                                    .foregroundStyle(accent)
                            }
                            if let desc = display.description, !desc.isEmpty {
                                Text(desc)
                                    .font(.system(size: 22))
                                    .foregroundStyle(.white.opacity(0.68))
                                    .lineLimit(3)
                            }
                        }
                        Spacer()
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.top, 24)

                    if isLoading && episodes.isEmpty {
                        ProgressView().padding(.horizontal, TVDesign.horizontalInset)
                    } else {
                        LazyVStack(spacing: 14) {
                            ForEach(Array(episodes.enumerated()), id: \.offset) { idx, ep in
                                TVTrackRowView(
                                    track: ep,
                                    index: idx,
                                    onPlay: {
                                        if TVPlaybackHelper.playSingle(episodes, at: idx, app: app) {
                                            showNowPlaying = true
                                        }
                                    }
                                )
                            }
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                    }
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
        }
        .task(id: show.id) {
            isLoading = true
            if let loaded = try? await app.activeSource.show(id: show.id, offset: 0) {
                page = loaded
            }
            isLoading = false
        }
    }
}

public struct TVBrowsePageDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let page: String
    public let fallbackTitle: String
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    @State private var browse: Browse? = nil
    @State private var isLoading = true

    private func shouldUseGridLayout(for section: MusicSection, totalSections: Int) -> Bool {
        if totalSections <= 1 { return true }
        let maxCollectionCount = max(
            section.links?.count ?? 0,
            max(
                section.playlists?.count ?? 0,
                max(
                    section.albums?.count ?? 0,
                    max(
                        section.artists?.count ?? 0,
                        max(section.shows?.count ?? 0, section.stations?.count ?? 0)
                    )
                )
            )
        )
        return maxCollectionCount > 12
    }

    private func singleSectionItemCount(_ sections: [MusicSection]) -> Int? {
        guard sections.count == 1, let sec = sections.first else { return nil }
        let counts = [
            sec.links?.count ?? 0,
            sec.playlists?.count ?? 0,
            sec.albums?.count ?? 0,
            sec.artists?.count ?? 0,
            sec.shows?.count ?? 0,
            sec.stations?.count ?? 0,
            sec.tracks?.count ?? 0
        ]
        let total = counts.max() ?? 0
        return total > 0 ? total : nil
    }

    /// 当该 Browse 详情页仅包含单个纯曲目列表分区（如排行榜 TOP500、最近播放、每日推荐、音乐云盘）时，返回该曲目数组以展示顶部播控键
    private func singleTrackList(_ sections: [MusicSection]) -> [Track]? {
        guard sections.count == 1, let sec = sections.first,
              let tracks = sec.tracks, !tracks.isEmpty else {
            return nil
        }
        let hasOtherCollections = !(sec.links?.isEmpty ?? true)
            || !(sec.playlists?.isEmpty ?? true)
            || !(sec.albums?.isEmpty ?? true)
            || !(sec.artists?.isEmpty ?? true)
            || !(sec.shows?.isEmpty ?? true)
            || !(sec.stations?.isEmpty ?? true)
        return hasOtherCollections ? nil : tracks
    }

    public var body: some View {
        let sections = browse?.sections ?? []
        let singleCount = singleSectionItemCount(sections)
        let headerTracks = singleTrackList(sections)
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)

        ZStack {
            TVAmbientBackdropView(artworkURL: browse?.imageUrl ?? headerTracks?.first?.album.imageUrl ?? app.player.currentTrack?.album.imageUrl, intensity: 0.88)
            ScrollView {
                LazyVStack(alignment: .leading, spacing: TVDesign.sectionSpacing) {
                    HStack(alignment: .center, spacing: 20) {
                        HStack(alignment: .firstTextBaseline, spacing: 18) {
                            Text(browse?.title ?? fallbackTitle)
                                .font(.system(size: 52, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            if let singleCount {
                                Text("· \(singleCount)")
                                    .font(.system(size: 30, weight: .medium))
                                    .foregroundStyle(.white.opacity(0.50))
                            }
                        }
                        Spacer(minLength: 20)
                        if let headerTracks {
                            HStack(spacing: 18) {
                                TVActionPillButton(
                                    title: I18n.t("Play All"),
                                    systemImage: "play.fill",
                                    prominent: true,
                                    accent: accent
                                ) {
                                    if TVPlaybackHelper.playAll(headerTracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                                TVActionPillButton(
                                    title: I18n.t("Shuffle"),
                                    systemImage: "shuffle",
                                    prominent: false,
                                    accent: accent
                                ) {
                                    if TVPlaybackHelper.playShuffled(headerTracks, app: app) {
                                        showNowPlaying = true
                                    }
                                }
                            }
                        }
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.top, 24)
                    .tvFocusSection()

                    if isLoading && browse == nil {
                        HStack(spacing: 16) {
                            ProgressView()
                            Text(I18n.t("Loading…"))
                                .font(.system(size: 25))
                                .foregroundStyle(.white.opacity(0.66))
                        }
                        .padding(.horizontal, TVDesign.horizontalInset)
                    } else if !sections.isEmpty {
                        ForEach(Array(sections.enumerated()), id: \.offset) { _, sec in
                            TVBrowseSectionView(
                                section: sec,
                                preferGridLayout: shouldUseGridLayout(for: sec, totalSections: sections.count),
                                onPlayTracks: { tracks, idx in
                                    if TVPlaybackHelper.playSingle(tracks, at: idx, app: app) {
                                        showNowPlaying = true
                                    }
                                },
                                onRoute: { navPath.append($0) },
                                onStartStation: { st in
                                    Task {
                                        await app.startStation(st)
                                        showNowPlaying = true
                                    }
                                }
                            )
                        }
                    }
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
        }
        .task(id: page) {
            isLoading = true
            let loadedBrowse = try? await app.activeSource.browse(page: page)
            browse = loadedBrowse
            isLoading = false
            let allTracks = loadedBrowse?.sections?.compactMap(\.tracks).flatMap { $0 } ?? []
            if !allTracks.isEmpty {
                await app.checkLikes(for: allTracks)
            }
        }
    }
}

// MARK: - MyGo Music 原版风格「每日推荐 / 推荐曲目」3 封面错落黑胶 Hero 大卡（1:1 对标 ui_daily.go）

private struct TVDailyFeatureCardView: View {
    @EnvironmentObject private var app: AppModel
    @ObservedObject var player: PlayerEngine
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    let section: MusicSection
    let accent: Color
    let onPlay: () -> Void
    let onOpen: () -> Void

    @State private var primaryImage: Image? = nil
    @State private var dominantRGB: BackdropRGBColor? = nil

    private var tracks: [Track] {
        section.tracks ?? []
    }

    private var coverURLs: [String?] {
        DailyFeatureCardMath.featuredCoverURLs(for: tracks, limit: 3)
    }

    private var primaryCoverURL: String? {
        coverURLs.first ?? tracks.first?.album.imageUrl
    }

    var body: some View {
        let isQueueActive = DailyFeatureCardMath.isQueueActive(
            queue: player.queue,
            currentTrack: player.currentTrack,
            sectionTracks: tracks
        )
        let isPlayingFromCard = isQueueActive && player.isPlaying
        let isAnimating = isPlayingFromCard && scenePhase == .active && !reduceMotion

        let colors = BackdropFogMath.dailyCardColors(from: dominantRGB)
        let deepColor = Color(red: colors.deep.r, green: colors.deep.g, blue: colors.deep.b)
        let richColor = Color(red: colors.rich.r, green: colors.rich.g, blue: colors.rich.b)
        let glowColor = Color(red: colors.glow.r, green: colors.glow.g, blue: colors.glow.b)
        let cardShape = RoundedRectangle(cornerRadius: TVDesign.heroCornerRadius, style: .continuous)

        let sleeveSize: CGFloat = 236
        let recordSize: CGFloat = 216
        let stackWidth: CGFloat = 430
        let coverCenterOffsetX: CGFloat = 22
        let recordPullOut: CGFloat = isQueueActive ? sleeveSize * 0.38 : sleeveSize * 0.28

        GeometryReader { geo in
            let trailingPad: CGFloat = 56
            let recordCenterX = geo.size.width
                - trailingPad
                - stackWidth * 0.5
                + coverCenterOffsetX
                + recordPullOut
            let recordCenter = CGPoint(x: recordCenterX, y: geo.size.height * 0.5)

            ZStack {
                TVDailyFeatureBackdropView(
                    blurredCover: primaryImage,
                    deepColor: deepColor,
                    richColor: richColor,
                    glowColor: glowColor,
                    recordCenter: recordCenter,
                    recordDiameter: recordSize,
                    isAnimating: isAnimating
                )

                HStack(alignment: .center, spacing: 44) {
                    VStack(alignment: .leading, spacing: 14) {
                        Text(I18n.today())
                            .font(.system(size: 22, weight: .semibold))
                            .tracking(0.4)
                            .foregroundStyle(.white.opacity(0.72))
                            .lineLimit(1)

                        Text(section.title ?? I18n.t("Daily Picks"))
                            .font(.system(size: 56, weight: .heavy))
                            .tracking(-0.8)
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.78)

                        Text(DailyFeatureCardMath.artistSummary(for: tracks))
                            .font(.system(size: 25, weight: .medium))
                            .foregroundStyle(.white.opacity(0.84))
                            .lineLimit(2)

                        Spacer(minLength: 10)

                        HStack(spacing: 20) {
                            TVActionPillButton(
                                title: isPlayingFromCard ? I18n.t("Pause") : I18n.t("Play"),
                                systemImage: isPlayingFromCard ? "pause.fill" : "play.fill",
                                prominent: true,
                                accent: accent,
                                action: onPlay
                            )
                            TVActionPillButton(
                                title: I18n.t("See All"),
                                systemImage: "list.bullet",
                                prominent: false,
                                accent: accent,
                                action: onOpen
                            )
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)

                    TVDailyHeroArtworkStack(
                        coverURLs: coverURLs,
                        primaryImage: primaryImage,
                        sleeveSize: sleeveSize,
                        recordSize: recordSize,
                        stackWidth: stackWidth,
                        coverCenterOffsetX: coverCenterOffsetX,
                        recordOffsetX: recordPullOut,
                        isPlaying: isPlayingFromCard,
                        isAnimating: isAnimating
                    )
                }
                .padding(.leading, 52)
                .padding(.trailing, trailingPad)
                .padding(.vertical, 36)
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .clipShape(cardShape)
            .overlay(
                cardShape.strokeBorder(.white.opacity(0.16), lineWidth: 1.0)
            )
            .shadow(color: .black.opacity(0.45), radius: 28, y: 14)
        }
        .frame(height: 336)
        .animation(.easeInOut(duration: 0.55), value: dominantRGB)
        .task(id: primaryCoverURL ?? "") {
            guard let url = primaryCoverURL, !url.isEmpty else {
                primaryImage = nil
                dominantRGB = nil
                return
            }
            let loaded = await TVArtworkCache.shared.load(
                rawURLString: url,
                pixelSize: 512,
                extractColor: true,
                headersProvider: { u in app.imageHeaders(for: u) }
            )
            if let img = loaded.image {
                #if canImport(UIKit)
                primaryImage = Image(uiImage: img)
                #else
                primaryImage = Image(nsImage: img)
                #endif
            }
            dominantRGB = loaded.rgb
        }
    }
}

private struct TVDailyFeatureBackdropView: View {
    let blurredCover: Image?
    let deepColor: Color
    let richColor: Color
    let glowColor: Color
    let recordCenter: CGPoint
    let recordDiameter: CGFloat
    let isAnimating: Bool

    @State private var phaseAnchor = Date()

    var body: some View {
        ZStack {
            LinearGradient(
                stops: [
                    .init(color: deepColor, location: 0.08),
                    .init(color: richColor, location: 0.84),
                    .init(color: deepColor.opacity(0.95), location: 1.0)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )

            if let blurredCover {
                Color.clear
                    .background {
                        blurredCover
                            .resizable()
                            .scaledToFill()
                            .scaleEffect(1.22)
                            .blur(radius: 44)
                            .opacity(0.24)
                    }
                    .clipped()
            }

            // 左侧压暗，保障大屏白色标题与副标题极高对比度
            LinearGradient(
                stops: [
                    .init(color: deepColor.opacity(0.88), location: 0.0),
                    .init(color: deepColor.opacity(0.0), location: 0.62)
                ],
                startPoint: .leading,
                endPoint: .trailing
            )

            // 右侧以黑胶圆心散发的柔和主题光晕
            GeometryReader { geo in
                RadialGradient(
                    colors: [glowColor.opacity(0.36), .clear],
                    center: UnitPoint(
                        x: geo.size.width > 0 ? recordCenter.x / geo.size.width : 0.80,
                        y: geo.size.height > 0 ? recordCenter.y / geo.size.height : 0.50
                    ),
                    startRadius: 8,
                    endRadius: 230
                )
            }

            // 以黑胶圆心向外逐圈淡出的细腻同心涟漪圆环
            TimelineView(.animation(minimumInterval: 1.0 / 24.0, paused: !isAnimating)) { timeline in
                let gap: CGFloat = 28
                let rippleOffset: CGFloat = isAnimating
                    ? CGFloat((timeline.date.timeIntervalSince(phaseAnchor) * Double(gap / 6.0)).truncatingRemainder(dividingBy: Double(gap)))
                    : 0

                Canvas { context, size in
                    var radius = recordDiameter * 0.5 + 10 + rippleOffset
                    let maxRadius = max(size.width, size.height) * 1.15
                    while radius < maxRadius {
                        let falloff = 1.0 - (radius - recordDiameter * 0.5) / (size.height * 1.65)
                        let fadeIn = min(1.0, (radius - recordDiameter * 0.5 - 10) / gap)
                        let alpha = 0.088 * falloff * fadeIn
                        if alpha <= 0.005 { break }
                        let rect = CGRect(
                            x: recordCenter.x - radius,
                            y: recordCenter.y - radius,
                            width: radius * 2,
                            height: radius * 2
                        )
                        context.stroke(
                            Path(ellipseIn: rect),
                            with: .color(.white.opacity(alpha)),
                            lineWidth: 1.2
                        )
                        radius += gap
                    }
                }
            }
        }
        .onChange(of: isAnimating) { _, active in
            if active { phaseAnchor = Date() }
        }
    }
}

private struct TVDailyHeroArtworkStack: View {
    let coverURLs: [String?]
    let primaryImage: Image?
    let sleeveSize: CGFloat
    let recordSize: CGFloat
    let stackWidth: CGFloat
    let coverCenterOffsetX: CGFloat
    let recordOffsetX: CGFloat
    let isPlaying: Bool
    let isAnimating: Bool

    var body: some View {
        let thirdSize = sleeveSize * 0.78
        let secondSize = sleeveSize * 0.89
        let placeholderBg = LinearGradient(
            colors: [Color(white: 0.18), Color(white: 0.10)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )

        ZStack {
            // 第 3 张错落专辑封面（深层左倾）
            if coverURLs.count >= 3 {
                ZStack {
                    RoundedRectangle(cornerRadius: 16, style: .continuous).fill(placeholderBg)
                    TVArtworkView(urlString: coverURLs[2], size: thirdSize, cornerRadius: 16)
                    RoundedRectangle(cornerRadius: 16, style: .continuous).fill(.black.opacity(0.18))
                }
                .frame(width: thirdSize, height: thirdSize)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .opacity(0.88)
                .rotationEffect(.degrees(-11.0))
                .offset(x: coverCenterOffsetX - sleeveSize * 0.36, y: 4)
                .shadow(color: .black.opacity(0.45), radius: 16, y: 8)
            }

            // 第 2 张错落专辑封面（中层左倾）
            if coverURLs.count >= 2 {
                ZStack {
                    RoundedRectangle(cornerRadius: 18, style: .continuous).fill(placeholderBg)
                    TVArtworkView(urlString: coverURLs[1], size: secondSize, cornerRadius: 18)
                    RoundedRectangle(cornerRadius: 18, style: .continuous).fill(.black.opacity(0.08))
                }
                .frame(width: secondSize, height: secondSize)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .opacity(0.95)
                .rotationEffect(.degrees(-5.4))
                .offset(x: coverCenterOffsetX - sleeveSize * 0.18, y: 2)
                .shadow(color: .black.opacity(0.48), radius: 18, y: 9)
            }

            // 探出的旋转黑胶唱片
            TVDailyMiniVinylRecordView(
                size: recordSize,
                labelImage: primaryImage,
                isAnimating: isAnimating
            )
            .offset(x: coverCenterOffsetX + recordOffsetX, y: 0)
            .shadow(color: .black.opacity(0.50), radius: 18, y: 8)
            .animation(.spring(duration: 0.65, bounce: 0.25), value: recordOffsetX)

            // 第 1 张主封套（含高光折光与极细亮边）
            let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
            ZStack {
                shape.fill(placeholderBg)
                if let primaryImage {
                    primaryImage
                        .resizable()
                        .scaledToFill()
                } else {
                    TVArtworkView(urlString: coverURLs.first ?? nil, size: sleeveSize, cornerRadius: 20)
                }
                LinearGradient(
                    stops: [
                        .init(color: .white.opacity(0.20), location: 0.0),
                        .init(color: .clear, location: 0.42),
                        .init(color: .clear, location: 0.72),
                        .init(color: .black.opacity(0.18), location: 1.0)
                    ],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            }
            .frame(width: sleeveSize, height: sleeveSize)
            .clipShape(shape)
            .overlay(shape.strokeBorder(.white.opacity(0.18), lineWidth: 1.2))
            .rotationEffect(.degrees(isPlaying ? -1.5 : 0))
            .offset(x: coverCenterOffsetX, y: isPlaying ? -2 : 0)
            .shadow(color: .black.opacity(0.55), radius: 22, y: 12)
            .animation(.spring(duration: 0.55, bounce: 0.25), value: isPlaying)
        }
        .frame(width: stackWidth, height: sleeveSize + 18)
    }
}

private struct TVDailyMiniVinylRecordView: View {
    let size: CGFloat
    let labelImage: Image?
    let isAnimating: Bool

    @State private var spinStart = Date()

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !isAnimating)) { timeline in
            let angleDeg: Double = isAnimating
                ? (timeline.date.timeIntervalSince(spinStart) * 55.0).truncatingRemainder(dividingBy: 360.0)
                : 0
            let labelDiameter = size * 0.36

            ZStack {
                Circle()
                    .fill(Color(red: 0.055, green: 0.055, blue: 0.063))

                Canvas { context, canvasSize in
                    let d = min(canvasSize.width, canvasSize.height)
                    let center = CGPoint(x: d * 0.5, y: d * 0.5)
                    var rr = d * 0.21
                    var index = 0
                    while rr < d * 0.48 {
                        let alpha = index.isMultiple(of: 3) ? 0.085 : 0.038
                        let rect = CGRect(x: center.x - rr, y: center.y - rr, width: rr * 2, height: rr * 2)
                        context.stroke(Path(ellipseIn: rect), with: .color(.white.opacity(alpha)), lineWidth: 0.9)
                        rr += 3.2
                        index += 1
                    }
                }

                // 对角金属光泽高光束
                Circle()
                    .fill(
                        AngularGradient(
                            stops: [
                                .init(color: .clear, location: 0.00),
                                .init(color: .white.opacity(0.14), location: 0.10),
                                .init(color: .clear, location: 0.22),
                                .init(color: .clear, location: 0.50),
                                .init(color: .white.opacity(0.11), location: 0.60),
                                .init(color: .clear, location: 0.72),
                                .init(color: .clear, location: 1.00)
                            ],
                            center: .center
                        )
                    )

                Circle()
                    .strokeBorder(.white.opacity(0.16), lineWidth: 1.2)

                // 中心专辑封面标签
                ZStack {
                    if let labelImage {
                        labelImage
                            .resizable()
                            .scaledToFill()
                    } else {
                        Circle().fill(Color(red: 0.85, green: 0.22, blue: 0.34))
                    }
                }
                .frame(width: labelDiameter, height: labelDiameter)
                .clipShape(Circle())
                .overlay(Circle().strokeBorder(.white.opacity(0.24), lineWidth: 1.0))

                // 中心转轴孔
                Circle()
                    .fill(Color(white: 0.08))
                    .frame(width: size * 0.075, height: size * 0.075)
                    .overlay(Circle().strokeBorder(.white.opacity(0.22), lineWidth: 0.8))
            }
            .frame(width: size, height: size)
            .rotationEffect(.degrees(angleDeg))
        }
        .onChange(of: isAnimating) { _, active in
            if active { spinStart = Date() }
        }
    }
}

// MARK: - 推荐曲目合集详情页（点击每日推荐大卡「查看全部」进入）

public struct TVSectionTracksDetailView: View {
    @EnvironmentObject private var app: AppModel
    public let title: String
    public let subtitle: String?
    public let tracks: [Track]
    @Binding public var showNowPlaying: Bool
    @Binding public var navPath: NavigationPath

    public var body: some View {
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)
        ZStack {
            TVAmbientBackdropView(artworkURL: tracks.first?.album.imageUrl, intensity: 0.9)
            ScrollView {
                VStack(alignment: .leading, spacing: 40) {
                    HStack(spacing: 48) {
                        TVArtworkView(urlString: tracks.first?.album.imageUrl, size: TVDesign.detailCoverSize, cornerRadius: 28)
                            .shadow(color: .black.opacity(0.45), radius: 28, y: 14)

                        VStack(alignment: .leading, spacing: 18) {
                            Text(I18n.today())
                                .font(.system(size: 22, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.66))
                            Text(title)
                                .font(.system(size: 50, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(2)
                            Text(subtitle ?? DailyFeatureCardMath.artistSummary(for: tracks))
                                .font(.system(size: 25, weight: .medium))
                                .foregroundStyle(.white.opacity(0.75))
                                .lineLimit(2)

                            HStack(spacing: 20) {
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
                            .padding(.top, 8)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, TVDesign.horizontalInset)
                    .padding(.top, 24)
                    .tvFocusSection()

                    LazyVStack(spacing: 14) {
                        ForEach(Array(tracks.enumerated()), id: \.offset) { idx, tr in
                            TVTrackRowView(
                                track: tr,
                                index: idx,
                                showArtwork: true,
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
                    .padding(.horizontal, TVDesign.horizontalInset)
                }
                .padding(.bottom, TVDesign.bottomInset)
            }
            .tvUnclippedScroll()
        }
    }
}
