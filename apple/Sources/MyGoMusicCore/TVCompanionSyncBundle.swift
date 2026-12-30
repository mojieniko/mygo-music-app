// TVCompanionSyncBundle.swift
// iOS ↔ Apple TV 局域网原生一键直连同步协议、打包引擎、安全落盘导入器、客户端与 Bonjour 自动发现器
// 设计原则：
// 1. 零云端、零外网依赖：iPhone 与 Apple TV 处于同一局域网下，通过 TVCompanionServer 的 POST /<token>/api/sync/import 1~2 秒直传完成；
// 2. 智能合并策略：同 ID 插件源码、配置与会员账号登录态以手机端最新覆盖，自动保留 Apple TV 端独有插件与 Top Shelf 等专属配置；
// 3. 安全防护：严格校验插件 ID 与相对文件路径，彻底拦截路径穿越（../）与超大异常负载；
// 4. 双入口兼容：支持 iOS App 内置扫码、Bonjour 自动发现客厅 Apple TV，以及系统相机扫码打开伴侣网页后通过 mygo-music://tv-sync?url=... 一键拉起同步。

import Foundation
import Network
#if canImport(UIKit)
import UIKit
#endif

// MARK: - 同步选项与跨端同步负载模型

public struct TVCompanionSyncOptions: Codable, Equatable, Sendable {
    /// 同步手机端已安装的插件完整源码与清单
    public var includePlugins: Bool
    /// 同步手机端各插件的配置、授权记录与账号登录态（Cookie / Token / storage）
    public var includePluginCredentials: Bool
    /// 同步跨端通用播放与视觉偏好（当前音源、音质、无缝播放、主题强调色、律动风格等；保留 TV 专属 Top Shelf 设置）
    public var includeSettings: Bool
    /// 将手机端当前正在播放的歌曲与待播队列接力至 Apple TV
    public var includePlaybackSession: Bool

    public init(
        includePlugins: Bool = true,
        includePluginCredentials: Bool = true,
        includeSettings: Bool = true,
        includePlaybackSession: Bool = false
    ) {
        self.includePlugins = includePlugins
        self.includePluginCredentials = includePluginCredentials
        self.includeSettings = includeSettings
        self.includePlaybackSession = includePlaybackSession
    }
}

public struct TVCompanionSyncedFile: Codable, Equatable, Sendable {
    public var relativePath: String
    public var data: Data

    public init(relativePath: String, data: Data) {
        self.relativePath = relativePath
        self.data = data
    }
}

public struct TVCompanionSyncedPluginArchive: Codable, Equatable, Sendable {
    public var id: String
    public var name: String
    public var version: String?
    public var origin: PluginOrigin?
    public var files: [TVCompanionSyncedFile]

    public init(
        id: String,
        name: String,
        version: String? = nil,
        origin: PluginOrigin? = nil,
        files: [TVCompanionSyncedFile]
    ) {
        self.id = id
        self.name = name
        self.version = version
        self.origin = origin
        self.files = files
    }
}

public struct TVCompanionSyncedPluginData: Codable, Equatable, Sendable {
    public var settingsJSON: Data?
    public var grantedJSON: Data?
    public var storageJSON: Data?

    public init(
        settingsJSON: Data? = nil,
        grantedJSON: Data? = nil,
        storageJSON: Data? = nil
    ) {
        self.settingsJSON = settingsJSON
        self.grantedJSON = grantedJSON
        self.storageJSON = storageJSON
    }
}

/// 跨平台通用偏好子集（绝不覆盖 tvOS 专属的 Top Shelf 与图标预设）
public struct TVCompanionPortableSettings: Codable, Equatable, Sendable {
    public var activeSourceID: String
    public var disabledPlugins: [String]
    public var wifiQuality: AudioQuality
    public var gaplessPlayback: Bool
    public var accentPreset: AccentColorPreset
    public var stageStyle: StageStyle
    public var stageSparks: Bool
    public var hotComments: Bool
    public var language: AppLanguage
    public var githubToken: String?

    public init(
        activeSourceID: String,
        disabledPlugins: [String],
        wifiQuality: AudioQuality,
        gaplessPlayback: Bool,
        accentPreset: AccentColorPreset,
        stageStyle: StageStyle,
        stageSparks: Bool,
        hotComments: Bool,
        language: AppLanguage,
        githubToken: String? = nil
    ) {
        self.activeSourceID = activeSourceID
        self.disabledPlugins = disabledPlugins
        self.wifiQuality = wifiQuality
        self.gaplessPlayback = gaplessPlayback
        self.accentPreset = accentPreset
        self.stageStyle = stageStyle
        self.stageSparks = stageSparks
        self.hotComments = hotComments
        self.language = language
        self.githubToken = githubToken
    }
}

public struct TVCompanionSyncPayload: Codable, Equatable, Sendable {
    public var version: Int
    public var sourceDeviceName: String
    public var exportedAt: TimeInterval
    public var options: TVCompanionSyncOptions
    public var plugins: [TVCompanionSyncedPluginArchive]
    public var pluginData: [String: TVCompanionSyncedPluginData]
    public var portableSettings: TVCompanionPortableSettings?
    public var playbackSessionJSON: Data?

    public init(
        version: Int = 1,
        sourceDeviceName: String,
        exportedAt: TimeInterval = Date().timeIntervalSince1970,
        options: TVCompanionSyncOptions = TVCompanionSyncOptions(),
        plugins: [TVCompanionSyncedPluginArchive] = [],
        pluginData: [String: TVCompanionSyncedPluginData] = [:],
        portableSettings: TVCompanionPortableSettings? = nil,
        playbackSessionJSON: Data? = nil
    ) {
        self.version = version
        self.sourceDeviceName = sourceDeviceName
        self.exportedAt = exportedAt
        self.options = options
        self.plugins = plugins
        self.pluginData = pluginData
        self.portableSettings = portableSettings
        self.playbackSessionJSON = playbackSessionJSON
    }
}

/// 供 iOS 同步确认页展示的本机待同步资产摘要
public struct TVCompanionSyncPreviewItem: Identifiable, Equatable, Sendable {
    public let id: String
    public let name: String
    public let version: String
    public let accountName: String?
    public let isEnabled: Bool

    public init(id: String, name: String, version: String, accountName: String?, isEnabled: Bool) {
        self.id = id
        self.name = name
        self.version = version
        self.accountName = accountName
        self.isEnabled = isEnabled
    }
}

public struct TVCompanionSyncApplyReport: Codable, Equatable, Sendable {
    public var ok: Bool
    public var sourceDeviceName: String
    public var syncedPluginIDs: [String]
    public var syncedCredentialIDs: [String]
    public var appliedSettings: Bool
    public var switchedSourceID: String?
    public var restoredPlaybackSession: Bool

    public init(
        ok: Bool = true,
        sourceDeviceName: String = "",
        syncedPluginIDs: [String] = [],
        syncedCredentialIDs: [String] = [],
        appliedSettings: Bool = false,
        switchedSourceID: String? = nil,
        restoredPlaybackSession: Bool = false
    ) {
        self.ok = ok
        self.sourceDeviceName = sourceDeviceName
        self.syncedPluginIDs = syncedPluginIDs
        self.syncedCredentialIDs = syncedCredentialIDs
        self.appliedSettings = appliedSettings
        self.switchedSourceID = switchedSourceID
        self.restoredPlaybackSession = restoredPlaybackSession
    }
}

public struct TVCompanionRemoteStatus: Equatable, Sendable {
    public var endpointURL: String
    public var deviceName: String
    public var activeSourceName: String
    public var installedPluginNames: [String]
    public var supportsAppSync: Bool
    public var nowPlayingTitle: String?

    public init(
        endpointURL: String,
        deviceName: String,
        activeSourceName: String,
        installedPluginNames: [String],
        supportsAppSync: Bool,
        nowPlayingTitle: String? = nil
    ) {
        self.endpointURL = endpointURL
        self.deviceName = deviceName
        self.activeSourceName = activeSourceName
        self.installedPluginNames = installedPluginNames
        self.supportsAppSync = supportsAppSync
        self.nowPlayingTitle = nowPlayingTitle
    }
}

public enum TVCompanionSyncError: LocalizedError, Equatable, Sendable {
    case invalidEndpointURL
    case payloadTooLarge
    case invalidPluginArchive(String)
    case remoteRejected(String)
    case networkFailure(String)

    public var errorDescription: String? {
        switch self {
        case .invalidEndpointURL:
            return I18n.t("Invalid Apple TV companion link or QR code")
        case .payloadTooLarge:
            return I18n.t("Sync payload exceeds size limit")
        case .invalidPluginArchive(let reason):
            return reason
        case .remoteRejected(let msg):
            return msg
        case .networkFailure(let msg):
            return msg
        }
    }
}

// MARK: - 同步打包与安全落盘核心服务

public enum TVCompanionSyncService {
    /// 单次配置与插件同步包硬上限（32 MB，足够容纳数十个完整 JS/TS 插件与全部账号数据）
    public static let maxPayloadBytes = 32 * 1024 * 1024
    /// 单插件最大体积上限（8 MB）
    private static let maxSinglePluginBytes = 8 * 1024 * 1024

    /// 校验并标准化同步文件相对路径，彻底阻断目录穿越（../）与隐藏缓存污染
    public static func sanitizedRelativePath(_ raw: String) -> String? {
        let replaced = raw.replacingOccurrences(of: "\\", with: "/")
        let trimmed = replaced.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        guard !trimmed.isEmpty, !trimmed.hasPrefix("/") else { return nil }
        let parts = trimmed.split(separator: "/", omittingEmptySubsequences: false)
        guard !parts.isEmpty else { return nil }
        for part in parts {
            let s = String(part)
            if s.isEmpty || s == "." || s == ".." {
                return nil
            }
        }
        let cleaned = parts.joined(separator: "/")
        if cleaned.contains(".DS_Store") || cleaned.hasSuffix(".transpiled-cache-v2.json") {
            return nil
        }
        return cleaned
    }

    /// 解析任意来源（电视二维码原始 HTTP 地址、带后缀斜杠、或 `mygo-music://tv-sync?url=...` 深链）为标准化的伴侣基础地址 `http://host:port/token`
    public static func extractCompanionEndpoint(from rawInput: String) -> String? {
        let trimmed = rawInput.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }

        // 1. 兼容深链格式：mygo-music://tv-sync?url=http%3A%2F%2F192.168.31.200%3A8790%2Fabc12345
        if let url = URL(string: trimmed),
           let scheme = url.scheme?.lowercased(),
           (scheme == "mygo-music" || scheme == "mygo-music-dev") {
            let host = (url.host ?? "").lowercased()
            let path = url.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).lowercased()
            if host == "tv-sync" || path == "tv-sync" {
                if let comps = URLComponents(url: url, resolvingAgainstBaseURL: false),
                   let embedded = comps.queryItems?.first(where: { $0.name == "url" })?.value,
                   !embedded.isEmpty {
                    return extractCompanionEndpoint(from: embedded)
                }
            }
            return nil
        }

        // 2. 兼容直接输入/扫描的 HTTP 地址：http://192.168.31.200:8790/token[/...]
        var candidate = trimmed
        if !candidate.lowercased().hasPrefix("http://") && !candidate.lowercased().hasPrefix("https://") {
            candidate = "http://" + candidate
        }
        guard let comps = URLComponents(string: candidate),
              let scheme = comps.scheme?.lowercased(),
              (scheme == "http" || scheme == "https"),
              let host = comps.host, !host.isEmpty else {
            return nil
        }
        let pathSegments = comps.path.split(separator: "/").map(String.init)
        guard let token = pathSegments.first, !token.isEmpty else {
            return nil
        }
        let portPart = comps.port.map { ":\($0)" } ?? ""
        return "\(scheme)://\(host)\(portPart)/\(token)"
    }

    /// 构造供伴侣网页按钮一键拉起 iOS MyGo Music App 的深链
    public static func makeDeepLinkURL(forCompanionEndpoint endpoint: String) -> URL? {
        var comps = URLComponents()
        comps.scheme = "mygo-music"
        comps.host = "tv-sync"
        comps.queryItems = [URLQueryItem(name: "url", value: endpoint)]
        return comps.url
    }

    /// 生成手机端当前可同步的插件与登录状态摘要列表
    @MainActor
    public static func buildPreviewItems(from app: AppModel) -> [TVCompanionSyncPreviewItem] {
        app.pluginSources.map { plugin in
            let info = plugin.info()
            let pid = info.id
            let accName = app.accountsBySource[pid]?.name
            return TVCompanionSyncPreviewItem(
                id: pid,
                name: info.name,
                version: info.version ?? "",
                accountName: accName,
                isEnabled: app.isSourceEnabled(pid)
            )
        }
    }

    /// 在 iPhone（或源设备）打包当前插件、登录态、通用偏好与可选播放会话
    @MainActor
    public static func buildPayload(
        from app: AppModel,
        options: TVCompanionSyncOptions = TVCompanionSyncOptions(),
        deviceName: String? = nil
    ) throws -> TVCompanionSyncPayload {
        let fm = FileManager.default
        let resolvedDeviceName: String = {
            if let deviceName, !deviceName.isEmpty { return deviceName }
            #if canImport(UIKit)
            return UIDevice.current.name
            #else
            return Host.current().localizedName ?? "MyGo Device"
            #endif
        }()

        var archives: [TVCompanionSyncedPluginArchive] = []
        var totalBytes = 0

        if options.includePlugins {
            let folders = (try? fm.contentsOfDirectory(
                at: app.pluginsDir,
                includingPropertiesForKeys: [.isDirectoryKey],
                options: [.skipsHiddenFiles]
            )) ?? []

            for folder in folders.sorted(by: { $0.lastPathComponent < $1.lastPathComponent }) {
                guard (try? folder.resourceValues(forKeys: [.isDirectoryKey]).isDirectory) == true else { continue }
                let manifestURL = folder.appendingPathComponent("plugin.json")
                guard let mData = try? Data(contentsOf: manifestURL),
                      let manifest = try? JSONDecoder().decode(PluginManifest.self, from: mData),
                      manifest.id != "demo",
                      PluginInstaller.isValidPluginID(manifest.id) else {
                    continue
                }

                var files: [TVCompanionSyncedFile] = []
                var pluginBytes = 0
                if let enumerator = fm.enumerator(
                    at: folder,
                    includingPropertiesForKeys: [.isRegularFileKey, .isSymbolicLinkKey],
                    options: []
                ) {
                    for case let fileURL as URL in enumerator {
                        let vals = try? fileURL.resourceValues(forKeys: [.isRegularFileKey, .isSymbolicLinkKey])
                        guard vals?.isRegularFile == true, vals?.isSymbolicLink != true else { continue }
                        let basePath = folder.standardizedFileURL.path
                        let fullPath = fileURL.standardizedFileURL.path
                        guard fullPath.hasPrefix(basePath + "/") else { continue }
                        let rawRel = String(fullPath.dropFirst(basePath.count + 1))
                        guard let safeRel = sanitizedRelativePath(rawRel) else { continue }
                        guard let data = try? Data(contentsOf: fileURL) else { continue }
                        pluginBytes += data.count
                        guard pluginBytes <= maxSinglePluginBytes else {
                            throw TVCompanionSyncError.payloadTooLarge
                        }
                        files.append(TVCompanionSyncedFile(relativePath: safeRel, data: data))
                    }
                }
                guard !files.isEmpty else { continue }
                totalBytes += pluginBytes
                guard totalBytes <= maxPayloadBytes else {
                    throw TVCompanionSyncError.payloadTooLarge
                }
                let origin = PluginInstaller.effectiveOrigin(for: folder, manifest: manifest)
                archives.append(
                    TVCompanionSyncedPluginArchive(
                        id: manifest.id,
                        name: manifest.name ?? manifest.id,
                        version: manifest.version,
                        origin: origin,
                        files: files.sorted(by: { $0.relativePath < $1.relativePath })
                    )
                )
            }
        }

        var pluginDataMap: [String: TVCompanionSyncedPluginData] = [:]
        if options.includePluginCredentials {
            // 打包前先强制刷盘各插件内存态存储，避免丢失防抖窗口内刚写入的 Cookie/Token
            app.flushAllPluginStorage()
            let dataFolders = (try? fm.contentsOfDirectory(
                at: app.pluginDataDir,
                includingPropertiesForKeys: [.isDirectoryKey],
                options: [.skipsHiddenFiles]
            )) ?? []

            for folder in dataFolders.sorted(by: { $0.lastPathComponent < $1.lastPathComponent }) {
                guard (try? folder.resourceValues(forKeys: [.isDirectoryKey]).isDirectory) == true else { continue }
                let pid = folder.lastPathComponent
                guard pid != "demo", PluginInstaller.isValidPluginID(pid) else { continue }

                let settingsData = try? Data(contentsOf: folder.appendingPathComponent("settings.json"))
                let grantedData = try? Data(contentsOf: folder.appendingPathComponent("granted.json"))
                let storageData = try? Data(contentsOf: folder.appendingPathComponent("storage.json"))
                if settingsData != nil || grantedData != nil || storageData != nil {
                    totalBytes += (settingsData?.count ?? 0) + (grantedData?.count ?? 0) + (storageData?.count ?? 0)
                    guard totalBytes <= maxPayloadBytes else {
                        throw TVCompanionSyncError.payloadTooLarge
                    }
                    pluginDataMap[pid] = TVCompanionSyncedPluginData(
                        settingsJSON: settingsData,
                        grantedJSON: grantedData,
                        storageJSON: storageData
                    )
                }
            }
        }

        let portable: TVCompanionPortableSettings? = options.includeSettings
            ? TVCompanionPortableSettings(
                activeSourceID: app.activeSourceID,
                disabledPlugins: app.settings.disabledPlugins,
                wifiQuality: app.settings.wifiQuality,
                gaplessPlayback: app.settings.gaplessPlayback,
                accentPreset: app.settings.accentPreset,
                stageStyle: app.settings.stageStyle,
                stageSparks: app.settings.stageSparks,
                hotComments: app.settings.hotComments,
                language: app.settings.language,
                githubToken: app.settings.githubToken.isEmpty ? nil : app.settings.githubToken
            )
            : nil

        var sessionData: Data? = nil
        if options.includePlaybackSession {
            if let liveSession = app.player.exportSession() {
                sessionData = try? JSONEncoder().encode(liveSession)
            } else {
                sessionData = try? Data(contentsOf: app.baseDataDir.appendingPathComponent("session.json"))
            }
        }

        return TVCompanionSyncPayload(
            version: 1,
            sourceDeviceName: resolvedDeviceName,
            exportedAt: Date().timeIntervalSince1970,
            options: options,
            plugins: archives,
            pluginData: pluginDataMap,
            portableSettings: portable,
            playbackSessionJSON: sessionData
        )
    }

    /// 在 Apple TV 端安全校验并原子合并导入来自手机端的同步包（保留 TV 独有插件与 Top Shelf 专属设置）
    @MainActor
    public static func applyPayload(
        _ payload: TVCompanionSyncPayload,
        to app: AppModel
    ) async throws -> TVCompanionSyncApplyReport {
        let fm = FileManager.default
        try fm.createDirectory(at: app.pluginsDir, withIntermediateDirectories: true)
        try fm.createDirectory(at: app.pluginDataDir, withIntermediateDirectories: true)

        var syncedPluginIDs: [String] = []
        var syncedCredentialIDs: [String] = []

        // 1. 原子落盘插件目录（先验路径安全与 plugin.json 合法性，再通过 staging 替换）
        if payload.options.includePlugins {
            for archive in payload.plugins {
                let pid = archive.id.trimmingCharacters(in: .whitespacesAndNewlines)
                guard pid != "demo", PluginInstaller.isValidPluginID(pid) else {
                    throw TVCompanionSyncError.invalidPluginArchive("Invalid plugin id: \(pid)")
                }
                guard archive.files.contains(where: { sanitizedRelativePath($0.relativePath) == "plugin.json" }) else {
                    throw TVCompanionSyncError.invalidPluginArchive("Missing plugin.json in \(pid)")
                }

                let staging = app.pluginsDir.appendingPathComponent(".sync-\(UUID().uuidString)", isDirectory: true)
                let target = app.pluginsDir.appendingPathComponent(pid, isDirectory: true)
                let backup = app.pluginsDir.appendingPathComponent(".sync-bak-\(UUID().uuidString)", isDirectory: true)
                defer {
                    try? fm.removeItem(at: staging)
                    try? fm.removeItem(at: backup)
                }

                try fm.createDirectory(at: staging, withIntermediateDirectories: true)
                for file in archive.files {
                    guard let safeRel = sanitizedRelativePath(file.relativePath) else {
                        throw TVCompanionSyncError.invalidPluginArchive("Unsafe relative path in \(pid): \(file.relativePath)")
                    }
                    let dest = staging.appendingPathComponent(safeRel)
                    let stdStaging = staging.standardizedFileURL.path
                    let stdDest = dest.standardizedFileURL.path
                    guard stdDest.hasPrefix(stdStaging + "/") else {
                        throw TVCompanionSyncError.invalidPluginArchive("Path traversal blocked in \(pid)")
                    }
                    try fm.createDirectory(at: dest.deletingLastPathComponent(), withIntermediateDirectories: true)
                    try file.data.write(to: dest, options: .atomic)
                }

                if let origin = archive.origin,
                   !fm.fileExists(atPath: staging.appendingPathComponent(".origin.json").path),
                   let originData = try? JSONEncoder().encode(origin) {
                    try? originData.write(to: staging.appendingPathComponent(".origin.json"), options: .atomic)
                }

                if fm.fileExists(atPath: target.path) {
                    try fm.moveItem(at: target, to: backup)
                }
                do {
                    try fm.moveItem(at: staging, to: target)
                } catch {
                    if fm.fileExists(atPath: backup.path) {
                        try? fm.moveItem(at: backup, to: target)
                    }
                    throw error
                }
                syncedPluginIDs.append(pid)
            }
        }

        // 2. 落盘各插件的配置、授权与登录态（覆盖同 ID 登录凭据，自动清理旧编译缓存以便新源码即时生效）
        if payload.options.includePluginCredentials {
            for (rawPID, entry) in payload.pluginData {
                let pid = rawPID.trimmingCharacters(in: .whitespacesAndNewlines)
                guard pid != "demo", PluginInstaller.isValidPluginID(pid) else { continue }
                let dir = app.pluginDataDir.appendingPathComponent(pid, isDirectory: true)
                try fm.createDirectory(at: dir, withIntermediateDirectories: true)

                var touched = false
                if let s = entry.settingsJSON {
                    try s.write(to: dir.appendingPathComponent("settings.json"), options: .atomic)
                    touched = true
                }
                if let g = entry.grantedJSON {
                    try g.write(to: dir.appendingPathComponent("granted.json"), options: .atomic)
                    touched = true
                }
                if let st = entry.storageJSON {
                    try st.write(to: dir.appendingPathComponent("storage.json"), options: .atomic)
                    touched = true
                }
                // 清除旧转译缓存确保同步的新插件脚本与配置 100% 重新初始化
                try? fm.removeItem(at: dir.appendingPathComponent(".transpiled-cache-v2.json"))
                if touched {
                    syncedCredentialIDs.append(pid)
                }
            }
            syncedCredentialIDs.sort()
        }

        // 3. 智能合并跨端通用偏好（严格保留 tvOS 独有的 Top Shelf 样式/壁纸/内容源与应用图标）
        var appliedSettings = false
        var desiredSourceID: String? = nil
        if payload.options.includeSettings, let portable = payload.portableSettings {
            var next = app.settings
            next.wifiQuality = portable.wifiQuality
            next.quality = portable.wifiQuality
            next.gaplessPlayback = portable.gaplessPlayback
            next.accentPreset = portable.accentPreset
            next.stageStyle = portable.stageStyle
            next.stageSparks = portable.stageSparks
            next.hotComments = portable.hotComments
            next.language = portable.language
            if let token = portable.githubToken, !token.isEmpty {
                next.githubToken = token
            }
            // 仅同步来自手机端显式禁用的插件，不误禁用电视端其他已启用音源
            let syncedIDsSet = Set(syncedPluginIDs + syncedCredentialIDs)
            var mergedDisabled = Set(next.disabledPlugins).subtracting(syncedIDsSet)
            for d in portable.disabledPlugins {
                mergedDisabled.insert(d)
            }
            next.disabledPlugins = Array(mergedDisabled).sorted()
            if !portable.activeSourceID.isEmpty {
                next.source = portable.activeSourceID
                desiredSourceID = portable.activeSourceID
            }
            app.settings = next
            appliedSettings = true
        }

        // 4. 热重载插件与账号状态，并切换至手机端当前音源
        if !syncedPluginIDs.isEmpty || !syncedCredentialIDs.isEmpty {
            app.reloadPlugins()
        }

        var switchedSourceID: String? = nil
        if let desired = desiredSourceID,
           app.enabledSources.contains(where: { $0.info().id == desired }) {
            if app.activeSourceID != desired {
                app.switchSource(to: desired)
            } else {
                await app.refreshActiveSource()
            }
            switchedSourceID = desired
        } else if !syncedPluginIDs.isEmpty || !syncedCredentialIDs.isEmpty {
            await app.refreshActiveSource()
        }

        // 5. 可选接力播放会话（写入 session.json 并恢复队列至播放器）
        var restoredSession = false
        if payload.options.includePlaybackSession,
           let sessionRaw = payload.playbackSessionJSON,
           let session = try? JSONDecoder().decode(SavedPlaybackSession.self, from: sessionRaw),
           !session.queue.isEmpty {
            let sessionURL = app.baseDataDir.appendingPathComponent("session.json")
            try? sessionRaw.write(to: sessionURL, options: .atomic)
            app.player.restoreSession(session)
            restoredSession = true
        }

        app.persistTVBackupSnapshot()
        app.publishTVTopShelfSnapshot()

        return TVCompanionSyncApplyReport(
            ok: true,
            sourceDeviceName: payload.sourceDeviceName,
            syncedPluginIDs: syncedPluginIDs.sorted(),
            syncedCredentialIDs: syncedCredentialIDs,
            appliedSettings: appliedSettings,
            switchedSourceID: switchedSourceID,
            restoredPlaybackSession: restoredSession
        )
    }
}

// MARK: - iOS 局域网同步客户端（握手校验 + 一键推送）

public enum TVCompanionSyncClient {
    /// 与 Apple TV 伴侣服务握手获取电视端当前名称、音源与插件数
    public static func fetchStatus(
        endpoint: String,
        session: URLSession = .shared
    ) async throws -> TVCompanionRemoteStatus {
        guard let normalized = TVCompanionSyncService.extractCompanionEndpoint(from: endpoint),
              let url = URL(string: "\(normalized)/api/status") else {
            throw TVCompanionSyncError.invalidEndpointURL
        }
        var req = URLRequest(url: url, timeoutInterval: 8)
        req.httpMethod = "GET"
        req.cachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: req)
        } catch {
            throw TVCompanionSyncError.networkFailure(error.localizedDescription)
        }
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        let obj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard (200...299).contains(code) else {
            let msg = (obj["error"] as? String) ?? "HTTP \(code)"
            throw TVCompanionSyncError.remoteRejected(msg)
        }
        let deviceName = (obj["deviceName"] as? String) ?? "Apple TV"
        let activeSourceName = (obj["activeSourceName"] as? String) ?? ""
        let plugins = (obj["plugins"] as? [[String: Any]] ?? []).compactMap { $0["name"] as? String }
        let supportsAppSync = (obj["supportsAppSync"] as? Bool) ?? false
        let nowPlaying = (obj["nowPlaying"] as? [String: Any])?["name"] as? String
        return TVCompanionRemoteStatus(
            endpointURL: normalized,
            deviceName: deviceName,
            activeSourceName: activeSourceName,
            installedPluginNames: plugins,
            supportsAppSync: supportsAppSync,
            nowPlayingTitle: nowPlaying
        )
    }

    /// 将打包好的手机端数据直推至 Apple TV 手机伴侣服务
    public static func pushSyncPayload(
        _ payload: TVCompanionSyncPayload,
        to endpoint: String,
        session: URLSession = .shared
    ) async throws -> TVCompanionSyncApplyReport {
        guard let normalized = TVCompanionSyncService.extractCompanionEndpoint(from: endpoint),
              let url = URL(string: "\(normalized)/api/sync/import") else {
            throw TVCompanionSyncError.invalidEndpointURL
        }
        let encoded = try JSONEncoder().encode(payload)
        guard encoded.count <= TVCompanionSyncService.maxPayloadBytes else {
            throw TVCompanionSyncError.payloadTooLarge
        }

        var req = URLRequest(url: url, timeoutInterval: 25)
        req.httpMethod = "POST"
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        req.httpBody = encoded

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: req)
        } catch {
            throw TVCompanionSyncError.networkFailure(error.localizedDescription)
        }
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(code) else {
            let obj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
            let msg = (obj["error"] as? String) ?? "HTTP \(code)"
            throw TVCompanionSyncError.remoteRejected(msg)
        }
        if let report = try? JSONDecoder().decode(TVCompanionSyncApplyReport.self, from: data) {
            return report
        }
        return TVCompanionSyncApplyReport(ok: true, sourceDeviceName: payload.sourceDeviceName)
    }
}

// MARK: - 局域网 Bonjour 自动发现客厅 Apple TV（_mygomusic-tv._tcp）

public struct DiscoveredAppleTVCompanion: Identifiable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let host: String
    public let port: UInt16

    public init(id: String, name: String, host: String, port: UInt16) {
        self.id = id
        self.name = name
        self.host = host
        self.port = port
    }
}

/// 利用 Apple 原生 `Network.framework` `NWBrowser` 在局域网内零配置发现开启手机伴侣的 Apple TV
@MainActor
public final class TVCompanionBonjourBrowser: ObservableObject {
    @Published public private(set) var discoveredDevices: [DiscoveredAppleTVCompanion] = []
    @Published public private(set) var isSearching: Bool = false

    private var browser: NWBrowser?
    private var resolvingConnections: [String: NWConnection] = [:]
    private let queue = DispatchQueue(label: "MyGoMusic.TVCompanion.bonjour", qos: .userInitiated)

    public init() {}

    public func start() {
        stop()
        let descriptor = NWBrowser.Descriptor.bonjour(type: "_mygomusic-tv._tcp", domain: nil)
        let params = NWParameters()
        params.includePeerToPeer = true
        let b = NWBrowser(for: descriptor, using: params)
        browser = b
        isSearching = true

        b.stateUpdateHandler = { [weak self] state in
            Task { @MainActor [weak self] in
                guard let self else { return }
                switch state {
                case .failed, .cancelled:
                    self.isSearching = false
                case .ready:
                    self.isSearching = true
                default:
                    break
                }
            }
        }

        b.browseResultsChangedHandler = { [weak self] results, _ in
            Task { @MainActor [weak self] in
                self?.handleResults(results)
            }
        }
        b.start(queue: queue)
    }

    public func stop() {
        browser?.cancel()
        browser = nil
        for c in resolvingConnections.values {
            c.cancel()
        }
        resolvingConnections.removeAll()
        isSearching = false
    }

    private func handleResults(_ results: Set<NWBrowser.Result>) {
        var activeIDs = Set<String>()
        for res in results {
            guard case .service(let name, let type, let domain, _) = res.endpoint else { continue }
            let id = "\(name).\(type).\(domain)"
            activeIDs.insert(id)
            if discoveredDevices.contains(where: { $0.id == id }) || resolvingConnections[id] != nil {
                continue
            }
            resolveEndpoint(res.endpoint, id: id, displayName: name)
        }
        discoveredDevices.removeAll { !activeIDs.contains($0.id) }
    }

    private func resolveEndpoint(_ endpoint: NWEndpoint, id: String, displayName: String) {
        let params = NWParameters.tcp
        params.includePeerToPeer = true
        let conn = NWConnection(to: endpoint, using: params)
        resolvingConnections[id] = conn
        let timeoutWork = DispatchWorkItem { [weak self, weak conn] in
            conn?.cancel()
            Task { @MainActor [weak self] in
                self?.resolvingConnections.removeValue(forKey: id)
            }
        }
        queue.asyncAfter(deadline: .now() + 4.0, execute: timeoutWork)
        conn.stateUpdateHandler = { [weak self, weak conn] state in
            if case .failed = state {
                timeoutWork.cancel()
                conn?.cancel()
                Task { @MainActor [weak self] in
                    self?.resolvingConnections.removeValue(forKey: id)
                }
                return
            }
            guard case .ready = state, let activeConn = conn else { return }
            timeoutWork.cancel()
            let resolved: (String, UInt16)? = {
                guard let remote = activeConn.currentPath?.remoteEndpoint,
                      case .hostPort(let host, let port) = remote else {
                    return nil
                }
                let rawHost: String
                switch host {
                case .ipv4(let addr):
                    rawHost = addr.debugDescription.split(separator: "%").first.map(String.init) ?? addr.debugDescription
                case .ipv6(let addr):
                    let clean = addr.debugDescription.split(separator: "%").first.map(String.init) ?? addr.debugDescription
                    rawHost = "[\(clean)]"
                case .name(let hostname, _):
                    rawHost = hostname
                @unknown default:
                    rawHost = ""
                }
                let portNum = port.rawValue
                guard !rawHost.isEmpty, portNum > 0 else { return nil }
                return (rawHost, portNum)
            }()
            activeConn.cancel()
            Task { @MainActor [weak self] in
                guard let self else { return }
                self.resolvingConnections.removeValue(forKey: id)
                guard let (rawHost, portNum) = resolved else { return }
                let item = DiscoveredAppleTVCompanion(
                    id: id,
                    name: displayName == "MyGoMusicTV" ? "Apple TV" : displayName,
                    host: rawHost,
                    port: portNum
                )
                if let idx = self.discoveredDevices.firstIndex(where: { $0.id == id }) {
                    self.discoveredDevices[idx] = item
                } else {
                    self.discoveredDevices.append(item)
                }
            }
        }
        conn.start(queue: queue)
    }

    deinit {
        browser?.cancel()
        for c in resolvingConnections.values {
            c.cancel()
        }
    }
}
