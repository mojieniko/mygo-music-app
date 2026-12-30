// PluginInstaller.swift
// 对应原项目 internal/plugin/install.go 的插件发现、GitHub 仓库解析与安装管理

import Compression
import Foundation

/// 插件来源记录（对应 plugin.Origin / .origin.json）
public struct PluginOrigin: Codable, Hashable, Sendable {
    public var repo: String
    public var version: String

    public init(repo: String, version: String) {
        self.repo = repo
        self.version = version
    }
}

/// 可注入的网络请求传输层（生产环境走 URLSession，单元测试可注入 Mock）
public typealias PluginHTTPTransport = @Sendable (URLRequest) async throws -> (Data, URLResponse)

/// GitHub 远端 Release 或 Commit 元数据（仅通过轻量 API 获取，不预下载源码包）
public struct PluginReleaseInfo: Codable, Hashable, Sendable {
    public var repo: String
    public var version: String
    public var downloadURL: String
    public var fallbackZipballURL: String?
    public var isReleaseAssetAPI: Bool

    public init(
        repo: String,
        version: String,
        downloadURL: String,
        fallbackZipballURL: String? = nil,
        isReleaseAssetAPI: Bool = false
    ) {
        self.repo = repo
        self.version = version
        self.downloadURL = downloadURL
        self.fallbackZipballURL = fallbackZipballURL
        self.isReleaseAssetAPI = isReleaseAssetAPI
    }
}

/// GitHub `topic:mygo-music-plugin` 社区插件目录条目
public struct CommunityPluginEntry: Identifiable, Hashable, Sendable {
    public var id: String { repo }
    public var repo: String
    public var shortName: String
    public var owner: String
    public var description: String
    public var stars: Int
    public var htmlURL: String

    public init(
        repo: String,
        shortName: String,
        owner: String,
        description: String,
        stars: Int,
        htmlURL: String
    ) {
        self.repo = repo
        self.shortName = shortName
        self.owner = owner
        self.description = description
        self.stars = stars
        self.htmlURL = htmlURL
    }
}

/// 待确认安装的插件包（对应 plugin.Pending）
public struct PendingPlugin: Identifiable, Sendable {
    public var id: String { manifest.id }
    public var repo: String?
    public var version: String?
    public var sourcePath: URL
    public var manifest: PluginManifest
    /// 试编译阶段产出的转译模块，供 install 直接写入缓存以消除重复编译
    var precompiled: PluginModuleTranspiler.TranspiledModule? = nil

    public init(repo: String? = nil, version: String? = nil, sourcePath: URL, manifest: PluginManifest) {
        self.repo = repo
        self.version = version
        self.sourcePath = sourcePath
        self.manifest = manifest
    }
}

/// 插件更新检测结果
public struct PluginUpdateInfo: Sendable {
    public var pluginID: String
    public var repo: String
    public var currentVersion: String
    public var latestVersion: String
    public var hasUpdate: Bool
    public var pending: PendingPlugin?
    public var release: PluginReleaseInfo?

    public init(
        pluginID: String,
        repo: String,
        currentVersion: String,
        latestVersion: String,
        hasUpdate: Bool,
        pending: PendingPlugin? = nil,
        release: PluginReleaseInfo? = nil
    ) {
        self.pluginID = pluginID
        self.repo = repo
        self.currentVersion = currentVersion
        self.latestVersion = latestVersion
        self.hasUpdate = hasUpdate
        self.pending = pending
        self.release = release
    }
}

/// 已安装但加载失败的插件诊断信息
public struct PluginLoadFailure: Identifiable, Sendable {
    public var id: String { folderName }
    public var folderName: String
    public var path: URL
    public var reason: String
}

/// 插件安装与发现管理器（1:1 移植自 internal/plugin/install.go）
public enum PluginInstaller {
    private static let repoRegex = try! NSRegularExpression(pattern: #"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$"#)
    private static let pluginIdRegex = try! NSRegularExpression(pattern: #"^[A-Za-z0-9][A-Za-z0-9_.-]*$"#)

    public static func isValidPluginID(_ id: String) -> Bool {
        let range = NSRange(id.startIndex..., in: id)
        return !id.isEmpty && pluginIdRegex.firstMatch(in: id, range: range)?.range == range
    }

    /// 解析 GitHub 仓库地址，支持 owner/repo、https://github.com/owner/repo/tree/main、git@github.com:owner/repo.git（对应 plugin.ParseRepo）
    public static func parseRepo(_ input: String) throws -> String {
        var s = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if let rest = cutPrefixCaseInsensitive(s, prefix: "git@github.com:") {
            s = rest
        } else {
            if let rest = cutPrefixCaseInsensitive(s, prefix: "https://") {
                s = rest
            } else if let rest = cutPrefixCaseInsensitive(s, prefix: "http://") {
                s = rest
            }
            if let rest = cutPrefixCaseInsensitive(s, prefix: "www.") {
                s = rest
            }
            if var rest = cutPrefixCaseInsensitive(s, prefix: "github.com/") {
                if let hashIdx = rest.firstIndex(of: "#") {
                    rest = String(rest[..<hashIdx])
                }
                if let queryIdx = rest.firstIndex(of: "?") {
                    rest = String(rest[..<queryIdx])
                }
                let parts = rest.split(separator: "/", maxSplits: 2, omittingEmptySubsequences: false)
                if parts.count >= 2 {
                    rest = "\(parts[0])/\(parts[1])"
                }
                s = rest
            }
        }
        while s.hasSuffix("/") {
            s.removeLast()
        }
        if s.hasSuffix(".git") {
            s = String(s.dropLast(4))
        }
        let ns = s as NSString
        let matches = repoRegex.matches(in: s, range: NSRange(location: 0, length: ns.length))
        if matches.isEmpty || s.contains("..") {
            throw SourceError.message("not a GitHub repository: \(input.trimmingCharacters(in: .whitespacesAndNewlines))")
        }
        return s
    }

    private static func cutPrefixCaseInsensitive(_ s: String, prefix: String) -> String? {
        guard s.count >= prefix.count else { return nil }
        let idx = s.index(s.startIndex, offsetBy: prefix.count)
        if s[..<idx].lowercased() == prefix.lowercased() {
            return String(s[idx...])
        }
        return nil
    }

    /// 根据平台选择 GitHub Release 资产（对应 pickAsset）
    public static func pickAsset(names: [String], goos: String = "darwin", goarch: String = "arm64") -> Int {
        let platforms = ["darwin", "linux", "windows"]
        var general = -1
        for (i, name) in names.enumerated() {
            let n = name.lowercased()
            guard n.hasSuffix(".zip") else { continue }
            if n.contains(goos) && n.contains(goarch) {
                return i
            }
            let isOtherPlatform = platforms.contains { n.contains($0) }
            if !isOtherPlatform && general < 0 {
                general = i
            }
        }
        return general
    }

    /// 规范化版本标签（去除空白与前导 v/V）
    public static func normalizeVersionTag(_ raw: String) -> String {
        var v = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        while v.hasPrefix("v") || v.hasPrefix("V") {
            v.removeFirst()
        }
        return v
    }

    /// 判断字符串是否为 Git 提交哈希短串（避免展示时误加 v 前缀）
    public static func isHexCommitSHA(_ version: String) -> Bool {
        let s = version.trimmingCharacters(in: .whitespacesAndNewlines)
        guard s.count >= 7, !s.contains(".") else { return false }
        return s.unicodeScalars.allSatisfy {
            (0x30...0x39).contains($0.value) || (0x61...0x66).contains($0.value) || (0x41...0x46).contains($0.value)
        }
    }

    /// 格式化面向用户的版本展示文本（语义化版本显示 vX.Y.Z，提交哈希保留短串）
    public static func displayVersion(_ version: String) -> String {
        let trimmed = version.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        if isHexCommitSHA(trimmed) {
            return String(trimmed.prefix(8))
        }
        let norm = normalizeVersionTag(trimmed)
        return norm.isEmpty ? "" : "v\(norm)"
    }

    /// 比较两个语义化版本号，判断 candidate 是否比 current 更新（对应 plugin.IsNewer）
    public static func isNewerVersion(_ candidate: String, than current: String) -> Bool {
        guard let a = parseVersionNumbers(candidate),
              let b = parseVersionNumbers(current) else {
            return candidate != current && !candidate.isEmpty
        }
        for i in 0..<max(a.count, b.count) {
            let av = i < a.count ? a[i] : 0
            let bv = i < b.count ? b[i] : 0
            if av != bv {
                return av > bv
            }
        }
        return false
    }

    /// 统一判断 candidate 是否应视为相对 current 的新版本（兼容 semver、commit SHA 与旧 8 位 SHA）
    public static func hasNewerUpdate(candidate: String, current: String) -> Bool {
        let cand = normalizeVersionTag(candidate)
        let cur = normalizeVersionTag(current)
        guard !cand.isEmpty else { return false }
        guard !cur.isEmpty else { return true }
        if parseVersionNumbers(cand) != nil && parseVersionNumbers(cur) != nil {
            return isNewerVersion(cand, than: cur)
        }
        if isHexCommitSHA(cand) && isHexCommitSHA(cur) {
            let n = min(cand.count, cur.count)
            return cand.prefix(n).lowercased() != cur.prefix(n).lowercased()
        }
        return cand != cur
    }

    /// 从任意配置字段（如 manifest.repository / homepage）严格提取 GitHub owner/repo（避免把非 GitHub 官网误认作仓库）
    public static func parseOptionalGitHubRepo(_ raw: String?) -> String? {
        guard let trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !trimmed.isEmpty else {
            return nil
        }
        let lower = trimmed.lowercased()
        let isExplicitGitHub = lower.contains("github.com/") || lower.hasPrefix("git@github.com:")
        let looksLikeOtherURL = lower.contains("://") && !isExplicitGitHub
        if looksLikeOtherURL {
            return nil
        }
        return try? parseRepo(trimmed)
    }

    /// 校验插件更新后是否请求了新的敏感权限（对应原项目 Pending.AsksForMore）
    public static func expandedPermissions(from old: PluginPermissions?, to new: PluginPermissions?) -> PluginPermissions? {
        let addedHosts = (new?.network ?? []).filter { rawHost in
            let host = rawHost.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !host.isEmpty else { return false }
            return !(old?.coversPattern(host) ?? false)
        }
        let oldProcesses = Set(
            (old?.process ?? [])
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
                .filter { !$0.isEmpty }
        )
        let addedProcesses = (new?.process ?? []).filter { rawProc in
            let proc = rawProc.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            guard !proc.isEmpty else { return false }
            return !oldProcesses.contains("*") && !oldProcesses.contains(proc)
        }
        guard !addedHosts.isEmpty || !addedProcesses.isEmpty else { return nil }
        return PluginPermissions(
            network: addedHosts.isEmpty ? nil : addedHosts,
            process: addedProcesses.isEmpty ? nil : addedProcesses
        )
    }

    public static func parseVersionNumbers(_ version: String) -> [Int]? {
        var v = version.trimmingCharacters(in: .whitespacesAndNewlines)
        if v.hasPrefix("v") || v.hasPrefix("V") {
            v.removeFirst()
        }
        if let dashIdx = v.firstIndex(of: "-") {
            v = String(v[..<dashIdx])
        }
        let parts = v.split(separator: ".")
        guard (2...4).contains(parts.count) else { return nil }
        var nums: [Int] = []
        for p in parts {
            guard let n = Int(p), n >= 0 else { return nil }
            nums.append(n)
        }
        return nums
    }

    /// 扫描插件目录并加载所有有效插件（对应 plugin.Discover）
    public static func discover(pluginsDir: URL, dataRootDir: URL) -> [JSPluginSource] {
        discoverDetailed(pluginsDir: pluginsDir, dataRootDir: dataRootDir).plugins
    }

    /// 扫描插件目录并返回成功列表与失败诊断，便于在设置中提示最低版本不兼容等错误
    public static func discoverDetailed(
        pluginsDir: URL,
        dataRootDir: URL
    ) -> (plugins: [JSPluginSource], failures: [PluginLoadFailure]) {
        try? FileManager.default.createDirectory(at: pluginsDir, withIntermediateDirectories: true)
        try? FileManager.default.createDirectory(at: dataRootDir, withIntermediateDirectories: true)

        guard let entries = try? FileManager.default.contentsOfDirectory(
            at: pluginsDir,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: [.skipsHiddenFiles]
        ) else {
            return ([], [])
        }

        var loaded: [JSPluginSource] = []
        var failures: [PluginLoadFailure] = []
        let sortedEntries = entries.sorted { $0.lastPathComponent < $1.lastPathComponent }
        for entry in sortedEntries {
            let manifestFile = entry.appendingPathComponent("plugin.json")
            guard FileManager.default.fileExists(atPath: manifestFile.path) else { continue }
            do {
                let plugin = try JSPluginSource(pluginDir: entry, dataRootDir: dataRootDir)
                if !loaded.contains(where: { $0.manifest.id == plugin.manifest.id }) {
                    loaded.append(plugin)
                }
            } catch {
                failures.append(PluginLoadFailure(
                    folderName: entry.lastPathComponent,
                    path: entry,
                    reason: error.localizedDescription
                ))
            }
        }
        return (loaded, failures)
    }

    /// 读取插件的 GitHub 来源记录（.origin.json）
    public static func readOrigin(in pluginDir: URL) -> PluginOrigin? {
        let originURL = pluginDir.appendingPathComponent(".origin.json")
        guard let data = try? Data(contentsOf: originURL) else { return nil }
        return try? JSONDecoder().decode(PluginOrigin.self, from: data)
    }

    /// 持久化插件的 GitHub 来源记录到 `.origin.json`
    public static func saveOrigin(_ origin: PluginOrigin, in pluginDir: URL) throws {
        let originURL = pluginDir.appendingPathComponent(".origin.json")
        let data = try JSONEncoder().encode(origin)
        try data.write(to: originURL, options: .atomic)
    }

    /// 获取插件有效更新源：优先读 `.origin.json`，其次从 `plugin.json` 的 `repository` / GitHub `homepage` 推断
    public static func effectiveOrigin(for pluginDir: URL, manifest: PluginManifest? = nil) -> PluginOrigin? {
        if let stored = readOrigin(in: pluginDir) {
            return stored
        }
        let resolvedManifest: PluginManifest?
        if let manifest {
            resolvedManifest = manifest
        } else if let data = try? Data(contentsOf: pluginDir.appendingPathComponent("plugin.json")) {
            resolvedManifest = try? JSONDecoder().decode(PluginManifest.self, from: data)
        } else {
            resolvedManifest = nil
        }
        guard let m = resolvedManifest else { return nil }
        let repo = parseOptionalGitHubRepo(m.repository) ?? parseOptionalGitHubRepo(m.homepage)
        guard let repo else { return nil }
        return PluginOrigin(repo: repo, version: normalizeVersionTag(m.version ?? ""))
    }

    /// 从本地文件夹或 `.zip` 压缩包读取待安装插件
    public static func openFromLocal(_ url: URL) throws -> PendingPlugin {
        let didAccess = url.startAccessingSecurityScopedResource()
        defer {
            if didAccess { url.stopAccessingSecurityScopedResource() }
        }

        var isDir: ObjCBool = false
        guard FileManager.default.fileExists(atPath: url.path, isDirectory: &isDir) else {
            throw SourceError.message("Plugin path does not exist")
        }

        if !isDir.boolValue && url.pathExtension.lowercased() == "zip" {
            let data = try Data(contentsOf: url)
            let tmpDir = FileManager.default.temporaryDirectory.appendingPathComponent("mygo-local-zip-\(UUID().uuidString)", isDirectory: true)
            try FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)
            do {
                try extractZipData(data, into: tmpDir)
                return try openFromFolder(tmpDir)
            } catch {
                try? FileManager.default.removeItem(at: tmpDir)
                throw error
            }
        }

        guard isDir.boolValue else {
            throw SourceError.message("Select a plugin folder or .zip archive")
        }
        return try openFromFolder(url)
    }

    /// 从本地文件夹读取待安装插件（对应 plugin.Open）
    public static func openFromFolder(_ folderURL: URL) throws -> PendingPlugin {
        let root = try locatePluginRoot(in: folderURL)
        let manifestData = try Data(contentsOf: root.appendingPathComponent("plugin.json"))
        let manifest = try JSONDecoder().decode(PluginManifest.self, from: manifestData)
        // 试编译校验（含 minAppVersion 与多文件模块解析），并复用编译产物避免 install 重复转译
        let tmpData = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: tmpData) }
        let validated = try JSPluginSource(pluginDir: root, dataRootDir: tmpData)
        var pending = PendingPlugin(sourcePath: root, manifest: manifest)
        pending.precompiled = validated.compiledModule
        return pending
    }

    /// 轻量检测已安装插件是否有 GitHub 更新（每次仅 1~2 次元数据请求，不预下载源码压缩包）
    public static func checkUpdate(
        for pluginDir: URL,
        token: String? = nil,
        transport: PluginHTTPTransport? = nil
    ) async throws -> PluginUpdateInfo {
        let manifestData = try Data(contentsOf: pluginDir.appendingPathComponent("plugin.json"))
        let manifest = try JSONDecoder().decode(PluginManifest.self, from: manifestData)
        guard let origin = effectiveOrigin(for: pluginDir, manifest: manifest) else {
            throw SourceError.message(I18n.t("Not installed via GitHub"))
        }

        let release = try await latestRelease(
            repoInput: origin.repo,
            token: token,
            transport: transport,
            allowWebFallback: false
        )
        let originVer = origin.version.trimmingCharacters(in: .whitespacesAndNewlines)
        let currentVersion = originVer.isEmpty ? normalizeVersionTag(manifest.version ?? "") : originVer
        let hasUpdate = hasNewerUpdate(candidate: release.version, current: currentVersion)

        return PluginUpdateInfo(
            pluginID: manifest.id,
            repo: origin.repo,
            currentVersion: currentVersion,
            latestVersion: release.version.isEmpty ? currentVersion : release.version,
            hasUpdate: hasUpdate,
            pending: nil,
            release: release
        )
    }

    private static func makeGitHubRequest(url: URL, token: String?, accept: String? = "application/vnd.github+json") -> URLRequest {
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 30)
        req.setValue("mygo-music", forHTTPHeaderField: "User-Agent")
        if let accept {
            req.setValue(accept, forHTTPHeaderField: "Accept")
        }
        if let trimmed = token?.trimmingCharacters(in: .whitespacesAndNewlines), !trimmed.isEmpty {
            req.setValue("Bearer \(trimmed)", forHTTPHeaderField: "Authorization")
        }
        return req
    }

    private static func performRequest(
        _ request: URLRequest,
        transport: PluginHTTPTransport?
    ) async throws -> (Data, URLResponse) {
        if let transport {
            return try await transport(request)
        }
        return try await URLSession.shared.data(for: request)
    }

    private static func isRateLimitStatus(_ http: HTTPURLResponse) -> Bool {
        if http.statusCode == 429 {
            return true
        }
        return http.statusCode == 403 && http.value(forHTTPHeaderField: "X-RateLimit-Remaining") == "0"
    }

    private static func isTransientAPIError(_ error: Error) -> Bool {
        let msg = error.localizedDescription.lowercased()
        return msg.contains("rate limit")
            || msg.contains("timed out")
            || msg.contains("network")
            || msg.contains("offline")
            || msg.contains("connection")
            || msg.contains("hostname")
            || msg.contains("answered 403")
            || msg.contains("answered 429")
            || msg.contains("answered 5")
    }

    private static func checkGitHubHTTPStatus(_ http: HTTPURLResponse) throws {
        if http.statusCode == 404 {
            throw SourceError.message(I18n.t("There's no such public repository on GitHub"))
        }
        if isRateLimitStatus(http) {
            throw SourceError.message("GitHub API rate limit exceeded; configure a GitHub Token in Settings")
        }
        guard (200...299).contains(http.statusCode) else {
            throw SourceError.message("GitHub answered \(http.statusCode)")
        }
    }

    private static func isAppCompatibilityError(_ error: Error) -> Bool {
        guard let srcErr = error as? SourceError else { return false }
        let msg = srcErr.localizedDescription
        return msg.contains("MyGo Music")
    }

    /// 免 API 限流回退：通过 GitHub Releases 网页跳转与 codeload 构造下载信息
    private static func resolveReleaseWithoutAPI(
        repo: String,
        transport: PluginHTTPTransport?
    ) async -> PluginReleaseInfo? {
        guard let webURL = URL(string: "https://github.com/\(repo)/releases/latest") else {
            return nil
        }
        var req = makeGitHubRequest(url: webURL, token: nil, accept: "text/html")
        req.timeoutInterval = 20

        guard let (data, resp) = try? await performRequest(req, transport: transport),
              let http = resp as? HTTPURLResponse else {
            return nil
        }
        if http.statusCode == 404 {
            return nil
        }

        let candidates: [String] = [
            http.url?.path ?? "",
            http.value(forHTTPHeaderField: "Location") ?? ""
        ]
        var extractedTag: String? = nil
        if let tagRegex = try? NSRegularExpression(pattern: #"/releases/tag/([^/?#]+)"#) {
            for candidate in candidates where !candidate.isEmpty {
                let ns = candidate as NSString
                if let match = tagRegex.firstMatch(in: candidate, range: NSRange(location: 0, length: ns.length)),
                   match.numberOfRanges >= 2 {
                    let raw = ns.substring(with: match.range(at: 1))
                    let decoded = raw.removingPercentEncoding ?? raw
                    let trimmed = decoded.trimmingCharacters(in: .whitespacesAndNewlines)
                    if !trimmed.isEmpty {
                        extractedTag = trimmed
                        break
                    }
                }
            }
        }

        if let rawTag = extractedTag {
            let version = normalizeVersionTag(rawTag)
            let encodedTag = rawTag.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? rawTag
            let codeloadTagURL = "https://codeload.github.com/\(repo)/zip/refs/tags/\(encodedTag)"
            let html = String(data: data, encoding: .utf8) ?? ""
            var assetNames: [String] = []
            var seenAssets = Set<String>()
            let escapedRepo = NSRegularExpression.escapedPattern(for: repo)
            let escapedTag = NSRegularExpression.escapedPattern(for: rawTag)
            if let assetRegex = try? NSRegularExpression(
                pattern: "/\(escapedRepo)/releases/download/\(escapedTag)/([^\"'?#\\s>]+\\.zip)",
                options: [.caseInsensitive]
            ) {
                let ns = html as NSString
                let matches = assetRegex.matches(in: html, range: NSRange(location: 0, length: ns.length))
                for m in matches where m.numberOfRanges >= 2 {
                    let name = ns.substring(with: m.range(at: 1))
                    if seenAssets.insert(name).inserted {
                        assetNames.append(name)
                    }
                }
            }
            let assetIdx = pickAsset(names: assetNames)
            if assetIdx >= 0 && assetIdx < assetNames.count {
                let assetName = assetNames[assetIdx]
                return PluginReleaseInfo(
                    repo: repo,
                    version: version.isEmpty ? rawTag : version,
                    downloadURL: "https://github.com/\(repo)/releases/download/\(rawTag)/\(assetName)",
                    fallbackZipballURL: codeloadTagURL,
                    isReleaseAssetAPI: false
                )
            }
            return PluginReleaseInfo(
                repo: repo,
                version: version.isEmpty ? rawTag : version,
                downloadURL: codeloadTagURL,
                fallbackZipballURL: "https://codeload.github.com/\(repo)/zip/refs/heads/main",
                isReleaseAssetAPI: false
            )
        }

        if (200...299).contains(http.statusCode) {
            return PluginReleaseInfo(
                repo: repo,
                version: "main",
                downloadURL: "https://codeload.github.com/\(repo)/zip/refs/heads/main",
                fallbackZipballURL: "https://codeload.github.com/\(repo)/zip/refs/heads/master",
                isReleaseAssetAPI: false
            )
        }
        return nil
    }

    /// 获取 GitHub 仓库最新版本元数据（优先查 `/releases/latest`，404 时回退 `/commits/HEAD`，安装场景在限流/故障时自动走免 API 网页回退）
    public static func latestRelease(
        repoInput: String,
        token: String? = nil,
        transport: PluginHTTPTransport? = nil,
        allowWebFallback: Bool = true
    ) async throws -> PluginReleaseInfo {
        let repo = try parseRepo(repoInput)

        struct GHAsset: Decodable {
            let name: String
            let url: String?
            let browser_download_url: String
        }
        struct GHRelease: Decodable {
            let tag_name: String?
            let zipball_url: String?
            let assets: [GHAsset]?
        }
        struct GHCommit: Decodable {
            let sha: String
        }

        let relURL = URL(string: "https://api.github.com/repos/\(repo)/releases/latest")!
        let relData: Data
        let relHTTP: HTTPURLResponse
        do {
            let (data, resp) = try await performRequest(makeGitHubRequest(url: relURL, token: token), transport: transport)
            guard let http = resp as? HTTPURLResponse else {
                throw SourceError.message("GitHub network error")
            }
            relData = data
            relHTTP = http
        } catch {
            if allowWebFallback, let webRelease = await resolveReleaseWithoutAPI(repo: repo, transport: transport) {
                return webRelease
            }
            throw error
        }

        if relHTTP.statusCode == 200 {
            let release = try JSONDecoder().decode(GHRelease.self, from: relData)
            let assets = release.assets ?? []
            let idx = pickAsset(names: assets.map(\.name))
            let rawTag = (release.tag_name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let version = normalizeVersionTag(rawTag.isEmpty ? "latest" : rawTag)
            let defaultZipball = release.zipball_url
                ?? "https://api.github.com/repos/\(repo)/zipball/\(rawTag.isEmpty ? "HEAD" : rawTag)"

            let hasToken = !(token?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true)
            let downloadURL: String
            let isAssetAPI: Bool
            var fallbackZipball: String? = nil

            if idx >= 0 && idx < assets.count {
                let asset = assets[idx]
                // 私有库在配置 Token 时需通过 API URL + Accept: application/octet-stream 拉取资产
                if hasToken, let apiAssetURL = asset.url, !apiAssetURL.isEmpty {
                    downloadURL = apiAssetURL
                    isAssetAPI = true
                } else {
                    downloadURL = asset.browser_download_url
                    isAssetAPI = false
                }
                if defaultZipball != downloadURL {
                    fallbackZipball = defaultZipball
                }
            } else {
                downloadURL = defaultZipball
                isAssetAPI = false
            }

            return PluginReleaseInfo(
                repo: repo,
                version: version.isEmpty ? "latest" : version,
                downloadURL: downloadURL,
                fallbackZipballURL: fallbackZipball,
                isReleaseAssetAPI: isAssetAPI
            )
        }

        if relHTTP.statusCode != 404 {
            if allowWebFallback,
               (isRateLimitStatus(relHTTP) || relHTTP.statusCode >= 500),
               let webRelease = await resolveReleaseWithoutAPI(repo: repo, transport: transport) {
                return webRelease
            }
            try checkGitHubHTTPStatus(relHTTP)
        }

        // 无 Release 的仓库回退到默认分支最新提交（单次轻量 API，12 位 commit SHA 对齐桌面端）
        let commitURL = URL(string: "https://api.github.com/repos/\(repo)/commits/HEAD")!
        let commitData: Data
        let commitHTTP: HTTPURLResponse
        do {
            let (data, resp) = try await performRequest(makeGitHubRequest(url: commitURL, token: token), transport: transport)
            guard let http = resp as? HTTPURLResponse else {
                throw SourceError.message("GitHub network error")
            }
            commitData = data
            commitHTTP = http
        } catch {
            if allowWebFallback, let webRelease = await resolveReleaseWithoutAPI(repo: repo, transport: transport) {
                return webRelease
            }
            throw error
        }
        if allowWebFallback,
           (isRateLimitStatus(commitHTTP) || commitHTTP.statusCode >= 500),
           let webRelease = await resolveReleaseWithoutAPI(repo: repo, transport: transport) {
            return webRelease
        }
        try checkGitHubHTTPStatus(commitHTTP)

        let commit = try JSONDecoder().decode(GHCommit.self, from: commitData)
        let fullSHA = commit.sha.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !fullSHA.isEmpty else {
            throw SourceError.message("Empty commit SHA returned from GitHub")
        }
        return PluginReleaseInfo(
            repo: repo,
            version: String(fullSHA.prefix(12)),
            downloadURL: "https://api.github.com/repos/\(repo)/zipball/\(fullSHA)",
            fallbackZipballURL: nil,
            isReleaseAssetAPI: false
        )
    }

    /// 依据已查询到的 `PluginReleaseInfo` 下载并解压验证待安装插件，避免重复查 API
    public static func fetchFromRelease(
        _ release: PluginReleaseInfo,
        token: String? = nil,
        transport: PluginHTTPTransport? = nil
    ) async throws -> PendingPlugin {
        let tmpDir = FileManager.default.temporaryDirectory.appendingPathComponent("mygo-plugin-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)

        func resetTmpDir() throws {
            try? FileManager.default.removeItem(at: tmpDir)
            try FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)
        }

        func downloadZipAndOpen(from urlStr: String, isAssetAPI: Bool) async throws -> PendingPlugin {
            guard let zipURL = URL(string: urlStr) else {
                throw SourceError.message("Invalid plugin archive URL")
            }
            // 对非 api.github.com 域名（如 release-assets 重定向 CDN / codeload）不发送 Authorization，避免令牌外泄
            let zipToken = (zipURL.host == "api.github.com") ? token : nil
            let accept = isAssetAPI ? "application/octet-stream" : nil
            let zipReq = makeGitHubRequest(url: zipURL, token: zipToken, accept: accept)
            let (zipData, zipResp) = try await performRequest(zipReq, transport: transport)
            guard let zHttp = zipResp as? HTTPURLResponse else {
                throw SourceError.message("GitHub network error")
            }
            try checkGitHubHTTPStatus(zHttp)
            try extractZipData(zipData, into: tmpDir)
            var pending = try openFromFolder(tmpDir)
            pending.repo = release.repo
            pending.version = release.version
            return pending
        }

        // 按优先级去重构造下载候选链：主地址 -> fallbackZipball -> codeload 直连 tag -> codeload main/master
        var candidates: [(url: String, isAssetAPI: Bool)] = []
        var seenURLs = Set<String>()
        func appendCandidate(_ url: String?, isAssetAPI: Bool = false) {
            guard let trimmed = url?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !trimmed.isEmpty,
                  seenURLs.insert(trimmed).inserted else { return }
            candidates.append((trimmed, isAssetAPI))
        }

        appendCandidate(release.downloadURL, isAssetAPI: release.isReleaseAssetAPI)
        appendCandidate(release.fallbackZipballURL, isAssetAPI: false)

        let normVer = normalizeVersionTag(release.version)
        let lowerVer = normVer.lowercased()
        if !normVer.isEmpty,
           lowerVer != "latest",
           lowerVer != "main",
           lowerVer != "master",
           !isHexCommitSHA(normVer) {
            let encV = "v\(normVer)".addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? "v\(normVer)"
            let encRaw = normVer.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? normVer
            appendCandidate("https://codeload.github.com/\(release.repo)/zip/refs/tags/\(encV)")
            appendCandidate("https://codeload.github.com/\(release.repo)/zip/refs/tags/\(encRaw)")
        }
        appendCandidate("https://codeload.github.com/\(release.repo)/zip/refs/heads/main")
        appendCandidate("https://codeload.github.com/\(release.repo)/zip/refs/heads/master")

        var primaryError: Error? = nil
        for candidate in candidates {
            do {
                return try await downloadZipAndOpen(from: candidate.url, isAssetAPI: candidate.isAssetAPI)
            } catch {
                if isAppCompatibilityError(error) {
                    try? FileManager.default.removeItem(at: tmpDir)
                    throw error
                }
                if primaryError == nil {
                    primaryError = error
                }
                try resetTmpDir()
            }
        }

        // 最后回退：通过 Contents API 递归拉取（兼容不支持 zipball 的极少数场景）
        do {
            var pending = try await fetchViaContentsAPI(
                repo: release.repo,
                into: tmpDir,
                token: token,
                transport: transport
            )
            if !release.version.isEmpty {
                pending.version = release.version
            }
            return pending
        } catch {
            try? FileManager.default.removeItem(at: tmpDir)
            if let primaryError, isTransientAPIError(error) || error.localizedDescription.contains("no such public repository") {
                throw primaryError
            }
            throw error
        }
    }

    private static func fetchViaContentsAPI(
        repo: String,
        into tmpDir: URL,
        token: String?,
        transport: PluginHTTPTransport?
    ) async throws -> PendingPlugin {
        struct GHContentItem: Decodable {
            let name: String
            let path: String
            let type: String
            let download_url: String?
            let sha: String?
        }

        let skipDirectories: Set<String> = [
            ".git", ".github", ".vscode", ".idea", ".husky",
            "node_modules", "__MACOSX", "tests", "test", "__tests__", "docs", "screenshots"
        ]
        var latestSHA: String?
        var fetchedFileCount = 0
        let maxFiles = 96

        func downloadDirectory(apiURL: URL, localDir: URL, depth: Int) async throws {
            guard depth <= 4, fetchedFileCount < maxFiles else { return }
            let req = makeGitHubRequest(url: apiURL, token: token)
            let (data, resp) = try await performRequest(req, transport: transport)
            guard let http = resp as? HTTPURLResponse else {
                throw SourceError.message("GitHub network error")
            }
            try checkGitHubHTTPStatus(http)

            let items = try JSONDecoder().decode([GHContentItem].self, from: data)
            try FileManager.default.createDirectory(at: localDir, withIntermediateDirectories: true)

            for item in items {
                guard fetchedFileCount < maxFiles else { break }
                if latestSHA == nil, let sha = item.sha, !sha.isEmpty {
                    latestSHA = String(sha.prefix(8))
                }
                if item.name.hasPrefix(".") && item.name != ".origin.json" {
                    continue
                }
                if item.type == "file", let dl = item.download_url, let dlURL = URL(string: dl) {
                    fetchedFileCount += 1
                    let fileReq = makeGitHubRequest(url: dlURL, token: (dlURL.host == "api.github.com" ? token : nil), accept: nil)
                    let (fileData, fileResp) = try await performRequest(fileReq, transport: transport)
                    if let fHttp = fileResp as? HTTPURLResponse, !(200...299).contains(fHttp.statusCode) {
                        throw SourceError.message("Failed to download \(item.path): HTTP \(fHttp.statusCode)")
                    }
                    try fileData.write(to: localDir.appendingPathComponent(item.name), options: .atomic)
                } else if item.type == "dir", !skipDirectories.contains(item.name) {
                    let encodedPath = item.path
                        .split(separator: "/")
                        .map { $0.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? String($0) }
                        .joined(separator: "/")
                    if let subURL = URL(string: "https://api.github.com/repos/\(repo)/contents/\(encodedPath)") {
                        try await downloadDirectory(
                            apiURL: subURL,
                            localDir: localDir.appendingPathComponent(item.name, isDirectory: true),
                            depth: depth + 1
                        )
                    }
                }
            }
        }

        let rootURL = URL(string: "https://api.github.com/repos/\(repo)/contents")!
        try await downloadDirectory(apiURL: rootURL, localDir: tmpDir, depth: 0)
        var pending = try openFromFolder(tmpDir)
        pending.repo = repo
        pending.version = latestSHA ?? "latest"
        return pending
    }

    /// 从 GitHub 下载最新版本插件（轻量查询最新 Release/Commit 后下载 zip 解压）
    public static func fetchFromGitHub(
        repoInput: String,
        token: String? = nil,
        transport: PluginHTTPTransport? = nil
    ) async throws -> PendingPlugin {
        let release = try await latestRelease(repoInput: repoInput, token: token, transport: transport)
        return try await fetchFromRelease(release, token: token, transport: transport)
    }

    /// 从 GitHub 搜索带 `mygo-music-plugin` topic 的社区开源插件目录
    public static func fetchCommunityPlugins(
        token: String? = nil,
        transport: PluginHTTPTransport? = nil
    ) async throws -> [CommunityPluginEntry] {
        struct GHSearchOwner: Decodable {
            let login: String
        }
        struct GHSearchRepo: Decodable {
            let full_name: String
            let name: String
            let owner: GHSearchOwner
            let description: String?
            let stargazers_count: Int?
            let html_url: String
        }
        struct GHSearchResponse: Decodable {
            let items: [GHSearchRepo]
        }

        let searchURL = URL(string: "https://api.github.com/search/repositories?q=topic:mygo-music-plugin+archived:false&sort=stars&order=desc&per_page=60")!
        let (data, resp) = try await performRequest(makeGitHubRequest(url: searchURL, token: token), transport: transport)
        guard let http = resp as? HTTPURLResponse else {
            throw SourceError.message("GitHub network error")
        }
        try checkGitHubHTTPStatus(http)

        let decoded = try JSONDecoder().decode(GHSearchResponse.self, from: data)
        return decoded.items.map { item in
            CommunityPluginEntry(
                repo: item.full_name,
                shortName: item.name,
                owner: item.owner.login,
                description: item.description ?? "",
                stars: item.stargazers_count ?? 0,
                htmlURL: item.html_url
            )
        }
    }

    /// 使用 Compression 流式解压原始 Deflate 流（避免输出缓冲恰满时返回 0 导致静默失败）
    private static func decompressRawDeflate(
        bytes: [UInt8],
        startOffset: Int,
        compressedSize: Int,
        expectedUncompressedSize: Int
    ) throws -> Data {
        if compressedSize == 0 || expectedUncompressedSize == 0 {
            return Data()
        }
        return try bytes.withUnsafeBufferPointer { srcBuffer -> Data in
            guard let base = srcBuffer.baseAddress else {
                throw SourceError.message("Invalid zip buffer")
            }

            let dummyPtr = UnsafeMutablePointer<UInt8>.allocate(capacity: 1)
            defer { dummyPtr.deallocate() }
            var stream = compression_stream(
                dst_ptr: dummyPtr,
                dst_size: 0,
                src_ptr: UnsafePointer(dummyPtr),
                src_size: 0,
                state: nil
            )
            let initStatus = compression_stream_init(&stream, COMPRESSION_STREAM_DECODE, COMPRESSION_ZLIB)
            guard initStatus != COMPRESSION_STATUS_ERROR else {
                throw SourceError.message("Failed to initialize deflate stream")
            }
            defer { compression_stream_destroy(&stream) }

            stream.src_ptr = base.advanced(by: startOffset)
            stream.src_size = compressedSize

            let chunkSize = max(16384, min(expectedUncompressedSize + 1024, 131072))
            var outChunk = [UInt8](repeating: 0, count: chunkSize)
            var result = Data(capacity: max(expectedUncompressedSize, 0))

            while true {
                let status: compression_status = outChunk.withUnsafeMutableBufferPointer { dstBuffer in
                    stream.dst_ptr = dstBuffer.baseAddress!
                    stream.dst_size = dstBuffer.count
                    return compression_stream_process(&stream, Int32(COMPRESSION_STREAM_FINALIZE.rawValue))
                }
                let produced = chunkSize - stream.dst_size
                if produced > 0 {
                    result.append(contentsOf: outChunk.prefix(produced))
                }
                if status == COMPRESSION_STATUS_END {
                    return result
                }
                if status == COMPRESSION_STATUS_ERROR {
                    throw SourceError.message("Corrupted deflate stream in zip archive")
                }
                if produced == 0 && stream.src_size == 0 {
                    // 部分旧 zip 流尾处理边界：已完成全部输入
                    return result
                }
            }
        }
    }

    /// 纯 Swift + Compression 框架解压 ZIP 数据（兼容 iOS 与 macOS，支持 Stored 与流式 Deflate）
    public static func extractZipData(_ data: Data, into destination: URL) throws {
        let bytes = [UInt8](data)
        let count = bytes.count
        guard count >= 22 else {
            throw SourceError.message("Invalid zip archive")
        }

        func readUInt16(_ offset: Int) -> UInt16 {
            UInt16(bytes[offset]) | (UInt16(bytes[offset + 1]) << 8)
        }
        func readUInt32(_ offset: Int) -> UInt32 {
            UInt32(bytes[offset])
                | (UInt32(bytes[offset + 1]) << 8)
                | (UInt32(bytes[offset + 2]) << 16)
                | (UInt32(bytes[offset + 3]) << 24)
        }

        // 查找 End of Central Directory Record (0x06054b50)
        var eocdOffset = -1
        let minSearch = max(0, count - 65557)
        for i in stride(from: count - 22, through: minSearch, by: -1) {
            if bytes[i] == 0x50 && bytes[i + 1] == 0x4b && bytes[i + 2] == 0x05 && bytes[i + 3] == 0x06 {
                eocdOffset = i
                break
            }
        }
        guard eocdOffset >= 0 else {
            throw SourceError.message("EOCD not found in zip archive")
        }

        let maxEntries = 512
        let maxSingleFileBytes = 8 * 1024 * 1024
        let maxTotalBytes = 32 * 1024 * 1024
        var totalExtractedBytes = 0
        let destStd = destination.standardizedFileURL.path
        let destPrefix = destStd.hasSuffix("/") ? destStd : destStd + "/"

        let totalEntries = Int(readUInt16(eocdOffset + 10))
        guard totalEntries <= maxEntries else {
            throw SourceError.message("Zip archive contains too many entries (\(totalEntries))")
        }
        var cdOffset = Int(readUInt32(eocdOffset + 16))
        guard cdOffset >= 0 && cdOffset <= count else {
            throw SourceError.message("Invalid central directory offset in zip archive")
        }

        for _ in 0..<totalEntries {
            guard cdOffset + 46 <= count, readUInt32(cdOffset) == 0x02014b50 else {
                throw SourceError.message("Malformed central directory entry in zip archive")
            }
            let flags = readUInt16(cdOffset + 8)
            let method = readUInt16(cdOffset + 10)
            let compSize = Int(readUInt32(cdOffset + 20))
            let uncompSize = Int(readUInt32(cdOffset + 24))
            let nameLen = Int(readUInt16(cdOffset + 28))
            let extraLen = Int(readUInt16(cdOffset + 30))
            let commentLen = Int(readUInt16(cdOffset + 32))
            let localHeaderOffset = Int(readUInt32(cdOffset + 42))

            guard cdOffset + 46 + nameLen <= count else {
                throw SourceError.message("Truncated entry name in zip archive")
            }
            let nameBytes = bytes[(cdOffset + 46)..<(cdOffset + 46 + nameLen)]
            let entryName = String(decoding: nameBytes, as: UTF8.self).replacingOccurrences(of: "\\", with: "/")
            cdOffset += 46 + nameLen + extraLen + commentLen

            // 忽略 macOS 打包附加元数据并严格防止路径穿越
            if entryName.hasPrefix("__MACOSX/") || entryName == "__MACOSX" {
                continue
            }
            let cleanRel = (entryName as NSString).standardizingPath
            if cleanRel.isEmpty || cleanRel == "." || cleanRel.hasPrefix("/") || cleanRel.contains("..") {
                continue
            }

            let outURL = destination.appendingPathComponent(cleanRel).standardizedFileURL
            guard outURL.path.hasPrefix(destPrefix) else {
                continue
            }
            if entryName.hasSuffix("/") {
                try FileManager.default.createDirectory(at: outURL, withIntermediateDirectories: true)
                continue
            }

            if (flags & 0x0001) != 0 {
                throw SourceError.message("Encrypted zip archives are not supported")
            }
            if uncompSize > maxSingleFileBytes {
                throw SourceError.message("Zip entry exceeds maximum allowed size: \(entryName)")
            }

            guard localHeaderOffset + 30 <= count, readUInt32(localHeaderOffset) == 0x04034b50 else {
                throw SourceError.message("Invalid local header for \(entryName)")
            }
            let localNameLen = Int(readUInt16(localHeaderOffset + 26))
            let localExtraLen = Int(readUInt16(localHeaderOffset + 28))
            let dataStart = localHeaderOffset + 30 + localNameLen + localExtraLen
            guard dataStart >= 0, compSize >= 0, dataStart + compSize <= count else {
                throw SourceError.message("Truncated zip entry data for \(entryName)")
            }

            try FileManager.default.createDirectory(at: outURL.deletingLastPathComponent(), withIntermediateDirectories: true)

            let outData: Data
            if method == 0 {
                // Stored (无压缩)
                guard compSize <= maxSingleFileBytes else {
                    throw SourceError.message("Zip entry exceeds maximum allowed size: \(entryName)")
                }
                outData = Data(bytes[dataStart..<(dataStart + compSize)])
            } else if method == 8 {
                // Deflate (流式解压，避免边界 0 字节静默丢失)
                outData = try decompressRawDeflate(
                    bytes: bytes,
                    startOffset: dataStart,
                    compressedSize: compSize,
                    expectedUncompressedSize: uncompSize
                )
                guard outData.count <= maxSingleFileBytes else {
                    throw SourceError.message("Zip entry exceeds maximum allowed size: \(entryName)")
                }
            } else {
                throw SourceError.message("Unsupported zip compression method \(method) for \(entryName)")
            }
            totalExtractedBytes += outData.count
            guard totalExtractedBytes <= maxTotalBytes else {
                throw SourceError.message("Zip archive exceeds maximum uncompressed size")
            }
            try outData.write(to: outURL, options: .atomic)
        }
    }

    /// 确认安装插件到 pluginsDir（对应 Pending.Install）
    public static func install(_ pending: PendingPlugin, into pluginsDir: URL, dataRootDir: URL) throws -> JSPluginSource {
        guard isValidPluginID(pending.manifest.id) else {
            throw SourceError.message("Invalid plugin id")
        }
        let fm = FileManager.default
        try fm.createDirectory(at: pluginsDir, withIntermediateDirectories: true)
        let dest = pluginsDir.appendingPathComponent(pending.manifest.id, isDirectory: true)
        let staging = pluginsDir.appendingPathComponent(".install-\(UUID().uuidString)", isDirectory: true)
        let backup = pluginsDir.appendingPathComponent(".backup-\(UUID().uuidString)", isDirectory: true)
        defer { try? fm.removeItem(at: staging) }

        try fm.copyItem(at: pending.sourcePath, to: staging)
        if let repo = pending.repo {
            let origin = PluginOrigin(repo: repo, version: pending.version ?? "")
            if let originData = try? JSONEncoder().encode(origin) {
                try? originData.write(to: staging.appendingPathComponent(".origin.json"), options: .atomic)
            }
        }

        if let precompiled = pending.precompiled {
            let stagedManifestData = try Data(contentsOf: staging.appendingPathComponent("plugin.json"))
            let stagedManifest = try JSONDecoder().decode(PluginManifest.self, from: stagedManifestData)
            guard stagedManifest.id == pending.manifest.id else {
                throw SourceError.message("Plugin id does not match its manifest")
            }
            if let minVer = stagedManifest.minAppVersion, !minVer.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                guard PluginInstaller.parseVersionNumbers(minVer) != nil else {
                    throw SourceError.message("minAppVersion is invalid: \(minVer)")
                }
                if PluginInstaller.isNewerVersion(minVer, than: JSPluginSource.appVersion) {
                    let pluginName = stagedManifest.name ?? stagedManifest.id
                    throw SourceError.message(I18n.tf("%s needs MyGo Music %s or later", pluginName, minVer))
                }
            }
            let relMain = (stagedManifest.main ?? "index.js").trimmingCharacters(in: .whitespacesAndNewlines)
            guard !relMain.isEmpty, !relMain.hasPrefix("/") else {
                throw SourceError.message("main must be a relative path in the plugin folder: \(relMain)")
            }
            let stagedMain = staging.appendingPathComponent(relMain).standardizedFileURL
            let stagingPrefix = staging.standardizedFileURL.path.hasSuffix("/")
                ? staging.standardizedFileURL.path
                : staging.standardizedFileURL.path + "/"
            guard stagedMain.path.hasPrefix(stagingPrefix) else {
                throw SourceError.message("main escapes plugin directory: \(relMain)")
            }

            let hadPrevious = fm.fileExists(atPath: dest.path)
            if hadPrevious { try fm.moveItem(at: dest, to: backup) }
            do {
                try fm.moveItem(at: staging, to: dest)
                let destMain = dest.appendingPathComponent(relMain).standardizedFileURL
                let cacheURL = dataRootDir
                    .appendingPathComponent(stagedManifest.id, isDirectory: true)
                    .appendingPathComponent(".transpiled-cache-v2.json")
                PluginModuleTranspiler.writeBundleCache(
                    precompiled,
                    entryURL: destMain,
                    pluginDir: dest,
                    cacheFileURL: cacheURL
                )
                let verified = try JSPluginSource(pluginDir: dest, dataRootDir: dataRootDir)
                if hadPrevious { try? fm.removeItem(at: backup) }
                return verified
            } catch {
                try? fm.removeItem(at: dest)
                if hadPrevious { try? fm.moveItem(at: backup, to: dest) }
                throw error
            }
        }

        let stagedPlugin = try JSPluginSource(pluginDir: staging, dataRootDir: dataRootDir)
        guard stagedPlugin.manifest.id == pending.manifest.id else {
            throw SourceError.message("Plugin id does not match its manifest")
        }

        let hadPrevious = fm.fileExists(atPath: dest.path)
        if hadPrevious { try fm.moveItem(at: dest, to: backup) }
        do {
            try fm.moveItem(at: staging, to: dest)
            let verified = try JSPluginSource(pluginDir: dest, dataRootDir: dataRootDir)
            if hadPrevious { try? fm.removeItem(at: backup) }
            return verified
        } catch {
            try? fm.removeItem(at: dest)
            if hadPrevious { try? fm.moveItem(at: backup, to: dest) }
            throw error
        }
    }

    /// 查找包含 plugin.json 的根目录（忽略 __MACOSX，最多向下探查 2 层目录）
    private static func locatePluginRoot(in dir: URL, depth: Int = 0) throws -> URL {
        let direct = dir.appendingPathComponent("plugin.json")
        if FileManager.default.fileExists(atPath: direct.path) {
            return dir
        }
        if depth < 2, let children = try? FileManager.default.contentsOfDirectory(
            at: dir,
            includingPropertiesForKeys: [.isDirectoryKey],
            options: [.skipsHiddenFiles]
        ) {
            let validDirs = children.filter { url in
                guard url.lastPathComponent != "__MACOSX" else { return false }
                return (try? url.resourceValues(forKeys: [.isDirectoryKey]).isDirectory) == true
            }
            let matching = validDirs.filter {
                FileManager.default.fileExists(atPath: $0.appendingPathComponent("plugin.json").path)
            }
            if matching.count == 1 {
                return matching[0]
            }
            if validDirs.count == 1 {
                if let nested = try? locatePluginRoot(in: validDirs[0], depth: depth + 1) {
                    return nested
                }
            }
        }
        throw SourceError.message("plugin.json not found in \(dir.lastPathComponent)")
    }
}
