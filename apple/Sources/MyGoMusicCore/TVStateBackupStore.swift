// TVStateBackupStore.swift
// 专为 tvOS 设计的轻量持久化灾备存储：
// tvOS 主数据目录位于 Library/Caches，系统存储紧张时可能被回收；
// 本模块将关键设置、已装插件 GitHub Origin 清单与插件登录态/配置镜像至 UserDefaults（严格控在 380 KB 安全红线内），
// 在 Caches 被清理后冷启动自动无感恢复。

import Foundation

public struct TVBackupRestoreReport: Equatable, Sendable {
    public var restoredSettings: Bool
    public var restoredSession: Bool
    public var restoredPluginDataIDs: [String]
    public var missingGitHubPlugins: [PluginOrigin]

    public init(
        restoredSettings: Bool = false,
        restoredSession: Bool = false,
        restoredPluginDataIDs: [String] = [],
        missingGitHubPlugins: [PluginOrigin] = []
    ) {
        self.restoredSettings = restoredSettings
        self.restoredSession = restoredSession
        self.restoredPluginDataIDs = restoredPluginDataIDs
        self.missingGitHubPlugins = missingGitHubPlugins
    }
}

public final class TVStateBackupStore: @unchecked Sendable {
    public static let shared = TVStateBackupStore()

    /// 严格低于 tvOS UserDefaults 500 KB 硬上限的安全字节预算
    public static let maxPayloadBytes = 380 * 1024
    private static let maxSingleStorageBytes = 96 * 1024
    private static let defaultsKey = "com.egoist.mygomusic.tvos.state_backup.v1"

    private struct PluginDataEntry: Codable {
        var settingsJSON: Data?
        var grantedJSON: Data?
        var storageJSON: Data?
    }

    private struct Snapshot: Codable {
        var version: Int = 1
        var updatedAt: TimeInterval
        var settingsJSON: Data?
        var sessionJSON: Data?
        var pluginOrigins: [String: PluginOrigin]
        var pluginData: [String: PluginDataEntry]
    }

    private let defaults: UserDefaults
    private let lock = NSLock()

    public init(userDefaults: UserDefaults = .standard) {
        self.defaults = userDefaults
    }

    /// 将当前磁盘上的关键配置与插件登录态打包镜像到 UserDefaults
    @discardableResult
    public func saveSnapshot(
        baseDataDir: URL,
        pluginsDir: URL,
        pluginDataDir: URL
    ) -> Int {
        let fm = FileManager.default
        let settingsData = try? Data(contentsOf: baseDataDir.appendingPathComponent("settings.json"))
        let sessionData = try? Data(contentsOf: baseDataDir.appendingPathComponent("session.json"))

        var origins: [String: PluginOrigin] = [:]
        if let folders = try? fm.contentsOfDirectory(
            at: pluginsDir,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: [.skipsHiddenFiles]
        ) {
            for folder in folders {
                guard (try? folder.resourceValues(forKeys: [.isDirectoryKey]).isDirectory) == true else { continue }
                let manifestURL = folder.appendingPathComponent("plugin.json")
                guard let mData = try? Data(contentsOf: manifestURL),
                      let manifest = try? JSONDecoder().decode(PluginManifest.self, from: mData),
                      manifest.id != "demo" else {
                    continue
                }
                if let origin = PluginInstaller.effectiveOrigin(for: folder, manifest: manifest) {
                    origins[manifest.id] = origin
                }
            }
        }

        var pluginDataMap: [String: PluginDataEntry] = [:]
        if let dataFolders = try? fm.contentsOfDirectory(
            at: pluginDataDir,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: [.skipsHiddenFiles]
        ) {
            for folder in dataFolders {
                guard (try? folder.resourceValues(forKeys: [.isDirectoryKey]).isDirectory) == true else { continue }
                let pid = folder.lastPathComponent
                guard pid != "demo", PluginInstaller.isValidPluginID(pid) else { continue }
                let pSettings = try? Data(contentsOf: folder.appendingPathComponent("settings.json"))
                let pGranted = try? Data(contentsOf: folder.appendingPathComponent("granted.json"))
                var pStorage = try? Data(contentsOf: folder.appendingPathComponent("storage.json"))
                if let s = pStorage, s.count > Self.maxSingleStorageBytes {
                    pStorage = nil
                }
                if pSettings != nil || pGranted != nil || pStorage != nil {
                    pluginDataMap[pid] = PluginDataEntry(
                        settingsJSON: pSettings,
                        grantedJSON: pGranted,
                        storageJSON: pStorage
                    )
                }
            }
        }

        var snapshot = Snapshot(
            updatedAt: Date().timeIntervalSince1970,
            settingsJSON: settingsData,
            sessionJSON: sessionData,
            pluginOrigins: origins,
            pluginData: pluginDataMap
        )

        let encoder = JSONEncoder()
        var encoded = (try? encoder.encode(snapshot)) ?? Data()

        // 若整体超过安全上限，依次裁剪：1) sessionJSON；2) 体积最大的 storageJSON
        if encoded.count > Self.maxPayloadBytes {
            snapshot.sessionJSON = nil
            encoded = (try? encoder.encode(snapshot)) ?? Data()
        }
        while encoded.count > Self.maxPayloadBytes {
            let largest = snapshot.pluginData
                .compactMap { (id, entry) -> (String, Int)? in
                    guard let d = entry.storageJSON else { return nil }
                    return (id, d.count)
                }
                .max(by: { $0.1 < $1.1 })
            guard let dropID = largest?.0 else { break }
            snapshot.pluginData[dropID]?.storageJSON = nil
            encoded = (try? encoder.encode(snapshot)) ?? Data()
        }

        guard !encoded.isEmpty, encoded.count <= Self.maxPayloadBytes else {
            return 0
        }

        lock.lock()
        defaults.set(encoded, forKey: Self.defaultsKey)
        lock.unlock()
        return encoded.count
    }

    /// 若磁盘缺失关键文件（例如 tvOS Caches 被系统回收后），从 UserDefaults 无感恢复
    public func restoreIfNeeded(
        baseDataDir: URL,
        pluginsDir: URL,
        pluginDataDir: URL
    ) -> TVBackupRestoreReport {
        lock.lock()
        let raw = defaults.data(forKey: Self.defaultsKey)
        lock.unlock()

        guard let raw, let snapshot = try? JSONDecoder().decode(Snapshot.self, from: raw) else {
            return TVBackupRestoreReport()
        }

        let fm = FileManager.default
        try? fm.createDirectory(at: baseDataDir, withIntermediateDirectories: true)
        try? fm.createDirectory(at: pluginsDir, withIntermediateDirectories: true)
        try? fm.createDirectory(at: pluginDataDir, withIntermediateDirectories: true)

        var report = TVBackupRestoreReport()

        let settingsFile = baseDataDir.appendingPathComponent("settings.json")
        if !fm.fileExists(atPath: settingsFile.path), let data = snapshot.settingsJSON {
            if (try? data.write(to: settingsFile, options: .atomic)) != nil {
                report.restoredSettings = true
            }
        }

        let sessionFile = baseDataDir.appendingPathComponent("session.json")
        if !fm.fileExists(atPath: sessionFile.path), let data = snapshot.sessionJSON {
            if (try? data.write(to: sessionFile, options: .atomic)) != nil {
                report.restoredSession = true
            }
        }

        for (pid, entry) in snapshot.pluginData where PluginInstaller.isValidPluginID(pid) {
            let dir = pluginDataDir.appendingPathComponent(pid, isDirectory: true)
            try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
            var touched = false
            let pairs: [(String, Data?)] = [
                ("settings.json", entry.settingsJSON),
                ("granted.json", entry.grantedJSON),
                ("storage.json", entry.storageJSON)
            ]
            for (name, content) in pairs {
                guard let content else { continue }
                let dest = dir.appendingPathComponent(name)
                if !fm.fileExists(atPath: dest.path) {
                    if (try? content.write(to: dest, options: .atomic)) != nil {
                        touched = true
                    }
                }
            }
            if touched {
                report.restoredPluginDataIDs.append(pid)
            }
        }
        report.restoredPluginDataIDs.sort()

        for (pid, origin) in snapshot.pluginOrigins where PluginInstaller.isValidPluginID(pid) {
            let manifestURL = pluginsDir.appendingPathComponent(pid, isDirectory: true)
                .appendingPathComponent("plugin.json")
            if !fm.fileExists(atPath: manifestURL.path), !origin.repo.isEmpty {
                report.missingGitHubPlugins.append(origin)
            }
        }
        report.missingGitHubPlugins.sort(by: { $0.repo < $1.repo })
        return report
    }

    public func clearBackup() {
        lock.lock()
        defaults.removeObject(forKey: Self.defaultsKey)
        lock.unlock()
    }
}
