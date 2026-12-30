import CoreGraphics
import Foundation
import ImageIO
import XCTest
@testable import MyGoMusicCore
@testable import MyGoMusicTVUI

final class TVCompanionAndBackupTests: XCTestCase {

    // MARK: - 1. tvOS Caches 灾备与体积预算保护测试

    func testTVStateBackupStoreSavesRestoresAndEnforcesSizeBudget() throws {
        let suiteName = "com.egoist.mygomusic.tvbackup.test.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { defaults.removePersistentDomain(forName: suiteName) }

        let store = TVStateBackupStore(userDefaults: defaults)
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("tv-backup-\(UUID().uuidString)")
        let pluginsDir = root.appendingPathComponent("plugins", isDirectory: true)
        let pluginDataDir = root.appendingPathComponent("plugin-data", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: root) }

        let fm = FileManager.default
        let kugouPluginDir = pluginsDir.appendingPathComponent("kugou-lite", isDirectory: true)
        let kugouDataDir = pluginDataDir.appendingPathComponent("kugou-lite", isDirectory: true)
        let hugePluginDataDir = pluginDataDir.appendingPathComponent("oversized", isDirectory: true)
        try fm.createDirectory(at: kugouPluginDir, withIntermediateDirectories: true)
        try fm.createDirectory(at: kugouDataDir, withIntermediateDirectories: true)
        try fm.createDirectory(at: hugePluginDataDir, withIntermediateDirectories: true)

        // 写入设置、酷狗概念版 manifest 与来源记录、登录 storage 与配置 settings，以及一个超标大文件
        let settingsPayload = Data(#"{"source":"kugou-lite","wifiQuality":"lossless"}"#.utf8)
        try settingsPayload.write(to: root.appendingPathComponent("settings.json"))
        try Data(#"{"id":"kugou-lite","name":"酷狗概念版","version":"1.4.0","main":"index.js"}"#.utf8)
            .write(to: kugouPluginDir.appendingPathComponent("plugin.json"))
        let origin = PluginOrigin(repo: "mygo/kugou-lite-plugin", version: "1.4.0")
        try JSONEncoder().encode(origin).write(to: kugouPluginDir.appendingPathComponent(".origin.json"))
        try Data(#"{"token":"kg_vip_token_123","userid":"998877"}"#.utf8).write(to: kugouDataDir.appendingPathComponent("storage.json"))
        try Data(#"{"quality":"flac"}"#.utf8).write(to: kugouDataDir.appendingPathComponent("settings.json"))
        // 写入 450 KB 超大数据验证 380 KB 预算保护不会被 tvOS UserDefaults 500 KB 上限拒写
        try Data(repeating: 0x41, count: 450 * 1024).write(to: hugePluginDataDir.appendingPathComponent("storage.json"))

        let savedBytes = store.saveSnapshot(baseDataDir: root, pluginsDir: pluginsDir, pluginDataDir: pluginDataDir)
        XCTAssertGreaterThan(savedBytes, 0)
        XCTAssertLessThanOrEqual(savedBytes, TVStateBackupStore.maxPayloadBytes, "灾备快照必须严格控制在 380 KB 预算内")

        // 模拟 tvOS 系统清理 Caches 目录
        try fm.removeItem(at: root)
        try fm.createDirectory(at: root, withIntermediateDirectories: true)

        let outcome = store.restoreIfNeeded(baseDataDir: root, pluginsDir: pluginsDir, pluginDataDir: pluginDataDir)
        XCTAssertTrue(outcome.restoredSettings)
        XCTAssertTrue(outcome.restoredPluginDataIDs.contains("kugou-lite"))
        XCTAssertEqual(outcome.missingGitHubPlugins.first?.repo, "mygo/kugou-lite-plugin")

        let restoredSettings = try Data(contentsOf: root.appendingPathComponent("settings.json"))
        XCTAssertEqual(restoredSettings, settingsPayload)
        let restoredStorage = try String(contentsOf: kugouDataDir.appendingPathComponent("storage.json"), encoding: .utf8)
        XCTAssertTrue(restoredStorage.contains("kg_vip_token_123"))
        let restoredPluginSettings = try String(contentsOf: kugouDataDir.appendingPathComponent("settings.json"), encoding: .utf8)
        XCTAssertTrue(restoredPluginSettings.contains("flac"))
    }

    // MARK: - 2. 局域网手机伴侣服务 API、鉴权、配置修改、上传与 WebSignIn 中继测试

    @MainActor
    func testTVCompanionServerEndpointsAuthPluginSettingsAndWebSignInRelay() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("tv-companion-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: root) }

        let pluginDir = root.appendingPathComponent("plugins/web-relay-fixture", isDirectory: true)
        try FileManager.default.createDirectory(at: pluginDir, withIntermediateDirectories: true)
        try """
        {
          "id": "web-relay-fixture",
          "name": "伴侣接管测试插件",
          "version": "1.0.0",
          "main": "index.js",
          "settings": [
            { "key": "api_host", "label": "API 地址", "type": "text" }
          ],
          "permissions": { "network": ["example.invalid"] }
        }
        """.write(to: pluginDir.appendingPathComponent("plugin.json"), atomically: true, encoding: .utf8)
        try #"""
        export async function signIn() {
            const cookie = await host.webSignIn({
                url: 'https://example.invalid/login',
                cookiesOf: 'https://example.invalid/',
                until: ['session_token']
            });
            host.storage.set('cookie', cookie);
            return { id: 'u-companion', name: 'iPhone伴侣登录成功' };
        }
        export function account() {
            return host.storage.get('cookie') ? { id: 'u-companion', name: 'iPhone伴侣登录成功' } : null;
        }
        """#.write(to: pluginDir.appendingPathComponent("index.js"), atomically: true, encoding: .utf8)

        let app = AppModel(baseDataDir: root)
        let server = TVCompanionServer(app: app)
        defer { server.stop() }

        XCTAssertTrue(server.start(preferredPort: 0, customToken: "tvtoken8"))
        let port = server.status.port
        XCTAssertGreaterThan(port, 0)

        let session = URLSession(configuration: .ephemeral)
        let base = "http://127.0.0.1:\(port)"

        // (a) 错误 Token 返回 403
        let (_, badResp) = try await session.data(from: URL(string: "\(base)/wrongtok/api/status")!)
        XCTAssertEqual((badResp as? HTTPURLResponse)?.statusCode, 403)

        // (b) 正确 Token 返回手机伴侣网页 HTML
        let (htmlData, htmlResp) = try await session.data(from: URL(string: "\(base)/tvtoken8/")!)
        XCTAssertEqual((htmlResp as? HTTPURLResponse)?.statusCode, 200)
        let html = String(data: htmlData, encoding: .utf8) ?? ""
        XCTAssertTrue(html.contains("MyGo Music"))
        XCTAssertTrue(html.contains("tvtoken8"))

        // (c) /api/status 返回已装插件列表
        let (statusData, statusResp) = try await session.data(from: URL(string: "\(base)/tvtoken8/api/status")!)
        XCTAssertEqual((statusResp as? HTTPURLResponse)?.statusCode, 200)
        let statusJSON = try XCTUnwrap(JSONSerialization.jsonObject(with: statusData) as? [String: Any])
        let plugins = try XCTUnwrap(statusJSON["plugins"] as? [[String: Any]])
        XCTAssertTrue(plugins.contains(where: { ($0["id"] as? String) == "web-relay-fixture" }))

        // (d) 通过手机伴侣远程写入插件设置
        var setReq = URLRequest(url: URL(string: "\(base)/tvtoken8/api/plugins/settings")!)
        setReq.httpMethod = "POST"
        setReq.setValue("application/json", forHTTPHeaderField: "Content-Type")
        setReq.httpBody = try JSONSerialization.data(withJSONObject: [
            "pluginId": "web-relay-fixture",
            "values": ["api_host": "https://tv-lan.example.invalid"]
        ])
        let (_, setResp) = try await session.data(for: setReq)
        XCTAssertEqual((setResp as? HTTPURLResponse)?.statusCode, 200)
        let targetPlugin = try XCTUnwrap(app.pluginSources.first(where: { $0.manifest.id == "web-relay-fixture" }))
        XCTAssertEqual(targetPlugin.setting("api_host"), "https://tv-lan.example.invalid")

        // (e) 通过手机伴侣上传本地音频文件到 Apple TV 沙箱
        var uploadReq = URLRequest(url: URL(string: "\(base)/tvtoken8/api/local/upload")!)
        uploadReq.httpMethod = "POST"
        uploadReq.setValue("test-demo.mp3", forHTTPHeaderField: "X-File-Name")
        uploadReq.httpBody = Data("ID3DUMMYAUDIO".utf8)
        let (_, uploadResp) = try await session.data(for: uploadReq)
        XCTAssertEqual((uploadResp as? HTTPURLResponse)?.statusCode, 200)
        let uploadedFile = root.appendingPathComponent("local/MusicFiles/test-demo.mp3")
        XCTAssertTrue(FileManager.default.fileExists(atPath: uploadedFile.path))

        // (f) 发起插件 webSignIn，由手机伴侣 API 提交 Cookie 闭环完成登录
        let loginTask = Task { await app.signIn(toSourceID: "web-relay-fixture") }
        for _ in 0..<200 where app.activeWebSignInRequest == nil {
            try await Task.sleep(nanoseconds: 10_000_000)
        }
        let activeReq = try XCTUnwrap(app.activeWebSignInRequest)

        var completeReq = URLRequest(url: URL(string: "\(base)/tvtoken8/api/signin/web-complete")!)
        completeReq.httpMethod = "POST"
        completeReq.setValue("application/json", forHTTPHeaderField: "Content-Type")
        completeReq.httpBody = try JSONSerialization.data(withJSONObject: [
            "requestId": activeReq.id,
            "cookie": "session_token=companion_ok_999"
        ])
        let (_, completeResp) = try await session.data(for: completeReq)
        XCTAssertEqual((completeResp as? HTTPURLResponse)?.statusCode, 200)

        await loginTask.value
        XCTAssertNil(app.activeWebSignInRequest)
        XCTAssertEqual(app.accountsBySource["web-relay-fixture"]?.name, "iPhone伴侣登录成功")

        // (g) 验证 iPhone 微信/相机扫码附带查询参数、大小写不敏感 Token、HEAD 预览、OPTIONS 预检与 /favicon.ico 均返回正常状态
        let (queryData, queryResp) = try await session.data(from: URL(string: "\(base)/TVTOKEN8?from=wechat&t=123")!)
        XCTAssertEqual((queryResp as? HTTPURLResponse)?.statusCode, 200)
        XCTAssertTrue((String(data: queryData, encoding: .utf8) ?? "").contains("MyGo Music"))

        var headReq = URLRequest(url: URL(string: "\(base)/tvtoken8")!)
        headReq.httpMethod = "HEAD"
        let (headData, headResp) = try await session.data(for: headReq)
        XCTAssertEqual((headResp as? HTTPURLResponse)?.statusCode, 200)
        XCTAssertTrue(headData.isEmpty)

        var optReq = URLRequest(url: URL(string: "\(base)/tvtoken8/api/status")!)
        optReq.httpMethod = "OPTIONS"
        let (_, optResp) = try await session.data(for: optReq)
        XCTAssertEqual((optResp as? HTTPURLResponse)?.statusCode, 204)

        let (_, favResp) = try await session.data(from: URL(string: "\(base)/favicon.ico")!)
        XCTAssertEqual((favResp as? HTTPURLResponse)?.statusCode, 200)

        // (h) 验证根路径浏览器访问返回配对码引导页，代理绝对 URI 解析与 chunked 解码均 100% 准确
        var rootReq = URLRequest(url: URL(string: "\(base)/")!)
        rootReq.setValue("text/html,application/xhtml+xml", forHTTPHeaderField: "Accept")
        let (rootData, rootResp) = try await session.data(for: rootReq)
        XCTAssertEqual((rootResp as? HTTPURLResponse)?.statusCode, 200)
        XCTAssertTrue((String(data: rootData, encoding: .utf8) ?? "").contains("配对码"))

        let parsedAbs = TVCompanionServer.parseRequestTarget("http://192.168.31.200:8790/69z6auqf?from=camera")
        XCTAssertEqual(parsedAbs.path, "/69z6auqf")
        XCTAssertEqual(parsedAbs.query, "from=camera")
        XCTAssertEqual(TVCompanionServer.matchTokenSubPath(normalizedPath: parsedAbs.path, expectedToken: "69z6auqf"), "/")

        let chunkedRaw = Data("5\r\nHello\r\n6\r\n World\r\n0\r\n\r\n".utf8)
        let decodedChunk = TVCompanionServer.decodeChunkedBody(chunkedRaw)
        XCTAssertEqual(decodedChunk?.complete, true)
        XCTAssertEqual(String(data: decodedChunk?.data ?? Data(), encoding: .utf8), "Hello World")

        // (i) 验证新增数据源切换 API
        var switchReq = URLRequest(url: URL(string: "\(base)/tvtoken8/api/sources/switch")!)
        switchReq.httpMethod = "POST"
        switchReq.setValue("application/json", forHTTPHeaderField: "Content-Type")
        switchReq.httpBody = try JSONSerialization.data(withJSONObject: ["sourceId": "web-relay-fixture"])
        let (_, switchResp) = try await session.data(for: switchReq)
        XCTAssertEqual((switchResp as? HTTPURLResponse)?.statusCode, 200)
        XCTAssertEqual(app.activeSourceID, "web-relay-fixture")
    }

    // MARK: - 3. 酷狗概念版（kugou-lite）tvOS 专项全链路端到端插件测试

    @MainActor
    func testKugouLitePluginEndToEndQRSignInBrowseSearchStreamAndLyrics() async throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent("tv-kugou-lite-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: root) }

        let pluginDir = root.appendingPathComponent("plugins/kugou-lite", isDirectory: true)
        try FileManager.default.createDirectory(at: pluginDir, withIntermediateDirectories: true)

        try """
        {
          "id": "kugou-lite",
          "name": "酷狗概念版",
          "version": "1.2.0",
          "main": "index.ts",
          "playback": "stream",
          "settings": [
            { "key": "preferred_quality", "label": "首选音质", "type": "text" }
          ],
          "permissions": {
            "network": ["kugou.example.invalid"]
          },
          "requestHeaders": [
            {
              "hosts": ["kugou.example.invalid"],
              "kinds": ["image", "audio"],
              "headers": { "X-Kugou-Client": "tvOS" }
            }
          ]
        }
        """.write(to: pluginDir.appendingPathComponent("plugin.json"), atomically: true, encoding: .utf8)

        // 使用 TypeScript 入口模拟酷狗概念版核心能力：大屏二维码登录、首页分区、搜索、无损流地址、逐字双语歌词、热评与防盗链请求头
        let kugouTS = #"""
        interface KGTrack {
            id: string;
            name: string;
            artists: { id: string; name: string }[];
            album: { id: string; name: string; imageUrl: string };
            duration: number;
        }

        const DEMO_TRACK: KGTrack = {
            id: "kg_hash_889900",
            name: "春日影 (Haruhikage)",
            artists: [{ id: "kg_ar_1", name: "MyGO!!!!!" }],
            album: {
                id: "kg_al_1",
                name: "迷星叫",
                imageUrl: "https://kugou.example.invalid/cover/haruhikage.jpg"
            },
            duration: 256000
        };

        export function account() {
            const token = host.storage.get("kugou_token");
            if (!token) return null;
            return { id: "kg_uid_2026", name: "酷狗概念版 VIP" };
        }

        export async function signIn() {
            host.signInPrompt({
                qr: "https://kugou.example.invalid/qr/login?key=kg_tv_2026",
                text: "请使用手机「酷狗概念版」扫码登录 Apple TV"
            });
            host.storage.set("kugou_token", "kg_tok_verified_2026");
            return { id: "kg_uid_2026", name: "酷狗概念版 VIP" };
        }

        export async function home() {
            return {
                title: "酷狗概念版",
                sections: [
                    {
                        title: "每日推荐",
                        tracks: [DEMO_TRACK]
                    },
                    {
                        title: "推荐歌单",
                        playlists: [
                            { id: "kg_pl_daily", name: "客厅 Hi-Fi 臻品母带", trackCount: 24 }
                        ]
                    }
                ]
            };
        }

        export async function search({ query, kind }: { query: string; kind: string }) {
            return {
                tracks: (query || "").includes("春日影") ? [DEMO_TRACK] : [],
                hasMore: false
            };
        }

        export async function stream({ id, quality }: { id: string; quality: string }) {
            return {
                url: `https://kugou.example.invalid/audio/${id}.flac`,
                type: "flac",
                quality: quality || "lossless",
                bitRate: 1024000,
                headers: { "Referer": "https://kugou.example.invalid/" }
            };
        }

        export async function lyrics({ id }: { id: string }) {
            return {
                lines: [
                    {
                        start: 1000,
                        end: 4500,
                        text: "眩しさに目を閉じた",
                        translation: "耀眼得让我闭上了双眼",
                        words: [
                            { start: 1000, end: 2000, text: "眩" },
                            { start: 2000, end: 3200, text: "しさに" },
                            { start: 3200, end: 4500, text: "目を閉じた" }
                        ]
                    }
                ]
            };
        }

        export async function comments({ trackId }: { trackId: string }) {
            return {
                total: 1,
                hasMore: false,
                comments: [
                    { id: "c1", author: "客厅发烧友", text: "在 Apple TV 大屏听春日影流光歌词绝了！", likes: 520 }
                ]
            };
        }
        """#
        try kugouTS.write(to: pluginDir.appendingPathComponent("index.ts"), atomically: true, encoding: .utf8)

        let app = AppModel(baseDataDir: root)
        XCTAssertTrue(app.pluginSources.contains(where: { $0.manifest.id == "kugou-lite" }), "酷狗概念版 TS 插件应被正确转译并加载")
        XCTAssertEqual(app.activeSourceID, "kugou-lite", "默认首选音源应命中酷狗概念版")

        let kugou = try XCTUnwrap(app.pluginSources.first(where: { $0.manifest.id == "kugou-lite" }))
        let initialAccount = try await kugou.account()
        XCTAssertNil(initialAccount, "登录前账号应为空")

        // 触发扫码登录并记录大屏二维码回调
        final class PromptBox: @unchecked Sendable {
            let lock = NSLock()
            var items: [SignInPrompt] = []
            func append(_ p: SignInPrompt) {
                lock.lock(); items.append(p); lock.unlock()
            }
            func first() -> SignInPrompt? {
                lock.lock(); defer { lock.unlock() }; return items.first
            }
        }
        let promptBox = PromptBox()
        kugou.onSignInPrompt = { prompt in
            promptBox.append(prompt)
        }
        let signedAccount = try await kugou.signIn()
        XCTAssertEqual(signedAccount?.name, "酷狗概念版 VIP")
        XCTAssertEqual(promptBox.first()?.qr, "https://kugou.example.invalid/qr/login?key=kg_tv_2026")
        XCTAssertTrue(promptBox.first()?.text?.contains("酷狗概念版") == true)

        // 验证首页分区、搜索、FLAC 无损流、逐字双语歌词、热评与自定义请求头
        let browse = try await kugou.home()
        XCTAssertEqual(browse.sections?.count, 2)
        XCTAssertEqual(browse.sections?.first?.tracks?.first?.name, "春日影 (Haruhikage)")

        let searchRes = try await kugou.search(query: "春日影", kind: .tracks, offset: 0)
        XCTAssertEqual(searchRes.tracks?.count, 1)

        let streamInfo = try await kugou.stream(id: "kg_hash_889900", quality: "lossless")
        XCTAssertEqual(streamInfo.type, "flac")
        XCTAssertEqual(streamInfo.bitRate, 1024000)

        let lyricDoc = try await kugou.lyrics(id: "kg_hash_889900")
        let parsed = LyricsEngine.fromSource(lyricDoc)
        XCTAssertEqual(parsed.count, 1)
        XCTAssertFalse(parsed[0].words.isEmpty, "酷狗逐字歌词应被解析为词级时间戳")
        XCTAssertEqual(parsed[0].translation, "耀眼得让我闭上了双眼")

        let commentsPage = try await kugou.comments(trackId: "kg_hash_889900", offset: 0)
        XCTAssertEqual(commentsPage.comments?.first?.author, "客厅发烧友")

        let headers = app.imageHeaders(for: URL(string: "https://kugou.example.invalid/cover/haruhikage.jpg")!)
        XCTAssertEqual(headers["X-Kugou-Client"], "tvOS")

        // 验证配合 TVStateBackupStore 灾备后酷狗登录态可完整恢复
        let suiteName = "com.egoist.mygomusic.kugou.tv.\(UUID().uuidString)"
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suiteName))
        defer { defaults.removePersistentDomain(forName: suiteName) }
        let backup = TVStateBackupStore(userDefaults: defaults)
        backup.saveSnapshot(baseDataDir: root, pluginsDir: app.pluginsDir, pluginDataDir: app.pluginDataDir)

        try FileManager.default.removeItem(at: app.pluginDataDir)
        let restored = backup.restoreIfNeeded(baseDataDir: root, pluginsDir: app.pluginsDir, pluginDataDir: app.pluginDataDir)
        XCTAssertTrue(restored.restoredPluginDataIDs.contains("kugou-lite"))

        let reloaded = try JSPluginSource(pluginDir: pluginDir, dataRootDir: app.pluginDataDir)
        let restoredAccount = try await reloaded.account()
        XCTAssertEqual(restoredAccount?.name, "酷狗概念版 VIP")
    }

    // MARK: - 4. tvOS 多行长歌词原子词元拆分与严格进度隔离测试

    func testDisplayWordsSplitsMultiCharCJKAndIsolatesSecondLineProgress() {
        // 模拟一条超长折两行日英混合歌词（含整段多字 CJK 词块与英文单词）
        let line = LyricLine(
            at: 10.0,
            end: 18.0,
            text: "散ることしか知らない春は 毎年冷たくあしらう Haruhikage",
            translation: "只懂得凋零的春天 每年都如此冷漠相待",
            words: [
                LyricWord(text: "散ることしか知らない春は ", start: 10.0, end: 14.0),
                LyricWord(text: "毎年冷たくあしらう ", start: 14.0, end: 17.0),
                LyricWord(text: "Haruhikage", start: 17.0, end: 18.0)
            ]
        )

        let atomic = LyricsEngine.displayWords(for: line)
        // 第一个多字 CJK 词块必须拆成单字原子词元，而英文单词 Haruhikage 保持完整
        XCTAssertEqual(atomic.last?.text, "Haruhikage")
        XCTAssertGreaterThan(atomic.count, 18, "多字 CJK 词组必须拆为单字原子单元以避免自跨两行")

        // 验证所有词元时间戳严格单调递增且覆盖 [10.0, 18.0]
        XCTAssertEqual(atomic.first?.start ?? -1, 10.0, accuracy: 0.001)
        XCTAssertEqual(atomic.last?.end ?? -1, 18.0, accuracy: 0.001)
        for i in 1..<atomic.count {
            XCTAssertGreaterThanOrEqual(atomic[i].start, atomic[i - 1].start)
            XCTAssertGreaterThanOrEqual(atomic[i].end, atomic[i].start)
        }

        // 歌曲播到 12.0s（处于前半句第 1 行中间）：后半句（>=14.0s，即第 2 行）所有字必须 100% 未点亮
        let posFirstLine: TimeInterval = 12.0
        let secondHalfWords = atomic.filter { $0.start >= 14.0 }
        XCTAssertFalse(secondHalfWords.isEmpty)
        for w in secondHalfWords {
            let motion = LyricsEngine.wordMotion(for: w, at: posFirstLine)
            XCTAssertEqual(motion.wipeProgress, 0.0, accuracy: 0.0001, "唱第 1 行时第 2 行词「\(w.text)」绝不可提前点亮")
        }

        // 歌曲播到 15.5s（处于后半句第 2 行中间）：前半句（<=14.0s）必须全部 100% 亮完，英文尾词（17.0s）尚未亮
        let posSecondLine: TimeInterval = 15.5
        for w in atomic.filter({ $0.end <= 14.0001 }) {
            XCTAssertEqual(LyricsEngine.wordMotion(for: w, at: posSecondLine).wipeProgress, 1.0, accuracy: 0.0001)
        }
        XCTAssertEqual(LyricsEngine.wordMotion(for: atomic.last!, at: posSecondLine).wipeProgress, 0.0, accuracy: 0.0001)
    }

    // MARK: - 5. Apple TV Top Shelf 快照、封面缓存清理与 Deep Link 路由测试

    func testTVTopShelfSnapshotRoundTripCoverCachingAndPruning() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("tv-topshelf-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: dir) }

        let oldCoverName = TVTopShelfSnapshotStore.coverFileName(for: "https://example.invalid/old.jpg")
        let keepCoverName = TVTopShelfSnapshotStore.coverFileName(for: "https://example.invalid/keep.jpg")

        let first = TVTopShelfSnapshot(
            sourceID: "kugou-lite",
            sourceName: "酷狗概念版",
            sections: [
                TVTopShelfSectionSnapshot(
                    id: "daily",
                    title: "每日推荐",
                    items: [
                        TVTopShelfEntrySnapshot(
                            id: "t1",
                            title: "春日影",
                            subtitle: "MyGO!!!!!",
                            kind: .track,
                            coverFileName: oldCoverName,
                            playbackProgress: 0.42,
                            playURL: TVTopShelfRoute.playTrack(sourceID: "kugou-lite", trackID: "t1", trackName: "春日影").toURL()?.absoluteString
                        )
                    ]
                )
            ]
        )
        XCTAssertTrue(
            TVTopShelfSnapshotStore.saveSnapshot(
                first,
                coverDataByFileName: [oldCoverName: Data("OLDJPG".utf8)],
                overrideDirectory: dir,
                notifySystem: false
            )
        )
        XCTAssertTrue(FileManager.default.fileExists(atPath: dir.appendingPathComponent("covers/\(oldCoverName)").path))

        // 更新快照为新封面，旧封面必须被自动清理
        let second = TVTopShelfSnapshot(
            sourceID: "kugou-lite",
            sourceName: "酷狗概念版",
            sections: [
                TVTopShelfSectionSnapshot(
                    id: "daily",
                    title: "每日推荐",
                    items: [
                        TVTopShelfEntrySnapshot(
                            id: "t2",
                            title: "碧天伴走",
                            subtitle: "MyGO!!!!!",
                            kind: .track,
                            coverFileName: keepCoverName,
                            playURL: TVTopShelfRoute.playTrack(sourceID: "kugou-lite", trackID: "t2", trackName: "碧天伴走").toURL()?.absoluteString
                        )
                    ]
                )
            ]
        )
        XCTAssertTrue(
            TVTopShelfSnapshotStore.saveSnapshot(
                second,
                coverDataByFileName: [keepCoverName: Data("NEWJPG".utf8)],
                overrideDirectory: dir,
                notifySystem: false
            )
        )

        let loaded = try XCTUnwrap(TVTopShelfSnapshotStore.loadSnapshot(overrideDirectory: dir))
        XCTAssertEqual(loaded.snapshot.sections.first?.items.first?.title, "碧天伴走")
        XCTAssertTrue(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(keepCoverName).path))
        XCTAssertFalse(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(oldCoverName).path), "过期封面应自动清理")
    }

    func testTopShelfDeepLinkRoutesParseRoundTrip() throws {
        let routes: [TVTopShelfRoute] = [
            .playTrack(sourceID: "kugou-lite", trackID: "kg_t1", trackName: "春日影"),
            .dailyMix(autoplay: true),
            .resumePlayback,
            .openLibrary(category: "liked"),
            .openPlaylist(sourceID: "kugou-lite", playlistID: "pl_1", name: "客厅 Hi-Fi"),
            .openAlbum(sourceID: "kugou-lite", albumID: "al_1", name: "迷星叫"),
            .openTab(tab: "settings", section: "companion")
        ]

        for route in routes {
            let url = try XCTUnwrap(route.toURL())
            let parsed = TVTopShelfRoute.parse(url: url)
            XCTAssertEqual(parsed, route, "Top Shelf Deep Link 编解码应 100% 还原: \(url.absoluteString)")
        }
    }

    // MARK: - 5. tvOS P0 + P1 体验修复专项回归测试

    func testDiscoverThemeArtworkDistributesPalettesAndSemanticSymbolsWithoutExploreTag() {
        XCTAssertEqual(TVNavIconKind.discover.badgeTag, "", "无封面通用发现卡片不应展示突兀英文 EXPLORE 角标")
        XCTAssertEqual(TVNavIconKind.themePalettes.count, 12, "应内置 12 套 Apple Music 低饱和渐变色盘")

        let sampleThemes: [(title: String, subtitle: String?, expectedSymbol: String)] = [
            ("嘻哈新势力", "刺激你的肾上腺，嘻哈说唱最前线", "flame.fill"),
            ("国风之韵", "国风歌曲每日更新", "leaf.fill"),
            ("心潮澎湃", "前方高能！每一个细胞都在躁动", "bolt.fill"),
            ("韩系流行订制", "韩语歌曲私人个性化订制", "globe.asia.australia.fill"),
            ("最强男声精选", "宝藏男声等你挖掘", "heart.circle.fill"),
            ("网络弄潮儿", "网络流行热歌", "headphones"),
            ("粤听越有味", "粤语歌曲私人个性化订制", "opticaldisc.fill"),
            ("乐队精选推荐", "魅力四射乐队推荐", "guitars.fill"),
            ("民谣乡村 club", "诗和远方", "music.mic"),
            ("和世界请个假", "夜深了就爱胡思乱想", "moon.stars.fill"),
            ("经典留声机", "经典老歌回味", "opticaldisc.fill"),
            ("整装出发", "上班路上好音乐", "figure.run"),
            ("咖啡馆下午茶", "慵懒爵士放松", "cup.and.saucer.fill"),
            ("公路自驾游", "车载旅途伴侣", "car.fill"),
            ("书房专注学习", "高效工作与读书", "book.fill")
        ]

        var paletteIndices = Set<Int>()
        for item in sampleThemes {
            let first = TVNavIconKind.resolveThemeArtwork(
                page: "theme/\(item.title)",
                title: item.title,
                subtitle: item.subtitle
            )
            let second = TVNavIconKind.resolveThemeArtwork(
                page: "theme/\(item.title)",
                title: item.title,
                subtitle: item.subtitle
            )
            XCTAssertEqual(first, second, "同一主题的色盘与图标解析必须确定性稳定")
            XCTAssertTrue(first.usesDynamicPalette, "\(item.title) 应使用 12 色动态主题盘")
            XCTAssertEqual(first.symbol, item.expectedSymbol, "\(item.title) 应匹配语义图标 \(item.expectedSymbol)")
            paletteIndices.insert(first.paletteIndex)
        }

        XCTAssertGreaterThanOrEqual(paletteIndices.count, 7, "15 个发现主题应自然分散至至少 7 种以上不同色盘，避免整屏撞色")

        // 核心品牌入口仍保留专属固定语义色与图标
        let chart = TVNavIconKind.resolveThemeArtwork(page: "charts", title: "排行榜", navigationIcon: "chart")
        XCTAssertFalse(chart.usesDynamicPalette)
        XCTAssertEqual(chart.symbol, "chart.bar.fill")
        let audiobook = TVNavIconKind.resolveThemeArtwork(page: "audiobooks", title: "有声书", navigationIcon: "podcast")
        XCTAssertFalse(audiobook.usesDynamicPalette)
        XCTAssertEqual(audiobook.symbol, "book.closed.fill")
    }

    func testTVPlaybackHelperSkipsUnavailableTracks() {
        let album = Album(id: "al1", name: "测试专辑")
        let unavailable1 = Track(id: "t1", name: "VIP 曲目 1", album: album, unavailable: true)
        let unavailable2 = Track(id: "t2", name: "VIP 曲目 2", album: album, unavailable: true)
        let playable = Track(id: "t3", name: "可播曲目", album: album, unavailable: false)

        XCTAssertFalse(TVPlaybackHelper.hasPlayableTracks([]))
        XCTAssertNil(TVPlaybackHelper.firstPlayableIndex(in: []))
        XCTAssertFalse(TVPlaybackHelper.hasPlayableTracks([unavailable1, unavailable2]))
        XCTAssertNil(TVPlaybackHelper.firstPlayableIndex(in: [unavailable1, unavailable2]))
        XCTAssertTrue(TVPlaybackHelper.hasPlayableTracks([unavailable1, playable, unavailable2]))
        XCTAssertEqual(TVPlaybackHelper.firstPlayableIndex(in: [unavailable1, playable, unavailable2]), 1)
    }

    func testKugouSelectSettingOptionsDecodeAndMatchDefaultEmptyValue() throws {
        let json = """
        [
          {
            "key": "platform",
            "label": "Protocol",
            "type": "select",
            "options": [
              { "value": "", "label": "Kugou Concept (default)" },
              { "value": "standard", "label": "Kugou Music" }
            ]
          },
          {
            "key": "autoVip",
            "label": "Daily free VIP",
            "type": "select",
            "options": [
              { "value": "", "label": "On (default)" },
              { "value": "0", "label": "Off" }
            ]
          }
        ]
        """
        let specs = try JSONDecoder().decode([PluginSettingSpec].self, from: Data(json.utf8))
        XCTAssertEqual(specs.count, 2)
        XCTAssertEqual(specs[0].type, "select")
        XCTAssertEqual(specs[0].options?.map(\.value), ["", "standard"])
        XCTAssertEqual(specs[1].options?.map(\.value), ["", "0"])
    }

    // MARK: - 6. Top Shelf 三大展示模式、流光海报合成与配置持久化测试

    func testTopShelfSnapshotV2DecodesLegacyJSONAndPreservesHeroAndWallpaperFiles() throws {
        // 1. 兼容旧版 v1 快照 JSON（无 style / contentFeed / wallpaper 字段）
        let legacyJSON = """
        {
          "version": 1,
          "updatedAt": 1700000000,
          "sourceID": "kugou-lite",
          "sourceName": "酷狗概念版",
          "sections": []
        }
        """
        let legacy = try JSONDecoder().decode(TVTopShelfSnapshot.self, from: Data(legacyJSON.utf8))
        XCTAssertEqual(legacy.style, .gallery)
        XCTAssertEqual(legacy.contentFeed, .smartMix)
        XCTAssertEqual(legacy.wallpaper, .prismLight)

        // 2. 新版 v2 快照落盘同时保留 cover / hero / customWallpaper 三类缓存文件并清理未引用旧文件
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("topshelf-v2-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: dir) }

        let coverFile = TVTopShelfSnapshotStore.coverFileName(for: "https://example.invalid/c1.jpg")
        let heroFile = TVTopShelfSnapshotStore.heroFileName(for: "https://example.invalid/c1.jpg")
        let wallFile = TVTopShelfSnapshotStore.wallpaperFileName(for: "https://example.invalid/c1.jpg")
        let staleFile = "cover_stale.jpg"

        let snap = TVTopShelfSnapshot(
            sourceID: "kugou-lite",
            sourceName: "酷狗概念版",
            style: .carousel,
            contentFeed: .albumsAndPlaylists,
            wallpaper: .nowPlayingArtwork,
            customWallpaperFileName: wallFile,
            sections: [
                TVTopShelfSectionSnapshot(
                    id: "albums",
                    title: "专辑",
                    items: [
                        TVTopShelfEntrySnapshot(
                            id: "al:1",
                            title: "迷星叫",
                            subtitle: "MyGO!!!!!",
                            contextTitle: "专辑 · 酷狗概念版",
                            kind: .album,
                            coverFileName: coverFile,
                            heroImageFileName: heroFile,
                            durationSeconds: 248
                        )
                    ]
                )
            ]
        )

        let coversDir = dir.appendingPathComponent("covers", isDirectory: true)
        try FileManager.default.createDirectory(at: coversDir, withIntermediateDirectories: true)
        try Data("STALE".utf8).write(to: coversDir.appendingPathComponent(staleFile))

        XCTAssertTrue(
            TVTopShelfSnapshotStore.saveSnapshot(
                snap,
                coverDataByFileName: [
                    coverFile: Data("COVER".utf8),
                    heroFile: Data("HERO".utf8),
                    wallFile: Data("WALL".utf8)
                ],
                overrideDirectory: dir,
                notifySystem: false
            )
        )

        let loaded = try XCTUnwrap(TVTopShelfSnapshotStore.loadSnapshot(overrideDirectory: dir))
        XCTAssertEqual(loaded.snapshot.style, .carousel)
        XCTAssertEqual(loaded.snapshot.contentFeed, .albumsAndPlaylists)
        XCTAssertEqual(loaded.snapshot.wallpaper, .nowPlayingArtwork)
        XCTAssertEqual(loaded.snapshot.customWallpaperFileName, wallFile)
        XCTAssertTrue(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(coverFile).path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(heroFile).path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(wallFile).path))
        XCTAssertFalse(FileManager.default.fileExists(atPath: loaded.coversDir.appendingPathComponent(staleFile).path))
    }

    func testTopShelfArtworkComposerGenerates16x9HeroAndWideWallpaperFromSquareCover() throws {
        // 构造一张 256×256 测试专辑封面 JPEG
        let cs = CGColorSpaceCreateDeviceRGB()
        let ctx = try XCTUnwrap(CGContext(
            data: nil, width: 256, height: 256, bitsPerComponent: 8, bytesPerRow: 0,
            space: cs, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        ctx.setFillColor(red: 0.90, green: 0.22, blue: 0.36, alpha: 1.0)
        ctx.fill(CGRect(x: 0, y: 0, width: 256, height: 256))
        ctx.setFillColor(red: 0.16, green: 0.54, blue: 0.94, alpha: 1.0)
        ctx.fillEllipse(in: CGRect(x: 40, y: 40, width: 176, height: 176))
        let cg = try XCTUnwrap(ctx.makeImage())
        let rawData = NSMutableData()
        let dest = try XCTUnwrap(CGImageDestinationCreateWithData(rawData, "public.jpeg" as CFString, 1, nil))
        CGImageDestinationAddImage(dest, cg, nil)
        XCTAssertTrue(CGImageDestinationFinalize(dest))

        let heroData = try XCTUnwrap(TVTopShelfArtworkComposer.composeCarouselHero(from: rawData as Data, width: 960, height: 540))
        let heroSrc = try XCTUnwrap(CGImageSourceCreateWithData(heroData as CFData, nil))
        let heroImg = try XCTUnwrap(CGImageSourceCreateImageAtIndex(heroSrc, 0, nil))
        XCTAssertEqual(heroImg.width, 960)
        XCTAssertEqual(heroImg.height, 540)

        let wallData = try XCTUnwrap(TVTopShelfArtworkComposer.composeNowPlayingWideWallpaper(from: rawData as Data, width: 1160, height: 360))
        let wallSrc = try XCTUnwrap(CGImageSourceCreateWithData(wallData as CFData, nil))
        let wallImg = try XCTUnwrap(CGImageSourceCreateImageAtIndex(wallSrc, 0, nil))
        XCTAssertEqual(wallImg.width, 1160)
        XCTAssertEqual(wallImg.height, 360)
    }

    func testAppSettingsDecodesTopShelfDefaultsFromLegacyPayload() throws {
        let decoded = try JSONDecoder().decode(AppSettings.self, from: Data("{}".utf8))
        XCTAssertEqual(decoded.tvTopShelfStyle, .gallery)
        XCTAssertEqual(decoded.tvTopShelfContentFeed, .smartMix)
        XCTAssertEqual(decoded.tvTopShelfWallpaper, .prismLight)
    }

    // MARK: - 7. iOS ↔ Apple TV 扫码直连同步、无损分级与歌手构图分析回归测试

    @MainActor
    func testCompanionSyncEndToEndTransferPreservesTVTopShelfAndBlocksPathTraversal() async throws {
        // 1. 端点与深链解析校验
        let rawEndpoint = "http://192.168.31.200:8790/abc12345/"
        XCTAssertEqual(
            TVCompanionSyncService.extractCompanionEndpoint(from: rawEndpoint),
            "http://192.168.31.200:8790/abc12345"
        )
        let deepLink = try XCTUnwrap(TVCompanionSyncService.makeDeepLinkURL(forCompanionEndpoint: "http://192.168.31.200:8790/abc12345"))
        XCTAssertEqual(
            TVCompanionSyncService.extractCompanionEndpoint(from: deepLink.absoluteString),
            "http://192.168.31.200:8790/abc12345"
        )
        XCTAssertNil(TVCompanionSyncService.sanitizedRelativePath("../evil.js"))
        XCTAssertNil(TVCompanionSyncService.sanitizedRelativePath("sub/../../escape.json"))
        XCTAssertEqual(TVCompanionSyncService.sanitizedRelativePath("locales/zh-CN.json"), "locales/zh-CN.json")

        // 2. 准备模拟 iPhone（源）与 Apple TV（目标）两个隔离沙箱目录
        let phoneDir = FileManager.default.temporaryDirectory.appendingPathComponent("mygo-sync-phone-\(UUID().uuidString)", isDirectory: true)
        let tvDir = FileManager.default.temporaryDirectory.appendingPathComponent("mygo-sync-tv-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: phoneDir, withIntermediateDirectories: true)
        try FileManager.default.createDirectory(at: tvDir, withIntermediateDirectories: true)
        defer {
            try? FileManager.default.removeItem(at: phoneDir)
            try? FileManager.default.removeItem(at: tvDir)
        }

        let phoneApp = AppModel(baseDataDir: phoneDir)
        let tvApp = AppModel(baseDataDir: tvDir)

        // 在模拟 iPhone 端安装一个真实插件并写入登录态与偏好
        let pluginFolder = phoneApp.pluginsDir.appendingPathComponent("sync-test-src", isDirectory: true)
        try FileManager.default.createDirectory(at: pluginFolder, withIntermediateDirectories: true)
        let manifestJSON = #"{"id":"sync-test-src","name":"同步测试源","version":"2.0.0","main":"index.js"}"#
        let indexJS = #"module.exports = { account: () => ({ id: "u1", name: "iPhone VIP 会员" }), browse: () => ({ sections: [] }) };"#
        try Data(manifestJSON.utf8).write(to: pluginFolder.appendingPathComponent("plugin.json"))
        try Data(indexJS.utf8).write(to: pluginFolder.appendingPathComponent("index.js"))

        let phonePluginDataDir = phoneApp.pluginDataDir.appendingPathComponent("sync-test-src", isDirectory: true)
        try FileManager.default.createDirectory(at: phonePluginDataDir, withIntermediateDirectories: true)
        try Data(#"{"region":"cn"}"#.utf8).write(to: phonePluginDataDir.appendingPathComponent("settings.json"))
        try Data(#"{"token":"secret_demo_cookie"}"#.utf8).write(to: phonePluginDataDir.appendingPathComponent("storage.json"))
        try Data(#"{"hosts":["api.example.com"]}"#.utf8).write(to: phonePluginDataDir.appendingPathComponent("granted.json"))

        phoneApp.reloadPlugins()
        phoneApp.switchSource(to: "sync-test-src")
        phoneApp.settings.wifiQuality = .lossless
        phoneApp.settings.accentPreset = .glacierBlue
        phoneApp.settings.stageStyle = .partita

        // 在模拟 Apple TV 端提前配置好专属 Top Shelf 偏好，验证同步不会将其覆盖
        tvApp.settings.tvTopShelfStyle = .carousel
        tvApp.settings.tvTopShelfContentFeed = .likedSongs
        tvApp.settings.tvTopShelfWallpaper = .mygoVinyl

        // 3. 启动真实 Apple TV 手机伴侣 HTTP 服务
        let server = TVCompanionServer(app: tvApp)
        XCTAssertTrue(server.start(preferredPort: 0, customToken: "sync9988"))
        defer { server.stop() }
        let endpoint = "http://127.0.0.1:\(server.status.port)/sync9988"

        // 4. 模拟 iOS 客户端先握手，再打包并推送至 Apple TV
        let remoteStatus = try await TVCompanionSyncClient.fetchStatus(endpoint: endpoint)
        XCTAssertTrue(remoteStatus.supportsAppSync)

        let payload = try TVCompanionSyncService.buildPayload(
            from: phoneApp,
            options: TVCompanionSyncOptions(
                includePlugins: true,
                includePluginCredentials: true,
                includeSettings: true,
                includePlaybackSession: false
            ),
            deviceName: "测试 iPhone 18 Pro"
        )
        let report = try await TVCompanionSyncClient.pushSyncPayload(payload, to: endpoint)
        XCTAssertTrue(report.ok)
        XCTAssertEqual(report.syncedPluginIDs, ["sync-test-src"])
        XCTAssertEqual(report.syncedCredentialIDs, ["sync-test-src"])
        XCTAssertTrue(report.appliedSettings)
        XCTAssertEqual(report.switchedSourceID, "sync-test-src")

        // 5. 验证 Apple TV 端已落盘加载插件与登录凭据，且专属 Top Shelf 设置丝毫未损
        XCTAssertNotNil(tvApp.source(forID: "sync-test-src"))
        let tvStorage = try Data(contentsOf: tvApp.pluginDataDir.appendingPathComponent("sync-test-src/storage.json"))
        XCTAssertEqual(String(data: tvStorage, encoding: .utf8), #"{"token":"secret_demo_cookie"}"#)
        XCTAssertEqual(tvApp.settings.accentPreset, .glacierBlue)
        XCTAssertEqual(tvApp.settings.stageStyle, .partita)
        XCTAssertEqual(tvApp.settings.tvTopShelfStyle, .carousel, "同步绝不能覆盖 Apple TV 专属 Top Shelf 样式")
        XCTAssertEqual(tvApp.settings.tvTopShelfContentFeed, .likedSongs)
        XCTAssertEqual(tvApp.settings.tvTopShelfWallpaper, .mygoVinyl)

        // 6. 验证恶意目录穿越同步包会被服务端拒绝
        let malicious = TVCompanionSyncPayload(
            sourceDeviceName: "Evil",
            options: TVCompanionSyncOptions(includePlugins: true, includePluginCredentials: false, includeSettings: false, includePlaybackSession: false),
            plugins: [
                TVCompanionSyncedPluginArchive(
                    id: "bad-src",
                    name: "Bad",
                    files: [
                        TVCompanionSyncedFile(relativePath: "plugin.json", data: Data("{}".utf8)),
                        TVCompanionSyncedFile(relativePath: "../escape.js", data: Data("boom".utf8))
                    ]
                )
            ]
        )
        do {
            _ = try await TVCompanionSyncClient.pushSyncPayload(malicious, to: endpoint)
            XCTFail("含路径穿越的同步包必须被拦截")
        } catch {
            // 预期拦截成功
        }
    }

    func testAudioSignalPathHiResAndLosslessTierDetection() {
        let hiRes = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "直连流",
            codecFormat: "FLAC",
            qualityTier: "高解析度无损",
            isLossless: true,
            sampleRateHz: 96_000,
            bitDepth: 24,
            transitionMode: "无缝播放",
            outputDeviceName: "Apple TV HDMI",
            outputPortType: "HDMI"
        )
        XCTAssertTrue(hiRes.isHiResLossless)
        XCTAssertEqual(hiRes.sampleSpecLabel, "24-bit / 96 kHz")

        let cdLossless = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "直连流",
            codecFormat: "FLAC",
            qualityTier: "无损",
            isLossless: true,
            sampleRateHz: 44_100,
            bitDepth: 16,
            transitionMode: "无缝播放",
            outputDeviceName: "Apple TV HDMI",
            outputPortType: "HDMI"
        )
        XCTAssertFalse(cdLossless.isHiResLossless)
        XCTAssertEqual(cdLossless.sampleSpecLabel, "16-bit / 44.1 kHz")

        let standard = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "直连流",
            codecFormat: "MP3",
            qualityTier: "高品",
            isLossless: false,
            sampleRateHz: 44_100,
            bitDepth: 16,
            transitionMode: "无缝播放",
            outputDeviceName: "Apple TV HDMI",
            outputPortType: "HDMI"
        )
        XCTAssertFalse(standard.isLossless)
        XCTAssertFalse(standard.isHiResLossless)
    }

    func testArtistHeroAnalyzerDetectsDarkStudioAndResolvesAllFourLayoutModes() throws {
        // 1. 验证 4 种头图形态决策纯函数
        XCTAssertEqual(
            TVArtistHeroAnalysis.resolveLayoutMode(hasArtistPortrait: true, artistAspectRatio: 1.78, albumArtworkCount: 3),
            .cinematicWide
        )
        XCTAssertEqual(
            TVArtistHeroAnalysis.resolveLayoutMode(hasArtistPortrait: true, artistAspectRatio: 1.0, albumArtworkCount: 3),
            .editorialPortrait
        )
        XCTAssertEqual(
            TVArtistHeroAnalysis.resolveLayoutMode(hasArtistPortrait: false, artistAspectRatio: nil, albumArtworkCount: 2),
            .vinylCollage
        )
        XCTAssertEqual(
            TVArtistHeroAnalysis.resolveLayoutMode(hasArtistPortrait: false, artistAspectRatio: nil, albumArtworkCount: 0),
            .monogramStage
        )

        // 2. 构造极暗棚拍 1:1 图像，确认触发轮廓背光 isDarkStudioPortrait
        let cs = CGColorSpaceCreateDeviceRGB()
        let darkCtx = try XCTUnwrap(CGContext(
            data: nil, width: 128, height: 128, bitsPerComponent: 8, bytesPerRow: 0,
            space: cs, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        darkCtx.setFillColor(red: 0.03, green: 0.03, blue: 0.04, alpha: 1.0)
        darkCtx.fill(CGRect(x: 0, y: 0, width: 128, height: 128))
        let darkImg = try XCTUnwrap(darkCtx.makeImage())
        let darkAnalysis = TVArtistArtworkAnalyzer.analyzeCGImage(darkImg)
        XCTAssertTrue(darkAnalysis.isDarkStudioPortrait)
        XCTAssertEqual(darkAnalysis.aspectRatio, 1.0, accuracy: 0.01)

        // 3. 构造纯白亮底 1:1 棚拍图，确认触发 isBrightStudioPortrait 与 isLowSaturationPortrait，且左缘色被安全压阶
        let whiteCtx = try XCTUnwrap(CGContext(
            data: nil, width: 128, height: 128, bitsPerComponent: 8, bytesPerRow: 0,
            space: cs, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        whiteCtx.setFillColor(red: 0.96, green: 0.96, blue: 0.97, alpha: 1.0)
        whiteCtx.fill(CGRect(x: 0, y: 0, width: 128, height: 128))
        let whiteImg = try XCTUnwrap(whiteCtx.makeImage())
        let whiteAnalysis = TVArtistArtworkAnalyzer.analyzeCGImage(whiteImg)
        XCTAssertFalse(whiteAnalysis.isDarkStudioPortrait)
        XCTAssertTrue(whiteAnalysis.isBrightStudioPortrait)
        XCTAssertTrue(whiteAnalysis.isLowSaturationPortrait)
        let midEdge = try XCTUnwrap(whiteAnalysis.leftEdgeMidRGB)
        let midLum = 0.2126 * midEdge.r + 0.7152 * midEdge.g + 0.0722 * midEdge.b
        XCTAssertLessThanOrEqual(midLum, 0.43, "纯白左边缘延展色必须经过影院压阶，避免左半屏发白降低文字对比度")

        // 4. 构造「视觉顶部红、中部绿、底部蓝」三段测试图，验证三段左边缘色采样坐标系上下方向 100% 准确
        let bandCtx = try XCTUnwrap(CGContext(
            data: nil, width: 120, height: 120, bitsPerComponent: 8, bytesPerRow: 0,
            space: cs, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        // CoreGraphics 绘图坐标 y=0 在底部：画底段蓝(0..40)、中段绿(40..80)、顶段红(80..120)
        bandCtx.setFillColor(red: 0.05, green: 0.10, blue: 0.85, alpha: 1.0)
        bandCtx.fill(CGRect(x: 0, y: 0, width: 120, height: 40))
        bandCtx.setFillColor(red: 0.05, green: 0.80, blue: 0.10, alpha: 1.0)
        bandCtx.fill(CGRect(x: 0, y: 40, width: 120, height: 40))
        bandCtx.setFillColor(red: 0.85, green: 0.05, blue: 0.08, alpha: 1.0)
        bandCtx.fill(CGRect(x: 0, y: 80, width: 120, height: 40))
        let bandImg = try XCTUnwrap(bandCtx.makeImage())
        let bandAnalysis = TVArtistArtworkAnalyzer.analyzeCGImage(bandImg)
        let topRGB = try XCTUnwrap(bandAnalysis.leftEdgeTopRGB)
        let midRGB = try XCTUnwrap(bandAnalysis.leftEdgeMidRGB)
        let botRGB = try XCTUnwrap(bandAnalysis.leftEdgeBottomRGB)
        XCTAssertGreaterThan(topRGB.r, topRGB.b * 2.0, "视觉顶段应采样到红色")
        XCTAssertGreaterThan(midRGB.g, midRGB.r * 2.0, "视觉中段应采样到绿色")
        XCTAssertGreaterThan(botRGB.b, botRGB.r * 2.0, "视觉底段应采样到蓝色")
    }

    func testArtworkCacheHighResCDNUpgradeAndFallbackSafety() {
        // 1. 酷狗 /400/ 歌手与专辑图在大屏 1080 请求下自动升级到 /1080/（保留尺寸段）
        XCTAssertEqual(
            TVArtworkCache.upgradedHighResURL(
                for: "https://imge.kugou.com/uploadpic/softhead/400/20230710/demo.jpg",
                targetPixelSize: 1080
            ),
            "https://imge.kugou.com/uploadpic/softhead/1080/20230710/demo.jpg"
        )
        XCTAssertEqual(
            TVArtworkCache.upgradedHighResURL(
                for: "https://imge.kugou.com/stdmusic/400/20260227/cover.jpg",
                targetPixelSize: 1080
            ),
            "https://imge.kugou.com/stdmusic/1080/20260227/cover.jpg"
        )
        // 小图请求与已是 1080 的链接不误改写
        XCTAssertNil(
            TVArtworkCache.upgradedHighResURL(
                for: "https://imge.kugou.com/uploadpic/softhead/400/20230710/demo.jpg",
                targetPixelSize: 400
            )
        )
        XCTAssertNil(
            TVArtworkCache.upgradedHighResURL(
                for: "https://imge.kugou.com/uploadpic/softhead/1080/20230710/demo.jpg",
                targetPixelSize: 1080
            )
        )

        // 2. 网易云音乐 param=WxH 升级
        XCTAssertEqual(
            TVArtworkCache.upgradedHighResURL(
                for: "https://p2.music.126.net/xyz/10995116.jpg?param=300y300",
                targetPixelSize: 1080
            ),
            "https://p2.music.126.net/xyz/10995116.jpg?param=1080y1080"
        )

        // 3. QQ 音乐 T001R/T002R 升级
        XCTAssertEqual(
            TVArtworkCache.upgradedHighResURL(
                for: "https://y.gtimg.cn/music/photo_new/T001R300x300M000002J4UUk29y8BY.jpg",
                targetPixelSize: 1080
            ),
            "https://y.gtimg.cn/music/photo_new/T001R800x800M000002J4UUk29y8BY.jpg"
        )

        // 4. 未知域名原样返回 nil，确保零副作用
        XCTAssertNil(
            TVArtworkCache.upgradedHighResURL(
                for: "https://cdn.example.com/uploadpic/softhead/400/a.jpg",
                targetPixelSize: 1080
            )
        )
    }

    func testTVIdleTimerAndChromeAutoHidePolicies() {
        // 防休眠策略：仅前台活跃 + 播放中 + 处于封面/歌词/律动主视觉时常亮
        XCTAssertTrue(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .cover, isSceneActive: true))
        XCTAssertTrue(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .lyrics, isSceneActive: true))
        XCTAssertTrue(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .stage, isSceneActive: true))
        XCTAssertFalse(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .queue, isSceneActive: true))
        XCTAssertFalse(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .comments, isSceneActive: true))
        XCTAssertFalse(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: false, isOnNowPlayingSurface: true, activePane: .stage, isSceneActive: true))
        XCTAssertFalse(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: false, activePane: .stage, isSceneActive: true))
        XCTAssertFalse(TVIdleTimerPolicy.shouldDisableIdleTimer(isPlaying: true, isOnNowPlayingSurface: true, activePane: .stage, isSceneActive: false))

        // 全屏自动隐退策略：仅全屏模态 + 律动模式 + 播放中触发
        XCTAssertTrue(TVNowPlayingChromePolicy.shouldAutoHideChrome(isFullScreenModal: true, pane: .stage, isPlaying: true))
        XCTAssertFalse(TVNowPlayingChromePolicy.shouldAutoHideChrome(isFullScreenModal: false, pane: .stage, isPlaying: true))
        XCTAssertFalse(TVNowPlayingChromePolicy.shouldAutoHideChrome(isFullScreenModal: true, pane: .lyrics, isPlaying: true))
        XCTAssertFalse(TVNowPlayingChromePolicy.shouldAutoHideChrome(isFullScreenModal: true, pane: .cover, isPlaying: true))
        XCTAssertFalse(TVNowPlayingChromePolicy.shouldAutoHideChrome(isFullScreenModal: true, pane: .stage, isPlaying: false))
    }

    @MainActor
    func testArtworkCacheBestAvailableCrossTierMemoryHit() {
        let url = "https://imge.kugou.com/stdmusic/{size}/20261226/cross_tier_unit_test.jpg"
        #if canImport(UIKit)
        let img = UIImage()
        #elseif canImport(AppKit)
        let img = NSImage(size: NSSize(width: 10, height: 10))
        #endif
        TVArtworkCache.shared.storeMemoryImageForTesting(img, rawURLString: url, pixelSize: 480)

        let fallbackHit = TVArtworkCache.shared.cachedBestAvailableImage(rawURLString: url, preferredPixelSize: 800)
        XCTAssertNotNil(fallbackHit, "请求 800 档时应瞬间命中内存中的 480 档作为零延迟占位")
        XCTAssertEqual(fallbackHit?.exact, false)

        let exactHit = TVArtworkCache.shared.cachedBestAvailableImage(rawURLString: url, preferredPixelSize: 480)
        XCTAssertNotNil(exactHit)
        XCTAssertEqual(exactHit?.exact, true)
    }

    func testTVNowPlayingFocusUpPolicyPreventsJumpingOverControlsToTopTabBar() {
        // 1. 封面模式：无论是否从全屏键按 ↑ 或右栏标志位如何，均优先落到主播放/暂停键
        XCTAssertEqual(
            TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                isFullScreenToggle: false,
                pane: .cover,
                rightPaneHasFocusableContent: false
            ),
            .coverPrimaryPlay
        )
        XCTAssertEqual(
            TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                isFullScreenToggle: true,
                pane: .cover,
                rightPaneHasFocusableContent: true
            ),
            .coverPrimaryPlay
        )

        // 2. 双栏模式：全屏键按 ↑ 或右栏无内容时，落到左栏主播放/暂停键；有内容时交还系统进入右栏
        for pane: TVNowPlayingView.Pane in [.lyrics, .queue, .comments] {
            XCTAssertEqual(
                TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                    isFullScreenToggle: true,
                    pane: pane,
                    rightPaneHasFocusableContent: true
                ),
                .compactPrimaryPlay
            )
            XCTAssertEqual(
                TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                    isFullScreenToggle: false,
                    pane: pane,
                    rightPaneHasFocusableContent: false
                ),
                .compactPrimaryPlay
            )
            XCTAssertEqual(
                TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                    isFullScreenToggle: false,
                    pane: pane,
                    rightPaneHasFocusableContent: true
                ),
                .systemDefault
            )
        }

        // 3. 律动模式：保持系统默认聚焦行为
        XCTAssertEqual(
            TVNowPlayingFocusPolicy.resolveUpTargetFromBottomBar(
                isFullScreenToggle: false,
                pane: .stage,
                rightPaneHasFocusableContent: false
            ),
            .systemDefault
        )

        // 4. 全屏律动有弹层或详情导航时不得自动隐退外围控制栏
        XCTAssertFalse(
            TVNowPlayingChromePolicy.shouldAutoHideChrome(
                isFullScreenModal: true,
                pane: .stage,
                isPlaying: true,
                hasOverlayOrDetail: true
            )
        )
    }
}
