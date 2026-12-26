// TVTopShelfSnapshot.swift
// Apple TV 主屏幕 Top Shelf 共享快照模型、显示模式与壁纸配置、App Group 自适应探测及 Deep Link 路由编解码
// 本文件仅依赖 Foundation / TVServices，可直接同时编入 MyGoMusicCore 与 MyGoMusicTopShelf.appex，零外部动态库负担

import Foundation
#if os(tvOS) && canImport(TVServices)
import TVServices
#endif

// MARK: - Top Shelf 显示样式、推荐源与壁纸预设配置

/// Apple TV 主屏幕 Top Shelf 展示风格
public enum TVTopShelfDisplayStyle: String, Codable, CaseIterable, Identifiable, Sendable {
    /// Apple Music 经典大封面横排画廊（真实歌曲/专辑/歌单封面）
    case gallery
    /// Apple TV+ 风格全屏 16:9 电影海报轮播（含流光封面合成与一键播放按钮）
    case carousel
    /// 纯净高定无字艺术壁纸（横幅大图，零杂乱图标）
    case wallpaper

    public var id: String { rawValue }

    public var labelKey: String {
        switch self {
        case .gallery: return "Top Shelf Style Gallery"
        case .carousel: return "Top Shelf Style Carousel"
        case .wallpaper: return "Top Shelf Style Wallpaper"
        }
    }

    public var descriptionKey: String {
        switch self {
        case .gallery: return "Top Shelf Style Gallery Description"
        case .carousel: return "Top Shelf Style Carousel Description"
        case .wallpaper: return "Top Shelf Style Wallpaper Description"
        }
    }

    public var systemImage: String {
        switch self {
        case .gallery: return "square.grid.2x2.fill"
        case .carousel: return "sparkles.tv.fill"
        case .wallpaper: return "photo.artframe"
        }
    }
}

/// 账号直通推荐内容源（用于「专辑与歌曲画廊」及「电影全屏轮播」）
public enum TVTopShelfContentFeed: String, Codable, CaseIterable, Identifiable, Sendable {
    /// 智能综合：每日推荐 + 精选专辑与歌单 + 继续聆听
    case smartMix
    /// 每日推荐歌曲
    case dailyPicks
    /// 精选专辑与歌单
    case albumsAndPlaylists
    /// 我喜欢的音乐
    case likedSongs
    /// 最近播放 / 继续聆听
    case recentlyPlayed

    public var id: String { rawValue }

    public var labelKey: String {
        switch self {
        case .smartMix: return "Top Shelf Feed Smart Mix"
        case .dailyPicks: return "Daily Picks"
        case .albumsAndPlaylists: return "Top Shelf Feed Albums & Playlists"
        case .likedSongs: return "Liked Songs"
        case .recentlyPlayed: return "Recently Played"
        }
    }

    public var systemImage: String {
        switch self {
        case .smartMix: return "wand.and.stars"
        case .dailyPicks: return "calendar"
        case .albumsAndPlaylists: return "square.stack.fill"
        case .likedSongs: return "heart.fill"
        case .recentlyPlayed: return "clock.fill"
        }
    }
}

/// 内置高定无字艺术壁纸（承袭新版 Apple Music 棱镜液态玻璃与 MyGo 黑胶美学）+ 当前播放专辑实时流光壁纸
public enum TVTopShelfWallpaperPreset: String, Codable, CaseIterable, Identifiable, Sendable {
    /// Apple Music 棱镜光影（晶莹瓷白液态玻璃 + 棱镜色散光带 + 浮雕黑曜石双音符，默认）
    case prismLight
    /// Apple Music 暗夜棱镜（深邃曜石黑底 + 流动棱镜光带 + 烟熏玻璃浮雕双音符）
    case prismDark
    /// MyGo 绯红黑胶（经典绯红底色 + 精密黑胶唱盘 + 极简纯白唱臂）
    case mygoVinyl
    /// 当前播放流光壁纸（由正在播放的专辑封面实时合成超宽流光黑胶横幅）
    case nowPlayingArtwork

    public var id: String { rawValue }

    public var labelKey: String {
        switch self {
        case .prismLight: return "Top Shelf Wallpaper Prism Light"
        case .prismDark: return "Top Shelf Wallpaper Prism Dark"
        case .mygoVinyl: return "Top Shelf Wallpaper MyGo Vinyl"
        case .nowPlayingArtwork: return "Top Shelf Wallpaper Now Playing"
        }
    }

    public var subtitleKey: String {
        switch self {
        case .prismLight: return "Top Shelf Wallpaper Prism Light Subtitle"
        case .prismDark: return "Top Shelf Wallpaper Prism Dark Subtitle"
        case .mygoVinyl: return "Top Shelf Wallpaper MyGo Vinyl Subtitle"
        case .nowPlayingArtwork: return "Top Shelf Wallpaper Now Playing Subtitle"
        }
    }

    /// 扩展资源包内对应的超宽横幅基础文件名
    public var bundledWideBaseName: String {
        switch self {
        case .prismLight: return "ts_wall_prism_light_wide"
        case .prismDark, .nowPlayingArtwork: return "ts_wall_prism_dark_wide"
        case .mygoVinyl: return "ts_wall_mygo_vinyl_wide"
        }
    }

    /// 扩展资源包内对应的 16:9 电影壁纸基础文件名
    public var bundled16x9BaseName: String {
        switch self {
        case .prismLight: return "ts_wall_prism_light_16x9"
        case .prismDark, .nowPlayingArtwork: return "ts_wall_prism_dark_16x9"
        case .mygoVinyl: return "ts_wall_mygo_vinyl_16x9"
        }
    }

    /// 主 App Assets.xcassets 内的预览图名称
    public var previewAssetName: String? {
        switch self {
        case .prismLight: return "TVTopShelfPreviewPrismLight"
        case .prismDark: return "TVTopShelfPreviewPrismDark"
        case .mygoVinyl: return "TVTopShelfPreviewMyGoVinyl"
        case .nowPlayingArtwork: return nil
        }
    }
}

// MARK: - Top Shelf 共享数据模型

public enum TVTopShelfEntryKind: String, Codable, Sendable {
    case track
    case playlist
    case album
    case daily
    case resume
    case library
    case tab
}

public struct TVTopShelfEntrySnapshot: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var title: String
    public var subtitle: String?
    public var contextTitle: String?
    public var kind: TVTopShelfEntryKind
    /// 共享容器 `covers/` 下的 1:1 封面本地缓存文件名（画廊模式优先使用，规避防盗链裂图）
    public var coverFileName: String?
    /// 共享容器 `covers/` 下的 16:9 流光电影海报缓存文件名（电影全屏轮播模式使用）
    public var heroImageFileName: String?
    /// 远程封面地址兜底
    public var remoteCoverURL: String?
    /// 曲目时长（秒，电影轮播展示用）
    public var durationSeconds: Double?
    /// 0...1 播放进度条（可选，当前正在播放曲目使用）
    public var playbackProgress: Double?
    /// 聚焦按播放键时触发的 Deep Link
    public var playURL: String?
    /// 点击卡片时触发的 Deep Link
    public var displayURL: String?

    public init(
        id: String,
        title: String,
        subtitle: String? = nil,
        contextTitle: String? = nil,
        kind: TVTopShelfEntryKind,
        coverFileName: String? = nil,
        heroImageFileName: String? = nil,
        remoteCoverURL: String? = nil,
        durationSeconds: Double? = nil,
        playbackProgress: Double? = nil,
        playURL: String? = nil,
        displayURL: String? = nil
    ) {
        self.id = id
        self.title = title
        self.subtitle = subtitle
        self.contextTitle = contextTitle
        self.kind = kind
        self.coverFileName = coverFileName
        self.heroImageFileName = heroImageFileName
        self.remoteCoverURL = remoteCoverURL
        self.durationSeconds = durationSeconds
        self.playbackProgress = playbackProgress
        self.playURL = playURL
        self.displayURL = displayURL
    }
}

public struct TVTopShelfSectionSnapshot: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var title: String
    public var items: [TVTopShelfEntrySnapshot]

    public init(id: String, title: String, items: [TVTopShelfEntrySnapshot]) {
        self.id = id
        self.title = title
        self.items = items
    }
}

public struct TVTopShelfSnapshot: Codable, Equatable, Sendable {
    public var version: Int
    public var updatedAt: TimeInterval
    public var sourceID: String
    public var sourceName: String
    public var style: TVTopShelfDisplayStyle
    public var contentFeed: TVTopShelfContentFeed
    public var wallpaper: TVTopShelfWallpaperPreset
    /// 当 `wallpaper == .nowPlayingArtwork` 时，实时合成的 2320×720 超宽流光横幅文件名
    public var customWallpaperFileName: String?
    public var sections: [TVTopShelfSectionSnapshot]

    private enum CodingKeys: String, CodingKey {
        case version, updatedAt, sourceID, sourceName
        case style, contentFeed, wallpaper, customWallpaperFileName
        case sections
    }

    public init(
        version: Int = 2,
        updatedAt: TimeInterval = Date().timeIntervalSince1970,
        sourceID: String,
        sourceName: String,
        style: TVTopShelfDisplayStyle = .gallery,
        contentFeed: TVTopShelfContentFeed = .smartMix,
        wallpaper: TVTopShelfWallpaperPreset = .prismLight,
        customWallpaperFileName: String? = nil,
        sections: [TVTopShelfSectionSnapshot]
    ) {
        self.version = version
        self.updatedAt = updatedAt
        self.sourceID = sourceID
        self.sourceName = sourceName
        self.style = style
        self.contentFeed = contentFeed
        self.wallpaper = wallpaper
        self.customWallpaperFileName = customWallpaperFileName
        self.sections = sections
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = try c.decodeIfPresent(Int.self, forKey: .version) ?? 1
        updatedAt = try c.decodeIfPresent(TimeInterval.self, forKey: .updatedAt) ?? 0
        sourceID = try c.decodeIfPresent(String.self, forKey: .sourceID) ?? ""
        sourceName = try c.decodeIfPresent(String.self, forKey: .sourceName) ?? ""
        style = try c.decodeIfPresent(TVTopShelfDisplayStyle.self, forKey: .style) ?? .gallery
        contentFeed = try c.decodeIfPresent(TVTopShelfContentFeed.self, forKey: .contentFeed) ?? .smartMix
        wallpaper = try c.decodeIfPresent(TVTopShelfWallpaperPreset.self, forKey: .wallpaper) ?? .prismLight
        customWallpaperFileName = try c.decodeIfPresent(String.self, forKey: .customWallpaperFileName)
        sections = try c.decodeIfPresent([TVTopShelfSectionSnapshot].self, forKey: .sections) ?? []
    }
}

// MARK: - Top Shelf Deep Link 编解码（mygo-music://topshelf/...）

public enum TVTopShelfRoute: Equatable, Sendable {
    case playTrack(sourceID: String?, trackID: String, trackName: String?)
    case dailyMix(autoplay: Bool)
    case resumePlayback
    case openLibrary(category: String)
    case openPlaylist(sourceID: String?, playlistID: String, name: String)
    case openAlbum(sourceID: String?, albumID: String, name: String)
    case openTab(tab: String, section: String?)

    public func toURL(scheme: String = "mygo-music") -> URL? {
        var comps = URLComponents()
        comps.scheme = scheme
        comps.host = "topshelf"
        switch self {
        case .playTrack(let sourceID, let trackID, let trackName):
            comps.path = "/play"
            var q: [URLQueryItem] = [URLQueryItem(name: "track", value: trackID)]
            if let sourceID, !sourceID.isEmpty { q.append(URLQueryItem(name: "source", value: sourceID)) }
            if let trackName, !trackName.isEmpty { q.append(URLQueryItem(name: "name", value: trackName)) }
            comps.queryItems = q
        case .dailyMix(let autoplay):
            comps.path = "/daily"
            comps.queryItems = [URLQueryItem(name: "autoplay", value: autoplay ? "1" : "0")]
        case .resumePlayback:
            comps.path = "/resume"
        case .openLibrary(let category):
            comps.path = "/library"
            comps.queryItems = [URLQueryItem(name: "category", value: category)]
        case .openPlaylist(let sourceID, let playlistID, let name):
            comps.path = "/playlist"
            var q: [URLQueryItem] = [
                URLQueryItem(name: "id", value: playlistID),
                URLQueryItem(name: "name", value: name)
            ]
            if let sourceID, !sourceID.isEmpty { q.append(URLQueryItem(name: "source", value: sourceID)) }
            comps.queryItems = q
        case .openAlbum(let sourceID, let albumID, let name):
            comps.path = "/album"
            var q: [URLQueryItem] = [
                URLQueryItem(name: "id", value: albumID),
                URLQueryItem(name: "name", value: name)
            ]
            if let sourceID, !sourceID.isEmpty { q.append(URLQueryItem(name: "source", value: sourceID)) }
            comps.queryItems = q
        case .openTab(let tab, let section):
            comps.path = "/tab"
            var q: [URLQueryItem] = [URLQueryItem(name: "name", value: tab)]
            if let section, !section.isEmpty { q.append(URLQueryItem(name: "section", value: section)) }
            comps.queryItems = q
        }
        return comps.url
    }

    public static func parse(url: URL) -> TVTopShelfRoute? {
        guard let scheme = url.scheme?.lowercased(),
              scheme == "mygo-music" || scheme == "mygo-music-dev",
              url.host?.lowercased() == "topshelf",
              let comps = URLComponents(url: url, resolvingAgainstBaseURL: false) else {
            return nil
        }
        let action = comps.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
        let query: (String) -> String? = { key in
            comps.queryItems?.first(where: { $0.name == key })?.value
        }

        switch action {
        case "play":
            guard let trackID = query("track"), !trackID.isEmpty else { return nil }
            return .playTrack(sourceID: query("source"), trackID: trackID, trackName: query("name"))
        case "daily":
            let autoplay = query("autoplay") != "0"
            return .dailyMix(autoplay: autoplay)
        case "resume":
            return .resumePlayback
        case "library":
            return .openLibrary(category: query("category") ?? "liked")
        case "playlist":
            guard let id = query("id"), !id.isEmpty else { return nil }
            return .openPlaylist(sourceID: query("source"), playlistID: id, name: query("name") ?? "")
        case "album":
            guard let id = query("id"), !id.isEmpty else { return nil }
            return .openAlbum(sourceID: query("source"), albumID: id, name: query("name") ?? "")
        case "tab":
            guard let tab = query("name"), !tab.isEmpty else { return nil }
            return .openTab(tab: tab, section: query("section"))
        default:
            return nil
        }
    }
}

// MARK: - 自适应 App Group 共享快照读写器

public enum TVTopShelfSnapshotStore {
    public static let snapshotFileName = "snapshot.json"
    public static let coversSubdirName = "covers"

    /// 检查当前签名环境是否已获得可用的 App Group 跨进程共享容器
    public static func isAppGroupAvailable(
        bundle: Bundle = .main,
        fileManager: FileManager = .default
    ) -> Bool {
        sharedTopShelfDirectory(bundle: bundle, fileManager: fileManager) != nil
    }

    /// 探测当前进程可用的共享容器目录：
    /// 1. 优先匹配 Info.plist 声明的 `MyGoTVAppGroupIdentifier`；
    /// 2. 自动解析 `embedded.mobileprovision` 中被重签工具授予的 `com.apple.security.application-groups`；
    /// 3. 按当前主包 Bundle ID 尝试 `group.<主包ID>`（兼容 AltStore / SideStore / 开发者签名）；
    /// 4. 若在免费 7 天个人账号下未获 App Group 权限，则平滑返回 nil，交由扩展优雅展示高定纯净艺术大图。
    public static func sharedTopShelfDirectory(
        bundle: Bundle = .main,
        fileManager: FileManager = .default,
        overrideDirectory: URL? = nil
    ) -> URL? {
        if let overrideDirectory {
            return overrideDirectory
        }
        for candidate in candidateAppGroupIdentifiers(bundle: bundle) {
            if let container = fileManager.containerURL(forSecurityApplicationGroupIdentifier: candidate) {
                return container
                    .appendingPathComponent("Library", isDirectory: true)
                    .appendingPathComponent("Caches", isDirectory: true)
                    .appendingPathComponent("MyGoTopShelf", isDirectory: true)
            }
        }
        return nil
    }

    public static func candidateAppGroupIdentifiers(bundle: Bundle = .main) -> [String] {
        var candidates: [String] = []
        let appendUnique: (String?) -> Void = { raw in
            guard let s = raw?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !s.isEmpty,
                  !candidates.contains(s) else { return }
            candidates.append(s)
        }

        appendUnique(bundle.object(forInfoDictionaryKey: "MyGoTVAppGroupIdentifier") as? String)

        for gid in parseProvisioningAppGroups(bundle: bundle) {
            appendUnique(gid)
        }

        if let bid = bundle.bundleIdentifier, !bid.isEmpty {
            if bid.hasSuffix(".topshelf") {
                let hostID = String(bid.dropLast(".topshelf".count))
                appendUnique("group.\(hostID)")
            } else {
                appendUnique("group.\(bid)")
            }
        }

        appendUnique("group.com.egoist.mygomusic.tvos")
        return candidates
    }

    /// 从已签名的 embedded.mobileprovision 提取实际被授予的 App Group 列表
    private static func parseProvisioningAppGroups(bundle: Bundle) -> [String] {
        var provisionURLs: [URL] = []
        if let own = bundle.url(forResource: "embedded", withExtension: "mobileprovision") {
            provisionURLs.append(own)
        }
        let bundleURL = bundle.bundleURL
        if bundleURL.pathExtension == "appex" {
            let hostAppURL = bundleURL
                .deletingLastPathComponent()
                .deletingLastPathComponent()
            provisionURLs.append(hostAppURL.appendingPathComponent("embedded.mobileprovision"))
        }

        for url in provisionURLs {
            guard let data = try? Data(contentsOf: url),
                  let raw = String(data: data, encoding: .isoLatin1),
                  let startRange = raw.range(of: "<?xml"),
                  let endRange = raw.range(of: "</plist>") else {
                continue
            }
            let plistString = String(raw[startRange.lowerBound..<endRange.upperBound])
            guard let plistData = plistString.data(using: .utf8),
                  let dict = try? PropertyListSerialization.propertyList(from: plistData, format: nil) as? [String: Any],
                  let entitlements = dict["Entitlements"] as? [String: Any],
                  let groups = entitlements["com.apple.security.application-groups"] as? [String],
                  !groups.isEmpty else {
                continue
            }
            return groups
        }
        return []
    }

    @discardableResult
    public static func saveSnapshot(
        _ snapshot: TVTopShelfSnapshot,
        coverDataByFileName: [String: Data] = [:],
        bundle: Bundle = .main,
        fileManager: FileManager = .default,
        overrideDirectory: URL? = nil,
        notifySystem: Bool = true
    ) -> Bool {
        guard let dir = sharedTopShelfDirectory(
            bundle: bundle,
            fileManager: fileManager,
            overrideDirectory: overrideDirectory
        ) else {
            return false
        }

        let coversDir = dir.appendingPathComponent(coversSubdirName, isDirectory: true)
        do {
            try fileManager.createDirectory(at: coversDir, withIntermediateDirectories: true)

            for (fileName, data) in coverDataByFileName where !fileName.isEmpty && !data.isEmpty {
                let target = coversDir.appendingPathComponent(fileName)
                if !fileManager.fileExists(atPath: target.path) {
                    try? data.write(to: target, options: .atomic)
                }
            }

            // 清理未被引用的旧封面与旧流光海报文件，保持共享缓存紧凑
            var referenced = Set<String>()
            for item in snapshot.sections.flatMap(\.items) {
                if let c = item.coverFileName, !c.isEmpty { referenced.insert(c) }
                if let h = item.heroImageFileName, !h.isEmpty { referenced.insert(h) }
            }
            if let customWall = snapshot.customWallpaperFileName, !customWall.isEmpty {
                referenced.insert(customWall)
            }
            if let existing = try? fileManager.contentsOfDirectory(atPath: coversDir.path) {
                for name in existing where !referenced.contains(name) {
                    try? fileManager.removeItem(at: coversDir.appendingPathComponent(name))
                }
            }

            let encoded = try JSONEncoder().encode(snapshot)
            try encoded.write(to: dir.appendingPathComponent(snapshotFileName), options: .atomic)
        } catch {
            return false
        }

        #if os(tvOS) && canImport(TVServices)
        if notifySystem && overrideDirectory == nil {
            TVTopShelfContentProvider.topShelfContentDidChange()
        }
        #endif
        return true
    }

    public static func loadSnapshot(
        bundle: Bundle = .main,
        fileManager: FileManager = .default,
        overrideDirectory: URL? = nil
    ) -> (snapshot: TVTopShelfSnapshot, coversDir: URL)? {
        guard let dir = sharedTopShelfDirectory(
            bundle: bundle,
            fileManager: fileManager,
            overrideDirectory: overrideDirectory
        ) else {
            return nil
        }
        let fileURL = dir.appendingPathComponent(snapshotFileName)
        guard let data = try? Data(contentsOf: fileURL),
              let snapshot = try? JSONDecoder().decode(TVTopShelfSnapshot.self, from: data) else {
            return nil
        }
        return (snapshot, dir.appendingPathComponent(coversSubdirName, isDirectory: true))
    }

    private static func fnv1aHash(_ raw: String) -> UInt64 {
        var hash: UInt64 = 14695981039346656037
        for byte in raw.utf8 {
            hash ^= UInt64(byte)
            hash &*= 1099511628211
        }
        return hash
    }

    public static func coverFileName(for rawURL: String) -> String {
        String(format: "cover_%016llx.jpg", fnv1aHash(rawURL))
    }

    public static func heroFileName(for rawURL: String) -> String {
        String(format: "hero16x9_%016llx.jpg", fnv1aHash(rawURL))
    }

    public static func wallpaperFileName(for rawURL: String) -> String {
        String(format: "wallwide_%016llx.jpg", fnv1aHash(rawURL))
    }
}
