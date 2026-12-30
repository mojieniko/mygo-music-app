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
}
