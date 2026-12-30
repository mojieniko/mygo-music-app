import XCTest
#if canImport(AppKit)
import AppKit
#elseif canImport(UIKit)
import UIKit
#endif
@testable import MyGoMusicCore
@testable import MyGoMusicUI

final class IOSHIGAndArtworkSyncTests: XCTestCase {
    private static func makeMinimalPNGData() -> Data {
        // 1x1 像素合法 PNG，供 ImageIO 异步解码测试使用
        let base64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        return Data(base64Encoded: base64)!
    }

    func testSharedCanonicalAndHighResArtworkUpgrade() {
        XCTAssertEqual(canonicalArtworkPixelSize(120), 240)
        XCTAssertEqual(canonicalArtworkPixelSize(400), 400)
        XCTAssertEqual(canonicalArtworkPixelSize(480), 480)
        XCTAssertEqual(canonicalArtworkPixelSize(600), 640)
        XCTAssertEqual(canonicalArtworkPixelSize(800), 800)
        XCTAssertEqual(canonicalArtworkPixelSize(960), 1080)

        // 酷狗：必须保留尺寸段，常规大封面升级到 800，歌手大片升级到 1080
        let kugou = "https://imge.kugou.com/stdmusic/400/20250101/demo.jpg"
        XCTAssertEqual(
            upgradedHighResArtworkURL(for: kugou, targetPixelSize: 800),
            "https://imge.kugou.com/stdmusic/800/20250101/demo.jpg"
        )
        XCTAssertEqual(
            upgradedHighResArtworkURL(for: kugou, targetPixelSize: 1080),
            "https://imge.kugou.com/stdmusic/1080/20250101/demo.jpg"
        )
        let kugouSofthead = "https://singerimg.kugou.com/uploadpic/softhead/400/20250101/artist.jpg"
        XCTAssertEqual(
            upgradedHighResArtworkURL(for: kugouSofthead, targetPixelSize: 1080),
            "https://singerimg.kugou.com/uploadpic/softhead/1080/20250101/artist.jpg"
        )
        // 小图请求不做升级
        XCTAssertNil(upgradedHighResArtworkURL(for: kugou, targetPixelSize: 200))

        // 网易云
        let netease = "https://p2.music.126.net/abc/123.jpg?param=200y200"
        XCTAssertEqual(
            upgradedHighResArtworkURL(for: netease, targetPixelSize: 800),
            "https://p2.music.126.net/abc/123.jpg?param=800y800"
        )

        // QQ 音乐
        let qq = "https://y.gtimg.cn/music/photo_new/T002R300x300M000001.jpg"
        XCTAssertEqual(
            upgradedHighResArtworkURL(for: qq, targetPixelSize: 1080),
            "https://y.gtimg.cn/music/photo_new/T002R800x800M000001.jpg"
        )

        // 非白名单域名保持 nil
        XCTAssertNil(upgradedHighResArtworkURL(for: "https://example.com/stdmusic/400/a.jpg", targetPixelSize: 1080))
    }

    @MainActor
    func testArtworkImageLoaderFallbackToOriginalURLWhenUpgradeFails() async {
        ArtworkImageLoader.clearMemoryCache()
        ArtworkImageLoader.clearDiskCacheForTesting()
        let rawURL = "https://imge.kugou.com/stdmusic/400/20250101/fallback-test.jpg"
        final class RequestRecorder: @unchecked Sendable {
            private let lock = NSLock()
            var urls: [String] = []
            var timeouts: [TimeInterval] = []
            func record(url: String, timeout: TimeInterval) {
                lock.lock()
                defer { lock.unlock() }
                urls.append(url)
                timeouts.append(timeout)
            }
        }
        let recorder = RequestRecorder()
        let pngData = Self.makeMinimalPNGData()

        let loader = ArtworkImageLoader()
        await loader.load(
            rawURLString: rawURL,
            pixelSize: 1080,
            networkFetcher: { request in
                let urlStr = request.url?.absoluteString ?? ""
                recorder.record(url: urlStr, timeout: request.timeoutInterval)
                let status = urlStr.contains("/1080/") ? 404 : 200
                let resp = HTTPURLResponse(
                    url: request.url!,
                    statusCode: status,
                    httpVersion: nil,
                    headerFields: nil
                )!
                return (status == 200 ? pngData : Data(), resp)
            },
            headersProvider: nil
        )

        XCTAssertEqual(recorder.urls.count, 2)
        XCTAssertTrue(recorder.urls[0].contains("/1080/"))
        XCTAssertEqual(recorder.timeouts[0], 4.5, accuracy: 0.01)
        XCTAssertEqual(recorder.urls[1], rawURL)
        XCTAssertEqual(recorder.timeouts[1], 10.0, accuracy: 0.01)
        XCTAssertNotNil(loader.image)
    }

    func testIOSQualityBadgePresentationSemantics() {
        let hiRes = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Direct",
            codecFormat: "FLAC",
            qualityTier: "Hi-Res",
            isLossless: true,
            sampleRateHz: 96_000,
            bitDepth: 24,
            transitionMode: "Gapless",
            outputDeviceName: "iPhone",
            outputPortType: "Speaker"
        )
        let hiResDesc = IOSAudioQualityBadgePresentation.describe(
            signalPath: hiRes,
            fallbackCodec: "FLAC",
            fallbackQualityTitle: "High"
        )
        XCTAssertTrue(hiResDesc.showsLosslessGlyph)
        XCTAssertTrue(hiResDesc.isHiResLossless)
        XCTAssertEqual(hiResDesc.title, I18n.t("Hi-Res Lossless"))

        let lossless = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Direct",
            codecFormat: "FLAC",
            qualityTier: "Lossless",
            isLossless: true,
            sampleRateHz: 44_100,
            bitDepth: 16,
            transitionMode: "Gapless",
            outputDeviceName: "iPhone",
            outputPortType: "Speaker"
        )
        let losslessDesc = IOSAudioQualityBadgePresentation.describe(
            signalPath: lossless,
            fallbackCodec: "FLAC",
            fallbackQualityTitle: "High"
        )
        XCTAssertTrue(losslessDesc.showsLosslessGlyph)
        XCTAssertFalse(losslessDesc.isHiResLossless)
        XCTAssertEqual(losslessDesc.title, "FLAC")

        // Apple Music 官方规范：24-bit / 44.1 kHz 与 24-bit / 48 kHz 属于标准无损（并非高解析度无损）
        let lossless24_44 = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Direct",
            codecFormat: "FLAC",
            qualityTier: "Lossless",
            isLossless: true,
            sampleRateHz: 44_100,
            bitDepth: 24,
            transitionMode: "Gapless",
            outputDeviceName: "Apple TV",
            outputPortType: "HDMI"
        )
        XCTAssertFalse(lossless24_44.isHiResLossless)
        XCTAssertFalse(IOSAudioQualityBadgePresentation.describe(signalPath: lossless24_44, fallbackCodec: "FLAC", fallbackQualityTitle: "High").isHiResLossless)

        let lossless24_48 = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Direct",
            codecFormat: "FLAC",
            qualityTier: "Lossless",
            isLossless: true,
            sampleRateHz: 48_000,
            bitDepth: 24,
            transitionMode: "Gapless",
            outputDeviceName: "Apple TV",
            outputPortType: "HDMI"
        )
        XCTAssertFalse(lossless24_48.isHiResLossless)

        let lossy = AudioSignalPathInfo(
            sourceName: "酷狗概念版",
            deliveryMode: "Direct",
            codecFormat: "MP3",
            qualityTier: "Standard",
            isLossless: false,
            sampleRateHz: 44_100,
            bitDepth: 16,
            transitionMode: "Gapless",
            outputDeviceName: "iPhone",
            outputPortType: "Speaker"
        )
        let lossyDesc = IOSAudioQualityBadgePresentation.describe(
            signalPath: lossy,
            fallbackCodec: "MP3",
            fallbackQualityTitle: "Standard"
        )
        XCTAssertFalse(lossyDesc.showsLosslessGlyph)
        XCTAssertFalse(lossyDesc.isHiResLossless)
        XCTAssertEqual(lossyDesc.title, "MP3")
    }

    func testI18nNoStaleTopShelfSubtitle() {
        I18n.setLanguage(.chinese)
        defer { I18n.setLanguage(.system) }
        let subtitle = I18n.t("Sync Playback Preferences Subtitle")
        XCTAssertFalse(subtitle.lowercased().contains("top shelf"))
        XCTAssertEqual(I18n.t("Save Playlist"), "收藏歌单")
        XCTAssertEqual(I18n.t("Back to Manual Input"), "返回手动输入")
    }

    func testI18nEnglishNoPlaceholderLeakAndChineseMissingKeysCovered() {
        I18n.setLanguage(.english)
        defer { I18n.setLanguage(.system) }
        let placeholderKeys = [
            "Stage Sparks Description",
            "Gapless Playback Description",
            "Clear Audio Cache Description",
            "Language Description",
            "Companion Step 1",
            "Companion Step 2",
            "Companion Step 3",
            "Seek Hint",
            "Hero Empty Subtitle",
            "Remove plugin confirmation message %s",
            "Sign out confirmation message %s",
            "Clear queue confirmation message",
            "Clear audio cache confirmation message %s",
            "Clear search history confirmation message",
            "Sync to Apple TV Subtitle",
            "Sync Installed Plugins Subtitle",
            "Sync Accounts & Plugin Settings Subtitle",
            "Sync Playback Preferences Subtitle",
            "Handoff Now Playing Queue Subtitle",
            "TV Companion Sync Tip",
            "GitHub rate limit hint"
        ]
        for key in placeholderKeys {
            let value = I18n.t(key)
            XCTAssertNotEqual(value, key, "英文模式不应直接返回占位符 Key: \(key)")
            XCTAssertFalse(value.lowercased().contains("confirmation message"))
        }
        XCTAssertEqual(I18n.t("High"), "High Quality")
        XCTAssertNotEqual(I18n.t("GitHub Repo Placeholder"), "GitHub Repo Placeholder")

        I18n.setLanguage(.chinese)
        let chineseKeys = [
            "Save Album", "Playback progress", "latest", "Asks for no network",
            "Signed in to %s", "Help", "Finish signing in in your browser",
            "Scan", "Switch", "Signed in as", "No editable playlists",
            "%d tracks", "Recenter", "Open Sign-In Link in Browser",
            "GitHub Repo Placeholder", "No community plugins available"
        ]
        for key in chineseKeys {
            XCTAssertNotEqual(I18n.t(key), key, "中文模式缺少翻译: \(key)")
        }
        XCTAssertEqual(I18n.t("High"), "高音质")
    }

    func testFLACStreamInfoHeaderDetects24BitHiRes() throws {
        // 构造最小合法 42 字节 FLAC STREAMINFO（48000 Hz, 24-bit）
        var bytes = [UInt8](repeating: 0, count: 42)
        bytes[0] = 0x66; bytes[1] = 0x4C; bytes[2] = 0x61; bytes[3] = 0x43 // "fLaC"
        bytes[4] = 0x80 // last metadata block + type 0 (STREAMINFO)
        bytes[5] = 0x00; bytes[6] = 0x00; bytes[7] = 34 // block length = 34
        let sampleRate = 48_000
        let bpsMinus1 = 23 // 24-bit
        bytes[18] = UInt8((sampleRate >> 12) & 0xFF)
        bytes[19] = UInt8((sampleRate >> 4) & 0xFF)
        bytes[20] = UInt8(((sampleRate & 0x0F) << 4) | (1 << 1) | ((bpsMinus1 >> 4) & 0x01))
        bytes[21] = UInt8((bpsMinus1 & 0x0F) << 4)

        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("test-hires-\(UUID().uuidString).flac")
        defer { try? FileManager.default.removeItem(at: tmp) }
        try Data(bytes).write(to: tmp)

        let parsed = PlayerEngine.parseFLACStreamInfo(from: tmp)
        XCTAssertEqual(parsed?.sampleRate, 48_000)
        XCTAssertEqual(parsed?.bitDepth, 24)
    }

    func testLyricsFromSourceMergesTranslationLRC() {
        let raw = RawLyrics(
            translation: "[00:01.00]你好世界\n[00:05.00]再次相遇",
            lines: [
                RawLyricLine(
                    start: 1000,
                    end: 3500,
                    text: "Hello world",
                    words: [
                        RawLyricWord(start: 1000, end: 2000, text: "Hello "),
                        RawLyricWord(start: 2000, end: 3500, text: "world")
                    ]
                ),
                RawLyricLine(start: 5000, end: 7500, text: "Meet again")
            ]
        )
        let lines = LyricsEngine.fromSource(raw)
        XCTAssertEqual(lines.count, 2)
        XCTAssertEqual(lines[0].translation, "你好世界")
        XCTAssertEqual(lines[1].translation, "再次相遇")
    }

    func testAudioDiskCacheDeletesOrphanFilesDuringEviction() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("orphan-cache-\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: dir) }
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)

        let orphan = dir.appendingPathComponent("stale-orphan.mp3")
        try Data(repeating: 0xAA, count: 4096).write(to: orphan)

        let cache = AudioDiskCache(cacheDir: dir)
        cache.limitMB = 1
        cache.evictIfNeeded()
        XCTAssertFalse(FileManager.default.fileExists(atPath: orphan.path))
    }
}
