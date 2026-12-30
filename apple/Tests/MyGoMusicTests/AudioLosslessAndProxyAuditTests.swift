import AVFoundation
import XCTest
@testable import MyGoMusicCore

final class AudioLosslessAndProxyAuditTests: XCTestCase {

    // 构造合法的 34 字节 FLAC STREAMINFO 块
    private static func makeFLACStreamInfo34(sampleRate: Int, bitDepth: Int, channels: Int = 2) -> [UInt8] {
        var s = [UInt8](repeating: 0, count: 34)
        let bpsMinus1 = bitDepth - 1
        let chMinus1 = channels - 1
        s[10] = UInt8((sampleRate >> 12) & 0xFF)
        s[11] = UInt8((sampleRate >> 4) & 0xFF)
        s[12] = UInt8(((sampleRate & 0x0F) << 4) | ((chMinus1 & 0x07) << 1) | ((bpsMinus1 >> 4) & 0x01))
        s[13] = UInt8((bpsMinus1 & 0x0F) << 4)
        return s
    }

    private static func appendUInt32LE(_ val: UInt32, to buf: inout [UInt8]) {
        buf.append(UInt8(val & 0xFF))
        buf.append(UInt8((val >> 8) & 0xFF))
        buf.append(UInt8((val >> 16) & 0xFF))
        buf.append(UInt8((val >> 24) & 0xFF))
    }

    private static func appendUInt32BE(_ val: UInt32, to buf: inout [UInt8]) {
        buf.append(UInt8((val >> 24) & 0xFF))
        buf.append(UInt8((val >> 16) & 0xFF))
        buf.append(UInt8((val >> 8) & 0xFF))
        buf.append(UInt8(val & 0xFF))
    }

    func testFLACStreamInfoHandlesID3v2PrefixAndMagicCookies() throws {
        let info96_24 = Self.makeFLACStreamInfo34(sampleRate: 96_000, bitDepth: 24)
        var flacHeader: [UInt8] = [0x66, 0x4C, 0x61, 0x43, 0x80, 0x00, 0x00, 0x22]
        flacHeader.append(contentsOf: info96_24)

        // 1. 裸 fLaC 文件头 + ID3v2 前置标签（长度 16 字节）
        var id3: [UInt8] = [0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10]
        id3.append(contentsOf: [UInt8](repeating: 0, count: 16))
        id3.append(contentsOf: flacHeader)

        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("id3-flac-\(UUID().uuidString).flac")
        defer { try? FileManager.default.removeItem(at: tmp) }
        try Data(id3).write(to: tmp)

        let parsedFile = PlayerEngine.parseFLACStreamInfo(from: tmp)
        XCTAssertEqual(parsedFile?.sampleRate, 96_000)
        XCTAssertEqual(parsedFile?.bitDepth, 24)

        // 2. MagicCookie: 裸 fLaC 形态
        let parsedCookieFlac = PlayerEngine.parseFLACStreamInfo(fromMagicCookie: Data(flacHeader))
        XCTAssertEqual(parsedCookieFlac?.sampleRate, 96_000)
        XCTAssertEqual(parsedCookieFlac?.bitDepth, 24)

        // 3. MagicCookie: fMP4 dfLa 形态（4 字节 version/flags + 4 字节块头 + 34 字节 STREAMINFO）
        var dfLa: [UInt8] = [0x00, 0x00, 0x00, 0x00, 0x80, 0x00, 0x00, 0x22]
        dfLa.append(contentsOf: Self.makeFLACStreamInfo34(sampleRate: 48_000, bitDepth: 24))
        let parsedDfLa = PlayerEngine.parseFLACStreamInfo(fromMagicCookie: Data(dfLa))
        XCTAssertEqual(parsedDfLa?.sampleRate, 48_000)
        XCTAssertEqual(parsedDfLa?.bitDepth, 24)

        // 4. MagicCookie: 裸 34 字节 STREAMINFO
        let parsedRaw34 = PlayerEngine.parseFLACStreamInfo(fromMagicCookie: Data(info96_24))
        XCTAssertEqual(parsedRaw34?.sampleRate, 96_000)
        XCTAssertEqual(parsedRaw34?.bitDepth, 24)
    }

    func testStreamUTTypePrioritizesContainersAndProtectsBilibiliM4S() {
        // B 站 .m4s fMP4 封装 FLAC：即使插件标 type:"flac"，容器层必须维持 mp4
        let m4sURL = URL(string: "https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/12/34/30251.m4s?e=1")!
        XCTAssertEqual(AudioStreamProxy.knownFileExtension(streamType: "flac", url: m4sURL), "mp4")
        XCTAssertEqual(
            AudioStreamProxy.resolveAudioUTType(streamType: "flac", responseMIMEType: "audio/mp4", url: m4sURL),
            AVFileType.mp4.rawValue
        )

        // .m4a 配合 type:"aac"：不得错标为裸 ADTS public.aac-audio
        let m4aURL = URL(string: "https://cdn.example.com/song.m4a")!
        XCTAssertEqual(AudioStreamProxy.knownFileExtension(streamType: "aac", url: m4aURL), "m4a")
        XCTAssertEqual(
            AudioStreamProxy.resolveAudioUTType(streamType: "aac", responseMIMEType: "audio/aac", url: m4aURL),
            "com.apple.m4a-audio"
        )

        // mpegurl 不得误命中 mpeg 判成 MP3
        let hlsURL = URL(string: "https://cdn.example.com/playlist?id=1")!
        XCTAssertNotEqual(
            AudioStreamProxy.resolveAudioUTType(streamType: nil, responseMIMEType: "application/vnd.apple.mpegurl", url: hlsURL),
            AVFileType.mp3.rawValue
        )

        // 无后缀 URL 当 CDN 真实 MIME 为 audio/flac 时应优先返回 flac
        let bareURL = URL(string: "https://cdn.example.com/audio/stream?id=99")!
        XCTAssertEqual(
            AudioStreamProxy.resolveAudioUTType(streamType: "mp3", responseMIMEType: "audio/flac", url: bareURL),
            "org.xiph.flac"
        )
        XCTAssertEqual(
            AudioStreamProxy.preferredFileExtension(streamType: "mp3", responseMIMEType: "audio/flac", url: bareURL),
            "flac"
        )

        // AIFF / CAF 映射
        let aiffURL = URL(string: "https://cdn.example.com/master.aiff")!
        XCTAssertEqual(AudioStreamProxy.resolveAudioUTType(streamType: nil, responseMIMEType: nil, url: aiffURL), "public.aiff-audio")
        let cafURL = URL(string: "https://cdn.example.com/master.caf")!
        XCTAssertEqual(AudioStreamProxy.resolveAudioUTType(streamType: nil, responseMIMEType: nil, url: cafURL), "com.apple.coreaudio-format")
    }

    func testCacheErrorDocumentAndBOMRejection() throws {
        let dummyURL = URL(string: "https://cdn.example.com/track.flac")!
        for mime in ["text/html", "application/xml", "text/xml", "text/plain", "application/json", "application/vnd.api+json"] {
            let resp = HTTPURLResponse(url: dummyURL, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type": mime])!
            XCTAssertTrue(AudioStreamProxy.isErrorDocument(resp), "应拦截错误文档 MIME: \(mime)")
        }
        let okResp = HTTPURLResponse(url: dummyURL, statusCode: 200, httpVersion: nil, headerFields: ["Content-Type": "audio/flac"])!
        XCTAssertFalse(AudioStreamProxy.isErrorDocument(okResp))

        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("err-doc-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: tmp) }
        let badPayloads = [
            "\u{FEFF}<html><body>Access Denied</body></html>",
            "<?xml version=\"1.0\"?><Error><Code>AccessDenied</Code></Error>",
            "{\n  \"code\": 403,\n  \"message\": \"forbidden\"\n}",
            "<!-- proxy error -->"
        ]
        for body in badPayloads {
            let data = Data(body.utf8)
            try data.write(to: tmp)
            XCTAssertFalse(
                AudioStreamProxy.verifiedCacheFile(tmp, handle: try FileHandle(forWritingTo: tmp), bytes: Int64(data.count)),
                "应拒绝伪装错误页: \(body.prefix(20))"
            )
        }
    }

    func testAudioDiskCacheProtectsActiveKeyFromLRUEviction() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("lru-protect-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: dir) }
        let cache = AudioDiskCache(cacheDir: dir)
        cache.limitMB = 1
        let payload = Data(repeating: 0x11, count: 480 * 1024)

        let kActive = AudioDiskCache.cacheKey(sourceID: "s", trackID: "playing", quality: "lossless")
        let kOld = AudioDiskCache.cacheKey(sourceID: "s", trackID: "old", quality: "lossless")
        let kNew = AudioDiskCache.cacheKey(sourceID: "s", trackID: "new", quality: "lossless")

        _ = try cache.store(data: payload, key: kActive, fileExtension: "flac")
        cache.markKeyActive(kActive)
        Thread.sleep(forTimeInterval: 0.02)
        _ = try cache.store(data: payload, key: kOld, fileExtension: "flac")
        Thread.sleep(forTimeInterval: 0.02)
        _ = try cache.store(data: payload, key: kNew, fileExtension: "flac")

        XCTAssertNotNil(cache.cachedFileURL(forKey: kActive), "正在播放的缓存文件不得被 LRU 淘汰")
        XCTAssertNil(cache.cachedFileURL(forKey: kOld), "未受保护的最旧缓存文件应被正常淘汰")
        XCTAssertNotNil(cache.cachedFileURL(forKey: kNew), "新写入缓存文件应保留")
        cache.unmarkKeyActive(kActive)
    }

    func testUnsupportedAudioFormatsAndURLSafeEncoding() {
        let blocked = [
            ("https://cdn.example.com/a.ape", "APE"),
            ("https://cdn.example.com/a.mflac", "Encrypted Audio"),
            ("https://cdn.example.com/a.ncm", "Encrypted Audio"),
            ("https://cdn.example.com/a.wma", "WMA"),
            ("https://cdn.example.com/a.dsf", "DSD")
        ]
        for (urlStr, expected) in blocked {
            let st = StreamInfo(url: urlStr)
            XCTAssertEqual(PlayerEngine.unsupportedAudioFormat(url: URL(string: urlStr)!, stream: st), expected)
        }
        for allowed in ["a.flac", "a.m4a", "a.wav", "a.aiff", "a.mp4", "a.mp3"] {
            let urlStr = "https://cdn.example.com/\(allowed)"
            XCTAssertNil(PlayerEngine.unsupportedAudioFormat(url: URL(string: urlStr)!, stream: StreamInfo(url: urlStr)))
        }

        // URL 安全编码不得把已有 %20 二次转义为 %2520
        let encoded = PlayerEngine.encodeURLPreservingExistingEscapes("https://cdn.example.com/a%20b/歌词.flac")
        XCTAssertNotNil(encoded)
        XCTAssertTrue(encoded!.contains("%20"))
        XCTAssertFalse(encoded!.contains("%2520"))
    }

    func testHeaderMergeCaseInsensitiveAndWirelessSignalPath() {
        let merged = JSPluginSource.mergeHTTPHeadersCaseInsensitive(
            base: ["Referer": "https://base.example.com", "User-Agent": "BaseUA"],
            override: ["referer": "https://override.example.com", "X-Token": "abc"]
        )
        XCTAssertEqual(merged.count, 3)
        XCTAssertEqual(merged["referer"], "https://override.example.com")
        XCTAssertNil(merged["Referer"])

        let btInfo = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Streaming",
            codecFormat: "FLAC",
            qualityTier: "Lossless",
            isLossless: true,
            sampleRateHz: 44_100,
            bitDepth: 24,
            transitionMode: "Gapless",
            outputDeviceName: "AirPods Pro",
            outputPortType: "BluetoothA2DPOutput",
            outputSampleRateHz: 48_000,
            isWirelessCompressedOutput: true
        )
        XCTAssertFalse(btInfo.isHiResLossless)
        XCTAssertTrue(btInfo.isWirelessCompressedOutput)
        I18n.setLanguage(.chinese)
        defer { I18n.setLanguage(.system) }
        XCTAssertEqual(btInfo.localizedOutputPortLabel, "蓝牙音频")
    }

    func testLocalFLACMetadataAndGB18030MojibakeRepair() throws {
        // 构造包含 VORBIS_COMMENT + PICTURE 的真实最小 FLAC 文件
        var flac: [UInt8] = [0x66, 0x4C, 0x61, 0x43]
        // Block 0: STREAMINFO (非最后一块)
        flac.append(contentsOf: [0x00, 0x00, 0x00, 0x22])
        flac.append(contentsOf: Self.makeFLACStreamInfo34(sampleRate: 44_100, bitDepth: 16))

        // Block 1: VORBIS_COMMENT (非最后一块)
        var vc: [UInt8] = []
        let vendor = Array("mygo".utf8)
        Self.appendUInt32LE(UInt32(vendor.count), to: &vc)
        vc.append(contentsOf: vendor)
        let comments = ["TITLE=春日影", "ARTIST=MyGO!!!!!", "ALBUM=迷星叫", "LYRICS=[00:01.00]春日影"]
        Self.appendUInt32LE(UInt32(comments.count), to: &vc)
        for c in comments {
            let bytes = Array(c.utf8)
            Self.appendUInt32LE(UInt32(bytes.count), to: &vc)
            vc.append(contentsOf: bytes)
        }
        flac.append(0x04)
        flac.append(UInt8((vc.count >> 16) & 0xFF))
        flac.append(UInt8((vc.count >> 8) & 0xFF))
        flac.append(UInt8(vc.count & 0xFF))
        flac.append(contentsOf: vc)

        // Block 2: PICTURE (最后一块)
        var pic: [UInt8] = []
        Self.appendUInt32BE(3, to: &pic) // Cover (front)
        let mime = Array("image/png".utf8)
        Self.appendUInt32BE(UInt32(mime.count), to: &pic)
        pic.append(contentsOf: mime)
        Self.appendUInt32BE(0, to: &pic) // desc len
        pic.append(contentsOf: [UInt8](repeating: 0, count: 16))
        let imgBytes: [UInt8] = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]
        Self.appendUInt32BE(UInt32(imgBytes.count), to: &pic)
        pic.append(contentsOf: imgBytes)
        flac.append(0x86) // isLast=1 | type=6
        flac.append(UInt8((pic.count >> 16) & 0xFF))
        flac.append(UInt8((pic.count >> 8) & 0xFF))
        flac.append(UInt8(pic.count & 0xFF))
        flac.append(contentsOf: pic)

        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("meta-\(UUID().uuidString).flac")
        defer { try? FileManager.default.removeItem(at: tmp) }
        try Data(flac).write(to: tmp)

        let meta = try XCTUnwrap(LocalMusicSource.parseFLACMetadata(from: tmp))
        XCTAssertEqual(meta.title, "春日影")
        XCTAssertEqual(meta.artist, "MyGO!!!!!")
        XCTAssertEqual(meta.album, "迷星叫")
        XCTAssertEqual(meta.lyrics, "[00:01.00]春日影")
        XCTAssertEqual(meta.artworkExt, "png")
        XCTAssertEqual(meta.artworkData, Data(imgBytes))

        // 验证 GB18030 被误读为 Latin-1 的中文标签自动纠错
        let gbkBytes = Data([0xC4, 0xE3, 0xBA, 0xC3]) // "你好"
        let latin1Mojibake = String(data: gbkBytes, encoding: .isoLatin1)!
        XCTAssertEqual(LocalMusicSource.repairMojibakeTag(latin1Mojibake), "你好")
    }
}
