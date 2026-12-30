// TVCompanionServer.swift
// tvOS 局域网「手机伴侣管理服务」（基于 Apple 原生 Network.framework NWListener + 全异步 HTTP/1.1）：
// - 完整适配 tvOS/iOS Local Network Privacy（配合 NSBonjourServices 触发系统合法授权，杜绝真机入站阻断）
// - 前后台/休眠自动健康巡检与无感自愈（杜绝休眠后假绿灯与 socket 死循环）
// - 完整兼容 iPhone 相机/微信扫码（自动剥离 ?query 参数、代理绝对 URI、HEAD/OPTIONS 预检、大小写不敏感配对码）
// - 完整支持 Expect: 100-continue、Transfer-Encoding: chunked、大文件上传与无 RST 优雅关闭
// - 移动端深色液态玻璃伴侣网页：增量刷新不打断表单输入，支持播控遥控、切音源、装插件、改配置、接管 Cookie/OAuth 与传本地无损音乐

import Darwin
import Foundation
import Network
#if canImport(UIKit)
import UIKit
#endif

/// 手机伴侣局域网服务状态快照
public struct TVCompanionStatus: Equatable, Sendable {
    public var isRunning: Bool
    public var hostIP: String
    public var port: UInt16
    public var token: String
    public var lastError: String?

    public init(
        isRunning: Bool,
        hostIP: String,
        port: UInt16,
        token: String,
        lastError: String? = nil
    ) {
        self.isRunning = isRunning
        self.hostIP = hostIP
        self.port = port
        self.token = token
        self.lastError = lastError
    }

    public var baseURLString: String {
        guard isRunning, port > 0 else { return "" }
        return "http://\(hostIP):\(port)/\(token)"
    }
}

/// 解析后的 HTTP/1.1 请求
public struct TVCompanionHTTPRequest: Sendable {
    public let method: String
    public let rawTarget: String
    public let normalizedPath: String
    public let query: String?
    public let headers: [String: String]
    public let body: Data
}

/// 轻量级、零外部依赖的局域网 HTTP/1.1 手机伴侣服务
@MainActor
public final class TVCompanionServer: ObservableObject {
    @Published public private(set) var status = TVCompanionStatus(
        isRunning: false,
        hostIP: "127.0.0.1",
        port: 0,
        token: "",
        lastError: nil
    )
    @Published public private(set) var lastEventMessage: String = ""

    private final class RuntimeState: @unchecked Sendable {
        let lock = NSLock()
        var listener: NWListener?
        var activeConnections: [ObjectIdentifier: NWConnection] = [:]
        var isStopped: Bool = true
        var activeToken: String = ""
        var boundPort: UInt16 = 0
        var preferredPort: UInt16 = 8790
        var lastListenerReady: Bool = false
    }

    private weak var app: AppModel?
    private let runtime = RuntimeState()
    private let networkQueue = DispatchQueue(label: "MyGoMusic.TVCompanion.network", qos: .userInitiated)

    /// 允许通过单测注入自定义 GitHub HTTP 传输器
    public var pluginTransport: PluginHTTPTransport? = nil

    public init(app: AppModel) {
        self.app = app
    }

    /// 启动伴侣服务（preferredPort 为 0 时由内核分配随机端口，便于单元测试并发运行）
    @discardableResult
    public func start(preferredPort: UInt16 = 8790, customToken: String? = nil) -> Bool {
        if status.isRunning && isListenerHealthy() {
            refreshHostIPIfNeeded()
            return true
        }
        stop()

        let token: String = {
            if let custom = customToken?.trimmingCharacters(in: .whitespacesAndNewlines), !custom.isEmpty {
                return custom
            }
            return Self.makeRandomToken()
        }()

        let portsToTry: [UInt16] = preferredPort == 0
            ? [0]
            : Array(preferredPort...min(UInt16.max - 1, preferredPort + 20))

        var lastBindError: String? = nil

        for candidate in portsToTry {
            let params = NWParameters.tcp
            params.allowLocalEndpointReuse = true
            params.includePeerToPeer = true
            if let tcpOpts = params.defaultProtocolStack.transportProtocol as? NWProtocolTCP.Options {
                tcpOpts.noDelay = true
            }

            let listener: NWListener
            do {
                if candidate == 0 {
                    listener = try NWListener(using: params)
                } else if let nwPort = NWEndpoint.Port(rawValue: candidate) {
                    listener = try NWListener(using: params, on: nwPort)
                } else {
                    continue
                }
            } catch {
                lastBindError = error.localizedDescription
                continue
            }

            #if os(tvOS)
            // 在 Apple TV 真机上声明 Bonjour 服务，合规触发系统 Local Network 权限并打通局域网入站访问
            listener.service = NWListener.Service(name: "MyGoMusicTV", type: "_mygomusic-tv._tcp")
            #endif

            let readySem = DispatchSemaphore(value: 0)
            let stateBox = ListenerStartupBox()

            listener.stateUpdateHandler = { [weak self] newState in
                switch newState {
                case .ready:
                    let actualPort = listener.port?.rawValue ?? candidate
                    if stateBox.finishOnce(port: actualPort, error: nil) {
                        readySem.signal()
                    } else {
                        self?.handleRuntimeListenerReady(port: actualPort)
                    }
                case .failed(let err):
                    let msg = err.localizedDescription
                    if stateBox.finishOnce(port: 0, error: msg) {
                        readySem.signal()
                    } else {
                        self?.handleRuntimeListenerFailed(message: msg)
                    }
                case .waiting(let err):
                    let msg = err.localizedDescription
                    if stateBox.finishOnce(port: 0, error: msg) {
                        readySem.signal()
                    }
                case .cancelled:
                    if stateBox.finishOnce(port: 0, error: "Listener cancelled") {
                        readySem.signal()
                    }
                default:
                    break
                }
            }

            listener.newConnectionHandler = { [weak self] connection in
                self?.acceptConnection(connection)
            }

            listener.start(queue: networkQueue)
            _ = readySem.wait(timeout: .now() + 2.0)

            let outcome = stateBox.snapshot()
            if outcome.port > 0, outcome.error == nil {
                let hostIP = Self.detectLANIPv4Address() ?? "127.0.0.1"
                runtime.lock.lock()
                runtime.listener = listener
                runtime.isStopped = false
                runtime.activeToken = token
                runtime.boundPort = outcome.port
                runtime.preferredPort = preferredPort
                runtime.lastListenerReady = true
                runtime.lock.unlock()

                status = TVCompanionStatus(
                    isRunning: true,
                    hostIP: hostIP,
                    port: outcome.port,
                    token: token,
                    lastError: nil
                )
                return true
            } else {
                lastBindError = outcome.error ?? "端口 \(candidate) 启动超时"
                listener.stateUpdateHandler = nil
                listener.newConnectionHandler = nil
                listener.cancel()
            }
        }

        let fallbackIP = Self.detectLANIPv4Address() ?? "127.0.0.1"
        status = TVCompanionStatus(
            isRunning: false,
            hostIP: fallbackIP,
            port: 0,
            token: "",
            lastError: lastBindError ?? "无法启动局域网监听端口，请检查 Apple TV 本地网络权限"
        )
        return false
    }

    /// 供 App 回到前台或打开手机伴侣页时调用：巡检监听健康态与局域网 IP，失效自动重启自愈
    @discardableResult
    public func ensureHealthy(preferredPort: UInt16 = 8790) -> Bool {
        if status.isRunning && isListenerHealthy() {
            refreshHostIPIfNeeded()
            return true
        }
        runtime.lock.lock()
        let savedPort = runtime.preferredPort > 0 ? runtime.preferredPort : preferredPort
        let savedToken = runtime.activeToken.isEmpty ? nil : runtime.activeToken
        runtime.lock.unlock()
        return start(preferredPort: savedPort, customToken: savedToken)
    }

    /// 强制重启并生成新的安全配对码（用于网络切换或权限重新授权后一键刷新二维码）
    @discardableResult
    public func restartWithFreshToken(preferredPort: UInt16 = 8790) -> Bool {
        stop()
        return start(preferredPort: preferredPort, customToken: nil)
    }

    /// 停止伴侣服务并释放监听端口与活跃连接
    public func stop() {
        runtime.lock.lock()
        runtime.isStopped = true
        runtime.lastListenerReady = false
        let listener = runtime.listener
        runtime.listener = nil
        let conns = Array(runtime.activeConnections.values)
        runtime.activeConnections.removeAll()
        runtime.lock.unlock()

        listener?.stateUpdateHandler = nil
        listener?.newConnectionHandler = nil
        listener?.cancel()
        for c in conns {
            c.cancel()
        }

        status = TVCompanionStatus(
            isRunning: false,
            hostIP: Self.detectLANIPv4Address() ?? status.hostIP,
            port: 0,
            token: "",
            lastError: nil
        )
    }

    deinit {
        runtime.lock.lock()
        runtime.isStopped = true
        let listener = runtime.listener
        runtime.listener = nil
        let conns = Array(runtime.activeConnections.values)
        runtime.activeConnections.removeAll()
        runtime.lock.unlock()

        listener?.stateUpdateHandler = nil
        listener?.newConnectionHandler = nil
        listener?.cancel()
        for c in conns {
            c.cancel()
        }
    }

    private func isListenerHealthy() -> Bool {
        runtime.lock.lock()
        let ok = !runtime.isStopped && runtime.listener != nil && runtime.lastListenerReady && runtime.boundPort > 0
        runtime.lock.unlock()
        return ok
    }

    private func refreshHostIPIfNeeded() {
        guard status.isRunning else { return }
        if let latest = Self.detectLANIPv4Address(), !latest.isEmpty, latest != status.hostIP {
            status = TVCompanionStatus(
                isRunning: status.isRunning,
                hostIP: latest,
                port: status.port,
                token: status.token,
                lastError: status.lastError
            )
        }
    }

    private nonisolated func handleRuntimeListenerReady(port: UInt16) {
        runtime.lock.lock()
        runtime.lastListenerReady = true
        if port > 0 { runtime.boundPort = port }
        let stopped = runtime.isStopped
        runtime.lock.unlock()
        guard !stopped else { return }
        Task { @MainActor [weak self] in
            self?.refreshHostIPIfNeeded()
        }
    }

    private nonisolated func handleRuntimeListenerFailed(message: String) {
        runtime.lock.lock()
        let stopped = runtime.isStopped
        runtime.lastListenerReady = false
        runtime.lock.unlock()
        guard !stopped else { return }
        Task { @MainActor [weak self] in
            guard let self else { return }
            self.status = TVCompanionStatus(
                isRunning: false,
                hostIP: self.status.hostIP,
                port: 0,
                token: "",
                lastError: message
            )
        }
    }

    private nonisolated static func makeRandomToken() -> String {
        let chars = Array("abcdefghjkmnpqrstuvwxyz23456789")
        return String((0..<8).map { _ in chars.randomElement()! })
    }

    /// 探测本机首选局域网 IPv4 地址（排除虚拟/隧道/回环网卡，优先 en0 / en1 私有局域网段）
    public nonisolated static func detectLANIPv4Address() -> String? {
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return nil }
        defer { freeifaddrs(ifaddr) }

        var scored: [(score: Int, ip: String)] = []
        var ptr: UnsafeMutablePointer<ifaddrs>? = first

        while let current = ptr {
            let flags = Int32(current.pointee.ifa_flags)
            let isUp = (flags & (IFF_UP | IFF_RUNNING)) == (IFF_UP | IFF_RUNNING)
            let isLoopback = (flags & IFF_LOOPBACK) != 0
            if isUp && !isLoopback, let sa = current.pointee.ifa_addr, sa.pointee.sa_family == UInt8(AF_INET) {
                var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
                if getnameinfo(
                    sa,
                    socklen_t(sa.pointee.sa_len),
                    &hostname,
                    socklen_t(hostname.count),
                    nil,
                    0,
                    NI_NUMERICHOST
                ) == 0 {
                    let ip = String(cString: hostname)
                    let name = String(cString: current.pointee.ifa_name)
                    if !ip.hasPrefix("169.254.") && !ip.hasPrefix("127.")
                        && !name.hasPrefix("utun") && !name.hasPrefix("awdl")
                        && !name.hasPrefix("llw") && !name.hasPrefix("lo")
                        && !name.hasPrefix("bridge") && !name.hasPrefix("ipsec") {
                        var score = 0
                        if name == "en0" { score += 100 }
                        else if name == "en1" { score += 90 }
                        else if name.hasPrefix("en") { score += 70 }
                        if Self.isPrivateRFC1918IPv4(ip) { score += 50 }
                        scored.append((score, ip))
                    }
                }
            }
            ptr = current.pointee.ifa_next
        }

        return scored.max(by: { $0.score < $1.score })?.ip
    }

    private nonisolated static func isPrivateRFC1918IPv4(_ ip: String) -> Bool {
        if ip.hasPrefix("192.168.") || ip.hasPrefix("10.") { return true }
        if ip.hasPrefix("172.") {
            let parts = ip.split(separator: ".")
            if parts.count == 4, let second = Int(parts[1]), (16...31).contains(second) {
                return true
            }
        }
        return false
    }

    // MARK: - HTTP/1.1 规范解析工具（公开供单测覆盖：绝对 URI / 查询参数 / Chunked / Token 匹配）

    /// 将任意 HTTP 请求目标（相对路径、带 ?query、或代理转发的绝对 URI）标准化为 `(path, query)`
    public nonisolated static func parseRequestTarget(_ rawTarget: String) -> (path: String, query: String?) {
        let trimmed = rawTarget.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return ("/", nil) }

        var work = trimmed
        // 兼容 iPhone 代理（如 Loon / HTTP Proxy）发送的绝对 URI: http://192.168.31.200:8790/token?x=1
        if work.lowercased().hasPrefix("http://") || work.lowercased().hasPrefix("https://") {
            if let comps = URLComponents(string: work) {
                let p = comps.path.isEmpty ? "/" : comps.path
                return (p, comps.percentEncodedQuery)
            }
            if let schemeRange = work.range(of: "://") {
                let afterScheme = work[schemeRange.upperBound...]
                if let slash = afterScheme.firstIndex(of: "/") {
                    work = String(afterScheme[slash...])
                } else {
                    return ("/", nil)
                }
            }
        }

        let parts = work.split(separator: "?", maxSplits: 1, omittingEmptySubsequences: false)
        var path = String(parts[0])
        if !path.hasPrefix("/") {
            path = "/" + path
        }
        let query = parts.count > 1 ? String(parts[1]) : nil
        return (path, query)
    }

    /// 校验路径是否匹配当前伴侣 Token（忽略大小写、兼容尾部斜杠与查询参数），返回去除 Token 后的子路径
    public nonisolated static func matchTokenSubPath(normalizedPath: String, expectedToken: String) -> String? {
        guard !expectedToken.isEmpty else { return nil }
        let pathLower = normalizedPath.lowercased()
        let tokenLower = "/\(expectedToken.lowercased())"
        if pathLower == tokenLower {
            return "/"
        }
        if pathLower.hasPrefix(tokenLower + "/") {
            let sub = String(normalizedPath.dropFirst(tokenLower.count))
            return sub.isEmpty ? "/" : sub
        }
        return nil
    }

    /// 解析 HTTP/1.1 `Transfer-Encoding: chunked` 请求体，返回 `(decodedData, isComplete)`
    public nonisolated static func decodeChunkedBody(_ raw: Data, maxBytes: Int = 128 * 1024 * 1024) -> (data: Data, complete: Bool)? {
        let crlf = Data("\r\n".utf8)
        var out = Data()
        var cursor = raw.startIndex

        while cursor < raw.endIndex {
            guard let lineEnd = raw[cursor...].range(of: crlf) else {
                return (out, false)
            }
            guard let sizeLine = String(data: raw[cursor..<lineEnd.lowerBound], encoding: .ascii) else {
                return nil
            }
            let hexPart = sizeLine.split(separator: ";", maxSplits: 1).first?
                .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard let chunkSize = Int(hexPart, radix: 16), chunkSize >= 0 else {
                return nil
            }
            let dataStart = lineEnd.upperBound
            if chunkSize == 0 {
                // 等待终止 CRLF（或 trailer headers 后的空行）
                if dataStart + 2 <= raw.endIndex {
                    return (out, true)
                }
                return (out, false)
            }
            guard out.count + chunkSize <= maxBytes else { return nil }
            let dataEnd = dataStart + chunkSize
            guard dataEnd + 2 <= raw.endIndex else {
                return (out, false)
            }
            out.append(raw[dataStart..<dataEnd])
            cursor = dataEnd + 2
        }
        return (out, false)
    }

    // MARK: - NWConnection 异步 HTTP/1.1 连接处理（零阻塞、无 TCP RST 截断）

    private nonisolated func acceptConnection(_ connection: NWConnection) {
        let cid = ObjectIdentifier(connection)
        runtime.lock.lock()
        let stopped = runtime.isStopped
        let tooMany = runtime.activeConnections.count >= 16
        if !stopped && !tooMany {
            runtime.activeConnections[cid] = connection
        }
        runtime.lock.unlock()
        guard !stopped && !tooMany else {
            connection.cancel()
            return
        }

        let reader = HTTPConnectionSession(connection: connection, server: self, connectionID: cid)
        connection.stateUpdateHandler = { [weak self] state in
            switch state {
            case .ready:
                reader.startReading()
            case .failed, .cancelled:
                reader.cancelTimeout()
                self?.removeConnection(cid)
            default:
                break
            }
        }
        connection.start(queue: networkQueue)
    }

    fileprivate nonisolated func expectedTokenSnapshot() -> String {
        runtime.lock.lock()
        let tok = runtime.activeToken
        runtime.lock.unlock()
        return tok
    }

    fileprivate nonisolated func removeConnection(_ id: ObjectIdentifier) {
        runtime.lock.lock()
        runtime.activeConnections.removeValue(forKey: id)
        runtime.lock.unlock()
    }

    fileprivate nonisolated func processHTTPRequest(
        _ req: TVCompanionHTTPRequest,
        sendResponse: @escaping @Sendable (Int, String, Data, Bool) -> Void
    ) {
        // 1. CORS 预检请求直接放行
        if req.method == "OPTIONS" {
            sendResponse(204, "text/plain; charset=utf-8", Data(), false)
            return
        }

        // 2. 浏览器自动请求的图标静默放行，避免 403 污染控制台
        if req.method == "GET" || req.method == "HEAD" {
            let lowPath = req.normalizedPath.lowercased()
            if lowPath == "/favicon.ico" || lowPath.hasPrefix("/apple-touch-icon") {
                let svg = Self.faviconSVGData
                sendResponse(200, "image/svg+xml", svg, req.method == "HEAD")
                return
            }
        }

        runtime.lock.lock()
        let expectedToken = runtime.activeToken
        runtime.lock.unlock()

        // 3. 统一 Token 鉴权（兼容大小写、?query、代理绝对 URI）
        guard let subPath = Self.matchTokenSubPath(normalizedPath: req.normalizedPath, expectedToken: expectedToken) else {
            let accept = (req.headers["accept"] ?? "").lowercased()
            let isHTMLBrowserNavigation = (req.method == "GET" || req.method == "HEAD")
                && !req.normalizedPath.lowercased().contains("/api/")
                && (req.normalizedPath == "/" || accept.contains("text/html"))

            if isHTMLBrowserNavigation {
                let html = Self.pairingEntryHTMLPage(invalidAttempt: req.normalizedPath != "/")
                let status = req.normalizedPath == "/" ? 200 : 403
                sendResponse(status, "text/html; charset=utf-8", Data(html.utf8), req.method == "HEAD")
            } else {
                sendResponse(
                    403,
                    "application/json; charset=utf-8",
                    Data(#"{"error":"Invalid or missing companion token"}"#.utf8),
                    req.method == "HEAD"
                )
            }
            return
        }

        // 4. 伴侣控制台主页面（支持 GET 与 iOS 相机/Safari 预览 HEAD 请求）
        if (req.method == "GET" || req.method == "HEAD") && (subPath == "/" || subPath.isEmpty) {
            let html = Self.companionHTMLPage(token: expectedToken)
            Task { @MainActor [weak self] in
                self?.recordClientConnected()
            }
            sendResponse(200, "text/html; charset=utf-8", Data(html.utf8), req.method == "HEAD")
            return
        }

        // 5. 异步分发至主线程 API 路由（零 DispatchSemaphore 阻塞）
        Task { @MainActor [weak self] in
            guard let self else {
                sendResponse(500, "application/json; charset=utf-8", Data(#"{"error":"Server unavailable"}"#.utf8), req.method == "HEAD")
                return
            }
            let (code, ct, data) = await self.routeAPI(
                method: req.method,
                subPath: subPath,
                headers: req.headers,
                body: req.body
            )
            sendResponse(code, ct, data, req.method == "HEAD")
        }
    }

    private func recordClientConnected() {
        let fmt = DateFormatter()
        fmt.dateFormat = "HH:mm:ss"
        lastEventMessage = "手机伴侣已连接 · \(fmt.string(from: Date()))"
    }

    // MARK: - 主线程 API 路由分发

    private func routeAPI(
        method: String,
        subPath: String,
        headers: [String: String],
        body: Data
    ) async -> (Int, String, Data) {
        guard let app else {
            return jsonResponse(500, ["error": "AppModel released"])
        }

        switch (method, subPath) {
        case ("GET", "/api/status"):
            let pluginsPayload: [[String: Any]] = app.pluginSources.map { plugin in
                let info = plugin.info()
                let pid = info.id
                let settingsSpecs: [[String: Any]] = (info.settings ?? []).map { spec in
                    var item: [String: Any] = [
                        "key": spec.key,
                        "label": plugin.translate(spec.label),
                        "type": spec.type ?? "text",
                        "value": plugin.setting(spec.key)
                    ]
                    if let help = spec.help { item["help"] = plugin.translate(help) }
                    if let link = spec.link { item["link"] = link }
                    if let opts = spec.options {
                        item["options"] = opts.map { ["value": $0.value, "label": plugin.translate($0.label)] }
                    }
                    return item
                }
                var dict: [String: Any] = [
                    "id": pid,
                    "name": info.name,
                    "version": info.version ?? "",
                    "enabled": app.isSourceEnabled(pid),
                    "active": app.activeSourceID == pid,
                    "canSignIn": plugin.can("signIn"),
                    "canSignOut": plugin.can("signOut"),
                    "settings": settingsSpecs
                ]
                if let acc = app.accountsBySource[pid] {
                    dict["account"] = ["id": acc.id, "name": acc.name]
                }
                if let origin = app.pluginOrigins[pid] {
                    dict["repo"] = origin.repo
                }
                return dict
            }

            let sourcesPayload: [[String: Any]] = app.enabledSources.map { src in
                let info = src.info()
                return [
                    "id": info.id,
                    "name": info.name,
                    "active": app.activeSourceID == info.id
                ]
            }

            var pendingWeb: [String: Any]? = nil
            if let req = app.activeWebSignInRequest {
                pendingWeb = [
                    "id": req.id,
                    "pluginId": req.pluginId ?? "",
                    "pluginName": req.pluginName ?? "",
                    "url": req.url,
                    "cookiesOf": req.cookiesOf,
                    "until": req.until
                ]
            }

            let deviceName: String = {
                #if canImport(UIKit)
                return UIDevice.current.name
                #else
                return Host.current().localizedName ?? "Apple TV"
                #endif
            }()
            var payload: [String: Any] = [
                "deviceName": deviceName,
                "protocolVersion": 2,
                "supportsAppSync": true,
                "activeSourceId": app.activeSourceID,
                "activeSourceName": app.activeSource.info().name,
                "sources": sourcesPayload,
                "plugins": pluginsPayload,
                "isSigningIn": app.isSigningIn,
                "localTrackCount": app.localSource.trackCount()
            ]
            if let pendingWeb { payload["webSignIn"] = pendingWeb }
            if let extURL = app.activeExternalAuthURL { payload["externalAuthUrl"] = extURL.absoluteString }
            if let prompt = app.activeSignInPrompt {
                payload["signInPrompt"] = ["qr": prompt.qr ?? "", "text": prompt.text ?? ""]
            }
            if let cur = app.player.currentTrack {
                payload["nowPlaying"] = [
                    "name": cur.name,
                    "artist": cur.artistNames,
                    "album": cur.album.name,
                    "isPlaying": app.player.isPlaying
                ]
            }
            return jsonResponse(200, payload)

        case ("POST", "/api/player/control"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let action = (obj["action"] as? String)?.lowercased() else {
                return jsonResponse(400, ["error": "Missing action"])
            }
            switch action {
            case "toggle":
                app.player.togglePlay()
            case "next":
                app.player.next()
            case "previous", "prev":
                app.player.previous()
            default:
                return jsonResponse(400, ["error": "Unsupported player action"])
            }
            return jsonResponse(200, ["ok": true, "isPlaying": app.player.isPlaying])

        case ("POST", "/api/sources/switch"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let sid = obj["sourceId"] as? String, !sid.isEmpty else {
                return jsonResponse(400, ["error": "Missing sourceId"])
            }
            app.switchSource(to: sid)
            lastEventMessage = "已通过手机伴侣切换音源：\(app.activeSource.info().name)"
            return jsonResponse(200, ["ok": true, "activeSourceId": app.activeSourceID])

        case ("POST", "/api/plugins/toggle"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let pid = obj["pluginId"] as? String,
                  let enabled = obj["enabled"] as? Bool else {
                return jsonResponse(400, ["error": "Invalid pluginId or enabled"])
            }
            app.setSourceEnabled(pid, enabled: enabled)
            lastEventMessage = enabled ? "已启用插件：\(pid)" : "已禁用插件：\(pid)"
            return jsonResponse(200, ["ok": true])

        case ("POST", "/api/plugins/install-github"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let repo = (obj["repo"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !repo.isEmpty else {
                return jsonResponse(400, ["error": "Missing repo"])
            }
            await app.installPluginFromGitHub(repoInput: repo, transport: pluginTransport)
            if let err = app.installErrorMessage, !err.isEmpty {
                return jsonResponse(400, ["error": err])
            }
            lastEventMessage = "已从 GitHub 安装插件：\(repo)"
            return jsonResponse(200, ["ok": true, "repo": repo])

        case ("POST", "/api/plugins/upload-zip"):
            guard !body.isEmpty else {
                return jsonResponse(400, ["error": "Empty zip payload"])
            }
            let rawName = headers["x-file-name"]?.removingPercentEncoding ?? "plugin.zip"
            let safeName = URL(fileURLWithPath: rawName).lastPathComponent
            let tmpURL = FileManager.default.temporaryDirectory
                .appendingPathComponent("mygo-companion-\(UUID().uuidString)-\(safeName.hasSuffix(".zip") ? safeName : safeName + ".zip")")
            defer { try? FileManager.default.removeItem(at: tmpURL) }
            do {
                try body.write(to: tmpURL, options: .atomic)
                await app.importLocalPlugin(from: tmpURL)
                if let err = app.installErrorMessage, !err.isEmpty {
                    return jsonResponse(400, ["error": err])
                }
                lastEventMessage = "已导入 ZIP 插件：\(safeName)"
                return jsonResponse(200, ["ok": true, "file": safeName])
            } catch {
                return jsonResponse(400, ["error": error.localizedDescription])
            }

        case ("POST", "/api/plugins/settings"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let pid = obj["pluginId"] as? String,
                  let values = obj["values"] as? [String: String],
                  let src = app.source(forID: pid) else {
                return jsonResponse(400, ["error": "Invalid pluginId or values"])
            }
            do {
                for (k, v) in values {
                    try src.setSetting(k, value: v)
                }
                app.persistTVBackupSnapshot()
                if app.activeSourceID == pid {
                    await app.refreshActiveSource()
                }
                lastEventMessage = "已更新插件配置：\(src.info().name)"
                return jsonResponse(200, ["ok": true])
            } catch {
                return jsonResponse(400, ["error": error.localizedDescription])
            }

        case ("POST", "/api/signin/start"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let pid = obj["pluginId"] as? String else {
                return jsonResponse(400, ["error": "Missing pluginId"])
            }
            Task { @MainActor in
                await app.signIn(toSourceID: pid)
            }
            lastEventMessage = "已从手机伴侣发起登录"
            return jsonResponse(200, ["ok": true])

        case ("POST", "/api/signin/web-complete"):
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let cookie = (obj["cookie"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                  !cookie.isEmpty else {
                return jsonResponse(400, ["error": "Cookie cannot be empty"])
            }
            let reqID = obj["requestId"] as? String
            app.completeWebSignIn(cookieHeader: cookie, requestID: reqID)
            lastEventMessage = "已通过手机伴侣完成网页 Cookie 登录"
            return jsonResponse(200, ["ok": true])

        case ("POST", "/api/signin/web-cancel"):
            let obj = (try? JSONSerialization.jsonObject(with: body) as? [String: Any]) ?? [:]
            app.cancelWebSignIn(requestID: obj["requestId"] as? String)
            return jsonResponse(200, ["ok": true])

        case ("POST", "/api/signin/redirect-relay"):
            guard app.activeExternalAuthURL != nil else {
                return jsonResponse(403, ["error": "No active external OAuth session"])
            }
            guard let obj = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
                  let rawURL = (obj["url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                  let parsed = URL(string: rawURL),
                  let host = parsed.host?.lowercased(),
                  (host == "127.0.0.1" || host == "localhost"),
                  let port = parsed.port, port >= 1024 else {
                return jsonResponse(400, ["error": "Only http://127.0.0.1:<port>=1024 redirect URLs are allowed"])
            }
            do {
                var comps = URLComponents(url: parsed, resolvingAgainstBaseURL: false)
                comps?.scheme = "http"
                comps?.host = "127.0.0.1"
                guard let localURL = comps?.url else {
                    return jsonResponse(400, ["error": "Invalid redirect URL"])
                }
                let (_, resp) = try await URLSession.shared.data(from: localURL)
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 200
                app.activeExternalAuthURL = nil
                lastEventMessage = "已中继 OAuth 回调至端口 \(port)"
                return jsonResponse(200, ["ok": true, "status": code])
            } catch {
                return jsonResponse(400, ["error": error.localizedDescription])
            }

        case ("POST", "/api/sync/import"):
            guard !body.isEmpty else {
                return jsonResponse(400, ["error": "Empty sync payload"])
            }
            guard body.count <= TVCompanionSyncService.maxPayloadBytes else {
                return jsonResponse(413, ["error": "Sync payload exceeds 32 MB limit"])
            }
            do {
                let syncPayload = try JSONDecoder().decode(TVCompanionSyncPayload.self, from: body)
                let report = try await TVCompanionSyncService.applyPayload(syncPayload, to: app)
                let fromName = report.sourceDeviceName.isEmpty ? "iPhone" : report.sourceDeviceName
                let msg = String(
                    format: I18n.t("Synced %d plugins and %d accounts from %@"),
                    report.syncedPluginIDs.count,
                    report.syncedCredentialIDs.count,
                    fromName
                )
                lastEventMessage = msg
                app.showToast(msg)
                let encoded = (try? JSONEncoder().encode(report)) ?? Data(#"{"ok":true}"#.utf8)
                return (200, "application/json; charset=utf-8", encoded)
            } catch {
                return jsonResponse(400, ["error": error.localizedDescription])
            }

        case ("POST", "/api/local/upload"):
            guard !body.isEmpty else {
                return jsonResponse(400, ["error": "Empty audio payload"])
            }
            let rawName = headers["x-file-name"]?.removingPercentEncoding ?? "track.mp3"
            do {
                let saved = try app.importLocalAudioData(body, fileName: rawName)
                lastEventMessage = "已上传本地文件：\(saved.lastPathComponent)"
                return jsonResponse(200, ["ok": true, "file": saved.lastPathComponent])
            } catch {
                return jsonResponse(400, ["error": error.localizedDescription])
            }

        default:
            return jsonResponse(404, ["error": "Not found"])
        }
    }

    private func jsonResponse(_ status: Int, _ dict: [String: Any]) -> (Int, String, Data) {
        let data = (try? JSONSerialization.data(withJSONObject: dict, options: [])) ?? Data("{}".utf8)
        return (status, "application/json; charset=utf-8", data)
    }

    private nonisolated static let faviconSVGData = Data(
        ##"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="16" fill="#fa2d48"/><path d="M44 18v22.5a6.5 6.5 0 1 1-4-6V24.5l-14 3.5v16.5a6.5 6.5 0 1 1-4-6V23l22-5z" fill="#fff"/></svg>"##.utf8
    )

    // MARK: - 手动访问根地址或配对码失效时的友好配对码输入引导页

    private nonisolated static func pairingEntryHTMLPage(invalidAttempt: Bool) -> String {
        let notice = invalidAttempt
            ? "<p class=\"err\">当前链接中的配对码已过期或无效，请核对 Apple TV「设置 → 手机伴侣」屏幕上的最新配对码并重新输入，或直接重新扫描二维码。</p>"
            : "<p class=\"sub\">请输入 Apple TV「设置 → 手机伴侣」屏幕上显示的 8 位配对码进入控制台。</p>"
        return """
        <!doctype html>
        <html lang="zh-CN">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
        <title>MyGo Music · 连接 Apple TV</title>
        <style>
          body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px;background:radial-gradient(circle at top,#271525 0%,#0b0c10 60%);color:#f5f5f7;font-family:-apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC",sans-serif}
          .box{width:100%;max-width:420px;background:rgba(255,255,255,.08);backdrop-filter:blur(24px);-webkit-backdrop-filter:blur(24px);border:1px solid rgba(255,255,255,.15);border-radius:22px;padding:24px}
          h1{margin:0 0 8px;font-size:22px}
          .sub{color:rgba(245,245,247,.68);font-size:14px;line-height:1.5;margin:0 0 18px}
          .err{color:#ff9f0a;background:rgba(255,159,10,.14);border:1px solid rgba(255,159,10,.3);border-radius:12px;padding:12px;font-size:13px;line-height:1.5;margin:0 0 18px}
          input{width:100%;box-sizing:border-box;background:rgba(0,0,0,.38);color:#fff;border:1px solid rgba(255,255,255,.18);border-radius:14px;padding:13px 14px;font-size:18px;letter-spacing:2px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;text-align:center;margin-bottom:14px;outline:none}
          button{width:100%;background:#fa2d48;color:#fff;border:0;border-radius:14px;padding:13px;font-size:15px;font-weight:700;cursor:pointer}
        </style>
        </head>
        <body>
        <div class="box">
          <h1>MyGo Music · 手机伴侣</h1>
          \(notice)
          <form onsubmit="go(event)">
            <input id="code" placeholder="输入 8 位配对码" autocomplete="off" autocapitalize="none" spellcheck="false" maxlength="24">
            <button type="submit">连接 Apple TV</button>
          </form>
        </div>
        <script>
        function go(e){
          e.preventDefault();
          var v=(document.getElementById('code').value||'').trim().split('/').join('').toLowerCase();
          if(!v) return;
          window.location.href='/' + encodeURIComponent(v) + '/';
        }
        </script>
        </body>
        </html>
        """
    }

    // MARK: - 移动端伴侣管理页 HTML（Apple 液态玻璃深色风格 · 增量刷新不丢输入）

    private nonisolated static func companionHTMLPage(token: String) -> String {
        #"""
        <!doctype html>
        <html lang="zh-CN">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
        <title>MyGo Music · Apple TV 手机伴侣</title>
        <style>
          :root{--bg:#0b0c10;--card:rgba(255,255,255,.08);--border:rgba(255,255,255,.14);--text:#f5f5f7;--muted:rgba(245,245,247,.62);--accent:#fa2d48;--ok:#30d158;--warn:#ff9f0a}
          *{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
          body{margin:0;padding:20px 16px 56px;background:radial-gradient(circle at top,#2a1628 0%,var(--bg) 56%);color:var(--text);font-family:-apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC",sans-serif;-webkit-font-smoothing:antialiased}
          .wrap{max-width:560px;margin:0 auto}
          .topbar{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:4px}
          h1{font-size:23px;margin:0;font-weight:700;letter-spacing:-.02em}
          .dot{display:inline-block;width:8px;height:8px;border-radius:50%;background:var(--warn);margin-right:6px;vertical-align:middle}
          .dot.ok{background:var(--ok)}
          .sub{color:var(--muted);font-size:13px;margin:0 0 18px;line-height:1.45}
          .card{background:var(--card);backdrop-filter:blur(22px);-webkit-backdrop-filter:blur(22px);border:1px solid var(--border);border-radius:18px;padding:16px;margin-bottom:14px}
          .card h2{font-size:16px;margin:0 0 12px;display:flex;align-items:center;justify-content:space-between;gap:8px}
          .badge{font-size:11px;padding:3px 9px;border-radius:99px;background:rgba(250,45,72,.2);color:#ff6b7f;font-weight:600;white-space:nowrap}
          .badge.ok{background:rgba(48,209,88,.2);color:var(--ok)}
          input,textarea,select{width:100%;background:rgba(0,0,0,.38);color:var(--text);border:1px solid var(--border);border-radius:12px;padding:11px 12px;font-size:14px;outline:none;margin-bottom:10px}
          input:focus,textarea:focus,select:focus{border-color:rgba(250,45,72,.75)}
          textarea{min-height:84px;resize:vertical;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px}
          button{background:var(--accent);color:#fff;border:0;border-radius:12px;padding:11px 14px;font-size:14px;font-weight:600;cursor:pointer;width:100%}
          button:active{opacity:.82}
          button.sec{background:rgba(255,255,255,.14)}
          button.mini{width:auto;padding:7px 12px;font-size:12px;border-radius:99px}
          .row{display:flex;gap:8px} .row button{flex:1}
          .chips{display:flex;flex-wrap:wrap;gap:8px}
          .chip{width:auto;padding:8px 14px;border-radius:99px;background:rgba(255,255,255,.11);font-size:13px;font-weight:600;color:var(--text)}
          .chip.active{background:var(--accent);color:#fff}
          .np-title{font-size:16px;font-weight:700;margin-bottom:2px}
          .np-sub{font-size:13px;color:var(--muted);margin-bottom:12px}
          .plugin{border-top:1px solid rgba(255,255,255,.09);padding-top:14px;margin-top:14px}
          .plugin:first-of-type{border-top:0;padding-top:0;margin-top:0}
          .pname{font-weight:600;font-size:15px}
          .pmeta{font-size:12px;color:var(--muted);margin:3px 0 8px;line-height:1.45}
          .label{font-size:12px;color:var(--muted);margin:6px 0 4px;display:block}
          #toast{position:fixed;left:50%;bottom:24px;transform:translateX(-50%);background:rgba(28,28,32,.96);border:1px solid var(--border);padding:10px 18px;border-radius:99px;font-size:13px;display:none;z-index:99;max-width:90vw;text-align:center;box-shadow:0 10px 28px rgba(0,0,0,.45)}
          .hidden{display:none}
        </style>
        </head>
        <body>
        <div class="wrap">
          <div class="topbar">
            <h1>MyGo Music · 伴侣</h1>
            <button type="button" class="sec mini" onclick="refresh(true)">刷新状态</button>
          </div>
          <p class="sub"><span class="dot" id="connDot"></span><span id="statusLine">正在连接 Apple TV…</span></p>

          <div class="card" id="iosAppSyncCard" style="border-color:rgba(250,45,72,.52);background:linear-gradient(135deg,rgba(250,45,72,.20),rgba(255,255,255,.07))">
            <h2><span>用 iPhone 版 MyGo Music 一键同步</span><span class="badge">推荐</span></h2>
            <p class="pmeta">直接将手机端已安装的插件、会员账号登录态与播放偏好秒传到这台 Apple TV，免重新装插件与扫码登录。</p>
            <button type="button" onclick="launchIOSAppSync()">打开 MyGo Music 一键同步到 Apple TV</button>
          </div>

          <div class="card hidden" id="nowPlayingCard">
            <h2><span>正在播放遥控</span><span class="badge ok" id="npState">播放中</span></h2>
            <div class="np-title" id="npTitle">-</div>
            <div class="np-sub" id="npSub">-</div>
            <div class="row">
              <button type="button" class="sec" onclick="playerCtrl('previous')">上一首</button>
              <button type="button" id="npToggleBtn" onclick="playerCtrl('toggle')">暂停</button>
              <button type="button" class="sec" onclick="playerCtrl('next')">下一首</button>
            </div>
          </div>

          <div class="card hidden" id="webSignInCard" style="border-color:rgba(250,45,72,.55)">
            <h2><span>等待网页 Cookie 登录</span><span class="badge" id="wsPlugin"></span></h2>
            <p class="pmeta" id="wsHint"></p>
            <div class="row" style="margin-bottom:10px">
              <a id="wsOpenLink" href="#" target="_blank" style="flex:1;text-decoration:none"><button type="button" class="sec">在手机浏览器打开登录页</button></a>
            </div>
            <textarea id="wsCookie" placeholder="登录完成后粘贴 Cookie（例如 MUSIC_U=... 或完整 Cookie 字符串）"></textarea>
            <div class="row">
              <button type="button" onclick="submitWebSignIn()">提交完成登录</button>
              <button type="button" class="sec" onclick="cancelWebSignIn()">取消</button>
            </div>
          </div>

          <div class="card hidden" id="oauthCard" style="border-color:rgba(10,132,255,.55)">
            <h2><span>等待外部授权回调</span><span class="badge">OAuth</span></h2>
            <p class="pmeta">在手机完成授权后，若浏览器跳转到无法访问的 127.0.0.1 地址，请复制完整地址粘贴到下方中继给 Apple TV。</p>
            <a id="oauthOpenLink" href="#" target="_blank" style="display:block;margin-bottom:10px;text-decoration:none"><button type="button" class="sec">打开授权网址</button></a>
            <input id="oauthRedirect" placeholder="粘贴 http://127.0.0.1:... 回调链接">
            <button type="button" onclick="relayOAuth()">中继回调至 Apple TV</button>
          </div>

          <div class="card hidden" id="sourcesCard">
            <h2><span>切换 Apple TV 音源</span><span class="badge" id="activeSourceBadge"></span></h2>
            <div class="chips" id="sourcesList"></div>
          </div>

          <div class="card">
            <h2><span>安装插件</span><span class="badge">GitHub / ZIP</span></h2>
            <input id="repoInput" placeholder="输入 GitHub 仓库（如 owner/repo 或完整链接）" autocomplete="off" autocapitalize="none">
            <button type="button" onclick="installGitHub()" style="margin-bottom:12px">从 GitHub 安装插件</button>
            <label class="label">或从手机上传 .zip 插件压缩包</label>
            <input type="file" id="zipFile" accept=".zip,application/zip">
            <button type="button" class="sec" onclick="uploadZip()">上传 ZIP 并安装</button>
          </div>

          <div class="card">
            <h2><span>已安装插件与配置</span><span class="badge ok" id="pluginCount">0</span></h2>
            <div id="pluginList"><p class="pmeta">暂无已安装插件</p></div>
          </div>

          <div class="card">
            <h2><span>传歌到 Apple TV 本地曲库</span><span class="badge" id="localCount">0 首</span></h2>
            <input type="file" id="audioFiles" multiple accept=".mp3,.flac,.m4a,.aac,.wav,.ogg,.lrc,audio/*">
            <button type="button" class="sec" id="uploadAudioBtn" onclick="uploadAudio()">上传音频 / .lrc 歌词</button>
          </div>
        </div>
        <div id="toast"></div>
        <script>
        const BASE = "/" + __TOKEN__;
        let activeReqId = null;
        let lastPluginFingerprint = "";
        let lastSourcesFingerprint = "";
        let toastTimer = null;

        function toast(msg){
          const t = document.getElementById('toast');
          t.textContent = msg;
          t.style.display = 'block';
          if(toastTimer) clearTimeout(toastTimer);
          toastTimer = setTimeout(()=>{ t.style.display = 'none'; }, 3000);
        }

        function launchIOSAppSync(){
          const endpoint = window.location.origin + BASE;
          window.location.href = 'mygo-music://tv-sync?url=' + encodeURIComponent(endpoint);
          toast('正在唤起 iPhone 版 MyGo Music…');
        }

        async function api(path, opts){
          const r = await fetch(BASE + path, opts || {});
          const text = await r.text();
          let j = {};
          try{ j = text ? JSON.parse(text) : {}; }catch(_){}
          if(!r.ok) throw new Error(j.error || ('HTTP ' + r.status));
          return j;
        }

        function isEditingPluginForm(){
          const ae = document.activeElement;
          if(!ae) return false;
          const box = document.getElementById('pluginList');
          return box && box.contains(ae) && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA' || ae.tagName === 'SELECT');
        }

        async function refresh(forceRender){
          try{
            const s = await api('/api/status');
            document.getElementById('connDot').classList.add('ok');
            const np = s.nowPlaying ? (' · 正在播放：' + s.nowPlaying.name) : '';
            document.getElementById('statusLine').textContent = '已连接 Apple TV · 当前音源：' + s.activeSourceName + np;
            document.getElementById('pluginCount').textContent = (s.plugins || []).length;
            document.getElementById('localCount').textContent = (s.localTrackCount || 0) + ' 首';

            const npCard = document.getElementById('nowPlayingCard');
            if(s.nowPlaying){
              npCard.classList.remove('hidden');
              document.getElementById('npTitle').textContent = s.nowPlaying.name || '-';
              document.getElementById('npSub').textContent = [s.nowPlaying.artist, s.nowPlaying.album].filter(Boolean).join(' · ') || '-';
              document.getElementById('npState').textContent = s.nowPlaying.isPlaying ? '播放中' : '已暂停';
              document.getElementById('npToggleBtn').textContent = s.nowPlaying.isPlaying ? '暂停' : '播放';
            }else{
              npCard.classList.add('hidden');
            }

            const wsCard = document.getElementById('webSignInCard');
            if(s.webSignIn){
              activeReqId = s.webSignIn.id;
              document.getElementById('wsPlugin').textContent = s.webSignIn.pluginName || '';
              document.getElementById('wsHint').textContent = '目标站点：' + (s.webSignIn.cookiesOf || '') + ' · 关键 Cookie：' + (s.webSignIn.until || []).join(', ');
              document.getElementById('wsOpenLink').href = s.webSignIn.url || '#';
              wsCard.classList.remove('hidden');
            }else{
              activeReqId = null;
              wsCard.classList.add('hidden');
            }

            const oa = document.getElementById('oauthCard');
            if(s.externalAuthUrl){
              document.getElementById('oauthOpenLink').href = s.externalAuthUrl;
              oa.classList.remove('hidden');
            }else{
              oa.classList.add('hidden');
            }

            renderSources(s.sources || [], s.activeSourceName || '', !!forceRender);
            renderPlugins(s.plugins || [], !!forceRender);
          }catch(e){
            document.getElementById('connDot').classList.remove('ok');
            document.getElementById('statusLine').textContent = '连接断开（请确保与 Apple TV 同一 Wi-Fi）：' + e.message;
          }
        }

        function esc(s){
          return String(s || '').replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m]));
        }

        function renderSources(list, activeName, force){
          const card = document.getElementById('sourcesCard');
          if(!list.length){ card.classList.add('hidden'); return; }
          card.classList.remove('hidden');
          document.getElementById('activeSourceBadge').textContent = activeName;
          const fp = JSON.stringify(list);
          if(!force && fp === lastSourcesFingerprint) return;
          lastSourcesFingerprint = fp;
          document.getElementById('sourcesList').innerHTML = list.map(src =>
            `<button type="button" class="chip ${src.active ? 'active' : ''}" onclick="switchSource('${esc(src.id)}')">${esc(src.name)}</button>`
          ).join('');
        }

        function renderPlugins(list, force){
          if(!force && isEditingPluginForm()) return;
          const fp = JSON.stringify(list);
          if(!force && fp === lastPluginFingerprint) return;
          lastPluginFingerprint = fp;

          const box = document.getElementById('pluginList');
          if(!list.length){
            box.innerHTML = '<p class="pmeta">尚未安装插件，可在上方输入 GitHub 仓库或上传 ZIP。</p>';
            return;
          }
          box.innerHTML = list.map(p => {
            const acc = p.account ? (' · 已登录：' + esc(p.account.name)) : (p.enabled ? ' · 已启用' : ' · 已禁用');
            const fields = (p.settings || []).map(f => {
              const id = 'set_' + p.id + '_' + f.key;
              if(f.type === 'select' && f.options){
                const opts = f.options.map(o => `<option value="${esc(o.value)}" ${o.value === f.value ? 'selected' : ''}>${esc(o.label)}</option>`).join('');
                return `<label class="label">${esc(f.label)}</label><select id="${esc(id)}" data-key="${esc(f.key)}">${opts}</select>`;
              }
              const itype = f.type === 'password' ? 'password' : 'text';
              return `<label class="label">${esc(f.label)}${f.help ? ('（' + esc(f.help) + '）') : ''}</label><input type="${itype}" id="${esc(id)}" data-key="${esc(f.key)}" value="${esc(f.value || '')}">`;
            }).join('');
            const saveBtn = fields ? `<button type="button" class="sec" onclick="saveSettings('${esc(p.id)}')">保存配置</button>` : '';
            const loginBtn = p.canSignIn ? `<button type="button" onclick="startSignIn('${esc(p.id)}')">${p.account ? '重新登录' : '在电视发起登录'}</button>` : '';
            return `<div class="plugin" data-pid="${esc(p.id)}"><div class="pname">${esc(p.name)} <span class="pmeta">${esc(p.version)}</span></div><div class="pmeta">ID: ${esc(p.id)}${acc}</div>${fields}<div class="row">${loginBtn}${saveBtn}</div></div>`;
          }).join('');
        }

        async function playerCtrl(action){
          try{
            await api('/api/player/control', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({action})});
            setTimeout(()=>refresh(false), 260);
          }catch(e){ toast(e.message); }
        }

        async function switchSource(sourceId){
          try{
            await api('/api/sources/switch', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({sourceId})});
            toast('已切换电视音源');
            refresh(true);
          }catch(e){ toast(e.message); }
        }

        async function installGitHub(){
          const repo = document.getElementById('repoInput').value.trim();
          if(!repo) return toast('请输入仓库地址');
          toast('正在下载并安装插件…');
          try{
            await api('/api/plugins/install-github', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({repo})});
            toast('插件安装成功');
            document.getElementById('repoInput').value = '';
            refresh(true);
          }catch(e){ toast('安装失败：' + e.message); }
        }

        async function uploadZip(){
          const f = document.getElementById('zipFile').files[0];
          if(!f) return toast('请先选择 .zip 文件');
          toast('正在上传并安装（' + (f.size / 1024).toFixed(0) + ' KB）…');
          try{
            const buf = await f.arrayBuffer();
            await api('/api/plugins/upload-zip', {method:'POST', headers:{'Content-Type':'application/octet-stream','X-File-Name':encodeURIComponent(f.name)}, body:buf});
            toast('ZIP 插件安装成功');
            document.getElementById('zipFile').value = '';
            refresh(true);
          }catch(e){ toast('导入失败：' + e.message); }
        }

        async function saveSettings(pid){
          const el = document.querySelector('.plugin[data-pid="' + CSS.escape(pid) + '"]');
          if(!el) return;
          const values = {};
          el.querySelectorAll('[data-key]').forEach(inp => { values[inp.dataset.key] = inp.value; });
          try{
            await api('/api/plugins/settings', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({pluginId:pid, values})});
            toast('插件配置已保存');
            refresh(true);
          }catch(e){ toast('保存失败：' + e.message); }
        }

        async function startSignIn(pid){
          try{
            await api('/api/signin/start', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({pluginId:pid})});
            toast('已在 Apple TV 发起登录');
            setTimeout(()=>refresh(true), 800);
          }catch(e){ toast(e.message); }
        }

        async function submitWebSignIn(){
          const cookie = document.getElementById('wsCookie').value.trim();
          if(!cookie) return toast('请粘贴 Cookie');
          try{
            await api('/api/signin/web-complete', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({requestId:activeReqId, cookie})});
            document.getElementById('wsCookie').value = '';
            toast('已提交 Cookie');
            setTimeout(()=>refresh(true), 800);
          }catch(e){ toast(e.message); }
        }

        async function cancelWebSignIn(){
          await api('/api/signin/web-cancel', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({requestId:activeReqId})}).catch(()=>{});
          refresh(true);
        }

        async function relayOAuth(){
          const url = document.getElementById('oauthRedirect').value.trim();
          if(!url) return toast('请粘贴 127.0.0.1 回调链接');
          try{
            await api('/api/signin/redirect-relay', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({url})});
            document.getElementById('oauthRedirect').value = '';
            toast('已中继 OAuth 回调');
            setTimeout(()=>refresh(true), 800);
          }catch(e){ toast(e.message); }
        }

        async function uploadAudio(){
          const files = Array.from(document.getElementById('audioFiles').files || []);
          if(!files.length) return toast('请选择音频或歌词文件');
          const btn = document.getElementById('uploadAudioBtn');
          btn.disabled = true;
          let ok = 0;
          for(let i = 0; i < files.length; i++){
            const f = files[i];
            btn.textContent = `正在上传 (${i + 1}/${files.length})：${f.name}`;
            try{
              const buf = await f.arrayBuffer();
              await api('/api/local/upload', {method:'POST', headers:{'Content-Type':'application/octet-stream','X-File-Name':encodeURIComponent(f.name)}, body:buf});
              ok++;
            }catch(e){ toast(f.name + '：' + e.message); }
          }
          btn.disabled = false;
          btn.textContent = '上传音频 / .lrc 歌词';
          document.getElementById('audioFiles').value = '';
          toast(`已上传 ${ok}/${files.length} 个文件`);
          refresh(true);
        }

        refresh(true);
        setInterval(()=>refresh(false), 3500);
        </script>
        </body>
        </html>
        """#.replacingOccurrences(of: "__TOKEN__", with: "\"\(token)\"")
    }
}

// MARK: - 内部线程安全启动结果容器与单连接异步 HTTP/1.1 状态机

private final class ListenerStartupBox: @unchecked Sendable {
    private let lock = NSLock()
    private var finished = false
    private var port: UInt16 = 0
    private var error: String?

    func finishOnce(port: UInt16, error: String?) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if finished { return false }
        finished = true
        self.port = port
        self.error = error
        return true
    }

    func snapshot() -> (port: UInt16, error: String?) {
        lock.lock()
        defer { lock.unlock() }
        return (port, error)
    }
}

private final class HTTPConnectionSession: @unchecked Sendable {
    private let connection: NWConnection
    private weak var server: TVCompanionServer?
    private let connectionID: ObjectIdentifier

    private var buffer = Data()
    private var parsedHeader: (method: String, rawTarget: String, headers: [String: String], bodyStart: Int)?
    private var sent100Continue = false
    private var responded = false

    private let maxHeaderBytes = 128 * 1024
    private let maxJSONBodyBytes = 1 * 1024 * 1024
    private let maxSyncBodyBytes = 32 * 1024 * 1024
    private let maxUploadBodyBytes = 128 * 1024 * 1024
    private var resolvedMaxBodyBytes = 1 * 1024 * 1024
    private var idleTimer: DispatchSourceTimer?
    private static let headerDelimiter = Data("\r\n\r\n".utf8)

    init(connection: NWConnection, server: TVCompanionServer, connectionID: ObjectIdentifier) {
        self.connection = connection
        self.server = server
        self.connectionID = connectionID
    }

    func startReading() {
        resetIdleTimeout()
        receiveMore()
    }

    func cancelTimeout() {
        idleTimer?.cancel()
        idleTimer = nil
    }

    private func resetIdleTimeout() {
        idleTimer?.cancel()
        let timer = DispatchSource.makeTimerSource(queue: DispatchQueue.global(qos: .utility))
        timer.schedule(deadline: .now() + 15.0)
        timer.setEventHandler { [weak self] in
            self?.closeConnection()
        }
        idleTimer = timer
        timer.resume()
    }

    private func receiveMore() {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] data, _, isComplete, error in
            guard let self, !self.responded else { return }
            self.resetIdleTimeout()
            if let data, !data.isEmpty {
                self.buffer.append(data)
            }

            if self.tryProcessBuffer(isEOF: isComplete || error != nil) {
                return
            }

            if isComplete || error != nil {
                self.closeConnection()
                return
            }
            self.receiveMore()
        }
    }

    /// 尝试解析完整 HTTP 请求；返回 true 表示已交由路由处理或已终止连接
    private func tryProcessBuffer(isEOF: Bool) -> Bool {
        if parsedHeader == nil {
            if let range = buffer.range(of: Self.headerDelimiter) {
                let headerData = buffer.subdata(in: 0..<range.lowerBound)
                guard let headerText = String(data: headerData, encoding: .utf8) else {
                    sendRawResponse(status: 400, contentType: "application/json; charset=utf-8", body: Data(#"{"error":"Malformed header"}"#.utf8), headOnly: false)
                    return true
                }
                let lines = headerText.components(separatedBy: "\r\n")
                guard let reqLine = lines.first else {
                    closeConnection()
                    return true
                }
                let parts = reqLine.split(separator: " ")
                guard parts.count >= 2 else {
                    sendRawResponse(status: 400, contentType: "application/json; charset=utf-8", body: Data(#"{"error":"Malformed request line"}"#.utf8), headOnly: false)
                    return true
                }
                let method = String(parts[0]).uppercased()
                let rawTarget = String(parts[1])
                var headers: [String: String] = [:]
                for line in lines.dropFirst() {
                    if let colon = line.firstIndex(of: ":") {
                        let k = line[..<colon].trimmingCharacters(in: .whitespaces).lowercased()
                        let v = line[line.index(after: colon)...].trimmingCharacters(in: .whitespaces)
                        headers[k] = v
                    }
                }
                parsedHeader = (method, rawTarget, headers, range.upperBound)

                // 解析完请求头后立即复用统一 Token 匹配逻辑分档限定请求体大小，避免未鉴权连接占用大内存
                let targetInfo = TVCompanionServer.parseRequestTarget(rawTarget)
                let lowPath = targetInfo.path.lowercased()
                let isSpecialAsset = (method == "OPTIONS") || lowPath == "/favicon.ico" || lowPath.hasPrefix("/apple-touch-icon") || lowPath == "/"
                let routeSuffix: String
                if isSpecialAsset {
                    routeSuffix = ""
                } else if let expected = server?.expectedTokenSnapshot(), !expected.isEmpty {
                    if let matched = TVCompanionServer.matchTokenSubPath(normalizedPath: targetInfo.path, expectedToken: expected) {
                        routeSuffix = matched
                    } else {
                        routeSuffix = ""
                        resolvedMaxBodyBytes = maxJSONBodyBytes
                    }
                } else {
                    routeSuffix = targetInfo.path
                }

                if routeSuffix == "/api/local/upload" || routeSuffix == "/api/plugins/install-zip" {
                    resolvedMaxBodyBytes = maxUploadBodyBytes
                } else if routeSuffix == "/api/sync/import" {
                    resolvedMaxBodyBytes = maxSyncBodyBytes
                } else {
                    resolvedMaxBodyBytes = maxJSONBodyBytes
                }

                // 支持 Expect: 100-continue（iOS Safari / curl 大文件上传必需）
                if !sent100Continue,
                   let expect = headers["expect"]?.lowercased(),
                   expect.contains("100-continue") {
                    sent100Continue = true
                    connection.send(content: Data("HTTP/1.1 100 Continue\r\n\r\n".utf8), completion: .contentProcessed { _ in })
                }
            } else {
                if buffer.count > maxHeaderBytes || isEOF {
                    closeConnection()
                    return true
                }
                return false
            }
        }

        guard let hdr = parsedHeader else { return false }
        let availableBodyBytes = buffer.count - hdr.bodyStart

        let isChunked = (hdr.headers["transfer-encoding"] ?? "").lowercased().contains("chunked")
        let finalBody: Data
        if isChunked {
            // 仅在收到结束标记或 EOF 时解码 chunked，避免每次 64KB 分片反复全量深拷贝
            let hasChunkEnd = buffer[hdr.bodyStart...].range(of: Data("0\r\n\r\n".utf8)) != nil
            if !hasChunkEnd && !isEOF {
                if availableBodyBytes > resolvedMaxBodyBytes + (1024 * 1024) {
                    sendRawResponse(status: 413, contentType: "application/json; charset=utf-8", body: Data(#"{"error":"Payload too large"}"#.utf8), headOnly: false)
                    return true
                }
                return false
            }
            let rawBody = Data(buffer[hdr.bodyStart...])
            guard let decoded = TVCompanionServer.decodeChunkedBody(rawBody, maxBytes: resolvedMaxBodyBytes) else {
                sendRawResponse(status: 400, contentType: "application/json; charset=utf-8", body: Data(#"{"error":"Invalid chunked encoding"}"#.utf8), headOnly: false)
                return true
            }
            if !decoded.complete {
                if isEOF {
                    closeConnection()
                    return true
                }
                return false
            }
            finalBody = decoded.data
        } else {
            let contentLength = Int(hdr.headers["content-length"] ?? "0") ?? 0
            guard contentLength >= 0, contentLength <= resolvedMaxBodyBytes else {
                sendRawResponse(status: 413, contentType: "application/json; charset=utf-8", body: Data(#"{"error":"Payload too large"}"#.utf8), headOnly: false)
                return true
            }
            if availableBodyBytes < contentLength {
                if isEOF {
                    closeConnection()
                    return true
                }
                return false
            }
            let endIdx = hdr.bodyStart + contentLength
            finalBody = Data(buffer[hdr.bodyStart..<endIdx])
        }

        responded = true
        let parsedTarget = TVCompanionServer.parseRequestTarget(hdr.rawTarget)
        let request = TVCompanionHTTPRequest(
            method: hdr.method,
            rawTarget: hdr.rawTarget,
            normalizedPath: parsedTarget.path,
            query: parsedTarget.query,
            headers: hdr.headers,
            body: finalBody
        )

        guard let server else {
            closeConnection()
            return true
        }
        server.processHTTPRequest(request) { [weak self] code, ct, body, headOnly in
            self?.sendRawResponse(status: code, contentType: ct, body: body, headOnly: headOnly)
        }
        return true
    }

    private func sendRawResponse(status: Int, contentType: String, body: Data, headOnly: Bool) {
        let reason: String
        switch status {
        case 200: reason = "OK"
        case 204: reason = "No Content"
        case 400: reason = "Bad Request"
        case 403: reason = "Forbidden"
        case 404: reason = "Not Found"
        case 413: reason = "Payload Too Large"
        default: reason = "Internal Server Error"
        }

        var header = "HTTP/1.1 \(status) \(reason)\r\n"
        header += "Content-Type: \(contentType)\r\n"
        header += "Content-Length: \(body.count)\r\n"
        header += "Cache-Control: no-store\r\n"
        header += "Access-Control-Allow-Origin: *\r\n"
        header += "Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n"
        header += "Access-Control-Allow-Headers: Content-Type, X-File-Name\r\n"
        header += "Connection: close\r\n\r\n"

        var payload = Data(header.utf8)
        if !headOnly && !body.isEmpty {
            payload.append(body)
        }

        // 等待数据完整发送至内核协议栈后再优雅关闭连接，杜绝 TCP RST 截断 Safari 页面
        connection.send(content: payload, isComplete: true, completion: .contentProcessed { [weak self] _ in
            self?.closeConnection()
        })
    }

    private func closeConnection() {
        cancelTimeout()
        connection.stateUpdateHandler = nil
        connection.cancel()
        server?.removeConnection(connectionID)
    }
}
