// TVThemeAndComponents.swift
// MyGo Music tvOS 原生 10-Foot 视觉系统、Liquid Glass 自适应材质、焦点卡片、封面缓存与二维码组件

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import CoreImage
import CryptoKit
import ImageIO
import SwiftUI
#if canImport(UIKit)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

// MARK: - tvOS 10-Foot 视觉规范常量（1920×1080 基准）

public enum TVDesign {
    public static let horizontalInset: CGFloat = 80
    public static let topInset: CGFloat = 44
    public static let bottomInset: CGFloat = 72
    public static let sectionSpacing: CGFloat = 48
    public static let shelfItemSpacing: CGFloat = 40
    public static let cardCornerRadius: CGFloat = 22
    public static let heroCornerRadius: CGFloat = 30
    public static let albumCardSize: CGFloat = 264
    public static let artistCardSize: CGFloat = 236
    public static let gridCardSize: CGFloat = 292
    public static let gridArtistCardSize: CGFloat = 248
    public static let sidebarWidth: CGFloat = 350
    public static let sidebarSpacing: CGFloat = 48
    public static let libraryGridCardSize: CGFloat = 280
    public static let detailCoverSize: CGFloat = 360

    public static func accentColor(for theme: AccentColorPreset) -> Color {
        let rgba = theme.rgba(isDark: true)
        return Color(red: rgba.r, green: rgba.g, blue: rgba.b)
    }

    public static func brightenedStageAccent(_ rgb: BackdropRGBColor?, fallback: Color) -> Color {
        guard let rgb else { return fallback }
        let mx = max(rgb.r, max(rgb.g, rgb.b))
        let boost = mx < 0.45 ? (0.68 / max(0.18, mx)) : 1.15
        let r = min(1.0, max(0.28, rgb.r * boost))
        let g = min(1.0, max(0.28, rgb.g * boost))
        let b = min(1.0, max(0.28, rgb.b * boost))
        return Color(red: r, green: g, blue: b)
    }

    public static func formatDuration(_ seconds: TimeInterval) -> String {
        guard seconds.isFinite, seconds >= 0 else { return "0:00" }
        let total = Int(seconds.rounded(.down))
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        if h > 0 {
            return String(format: "%d:%02d:%02d", h, m, s)
        }
        return String(format: "%d:%02d", m, s)
    }
}

// MARK: - tvOS 26+ Liquid Glass / tvOS 17–18 材质自适应封装

public struct TVGlassSurfaceModifier: ViewModifier {
    let cornerRadius: CGFloat
    let tint: Color?
    let strokeOpacity: Double

    public init(cornerRadius: CGFloat = 24, tint: Color? = nil, strokeOpacity: Double = 0.16) {
        self.cornerRadius = cornerRadius
        self.tint = tint
        self.strokeOpacity = strokeOpacity
    }

    public func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        #if os(tvOS) && compiler(>=6.2)
        if #available(tvOS 26.0, *) {
            content
                .background(
                    shape
                        .fill((tint ?? Color.white).opacity(tint == nil ? 0.06 : 0.16))
                )
                .glassEffect(.regular, in: shape)
                .overlay(
                    shape.strokeBorder(Color.white.opacity(strokeOpacity), lineWidth: 1)
                )
        } else {
            content
                .background(
                    shape
                        .fill(.ultraThinMaterial)
                        .overlay(shape.fill((tint ?? Color.black).opacity(tint == nil ? 0.28 : 0.22)))
                )
                .overlay(
                    shape.strokeBorder(Color.white.opacity(strokeOpacity), lineWidth: 1)
                )
        }
        #else
        content
            .background(
                shape
                    .fill(.ultraThinMaterial)
                    .overlay(shape.fill((tint ?? Color.black).opacity(0.25)))
            )
            .overlay(
                shape.strokeBorder(Color.white.opacity(strokeOpacity), lineWidth: 1)
            )
        #endif
    }
}

public extension View {
    func tvGlassSurface(cornerRadius: CGFloat = 24, tint: Color? = nil, strokeOpacity: Double = 0.16) -> some View {
        modifier(TVGlassSurfaceModifier(cornerRadius: cornerRadius, tint: tint, strokeOpacity: strokeOpacity))
    }

    /// 仅在 tvOS 上启用原生 focusSection()，消除错位多栏布局中的遥控器方向键焦点死角
    @ViewBuilder
    func tvFocusSection() -> some View {
        #if os(tvOS)
        self.focusSection()
        #else
        self
        #endif
    }

    /// 关闭 ScrollView 边缘裁切，避免焦点放大与投影在顶部/左右边缘被切平
    @ViewBuilder
    func tvUnclippedScroll() -> some View {
        if #available(tvOS 17.0, iOS 17.0, macOS 14.0, *) {
            self.scrollClipDisabled()
        } else {
            self
        }
    }

    /// 禁用 tvOS 默认叠加的巨型白色矩形焦点光环，保留完全自定义的胶囊/卡片焦点态与交互
    @ViewBuilder
    func tvCleanFocusButton() -> some View {
        #if os(tvOS)
        self.buttonStyle(TVCleanButtonStyle())
            .focusEffectDisabled()
        #else
        self.buttonStyle(TVCleanButtonStyle())
        #endif
    }

    /// 在 tvOS 二级详情页自动隐藏顶部原生 TabBar（对标 Apple Music tvOS）：
    /// 防止焦点滞留顶栏导致按遥控器 Menu 键直接退回系统桌面，并释放影院级垂直呼吸空间
    @ViewBuilder
    func tvHideTabBarInDetail() -> some View {
        #if os(tvOS)
        self.toolbar(.hidden, for: .tabBar)
        #else
        self
        #endif
    }
}

/// 统一安全起播辅助工具：全端「播放全部 / 随机播放 / 点播单曲」统一跳过或拦截不可播（VIP/无版权）曲目
public enum TVPlaybackHelper {
    public static func firstPlayableIndex(in tracks: [Track]) -> Int? {
        tracks.firstIndex(where: { $0.unavailable != true })
    }

    public static func hasPlayableTracks(_ tracks: [Track]) -> Bool {
        firstPlayableIndex(in: tracks) != nil
    }

    @MainActor
    @discardableResult
    public static func playAll(_ tracks: [Track], app: AppModel) -> Bool {
        guard !tracks.isEmpty else { return false }
        guard hasPlayableTracks(tracks) else {
            app.showToast(I18n.t("No playable tracks in this list (VIP or copyright restricted)"))
            return false
        }
        app.player.playQueue(tracks, start: 0)
        return true
    }

    @MainActor
    @discardableResult
    public static func playShuffled(_ tracks: [Track], app: AppModel) -> Bool {
        guard !tracks.isEmpty else { return false }
        guard hasPlayableTracks(tracks) else {
            app.showToast(I18n.t("No playable tracks in this list (VIP or copyright restricted)"))
            return false
        }
        app.player.playShuffled(tracks)
        return true
    }

    @MainActor
    @discardableResult
    public static func playSingle(_ tracks: [Track], at index: Int, app: AppModel) -> Bool {
        guard tracks.indices.contains(index) else { return false }
        if tracks[index].unavailable == true {
            app.showToast(I18n.t("This track is currently unavailable (VIP or copyright restricted)"))
            return false
        }
        app.player.playTrack(tracks, at: index)
        return true
    }
}

/// 专为 tvOS 设计的无系统白框自定义按钮样式（配合自定义 @FocusState 高亮与投影）
public struct TVCleanButtonStyle: ButtonStyle {
    public init() {}
    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.96 : 1.0)
            .animation(.spring(response: 0.20, dampingFraction: 0.80), value: configuration.isPressed)
    }
}

// MARK: - 轻量化高清二维码生成（3 米客厅扫码友好）

public enum TVQRCodeGenerator {
    private static let context = CIContext()

    public static func image(from content: String) -> Image? {
        let trimmed = content.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }

        if trimmed.hasPrefix("data:image/"), let comma = trimmed.firstIndex(of: ",") {
            let b64 = String(trimmed[trimmed.index(after: comma)...])
            if let data = Data(base64Encoded: b64, options: .ignoreUnknownCharacters) {
                return platformImage(from: data)
            }
        }

        guard let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filter.setValue(Data(trimmed.utf8), forKey: "inputMessage")
        filter.setValue("Q", forKey: "inputCorrectionLevel")
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 14, y: 14))
        guard let cg = context.createCGImage(scaled, from: scaled.extent) else { return nil }
        #if canImport(UIKit)
        return Image(uiImage: UIImage(cgImage: cg))
        #elseif canImport(AppKit)
        return Image(nsImage: NSImage(cgImage: cg, size: NSSize(width: cg.width, height: cg.height)))
        #endif
    }

    private static func platformImage(from data: Data) -> Image? {
        #if canImport(UIKit)
        guard let ui = UIImage(data: data) else { return nil }
        return Image(uiImage: ui)
        #elseif canImport(AppKit)
        guard let ns = NSImage(data: data) else { return nil }
        return Image(nsImage: ns)
        #endif
    }
}

public struct TVQRCodeView: View {
    public let content: String
    public let size: CGFloat

    public init(content: String, size: CGFloat = 300) {
        self.content = content
        self.size = size
    }

    public var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 26, style: .continuous)
                .fill(Color.white)
                .shadow(color: .black.opacity(0.35), radius: 24, y: 12)
            if let img = TVQRCodeGenerator.image(from: content) {
                img
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .padding(26)
            } else {
                ProgressView()
                    .tint(.black)
            }
        }
        .frame(width: size, height: size)
    }
}

// MARK: - tvOS 封面异步缓存与专辑主色提取管线

private final class TVRGBBox: NSObject {
    let rgb: BackdropRGBColor
    init(_ rgb: BackdropRGBColor) { self.rgb = rgb }
}

@MainActor
public final class TVArtworkCache {
    #if canImport(UIKit)
    public typealias PlatformImage = UIImage
    #elseif canImport(AppKit)
    public typealias PlatformImage = NSImage
    #endif

    public static let shared = TVArtworkCache()

    private let imageCache: NSCache<NSString, PlatformImage> = {
        let c = NSCache<NSString, PlatformImage>()
        c.totalCostLimit = 160 * 1024 * 1024
        c.countLimit = 500
        return c
    }()

    private let rgbCache: NSCache<NSString, TVRGBBox> = {
        let c = NSCache<NSString, TVRGBBox>()
        c.countLimit = 500
        return c
    }()

    /// 并发请求去重表：避免同一帧多个组件同时请求同一张封面造成重复下载与连接池拥塞
    private var inFlightTasks: [String: Task<(PlatformImage?, BackdropRGBColor?), Never>] = [:]

    /// 专用高并发图片加载会话（12 并发/host + 8s 单请求超时 + 禁用系统重复 URLCache），彻底消除与 API/音频流争抢连接
    private nonisolated static let artworkSession: URLSession = {
        let config = URLSessionConfiguration.default
        config.httpMaximumConnectionsPerHost = 12
        config.timeoutIntervalForRequest = 8
        config.timeoutIntervalForResource = 15
        config.urlCache = nil
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: config)
    }()

    private nonisolated static let fallbackCacheTiers: [Int] = [1080, 800, 640, 480, 400, 240]

    private let diskDir: URL = {
        let dir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("MyGoMusicTVArtwork", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }()

    private init() {}

    /// 清空磁盘图片缓存（供设置页清理缓存与内存压力释放调用）
    public func clearDiskCache() {
        try? FileManager.default.removeItem(at: diskDir)
        try? FileManager.default.createDirectory(at: diskDir, withIntermediateDirectories: true)
    }

    /// 统计磁盘图片缓存总字节数
    public func diskCacheBytes() -> Int64 {
        let fm = FileManager.default
        guard let urls = try? fm.contentsOfDirectory(at: diskDir, includingPropertiesForKeys: [.fileSizeKey], options: [.skipsHiddenFiles]) else {
            return 0
        }
        var total: Int64 = 0
        for u in urls {
            if let size = (try? u.resourceValues(forKeys: [.fileSizeKey]))?.fileSize {
                total += Int64(size)
            }
        }
        return total
    }

    /// 将任意请求像素收敛为酷狗/网易/QQ 等主流音乐 CDN 通用标准档位，避免非标尺寸（如 422）触发 404 灰图
    public nonisolated static func canonicalPixelSize(_ requested: Int) -> Int {
        canonicalArtworkPixelSize(requested)
    }

    /// 针对大屏展示场景（targetPixelSize >= 640），对主流音乐源写死低分辨率缩略图的 CDN 链接做白名单高清升级。
    /// 调用方会将升级结果置于请求候选首位、原始 URL 置于次位，确保即使个别冷门旧资源无高清档位也能零感回退。
    public nonisolated static func upgradedHighResURL(for urlString: String, targetPixelSize: Int) -> String? {
        upgradedHighResArtworkURL(for: urlString, targetPixelSize: targetPixelSize)
    }

    private nonisolated static func normalizedRawURL(_ raw: String?) -> String? {
        guard var trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !trimmed.isEmpty else {
            return nil
        }
        if trimmed.hasPrefix("//") {
            trimmed = "https:" + trimmed
        }
        return trimmed
    }

    public func cachedImage(rawURLString: String?, pixelSize: Int = 512) -> PlatformImage? {
        let px = Self.canonicalPixelSize(pixelSize)
        guard let norm = Self.normalizedRawURL(rawURLString),
              let resolved = sizedImageURL(norm, px: px), !resolved.isEmpty else { return nil }
        return imageCache.object(forKey: "\(resolved)#\(px)" as NSString)
    }

    /// 首帧秒显检索：优先匹配精确像素档位；未命中时返回内存中已缓存的任意其他档位作为零延迟占位，后台再静默替换为高清版
    public func cachedBestAvailableImage(rawURLString: String?, preferredPixelSize: Int) -> (image: PlatformImage, exact: Bool)? {
        let px = Self.canonicalPixelSize(preferredPixelSize)
        guard let norm = Self.normalizedRawURL(rawURLString) else { return nil }
        if let resolved = sizedImageURL(norm, px: px), !resolved.isEmpty,
           let exact = imageCache.object(forKey: "\(resolved)#\(px)" as NSString) {
            return (exact, true)
        }
        for tier in Self.fallbackCacheTiers where tier != px {
            if let resolved = sizedImageURL(norm, px: tier), !resolved.isEmpty,
               let fallback = imageCache.object(forKey: "\(resolved)#\(tier)" as NSString) {
                return (fallback, false)
            }
        }
        return nil
    }

    public func storeMemoryImageForTesting(_ image: PlatformImage, rawURLString: String, pixelSize: Int) {
        let px = Self.canonicalPixelSize(pixelSize)
        guard let norm = Self.normalizedRawURL(rawURLString),
              let resolved = sizedImageURL(norm, px: px), !resolved.isEmpty else { return }
        imageCache.setObject(image, forKey: "\(resolved)#\(px)" as NSString, cost: px * px * 4)
    }

    public func cachedRGB(rawURLString: String?, pixelSize: Int = 512) -> BackdropRGBColor? {
        let px = Self.canonicalPixelSize(pixelSize)
        guard let norm = Self.normalizedRawURL(rawURLString),
              let resolved = sizedImageURL(norm, px: px), !resolved.isEmpty else { return nil }
        return rgbCache.object(forKey: "\(resolved)#\(px)" as NSString)?.rgb
    }

    public func load(
        rawURLString: String?,
        pixelSize: Int = 512,
        extractColor: Bool = false,
        headersProvider: @MainActor (URL) -> [String: String]
    ) async -> (image: PlatformImage?, rgb: BackdropRGBColor?) {
        let px = Self.canonicalPixelSize(pixelSize)
        guard let norm = Self.normalizedRawURL(rawURLString),
              let resolved = sizedImageURL(norm, px: px), !resolved.isEmpty else {
            return (nil, nil)
        }
        let key = "\(resolved)#\(px)" as NSString
        if let hit = imageCache.object(forKey: key) {
            let colorHit = rgbCache.object(forKey: key)?.rgb
            if !extractColor || colorHit != nil {
                return (hit, colorHit)
            }
        }

        let inFlightKey = "\(resolved)#\(px)#\(extractColor ? 1 : 0)"
        if let existingTask = inFlightTasks[inFlightKey] {
            return await existingTask.value
        }

        // 优先尝试白名单高清 CDN 升级，原始 URL 紧随其后零风险兜底；若含 {size} 占位符则再附 400 / 240 降级候选
        let hasSizePlaceholder = norm.contains("{size}") || norm.localizedCaseInsensitiveContains("%7Bsize%7D")
        var candidateURLs: [String] = []
        if let highRes = Self.upgradedHighResURL(for: resolved, targetPixelSize: px) {
            candidateURLs.append(highRes)
        }
        if !candidateURLs.contains(resolved) {
            candidateURLs.append(resolved)
        }
        if hasSizePlaceholder {
            for fallbackPx in [400, 240] where fallbackPx < px {
                if let fb = sizedImageURL(norm, px: fallbackPx), !candidateURLs.contains(fb) {
                    candidateURLs.append(fb)
                }
            }
        }

        let headers: [String: String]
        if let u = URL(string: resolved), !u.isFileURL, u.scheme?.hasPrefix("http") == true {
            headers = headersProvider(u)
        } else {
            headers = [:]
        }

        let diskPath = diskDir.appendingPathComponent(Self.sha256Key("\(resolved)#\(px)") + ".img")
        let task = Task.detached(priority: .userInitiated) { () -> (PlatformImage?, BackdropRGBColor?) in
            var rawData: Data?
            if resolved.hasPrefix("data:image/"), let comma = resolved.firstIndex(of: ",") {
                rawData = Data(base64Encoded: String(resolved[resolved.index(after: comma)...]), options: .ignoreUnknownCharacters)
            } else if resolved.hasPrefix("file://"), let u = URL(string: resolved) {
                rawData = try? Data(contentsOf: u)
            } else if resolved.hasPrefix("/") {
                rawData = try? Data(contentsOf: URL(fileURLWithPath: resolved))
            } else {
                if let cachedDisk = try? Data(contentsOf: diskPath), !cachedDisk.isEmpty {
                    rawData = cachedDisk
                } else {
                    for (idx, urlStr) in candidateURLs.enumerated() {
                        guard let u = URL(string: urlStr) else { continue }
                        var req = URLRequest(url: u)
                        // 白名单高清候选快速超时（4.5s），一旦 CDN 边缘节点回源缓慢立即切回原图 URL，绝不拖慢首屏
                        req.timeoutInterval = (candidateURLs.count > 1 && idx == 0) ? 4.5 : 8.0
                        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
                        if let (data, resp) = try? await Self.artworkSession.data(for: req),
                           ((resp as? HTTPURLResponse)?.statusCode ?? 200) < 400,
                           !data.isEmpty,
                           CGImageSourceCreateWithData(data as CFData, nil).flatMap({ CGImageSourceGetCount($0) > 0 ? $0 : nil }) != nil {
                            rawData = data
                            try? data.write(to: diskPath, options: .atomic)
                            break
                        }
                    }
                }
            }

            guard let data = rawData,
                  let cg = Self.decodeCGImage(data: data, maxPixelSize: px) else {
                // 解码失败说明磁盘缓存文件已损坏，立即删除自愈避免后续反复命中灰图
                try? FileManager.default.removeItem(at: diskPath)
                return (nil, nil)
            }
            let dom = extractColor ? Self.sampleDominantRGB(from: cg) : nil
            #if canImport(UIKit)
            let ui = UIImage(cgImage: cg)
            return (ui.preparingForDisplay() ?? ui, dom)
            #elseif canImport(AppKit)
            let ns = NSImage(cgImage: cg, size: NSSize(width: cg.width, height: cg.height))
            return (ns, dom)
            #endif
        }

        inFlightTasks[inFlightKey] = task
        let result = await task.value
        inFlightTasks.removeValue(forKey: inFlightKey)

        if let img = result.0 {
            imageCache.setObject(img, forKey: key, cost: px * px * 4)
        }
        if let rgb = result.1 {
            rgbCache.setObject(TVRGBBox(rgb), forKey: key)
        }
        return result
    }

    private nonisolated static func sha256Key(_ s: String) -> String {
        let digest = SHA256.hash(data: Data(s.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    private nonisolated static func decodeCGImage(data: Data, maxPixelSize: Int) -> CGImage? {
        guard let src = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let opts: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: max(64, maxPixelSize)
        ]
        return CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary)
            ?? CGImageSourceCreateImageAtIndex(src, 0, nil)
    }

    private nonisolated static func sampleDominantRGB(from cgImage: CGImage) -> BackdropRGBColor? {
        let w = 24
        let h = 24
        var buf = [UInt8](repeating: 0, count: w * h * 4)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: &buf,
            width: w,
            height: h,
            bitsPerComponent: 8,
            bytesPerRow: w * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return nil }
        ctx.interpolationQuality = .low
        ctx.draw(cgImage, in: CGRect(x: 0, y: 0, width: w, height: h))

        var rSum = 0.0, gSum = 0.0, bSum = 0.0, wSum = 0.0
        for i in stride(from: 0, to: buf.count, by: 4) {
            let r = Double(buf[i]) / 255.0
            let g = Double(buf[i + 1]) / 255.0
            let b = Double(buf[i + 2]) / 255.0
            let mx = max(r, max(g, b))
            let mn = min(r, min(g, b))
            let sat = mx > 0.001 ? (mx - mn) / mx : 0.0
            let lum = 0.299 * r + 0.587 * g + 0.114 * b
            if lum < 0.06 || lum > 0.94 { continue }
            let weight = 0.25 + sat * 2.2
            rSum += r * weight
            gSum += g * weight
            bSum += b * weight
            wSum += weight
        }
        guard wSum > 0.01 else { return nil }
        return BackdropRGBColor(r: rSum / wSum, g: gSum / wSum, b: bSum / wSum)
    }
}

public struct TVArtworkView: View {
    @EnvironmentObject private var app: AppModel
    public let urlString: String?
    public let size: CGFloat
    public let cornerRadius: CGFloat
    public let circular: Bool
    public let hideFallbackBackground: Bool

    @State private var loadedImage: Image? = nil

    public init(
        urlString: String?,
        size: CGFloat,
        cornerRadius: CGFloat = TVDesign.cardCornerRadius,
        circular: Bool = false,
        hideFallbackBackground: Bool = false
    ) {
        self.urlString = urlString
        self.size = size
        self.cornerRadius = cornerRadius
        self.circular = circular
        self.hideFallbackBackground = hideFallbackBackground
        let requestedPx = size >= 340 ? 800 : Int(min(640, max(240, size * 1.6)))
        let px = TVArtworkCache.canonicalPixelSize(requestedPx)
        if let hit = TVArtworkCache.shared.cachedBestAvailableImage(rawURLString: urlString, preferredPixelSize: px) {
            #if canImport(UIKit)
            self._loadedImage = State(initialValue: Image(uiImage: hit.image))
            #elseif canImport(AppKit)
            self._loadedImage = State(initialValue: Image(nsImage: hit.image))
            #endif
        } else {
            self._loadedImage = State(initialValue: nil)
        }
    }

    public var body: some View {
        ZStack {
            if !hideFallbackBackground {
                LinearGradient(
                    colors: [Color(white: 0.18), Color(white: 0.10)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
            }
            if let loadedImage {
                loadedImage
                    .resizable()
                    .scaledToFill()
                    .transition(.opacity.animation(.easeOut(duration: 0.18)))
            } else if !hideFallbackBackground {
                Image(systemName: circular ? "person.fill" : "music.note")
                    .font(.system(size: max(22, size * 0.28), weight: .semibold))
                    .foregroundStyle(.white.opacity(0.28))
            }
        }
        .frame(width: size, height: size)
        .clipShape(circular ? AnyShape(Circle()) : AnyShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)))
        .task(id: "\(urlString ?? "")-\(Int(size))") {
            let requestedPx = size >= 340 ? 800 : Int(min(640, max(240, size * 1.6)))
            let px = TVArtworkCache.canonicalPixelSize(requestedPx)
            var hasPlaceholder = false
            if let cached = TVArtworkCache.shared.cachedBestAvailableImage(rawURLString: urlString, preferredPixelSize: px) {
                #if canImport(UIKit)
                loadedImage = Image(uiImage: cached.image)
                #elseif canImport(AppKit)
                loadedImage = Image(nsImage: cached.image)
                #endif
                if cached.exact { return }
                hasPlaceholder = true
            }
            let res = await TVArtworkCache.shared.load(
                rawURLString: urlString,
                pixelSize: px,
                extractColor: false,
                headersProvider: { url in app.imageHeaders(for: url) }
            )
            if let img = res.image {
                #if canImport(UIKit)
                loadedImage = Image(uiImage: img)
                #elseif canImport(AppKit)
                loadedImage = Image(nsImage: img)
                #endif
            } else if !hasPlaceholder {
                loadedImage = nil
            }
        }
    }
}

// MARK: - 客厅大屏动态封面弥散流光背景

public struct TVAmbientBackdropView: View {
    @EnvironmentObject private var app: AppModel
    public let artworkURL: String?
    public let intensity: Double

    @State private var rgb: BackdropRGBColor?

    public init(artworkURL: String?, intensity: Double = 1.0) {
        self.artworkURL = artworkURL
        self.intensity = intensity
        // 同步读取内存主色缓存，避免切 Tab 首帧先闪默认色再跳变
        self._rgb = State(initialValue: TVArtworkCache.shared.cachedRGB(rawURLString: artworkURL, pixelSize: 220))
    }

    public var body: some View {
        let baseAccent = TVDesign.accentColor(for: app.settings.accentPreset)
        let (primaryColor, secondaryColor): (Color, Color) = {
            if let rgb {
                // 使用 MyGoMusicCore 同源 HSV 氛围配色，保持原色相不偏移，彻底杜绝通道错位导致边缘发绿
                let pair = BackdropFogMath.backdropColors(from: rgb)
                return (
                    Color(red: pair.top.r, green: pair.top.g, blue: pair.top.b),
                    Color(red: pair.foot.r, green: pair.foot.g, blue: pair.foot.b)
                )
            }
            return (
                baseAccent.opacity(0.62),
                Color(red: 0.10, green: 0.11, blue: 0.18)
            )
        }()

        ZStack {
            Color(red: 0.045, green: 0.05, blue: 0.07)

            RadialGradient(
                colors: [primaryColor.opacity(0.68 * intensity), primaryColor.opacity(0.20 * intensity), .clear],
                center: UnitPoint(x: 0.22, y: 0.18),
                startRadius: 40,
                endRadius: 960
            )

            RadialGradient(
                colors: [secondaryColor.opacity(0.54 * intensity), secondaryColor.opacity(0.14 * intensity), .clear],
                center: UnitPoint(x: 0.84, y: 0.82),
                startRadius: 30,
                endRadius: 880
            )

            LinearGradient(
                colors: [Color.black.opacity(0.18), Color.black.opacity(0.58)],
                startPoint: .top,
                endPoint: .bottom
            )
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.65), value: rgb)
        .task(id: artworkURL ?? "") {
            guard let artworkURL, !artworkURL.isEmpty else {
                rgb = nil
                return
            }
            if let hit = TVArtworkCache.shared.cachedRGB(rawURLString: artworkURL, pixelSize: 220) {
                rgb = hit
                return
            }
            let res = await TVArtworkCache.shared.load(
                rawURLString: artworkURL,
                pixelSize: 220,
                extractColor: true,
                headersProvider: { url in app.imageHeaders(for: url) }
            )
            rgb = res.rgb
        }
    }
}

// MARK: - tvOS 通用卡片与大屏聚焦控件

public struct TVSectionHeader: View {
    public let title: String
    public let subtitle: String?
    public let actionTitle: String?
    public let action: (() -> Void)?

    public init(
        title: String,
        subtitle: String? = nil,
        actionTitle: String? = nil,
        action: (() -> Void)? = nil
    ) {
        self.title = title
        self.subtitle = subtitle
        self.actionTitle = actionTitle
        self.action = action
    }

    public var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 20) {
            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 36, weight: .bold))
                    .foregroundStyle(.white)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 22, weight: .regular))
                        .foregroundStyle(.white.opacity(0.60))
                }
            }
            Spacer()
            if let actionTitle, let action {
                TVSectionSeeAllButton(title: actionTitle, action: action)
            }
        }
        .padding(.horizontal, TVDesign.horizontalInset)
        .tvFocusSection()
    }
}

/// 分区标题栏右上角「查看全部 >」按钮：自带清晰高对比聚焦高亮态，彻底消除隐形焦点（全站统一复用）
public struct TVSectionSeeAllButton: View {
    public let title: String
    public let systemImage: String
    public let action: () -> Void
    @FocusState private var isFocused: Bool

    public init(
        title: String,
        systemImage: String = "chevron.right",
        action: @escaping () -> Void
    ) {
        self.title = title
        self.systemImage = systemImage
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Text(title)
                    .font(.system(size: 22, weight: .semibold))
                    .lineLimit(1)
                Image(systemName: systemImage)
                    .font(.system(size: 20, weight: .bold))
            }
            .foregroundStyle(isFocused ? .black : .white.opacity(0.80))
            .padding(.horizontal, 24)
            .padding(.vertical, 11)
            .background(
                Capsule()
                    .fill(isFocused ? Color.white : Color.white.opacity(0.09))
            )
            .overlay(
                Capsule()
                    .strokeBorder(Color.white.opacity(isFocused ? 0 : 0.16), lineWidth: 1)
            )
            .scaleEffect(isFocused ? 1.07 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.40 : 0), radius: isFocused ? 18 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// 专辑 / 歌单 / 播客 / 歌手统一大屏视差焦点卡片
public struct TVPosterCardButton: View {
    @EnvironmentObject private var app: AppModel
    public let title: String
    public let subtitle: String?
    public let imageURL: String?
    public let size: CGFloat
    public let circular: Bool
    public let onPlayNow: (() -> Void)?
    public let onShuffleNow: (() -> Void)?
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        subtitle: String? = nil,
        imageURL: String?,
        size: CGFloat = TVDesign.albumCardSize,
        circular: Bool = false,
        onPlayNow: (() -> Void)? = nil,
        onShuffleNow: (() -> Void)? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle
        self.imageURL = imageURL
        self.size = size
        self.circular = circular
        self.onPlayNow = onPlayNow
        self.onShuffleNow = onShuffleNow
        self.action = action
    }

    public var body: some View {
        VStack(alignment: circular ? .center : .leading, spacing: 14) {
            Button(action: action) {
                TVArtworkView(
                    urlString: imageURL,
                    size: size,
                    cornerRadius: TVDesign.cardCornerRadius,
                    circular: circular
                )
            }
            #if os(tvOS)
            .buttonStyle(.card)
            .onPlayPauseCommand {
                if let onPlayNow {
                    onPlayNow()
                } else {
                    app.player.togglePlay()
                }
            }
            #else
            .buttonStyle(.plain)
            #endif
            .focused($isFocused)
            .contextMenu {
                if let onPlayNow {
                    Button(action: onPlayNow) {
                        Label(I18n.t("Play All"), systemImage: "play.fill")
                    }
                }
                if let onShuffleNow {
                    Button(action: onShuffleNow) {
                        Label(I18n.t("Shuffle"), systemImage: "shuffle")
                    }
                }
                Button(action: action) {
                    Label(I18n.t("View Details"), systemImage: "info.circle")
                }
            }

            VStack(alignment: circular ? .center : .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 25, weight: isFocused ? .bold : .semibold))
                    .foregroundStyle(isFocused ? .white : .white.opacity(0.88))
                    .lineLimit(isFocused ? 2 : 1)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(.white.opacity(isFocused ? 0.78 : 0.56))
                        .lineLimit(1)
                }
            }
            .frame(width: size, alignment: circular ? .center : .leading)
            .offset(y: isFocused ? 12 : 0)
            .animation(.spring(response: 0.28, dampingFraction: 0.82), value: isFocused)
        }
    }
}

// MARK: - 发现链接与电台艺术海报卡片（对标 iOS MyGoNavIconKind，彻底解决无图灰底音符占位问题）

public enum TVNavIconKind: String, Sendable {
    case chart
    case radio
    case calendar
    case audiobook
    case podcast
    case discover
    case artist
    case album
    case playlist
    case heart
    case recent
    case cloud
    case vip
    case note

    public var badgeSymbol: String {
        switch self {
        case .chart: return "chart.bar.fill"
        case .radio: return "dot.radiowaves.left.and.right"
        case .calendar: return "calendar"
        case .audiobook: return "book.closed.fill"
        case .podcast: return "mic.fill"
        case .discover: return "sparkles"
        case .artist: return "person.wave.2.fill"
        case .album: return "opticaldisc.fill"
        case .playlist: return "music.note.list"
        case .heart: return "heart.fill"
        case .recent: return "clock.fill"
        case .cloud: return "icloud.fill"
        case .vip: return "crown.fill"
        case .note: return "music.note"
        }
    }

    public var watermarkSymbol: String {
        switch self {
        case .chart: return "chart.line.uptrend.xyaxis"
        case .radio: return "antenna.radiowaves.left.and.right"
        case .audiobook: return "headphones"
        case .podcast: return "waveform"
        case .discover: return "music.quarternote.3"
        default: return badgeSymbol
        }
    }

    public var badgeTag: String {
        switch self {
        case .chart: return "TOP"
        case .radio: return "FM"
        case .vip: return "VIP"
        default: return ""
        }
    }

    /// 12 套 Apple Music 级低饱和客厅大屏渐变色盘（确保无封面主题卡多姿多彩、白字高对比且永不撞成同一块紫）
    public static let themePalettes: [(start: Color, end: Color)] = [
        (Color(red: 0.84, green: 0.24, blue: 0.36), Color(red: 0.48, green: 0.10, blue: 0.24)), // 0. 绯红莓果
        (Color(red: 0.22, green: 0.42, blue: 0.86), Color(red: 0.12, green: 0.20, blue: 0.54)), // 1. 午夜钴蓝
        (Color(red: 0.14, green: 0.60, blue: 0.56), Color(red: 0.07, green: 0.32, blue: 0.38)), // 2. 翡翠青瓷
        (Color(red: 0.84, green: 0.52, blue: 0.18), Color(red: 0.50, green: 0.24, blue: 0.08)), // 3. 暖金琥珀
        (Color(red: 0.48, green: 0.30, blue: 0.82), Color(red: 0.26, green: 0.14, blue: 0.54)), // 4. 暮光紫罗兰
        (Color(red: 0.86, green: 0.36, blue: 0.24), Color(red: 0.52, green: 0.16, blue: 0.14)), // 5. 珊瑚赤橙
        (Color(red: 0.18, green: 0.54, blue: 0.78), Color(red: 0.09, green: 0.26, blue: 0.48)), // 6. 深海靛青
        (Color(red: 0.76, green: 0.24, blue: 0.52), Color(red: 0.42, green: 0.10, blue: 0.34)), // 7. 玫瑰酒红
        (Color(red: 0.20, green: 0.58, blue: 0.38), Color(red: 0.10, green: 0.32, blue: 0.22)), // 8. 森林松绿
        (Color(red: 0.68, green: 0.44, blue: 0.26), Color(red: 0.38, green: 0.22, blue: 0.14)), // 9. 焦糖古铜
        (Color(red: 0.66, green: 0.26, blue: 0.74), Color(red: 0.36, green: 0.12, blue: 0.48)), // 10. 霞光洋红
        (Color(red: 0.16, green: 0.62, blue: 0.72), Color(red: 0.08, green: 0.30, blue: 0.44))  // 11. 极光青蓝
    ]

    /// 跨进程稳定的 FNV-1a 确定性色盘索引，保证同一主题每次打开保持一致视觉印象，同时 40 个无图主题自然分散不撞色
    public static func stablePaletteIndex(for seed: String, paletteCount: Int = 12) -> Int {
        guard paletteCount > 0 else { return 0 }
        let normalized = seed.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        var hash: UInt64 = 14_695_981_039_346_656_037
        for byte in normalized.utf8 {
            hash ^= UInt64(byte)
            hash &*= 1_099_511_628_211
        }
        return Int(hash % UInt64(paletteCount))
    }

    /// 主题卡片的完整视觉解析结果（色盘索引 + 中文语义图标 + 水印）
    public struct ResolvedThemeArtwork: Equatable, Sendable {
        public let paletteIndex: Int
        public let symbol: String
        public let watermarkSymbol: String
        public let usesDynamicPalette: Bool
    }

    /// 按中文流派 / 情绪 / 场景语义解析无封面卡片的专属图标与 12 色盘索引
    public static func resolveThemeArtwork(
        page: String,
        title: String,
        subtitle: String? = nil,
        navigationIcon: String? = nil
    ) -> ResolvedThemeArtwork {
        let kind = resolve(page: page, title: title, subtitle: subtitle, navigationIcon: navigationIcon)
        // 非通用主题入口（排行榜、私人 FM、有声书、日推等）沿用各自固定品牌语义与图标
        guard kind == .discover || kind == .note || kind == .playlist else {
            return ResolvedThemeArtwork(
                paletteIndex: stablePaletteIndex(for: title),
                symbol: kind.badgeSymbol,
                watermarkSymbol: kind.watermarkSymbol,
                usesDynamicPalette: false
            )
        }

        let seed = title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? page : title
        let paletteIdx = stablePaletteIndex(for: seed, paletteCount: themePalettes.count)
        let text = "\(title) \(subtitle ?? "")".lowercased()

        let matchedSymbol: String? = {
            if text.contains("嘻哈") || text.contains("说唱") || text.contains("rap") || text.contains("hip") {
                return "flame.fill"
            }
            if text.contains("摇滚") || text.contains("乐队") || text.contains("rock") || text.contains("朋克") || text.contains("金属") || text.contains("吉他") {
                return "guitars.fill"
            }
            if text.contains("国风") || text.contains("古风") || text.contains("戏曲") || text.contains("民乐") || text.contains("古韵") {
                return "leaf.fill"
            }
            if text.contains("电音") || text.contains("dj") || text.contains("舞曲") || text.contains("蹦迪") || text.contains("劲爆") || text.contains("心潮") || text.contains("高能") || text.contains("燃") {
                return "bolt.fill"
            }
            if text.contains("民谣") || text.contains("乡村") || text.contains("民歌") || text.contains("诗和远方") {
                return "music.mic"
            }
            if text.contains("粤") || text.contains("港乐") || text.contains("经典") || text.contains("怀旧") || text.contains("留声机") || text.contains("老歌") || text.contains("80") || text.contains("90") {
                return "opticaldisc.fill"
            }
            if text.contains("睡") || text.contains("夜") || text.contains("晚安") || text.contains("助眠") || text.contains("安静") || text.contains("请个假") || text.contains("治愈") || text.contains("轻音乐") || text.contains("纯音乐") {
                return "moon.stars.fill"
            }
            if text.contains("运动") || text.contains("跑步") || text.contains("健身") || text.contains("燃脂") || text.contains("出发") || text.contains("早安") || text.contains("通勤") {
                return "figure.run"
            }
            if text.contains("欧美") || text.contains("韩") || text.contains("日") || text.contains("英文") || text.contains("外语") || text.contains("k-pop") || text.contains("j-pop") {
                return "globe.asia.australia.fill"
            }
            if text.contains("学习") || text.contains("专注") || text.contains("工作") || text.contains("办公") || text.contains("读书") || text.contains("书房") {
                return "book.fill"
            }
            if text.contains("咖啡") || text.contains("下午茶") || text.contains("爵士") || text.contains("jazz") || text.contains("chill") || text.contains("放松") {
                return "cup.and.saucer.fill"
            }
            if text.contains("车") || text.contains("驾") || text.contains("旅行") || text.contains("公路") || text.contains("自驾") {
                return "car.fill"
            }
            if text.contains("影视") || text.contains("电影") || text.contains("ost") || text.contains("剧") {
                return "film.fill"
            }
            if text.contains("游戏") || text.contains("电竞") || text.contains("二次元") || text.contains("动漫") || text.contains("acg") {
                return "gamecontroller.fill"
            }
            if text.contains("男声") || text.contains("女声") || text.contains("情歌") || text.contains("浪漫") || text.contains("恋爱") || text.contains("甜蜜") || text.contains("伤感") {
                return "heart.circle.fill"
            }
            if text.contains("网络") || text.contains("潮流") || text.contains("流行") || text.contains("热歌") || text.contains("宝藏") || text.contains("00后") || text.contains("最前线") {
                return "headphones"
            }
            return nil
        }()

        let fallbackSymbols = [
            "headphones",
            "music.quarternote.3",
            "waveform",
            "music.note",
            "hifispeaker.fill",
            "sparkles"
        ]
        let resolvedSymbol = matchedSymbol ?? fallbackSymbols[paletteIdx % fallbackSymbols.count]
        return ResolvedThemeArtwork(
            paletteIndex: paletteIdx,
            symbol: resolvedSymbol,
            watermarkSymbol: resolvedSymbol,
            usesDynamicPalette: true
        )
    }

    public var gradientColors: (start: Color, end: Color) {
        switch self {
        case .chart:
            return (Color(red: 0.98, green: 0.26, blue: 0.36), Color(red: 0.68, green: 0.08, blue: 0.22))
        case .radio:
            return (Color(red: 0.32, green: 0.42, blue: 0.98), Color(red: 0.46, green: 0.18, blue: 0.84))
        case .calendar:
            return (Color(red: 0.99, green: 0.50, blue: 0.20), Color(red: 0.82, green: 0.22, blue: 0.18))
        case .audiobook:
            return (Color(red: 0.94, green: 0.62, blue: 0.18), Color(red: 0.66, green: 0.30, blue: 0.10))
        case .podcast:
            return (Color(red: 0.58, green: 0.32, blue: 0.96), Color(red: 0.34, green: 0.14, blue: 0.74))
        case .discover:
            return (Color(red: 0.94, green: 0.28, blue: 0.56), Color(red: 0.54, green: 0.16, blue: 0.78))
        case .artist:
            return (Color(red: 0.95, green: 0.40, blue: 0.28), Color(red: 0.68, green: 0.18, blue: 0.22))
        case .album, .playlist, .note:
            return (Color(red: 0.16, green: 0.68, blue: 0.64), Color(red: 0.08, green: 0.38, blue: 0.50))
        case .heart:
            return (Color(red: 0.98, green: 0.26, blue: 0.46), Color(red: 0.68, green: 0.10, blue: 0.28))
        case .recent, .cloud:
            return (Color(red: 0.18, green: 0.64, blue: 0.98), Color(red: 0.10, green: 0.34, blue: 0.78))
        case .vip:
            return (Color(red: 0.95, green: 0.70, blue: 0.22), Color(red: 0.66, green: 0.38, blue: 0.08))
        }
    }

    public static func resolve(page: String, title: String, subtitle: String? = nil, navigationIcon: String? = nil) -> TVNavIconKind {
        let combined = "\(page) \(title) \(subtitle ?? "")".lowercased()
        // 「有声书/小说/广播剧」在插件 navigation 中常复用 podcast 图标，优先按内容语义展示暖金书本艺术卡以提升辨识度
        if combined.contains("有声") || combined.contains("小说") || combined.contains("广播剧") || combined.contains("讲座") || combined.contains("audiobook") {
            return .audiobook
        }

        let iconLower = navigationIcon?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() ?? ""
        switch iconLower {
        case "chart": return .chart
        case "radio": return .radio
        case "calendar": return .calendar
        case "podcast": return .podcast
        case "artist": return .artist
        case "album": return .album
        case "playlist": return .playlist
        case "heart": return .heart
        case "recent": return .recent
        case "cloud": return .cloud
        case "vip": return .vip
        case "discover", "star", "home": return .discover
        default: break
        }

        if combined.contains("排行") || combined.contains("榜单") || combined.contains("chart") || combined.contains("rank") || combined.contains("toplist") {
            return .chart
        }
        if combined.contains("book") {
            return .audiobook
        }
        if combined.contains("fm") || combined.contains("电台") || combined.contains("radio") || combined.contains("station") {
            return .radio
        }
        if combined.contains("每日推荐") || combined.contains("日推") || combined.contains("daily") {
            return .calendar
        }
        if combined.contains("播客") || combined.contains("podcast") || combined.contains("show") {
            return .podcast
        }
        if combined.contains("发现") || combined.contains("discover") || combined.contains("explore") {
            return .discover
        }
        if combined.contains("歌手") || combined.contains("artist") {
            return .artist
        }
        if combined.contains("专辑") || combined.contains("新碟") || combined.contains("album") {
            return .album
        }
        if combined.contains("歌单") || combined.contains("playlist") {
            return .playlist
        }
        if combined.contains("vip") || combined.contains("会员") { return .vip }
        if combined.contains("云盘") || combined.contains("cloud") { return .cloud }
        if combined.contains("喜欢") || combined.contains("heart") { return .heart }
        if combined.contains("最近") || combined.contains("recent") { return .recent }
        return .discover
    }
}

/// 发现分区链接卡片：有封面图自动展示高清封套，无封面图则呈现 Apple Music 风格渐变语义艺术海报
public struct TVBrowseLinkCardButton: View {
    public let title: String
    public let subtitle: String?
    public let page: String
    public let imageURL: String?
    public let navigationIcon: String?
    public let size: CGFloat
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        subtitle: String? = nil,
        page: String,
        imageURL: String? = nil,
        navigationIcon: String? = nil,
        size: CGFloat = TVDesign.albumCardSize,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle
        self.page = page
        self.imageURL = imageURL
        self.navigationIcon = navigationIcon
        self.size = size
        self.action = action
    }

    public var body: some View {
        let hasURL = !(imageURL?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true)
        let kind = TVNavIconKind.resolve(page: page, title: title, subtitle: subtitle, navigationIcon: navigationIcon)
        let artwork = TVNavIconKind.resolveThemeArtwork(
            page: page,
            title: title,
            subtitle: subtitle,
            navigationIcon: navigationIcon
        )
        let colors = artwork.usesDynamicPalette
            ? TVNavIconKind.themePalettes[artwork.paletteIndex % TVNavIconKind.themePalettes.count]
            : kind.gradientColors
        let shape = RoundedRectangle(cornerRadius: TVDesign.cardCornerRadius, style: .continuous)

        VStack(alignment: .leading, spacing: 14) {
            Button(action: action) {
                ZStack {
                    // 语义渐变艺术海报作为无图态与网络图加载/失败兜底，杜绝出现灰底空框或千篇一律粉紫块
                    LinearGradient(
                        colors: [colors.start, colors.end],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )

                    // 左上玻璃高光折射
                    RadialGradient(
                        colors: [.white.opacity(0.28), .clear],
                        center: UnitPoint(x: 0.16, y: 0.14),
                        startRadius: 6,
                        endRadius: size * 0.78
                    )

                    // 右下低饱和巨幅装饰水印
                    Image(systemName: artwork.watermarkSymbol)
                        .font(.system(size: size * 0.56, weight: .bold))
                        .foregroundStyle(.white.opacity(0.11))
                        .offset(x: size * 0.24, y: size * 0.24)

                    if !hasURL {
                        // 底部柔和暗化衬托卡内大字标题，对标 Apple Music 浏览分类海报
                        LinearGradient(
                            stops: [
                                .init(color: .clear, location: 0.36),
                                .init(color: .black.opacity(0.36), location: 1.0)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        )

                        VStack(alignment: .leading, spacing: 0) {
                            HStack(alignment: .top) {
                                // 左上角磨砂玻璃图标圆徽
                                ZStack {
                                    Circle()
                                        .fill(.white.opacity(0.18))
                                        .frame(width: size * 0.25, height: size * 0.25)
                                    Image(systemName: artwork.symbol)
                                        .font(.system(size: size * 0.125, weight: .semibold))
                                        .foregroundStyle(.white)
                                }
                                Spacer(minLength: 8)
                                if !kind.badgeTag.isEmpty {
                                    Text(kind.badgeTag)
                                        .font(.system(size: 16, weight: .heavy, design: .rounded))
                                        .tracking(1.1)
                                        .foregroundStyle(.white.opacity(0.90))
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 5)
                                        .background(Capsule().fill(.white.opacity(0.18)))
                                }
                            }
                            Spacer(minLength: 8)
                            Text(title)
                                .font(.system(size: max(22, size * 0.105), weight: .heavy))
                                .foregroundStyle(.white)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                                .shadow(color: .black.opacity(0.32), radius: 8, y: 3)
                        }
                        .padding(22)
                    } else {
                        // 有封面图时的极简图标兜底（无文字避免加载前闪烁）
                        Image(systemName: artwork.symbol)
                            .font(.system(size: size * 0.32, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.92))
                            .shadow(color: .black.opacity(0.28), radius: 14, y: 6)

                        TVArtworkView(
                            urlString: imageURL,
                            size: size,
                            cornerRadius: TVDesign.cardCornerRadius,
                            hideFallbackBackground: true
                        )
                    }
                }
                .frame(width: size, height: size)
                .clipShape(shape)
                .overlay(shape.strokeBorder(.white.opacity(hasURL ? 0.14 : 0.22), lineWidth: 1.2))
            }
            #if os(tvOS)
            .buttonStyle(.card)
            #else
            .buttonStyle(.plain)
            #endif
            .focused($isFocused)

            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 25, weight: isFocused ? .bold : .semibold))
                    .foregroundStyle(isFocused ? .white : .white.opacity(0.88))
                    .lineLimit(1)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(.white.opacity(isFocused ? 0.78 : 0.56))
                        .lineLimit(1)
                }
            }
            .frame(width: size, alignment: .leading)
            .offset(y: isFocused ? 12 : 0)
            .animation(.spring(response: 0.28, dampingFraction: 0.82), value: isFocused)
        }
    }
}

/// 无限电台艺术卡片：有封面图展示真实封面，无封面图展示 Apple Music Radio 风格同心电波主题海报
public struct TVStationCardButton: View {
    public let station: Station
    public let paletteIndex: Int
    public let size: CGFloat
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        station: Station,
        paletteIndex: Int = 0,
        size: CGFloat = TVDesign.albumCardSize,
        action: @escaping () -> Void
    ) {
        self.station = station
        self.paletteIndex = paletteIndex
        self.size = size
        self.action = action
    }

    private static let palettes: [(start: Color, end: Color, symbol: String)] = [
        (Color(red: 0.28, green: 0.44, blue: 0.98), Color(red: 0.48, green: 0.18, blue: 0.86), "dot.radiowaves.left.and.right"),
        (Color(red: 0.10, green: 0.72, blue: 0.66), Color(red: 0.08, green: 0.36, blue: 0.58), "waveform.path.ecg"),
        (Color(red: 0.96, green: 0.34, blue: 0.46), Color(red: 0.66, green: 0.14, blue: 0.42), "sparkles"),
        (Color(red: 0.96, green: 0.54, blue: 0.20), Color(red: 0.74, green: 0.22, blue: 0.22), "music.note.house.fill")
    ]

    public var body: some View {
        let hasURL = !(station.imageUrl?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true)
        let palette = Self.palettes[abs(paletteIndex) % Self.palettes.count]
        let shape = RoundedRectangle(cornerRadius: TVDesign.cardCornerRadius, style: .continuous)

        VStack(alignment: .leading, spacing: 14) {
            Button(action: action) {
                ZStack {
                    LinearGradient(
                        colors: [palette.start, palette.end],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )

                    // 同心柔和电波装饰圈
                    ForEach([0.42, 0.64, 0.86], id: \.self) { ratio in
                        Circle()
                            .strokeBorder(.white.opacity(0.14), lineWidth: 1.5)
                            .frame(width: size * ratio, height: size * ratio)
                    }

                    RadialGradient(
                        colors: [.white.opacity(0.28), .clear],
                        center: UnitPoint(x: 0.2, y: 0.15),
                        startRadius: 4,
                        endRadius: size * 0.75
                    )

                    // 左上 FM 电台徽标 + 右下轻盈播放圆徽
                    VStack {
                        HStack {
                            HStack(spacing: 5) {
                                Circle()
                                    .fill(Color.white)
                                    .frame(width: 7, height: 7)
                                Text("FM")
                                    .font(.system(size: 16, weight: .heavy, design: .rounded))
                                    .tracking(1.0)
                            }
                            .foregroundStyle(.white.opacity(0.92))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(Capsule().fill(.white.opacity(0.18)))
                            Spacer()
                        }
                        Spacer()
                        HStack {
                            Spacer()
                            Image(systemName: "play.circle.fill")
                                .font(.system(size: 36, weight: .semibold))
                                .foregroundStyle(.white.opacity(0.88))
                                .shadow(color: .black.opacity(0.28), radius: 8, y: 4)
                        }
                    }
                    .padding(18)

                    // 居中电台主符号
                    Image(systemName: palette.symbol)
                        .font(.system(size: size * 0.32, weight: .semibold))
                        .foregroundStyle(.white)
                        .shadow(color: .black.opacity(0.28), radius: 14, y: 6)

                    if hasURL {
                        TVArtworkView(
                            urlString: station.imageUrl,
                            size: size,
                            cornerRadius: TVDesign.cardCornerRadius,
                            hideFallbackBackground: true
                        )
                    }
                }
                .frame(width: size, height: size)
                .clipShape(shape)
                .overlay(shape.strokeBorder(.white.opacity(hasURL ? 0.14 : 0.22), lineWidth: 1.2))
            }
            #if os(tvOS)
            .buttonStyle(.card)
            #else
            .buttonStyle(.plain)
            #endif
            .focused($isFocused)

            VStack(alignment: .leading, spacing: 4) {
                Text(station.name)
                    .font(.system(size: 25, weight: isFocused ? .bold : .semibold))
                    .foregroundStyle(isFocused ? .white : .white.opacity(0.88))
                    .lineLimit(1)
                if let desc = station.description, !desc.isEmpty {
                    Text(desc)
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(.white.opacity(isFocused ? 0.78 : 0.56))
                        .lineLimit(1)
                }
            }
            .frame(width: size, alignment: .leading)
            .offset(y: isFocused ? 12 : 0)
            .animation(.spring(response: 0.28, dampingFraction: 0.82), value: isFocused)
        }
    }
}

/// 精致可聚焦内联元数据跳转胶囊（用于播放页/专辑页一键直达歌手或专辑详情，默认极简、聚焦高对比白亮）
public struct TVMetadataLinkPill: View {
    public let title: String
    public let systemImage: String?
    public let fontSize: CGFloat
    public let fontWeight: Font.Weight
    public let foregroundColor: Color
    public let compact: Bool
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        systemImage: String? = nil,
        fontSize: CGFloat = 26,
        fontWeight: Font.Weight = .semibold,
        foregroundColor: Color = .white.opacity(0.82),
        compact: Bool = false,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.systemImage = systemImage
        self.fontSize = fontSize
        self.fontWeight = fontWeight
        self.foregroundColor = foregroundColor
        self.compact = compact
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: compact ? 6 : 9) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: fontSize * 0.74, weight: .semibold))
                }
                Text(title)
                    .font(.system(size: fontSize, weight: fontWeight))
                    .lineLimit(1)
                Image(systemName: "chevron.right")
                    .font(.system(size: fontSize * 0.56, weight: .bold))
                    .opacity(isFocused ? 0.85 : 0.48)
            }
            .foregroundStyle(isFocused ? .black : foregroundColor)
            .padding(.horizontal, compact ? 12 : 16)
            .padding(.vertical, compact ? 5 : 8)
            .background(
                Capsule()
                    .fill(isFocused ? Color.white : Color.white.opacity(0.08))
            )
            .overlay(
                Capsule()
                    .strokeBorder(Color.white.opacity(isFocused ? 0 : 0.12), lineWidth: 1)
            )
            .scaleEffect(isFocused ? 1.04 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.34 : 0), radius: isFocused ? 14 : 0, y: isFocused ? 6 : 0)
            .animation(.spring(response: 0.22, dampingFraction: 0.80), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// 大屏高对比聚焦胶囊按钮（用于 Hero / 详情页 / 播放控制）
public struct TVActionPillButton: View {
    public let title: String
    public let systemImage: String
    public let prominent: Bool
    public let accent: Color
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        systemImage: String,
        prominent: Bool = false,
        accent: Color = TVDesign.accentColor(for: .crimson),
        action: @escaping () -> Void
    ) {
        self.title = title
        self.systemImage = systemImage
        self.prominent = prominent
        self.accent = accent
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: systemImage)
                    .font(.system(size: 23, weight: .semibold))
                Text(title)
                    .font(.system(size: 24, weight: .semibold))
                    .lineLimit(1)
            }
            .foregroundStyle(isFocused ? .black : (prominent ? .white : .white.opacity(0.92)))
            .padding(.horizontal, 30)
            .padding(.vertical, 16)
            .background(
                Capsule()
                    .fill(
                        isFocused
                            ? Color.white
                            : (prominent ? accent : Color.white.opacity(0.14))
                    )
            )
            .overlay(
                Capsule()
                    .strokeBorder(Color.white.opacity(isFocused ? 0 : 0.20), lineWidth: 1)
            )
            .scaleEffect(isFocused ? 1.06 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.42 : 0.16), radius: isFocused ? 20 : 8, y: isFocused ? 10 : 4)
            .animation(.spring(response: 0.25, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// 客厅大屏歌曲行（支持焦点弹性放大、播放中声波动画、长按上下文菜单）
public struct TVTrackRowView: View {
    @EnvironmentObject private var app: AppModel
    public let track: Track
    public let index: Int?
    public let showArtwork: Bool
    public let showAlbumName: Bool
    public let onPlay: () -> Void
    public let onOpenAlbum: ((Album) -> Void)?
    public let onOpenArtist: ((Artist) -> Void)?
    public let onRemoveFromQueue: (() -> Void)?

    @FocusState private var isFocused: Bool

    public init(
        track: Track,
        index: Int? = nil,
        showArtwork: Bool = true,
        showAlbumName: Bool = true,
        onPlay: @escaping () -> Void,
        onOpenAlbum: ((Album) -> Void)? = nil,
        onOpenArtist: ((Artist) -> Void)? = nil,
        onRemoveFromQueue: (() -> Void)? = nil
    ) {
        self.track = track
        self.index = index
        self.showArtwork = showArtwork
        self.showAlbumName = showAlbumName
        self.onPlay = onPlay
        self.onOpenAlbum = onOpenAlbum
        self.onOpenArtist = onOpenArtist
        self.onRemoveFromQueue = onRemoveFromQueue
    }

    public var body: some View {
        let isCurrent = app.player.currentTrack?.compositeKey == track.compositeKey
        let isLiked = app.isTrackLiked(track)
        let isUnavailable = track.unavailable == true
        let accent = TVDesign.accentColor(for: app.settings.accentPreset)

        Button {
            if isUnavailable {
                app.showToast(I18n.t("This track is currently unavailable (VIP or copyright restricted)"))
            } else {
                onPlay()
            }
        } label: {
            HStack(spacing: 20) {
                if let index {
                    ZStack {
                        // 仅在无封面列表（如专辑曲目页）于序号列显示播控状态，避免与封面叠层形成双图标冗余
                        if isCurrent && !showArtwork {
                            Image(systemName: app.player.isPlaying ? "waveform" : "pause.fill")
                                .font(.system(size: 22, weight: .bold))
                                .foregroundStyle(isFocused ? .black : accent)
                        } else {
                            Text("\(index + 1)")
                                .font(.system(size: 22, weight: isCurrent ? .bold : .medium, design: .rounded))
                                .foregroundStyle(
                                    isFocused
                                        ? .black.opacity(isUnavailable ? 0.45 : 0.68)
                                        : (isCurrent ? accent : .white.opacity(0.45))
                                )
                        }
                    }
                    .frame(width: 42, alignment: .center)
                }

                if showArtwork {
                    ZStack {
                        TVArtworkView(urlString: track.album.imageUrl, size: 74, cornerRadius: 12)
                            .saturation(isUnavailable ? 0.35 : 1.0)
                        if isCurrent {
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(.black.opacity(0.45))
                                .frame(width: 74, height: 74)
                            Image(systemName: app.player.isPlaying ? "waveform" : "pause.fill")
                                .font(.system(size: 26, weight: .bold))
                                .foregroundStyle(accent)
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 5) {
                    Text(track.name)
                        .font(.system(size: 26, weight: .semibold))
                        .foregroundStyle(
                            isFocused
                                ? (isUnavailable ? Color.black.opacity(0.55) : Color.black)
                                : (isCurrent ? accent : .white)
                        )
                        .lineLimit(1)

                    HStack(spacing: 10) {
                        if !track.artistNames.isEmpty {
                            Text(track.artistNames)
                                .lineLimit(1)
                        }
                        if showAlbumName && !track.album.name.isEmpty {
                            if !track.artistNames.isEmpty {
                                Text("·")
                            }
                            Text(track.album.name)
                                .lineLimit(1)
                        }
                    }
                    .font(.system(size: 20, weight: .regular))
                    .foregroundStyle(isFocused ? .black.opacity(isUnavailable ? 0.45 : 0.68) : .white.opacity(0.58))
                }

                Spacer(minLength: 16)

                if isUnavailable {
                    Text(I18n.t("Unavailable"))
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundStyle(isFocused ? Color.black.opacity(0.66) : Color.white.opacity(0.74))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 5)
                        .background(
                            Capsule()
                                .fill(isFocused ? Color.black.opacity(0.10) : Color.white.opacity(0.12))
                        )
                }

                if isLiked {
                    Image(systemName: "heart.fill")
                        .font(.system(size: 20))
                        .foregroundStyle(isFocused ? accent : accent.opacity(0.9))
                }

                if track.duration > 0 {
                    Text(TVDesign.formatDuration(track.durationSeconds))
                        .font(.system(size: 22, weight: .medium, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(isFocused ? .black.opacity(isUnavailable ? 0.45 : 0.68) : .white.opacity(0.50))
                }
            }
            .opacity(isUnavailable && !isFocused ? 0.45 : 1.0)
            .padding(.horizontal, 24)
            .padding(.vertical, 16)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(
                        isFocused
                            ? Color.white
                            : (isCurrent ? Color.white.opacity(0.11) : Color.white.opacity(0.05))
                    )
            )
            .scaleEffect(isFocused ? 1.025 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.38 : 0), radius: isFocused ? 18 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.80), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
        #if os(tvOS)
        .onPlayPauseCommand {
            if isCurrent || isUnavailable {
                app.player.togglePlay()
            } else {
                onPlay()
            }
        }
        #endif
        .contextMenu {
            if !isUnavailable {
                Button {
                    onPlay()
                } label: {
                    Label(I18n.t("Play"), systemImage: "play.fill")
                }
                Button {
                    app.player.playNext(track)
                    app.showToast(I18n.t("Playing next"))
                } label: {
                    Label(I18n.t("Play Next"), systemImage: "text.insert")
                }
                Button {
                    app.player.enqueue(track)
                    app.showToast(I18n.t("Added to Up Next"))
                } label: {
                    Label(I18n.t("Add to Up Next"), systemImage: "text.append")
                }
            }
            Button {
                Task { await app.toggleLike(track) }
            } label: {
                Label(
                    isLiked ? I18n.t("Unlike") : I18n.t("Like"),
                    systemImage: isLiked ? "heart.slash" : "heart"
                )
            }
            if !track.album.id.isEmpty, let onOpenAlbum {
                Button {
                    onOpenAlbum(track.album)
                } label: {
                    Label(I18n.t("Go to Album"), systemImage: "square.stack")
                }
            }
            if let firstArtist = track.resolvedArtistsForNavigation.first, let onOpenArtist {
                Button {
                    onOpenArtist(firstArtist)
                } label: {
                    Label(I18n.t("Go to Artist"), systemImage: "person.wave.2")
                }
            }
            if let onRemoveFromQueue {
                Divider()
                Button(role: .destructive, action: onRemoveFromQueue) {
                    Label(I18n.t("Remove from Up Next"), systemImage: "minus.circle")
                }
            }
        }
    }
}

/// 音质与编码格式徽标（FLAC / ALAC / AAC / MP3）
/// 100% 原生 Apple Music 官方无损矢量图标（直接采用 CoreGlyphsPrivate `apple.music.lossless` Semibold 42 段三次贝塞尔闭合轮廓）
public struct TVAppleLosslessGlyphView: View {
    public let color: Color

    public init(color: Color) {
        self.color = color
    }

    public var body: some View {
        TVAppleOfficialLosslessShape()
            .fill(color)
            .accessibilityHidden(true)
    }
}

private struct TVAppleOfficialLosslessShape: Shape {
    func path(in rect: CGRect) -> Path {
        let w = rect.width
        let h = rect.height
        let bw: CGFloat = 38.553
        let bh: CGFloat = 20.3166
        @inline(__always) func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
            CGPoint(x: rect.minX + (x / bw) * w, y: rect.minY + (y / bh) * h)
        }

        var p = Path()
        p.move(to: pt(17.4265, 20.3166))
        p.addCurve(to: pt(20.3736, 18.9226), control1: pt(18.7106, 20.3166), control2: pt(19.6537, 19.6949))
        p.addLine(to: pt(19.4400, 17.5569))
        p.addCurve(to: pt(17.9373, 18.2647), control1: pt(18.9825, 18.0158), control2: pt(18.4782, 18.2647))
        p.addCurve(to: pt(6.4345, 0.0000), control1: pt(13.9187, 18.2647), control2: pt(13.4054, 0.0000))
        p.addCurve(to: pt(0.0667, 11.3153), control1: pt(2.5454, 0.0000), control2: pt(0.6523, 5.5869))
        p.addCurve(to: pt(0.8247, 12.3033), control1: pt(0.0000, 11.9590), control2: pt(0.2751, 12.3033))
        p.addCurve(to: pt(1.5550, 11.5762), control1: pt(1.2376, 12.3033), control2: pt(1.4989, 12.0639))
        p.addCurve(to: pt(5.8014, 2.0782), control1: pt(1.9151, 8.1912), control2: pt(3.2274, 2.0782))
        p.addCurve(to: pt(8.5462, 5.4584), control1: pt(7.2308, 2.0782), control2: pt(8.0552, 3.7081))
        p.addCurve(to: pt(7.3797, 11.3153), control1: pt(8.0665, 7.0166), control2: pt(7.6613, 8.7360))
        p.addCurve(to: pt(8.1377, 12.3033), control1: pt(7.3174, 11.9590), control2: pt(7.5838, 12.3033))
        p.addCurve(to: pt(8.8706, 11.5762), control1: pt(8.5619, 12.3033), control2: pt(8.8232, 12.0639))
        p.addCurve(to: pt(9.4831, 8.0118), control1: pt(8.9790, 10.6656), control2: pt(9.2170, 8.9324))
        p.addCurve(to: pt(17.4265, 20.3166), control1: pt(10.9590, 12.8857), control2: pt(13.0785, 20.3166))
        p.closeSubpath()

        p.move(to: pt(24.8399, 20.3166))
        p.addCurve(to: pt(27.6663, 19.0471), control1: pt(25.9926, 20.3166), control2: pt(26.9602, 19.7932))
        p.addLine(to: pt(26.7027, 17.6970))
        p.addCurve(to: pt(25.3570, 18.2647), control1: pt(26.3371, 18.0158), control2: pt(25.8804, 18.2647))
        p.addCurve(to: pt(13.8414, 0.0000), control1: pt(21.3716, 18.2647), control2: pt(20.8274, 0.0000))
        p.addCurve(to: pt(10.8135, 1.3941), control1: pt(12.5047, 0.0000), control2: pt(11.5246, 0.6217))
        p.addLine(to: pt(11.7603, 2.7773))
        p.addCurve(to: pt(13.2630, 2.0782), control1: pt(12.2284, 2.3271), control2: pt(12.7221, 2.0782))
        p.addCurve(to: pt(24.8399, 20.3166), control1: pt(17.0405, 2.0782), control2: pt(17.8761, 20.3166))
        p.closeSubpath()

        p.move(to: pt(32.1690, 20.3166))
        p.addCurve(to: pt(38.5456, 9.0013), control1: pt(36.0581, 20.3166), control2: pt(37.9600, 14.7297))
        p.addCurve(to: pt(37.7788, 8.0133), control1: pt(38.6035, 8.3576), control2: pt(38.3284, 8.0133))
        p.addCurve(to: pt(37.0485, 8.7404), control1: pt(37.3659, 8.0133), control2: pt(37.1046, 8.2527))
        p.addCurve(to: pt(32.8109, 18.2296), control1: pt(36.6885, 12.1254), control2: pt(35.3893, 18.2296))
        p.addCurve(to: pt(30.0661, 14.8495), control1: pt(31.3815, 18.2296), control2: pt(30.5483, 16.6086))
        p.addCurve(to: pt(31.2326, 9.0013), control1: pt(30.5370, 13.3000), control2: pt(30.9510, 11.5788))
        p.addCurve(to: pt(30.4746, 8.0133), control1: pt(31.2949, 8.3576), control2: pt(31.0234, 8.0133))
        p.addCurve(to: pt(29.7330, 8.7404), control1: pt(30.0416, 8.0133), control2: pt(29.7909, 8.2527))
        p.addCurve(to: pt(29.1292, 12.3048), control1: pt(29.6352, 9.6511), control2: pt(29.3865, 11.3755))
        p.addCurve(to: pt(21.1771, 0.0000), control1: pt(27.6533, 7.4310), control2: pt(25.5251, 0.0000))
        p.addCurve(to: pt(18.2387, 1.4028), control1: pt(19.8930, 0.0000), control2: pt(18.9498, 0.6217))
        p.addLine(to: pt(19.1723, 2.7598))
        p.addCurve(to: pt(20.6681, 2.0520), control1: pt(19.6229, 2.3008), control2: pt(20.1253, 2.0520))
        p.addCurve(to: pt(32.1690, 20.3166), control1: pt(24.6848, 2.0520), control2: pt(25.2069, 20.3166))
        p.closeSubpath()
        return p
    }
}

/// Apple Music 官方级音质与无损徽标（100% 复用官方无损三波浪矢量标 + 真实解码容器/采样率分级，支持聚焦点击弹出音频信号链路详情）
public struct TVAudioFormatBadge: View {
    public let signalPath: AudioSignalPathInfo
    public let stream: StreamInfo?
    public let track: Track?
    public var compact: Bool = false
    public var onTap: (() -> Void)? = nil

    @FocusState private var isFocused: Bool

    public init(
        signalPath: AudioSignalPathInfo,
        stream: StreamInfo?,
        track: Track?,
        compact: Bool = false,
        onTap: (() -> Void)? = nil
    ) {
        self.signalPath = signalPath
        self.stream = stream
        self.track = track
        self.compact = compact
        self.onTap = onTap
    }

    private var losslessGold: Color {
        Color(red: 0.98, green: 0.85, blue: 0.50)
    }

    private var resolvedCodecText: String {
        let c = signalPath.codecFormat.trimmingCharacters(in: .whitespacesAndNewlines)
        if !c.isEmpty && c.caseInsensitiveCompare("Audio") != .orderedSame {
            return c
        }
        if let rawType = stream?.type?.trimmingCharacters(in: .whitespacesAndNewlines), !rawType.isEmpty {
            return PlayerEngine.resolvedCodecLabel(streamType: rawType, url: stream.flatMap { URL(string: $0.url) })
        }
        if let urlStr = stream?.url,
           let parsed = URL(string: urlStr) {
            let ext = parsed.pathExtension.uppercased()
            if !ext.isEmpty && ext.count <= 5 { return ext }
        }
        return ""
    }

    private var resolvedBitrateText: String? {
        guard let br = stream?.bitRate, br > 0 else { return nil }
        let kbps = br > 10_000 ? br / 1000 : br
        guard kbps > 0 else { return nil }
        return "\(kbps) kbps"
    }

    private var badgeLabel: String {
        let codec = resolvedCodecText
        if signalPath.isHiResLossless {
            if compact {
                return I18n.t("Hi-Res Lossless")
            }
            let spec = signalPath.sampleSpecLabel
            return spec.isEmpty ? I18n.t("Hi-Res Lossless") : "\(I18n.t("Hi-Res Lossless")) · \(spec)"
        }
        if signalPath.isLossless {
            if compact {
                return codec.isEmpty ? I18n.t("Lossless") : "\(I18n.t("Lossless")) · \(codec)"
            }
            if !codec.isEmpty && codec != "Audio" {
                let spec = signalPath.sampleSpecLabel
                if !spec.isEmpty {
                    return "\(I18n.t("Lossless")) · \(codec) \(spec)"
                }
                if let br = resolvedBitrateText {
                    return "\(I18n.t("Lossless")) · \(codec) \(br)"
                }
                return "\(I18n.t("Lossless")) · \(codec)"
            }
            return I18n.t("Lossless")
        }
        if !codec.isEmpty && codec != "Audio" {
            if !compact, let br = resolvedBitrateText {
                return "\(codec) · \(br)"
            }
            return codec
        }
        return signalPath.qualityTier
    }

    @ViewBuilder
    private var badgeContent: some View {
        let isLossless = signalPath.isLossless
        let isHiRes = signalPath.isHiResLossless
        let tint: Color = isFocused
            ? .black
            : (isHiRes ? losslessGold : (isLossless ? Color.white.opacity(0.95) : Color.white.opacity(0.80)))
        let strokeTint: Color = isFocused
            ? .clear
            : (isHiRes ? losslessGold.opacity(0.45) : (isLossless ? Color.white.opacity(0.28) : Color.white.opacity(0.18)))
        let fillColor: Color = isFocused
            ? .white
            : (isHiRes ? losslessGold.opacity(0.18) : Color.white.opacity(isLossless ? 0.14 : 0.10))

        HStack(spacing: compact ? 7 : 9) {
            if isLossless {
                TVAppleLosslessGlyphView(color: tint)
                    .frame(width: compact ? 22 : 25, height: compact ? 13 : 15)
            } else {
                Image(systemName: "waveform")
                    .font(.system(size: compact ? 14 : 16, weight: .bold))
                    .foregroundStyle(tint)
            }
            Text(badgeLabel)
                .font(.system(size: compact ? 16 : 18, weight: .semibold, design: .rounded))
                .foregroundStyle(tint)
                .lineLimit(1)
                .minimumScaleFactor(0.72)
                .allowsTightening(true)
        }
        .padding(.horizontal, compact ? 14 : 18)
        .padding(.vertical, compact ? 6 : 8)
        .background(
            Capsule()
                .fill(fillColor)
                .overlay(
                    Capsule()
                        .strokeBorder(strokeTint, lineWidth: 1)
                )
        )
        .scaleEffect(isFocused ? 1.07 : 1.0)
        .shadow(color: .black.opacity(isFocused ? 0.35 : 0), radius: isFocused ? 14 : 0, y: isFocused ? 6 : 0)
        .animation(.spring(response: 0.22, dampingFraction: 0.8), value: isFocused)
    }

    public var body: some View {
        if let onTap {
            Button(action: onTap) {
                badgeContent
            }
            .tvCleanFocusButton()
            .focused($isFocused)
            .accessibilityLabel(I18n.t("Audio Signal Path"))
        } else {
            badgeContent
        }
    }
}

/// Apple TV 大屏「音频信号链路」详情弹窗（1:1 对标 iOS AudioSignalPathSheet）
public struct TVAudioSignalPathSheet: View {
    public let info: AudioSignalPathInfo
    public let stream: StreamInfo?
    public let track: Track?
    public let accent: Color
    public let onDismiss: () -> Void

    public init(
        info: AudioSignalPathInfo,
        stream: StreamInfo?,
        track: Track?,
        accent: Color,
        onDismiss: @escaping () -> Void
    ) {
        self.info = info
        self.stream = stream
        self.track = track
        self.accent = accent
        self.onDismiss = onDismiss
    }

    private var losslessGold: Color {
        Color(red: 0.98, green: 0.85, blue: 0.50)
    }

    public var body: some View {
        let highlight = info.isLossless ? losslessGold : accent
        let bitrateLabel: String? = {
            guard let br = stream?.bitRate, br > 0 else { return nil }
            let kbps = br > 10_000 ? br / 1000 : br
            return kbps > 0 ? "\(kbps) kbps" : nil
        }()

        ZStack {
            TVAmbientBackdropView(artworkURL: track?.album.imageUrl, intensity: 0.82)

            VStack(alignment: .leading, spacing: 30) {
                HStack(alignment: .center, spacing: 24) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .fill(highlight.opacity(0.18))
                            .frame(width: 96, height: 96)
                            .overlay(
                                RoundedRectangle(cornerRadius: 24, style: .continuous)
                                    .strokeBorder(highlight.opacity(0.34), lineWidth: 1.2)
                            )
                        if info.isLossless {
                            TVAppleLosslessGlyphView(color: highlight)
                                .frame(width: 52, height: 28)
                        } else {
                            Image(systemName: "waveform")
                                .font(.system(size: 38, weight: .bold))
                                .foregroundStyle(highlight)
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text(info.isLossless && info.isWirelessCompressedOutput
                             ? I18n.t("Lossless Source · Bluetooth Audio")
                             : (info.isHiResLossless
                                ? I18n.t("Hi-Res Lossless")
                                : (info.isLossless ? I18n.t("Bit-Perfect Lossless") : I18n.t("Standard Audio"))))
                            .font(.system(size: 40, weight: .bold))
                            .foregroundStyle(.white)
                        if let track {
                            Text("\(track.name) · \(track.artistNames)")
                                .font(.system(size: 22, weight: .medium))
                                .foregroundStyle(.white.opacity(0.66))
                                .lineLimit(1)
                        }
                    }

                    Spacer()

                    TVActionPillButton(title: I18n.t("Done"), systemImage: "checkmark", prominent: true, accent: accent) {
                        onDismiss()
                    }
                }
                .tvFocusSection()

                LazyVGrid(
                    columns: [GridItem(.flexible(), spacing: 24), GridItem(.flexible(), spacing: 24)],
                    spacing: 20
                ) {
                    signalRow(title: I18n.t("Source"), value: info.sourceName, icon: "music.note.list", tint: highlight)
                    signalRow(
                        title: I18n.t("Container Format"),
                        value: "\(info.codecFormat) (\(info.qualityTier))",
                        icon: "doc.text.fill",
                        tint: highlight
                    )
                    signalRow(
                        title: I18n.t("Sample Rate & Bit Depth"),
                        value: info.sampleSpecLabel.isEmpty ? I18n.t("Detecting…") : info.sampleSpecLabel,
                        icon: "dial.high.fill",
                        tint: highlight
                    )
                    if let bitrateLabel {
                        signalRow(title: I18n.t("Bitrate"), value: bitrateLabel, icon: "speedometer", tint: highlight)
                    }
                    signalRow(title: I18n.t("Delivery"), value: info.deliveryMode, icon: "network", tint: highlight)
                    signalRow(title: I18n.t("Transition"), value: info.transitionMode, icon: "infinity", tint: highlight)
                    signalRow(
                        title: I18n.t("Audio Output"),
                        value: {
                            let portLabel = info.localizedOutputPortLabel
                            if info.outputSampleRateHz > 0 {
                                let khz = Double(info.outputSampleRateHz) / 1000.0
                                let khzText = abs(khz.rounded() - khz) < 0.05
                                    ? String(format: "%.0f kHz", khz)
                                    : String(format: "%.1f kHz", khz)
                                return "\(info.outputDeviceName) · \(portLabel) · \(khzText)"
                            }
                            return "\(info.outputDeviceName) · \(portLabel)"
                        }(),
                        icon: "appletv.fill",
                        tint: highlight
                    )
                }
            }
            .padding(.horizontal, TVDesign.horizontalInset)
            .padding(.vertical, 64)
            .frame(maxWidth: 1320)
        }
    }

    private func signalRow(title: String, value: String, icon: String, tint: Color) -> some View {
        HStack(spacing: 18) {
            Image(systemName: icon)
                .font(.system(size: 24, weight: .semibold))
                .foregroundStyle(tint)
                .frame(width: 44, height: 44)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(tint.opacity(0.16)))

            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.system(size: 20, weight: .medium))
                    .foregroundStyle(.white.opacity(0.56))
                Text(value)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(.white)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 20)
        .tvGlassSurface(cornerRadius: 22, strokeOpacity: 0.14)
    }
}

// MARK: - Apple tvOS HIG 标准原子组件（分段胶囊 / 色卡选项 / 设置行 / 迷你正在播放入口）

/// 统一液态玻璃分段选择器（用于搜索分类、音质档位、舞台风格等单选组；内置焦点锁定防内容刷新时焦点击飞）
public struct TVSegmentedControl<Option: Identifiable & Hashable>: View {
    public let options: [Option]
    @Binding public var selection: Option
    public let title: (Option) -> String
    public let systemImage: ((Option) -> String)?
    public let accent: Color
    public let embeddedInGlass: Bool
    public let onSelect: ((Option) -> Void)?

    @FocusState private var focusedOption: Option?

    public init(
        options: [Option],
        selection: Binding<Option>,
        accent: Color,
        embeddedInGlass: Bool = false,
        systemImage: ((Option) -> String)? = nil,
        title: @escaping (Option) -> String,
        onSelect: ((Option) -> Void)? = nil
    ) {
        self.options = options
        self._selection = selection
        self.accent = accent
        self.embeddedInGlass = embeddedInGlass
        self.systemImage = systemImage
        self.title = title
        self.onSelect = onSelect
    }

    public var body: some View {
        let baseRow = HStack(spacing: 8) {
            ForEach(options) { item in
                TVSegmentOptionButton(
                    option: item,
                    title: title(item),
                    systemImage: systemImage?(item),
                    selected: selection == item,
                    accent: accent,
                    focusedOption: $focusedOption
                ) {
                    selection = item
                    focusedOption = item
                    onSelect?(item)
                    DispatchQueue.main.async {
                        focusedOption = item
                    }
                }
            }
        }
        .padding(7)

        Group {
            if embeddedInGlass {
                baseRow
                    .background(
                        Capsule()
                            .fill(Color.white.opacity(0.08))
                            .overlay(Capsule().strokeBorder(Color.white.opacity(0.14), lineWidth: 1))
                    )
            } else {
                baseRow
                    .tvGlassSurface(cornerRadius: 32, strokeOpacity: 0.16)
            }
        }
        .tvFocusSection()
    }
}

private struct TVSegmentOptionButton<Option: Hashable>: View {
    let option: Option
    let title: String
    let systemImage: String?
    let selected: Bool
    let accent: Color
    var focusedOption: FocusState<Option?>.Binding
    let action: () -> Void

    private var isFocused: Bool {
        focusedOption.wrappedValue == option
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 9) {
                if let systemImage, !systemImage.isEmpty {
                    Image(systemName: systemImage)
                        .font(.system(size: 20, weight: .semibold))
                }
                Text(title)
                    .font(.system(size: 22, weight: .semibold))
                    .lineLimit(1)
            }
            .fixedSize(horizontal: true, vertical: false)
            .foregroundStyle(isFocused ? .black : (selected ? .white : .white.opacity(0.76)))
            .padding(.horizontal, 24)
            .padding(.vertical, 12)
            .background(
                Capsule()
                    .fill(isFocused ? Color.white : (selected ? accent : Color.clear))
            )
            .scaleEffect(isFocused ? 1.05 : 1.0)
            .animation(.spring(response: 0.22, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused(focusedOption, equals: option)
    }
}

/// 带真实色卡圆点的主题强调色按钮（未选中时亦可直观辨识真实颜色）
public struct TVColorSwatchButton: View {
    public let title: String
    public let swatchColor: Color
    public let isSelected: Bool
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(title: String, swatchColor: Color, isSelected: Bool, action: @escaping () -> Void) {
        self.title = title
        self.swatchColor = swatchColor
        self.isSelected = isSelected
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Circle()
                    .fill(swatchColor)
                    .frame(width: 22, height: 22)
                    .overlay(
                        Circle()
                            .strokeBorder(
                                isFocused ? Color.black.opacity(0.22) : Color.white.opacity(isSelected ? 0.90 : 0.35),
                                lineWidth: isSelected ? 2.5 : 1.2
                            )
                    )
                Text(title)
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundStyle(isFocused ? .black : .white)
                    .lineLimit(1)
                if isSelected {
                    Image(systemName: "checkmark")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(isFocused ? .black : .white)
                }
            }
            .fixedSize(horizontal: true, vertical: false)
            .padding(.horizontal, 22)
            .padding(.vertical, 13)
            .background(
                Capsule()
                    .fill(
                        isFocused
                            ? Color.white
                            : (isSelected ? swatchColor.opacity(0.24) : Color.white.opacity(0.09))
                    )
            )
            .overlay(
                Capsule()
                    .strokeBorder(
                        isFocused ? Color.clear : (isSelected ? swatchColor.opacity(0.65) : Color.white.opacity(0.14)),
                        lineWidth: 1.2
                    )
            )
            .scaleEffect(isFocused ? 1.06 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.35 : 0.12), radius: isFocused ? 16 : 6, y: isFocused ? 8 : 3)
            .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// Apple TV 原生对称设置开关行（左标题与说明，右优雅状态胶囊）
public struct TVSettingsToggleRow: View {
    public let title: String
    public let subtitle: String
    public let systemImage: String
    public let isOn: Bool
    public let accent: Color
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        subtitle: String,
        systemImage: String,
        isOn: Bool,
        accent: Color,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle
        self.systemImage = systemImage
        self.isOn = isOn
        self.accent = accent
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 20) {
                Image(systemName: systemImage)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(isFocused ? .black : accent)
                    .frame(width: 38)

                VStack(alignment: .leading, spacing: 4) {
                    Text(title)
                        .font(.system(size: 25, weight: .semibold))
                        .foregroundStyle(isFocused ? .black : .white)
                    Text(subtitle)
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(isFocused ? .black.opacity(0.65) : .white.opacity(0.56))
                        .lineLimit(1)
                }

                Spacer(minLength: 16)

                // Apple 风格迷你滑动开关（明确区分「状态开关」与「主操作按钮」）
                ZStack(alignment: isOn ? .trailing : .leading) {
                    Capsule()
                        .fill(
                            isFocused
                                ? (isOn ? accent : Color.black.opacity(0.20))
                                : (isOn ? accent : Color.white.opacity(0.22))
                        )
                        .frame(width: 72, height: 38)
                        .overlay(
                            Capsule()
                                .strokeBorder(
                                    isFocused ? Color.black.opacity(0.08) : Color.white.opacity(isOn ? 0.0 : 0.16),
                                    lineWidth: 1
                                )
                        )

                    Circle()
                        .fill(Color.white)
                        .frame(width: 30, height: 30)
                        .shadow(color: .black.opacity(0.26), radius: 4, y: 2)
                        .padding(4)
                }
                .animation(.spring(response: 0.24, dampingFraction: 0.82), value: isOn)
                .accessibilityValue(isOn ? I18n.t("Enabled") : I18n.t("Disabled"))
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 18)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(isFocused ? Color.white : Color.white.opacity(0.06))
            )
            .scaleEffect(isFocused ? 1.02 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.32 : 0), radius: isFocused ? 16 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.80), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// Apple TV 原生对称设置操作行（左标题与说明，右当前值与箭头）
public struct TVSettingsActionRow: View {
    public let title: String
    public let subtitle: String
    public let systemImage: String
    public let valueText: String
    public let accent: Color
    public let destructive: Bool
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(
        title: String,
        subtitle: String,
        systemImage: String,
        valueText: String,
        accent: Color,
        destructive: Bool = false,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle
        self.systemImage = systemImage
        self.valueText = valueText
        self.accent = accent
        self.destructive = destructive
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 20) {
                Image(systemName: systemImage)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(isFocused ? (destructive ? .red : .black) : (destructive ? .red.opacity(0.9) : accent))
                    .frame(width: 38)

                VStack(alignment: .leading, spacing: 4) {
                    Text(title)
                        .font(.system(size: 25, weight: .semibold))
                        .foregroundStyle(isFocused ? (destructive ? .red : .black) : .white)
                    Text(subtitle)
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(isFocused ? .black.opacity(0.65) : .white.opacity(0.56))
                        .lineLimit(1)
                }

                Spacer(minLength: 16)

                HStack(spacing: 10) {
                    Text(valueText)
                        .font(.system(size: 21, weight: .semibold))
                        .foregroundStyle(isFocused ? .black.opacity(0.72) : .white.opacity(0.70))
                    Image(systemName: "chevron.right")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(isFocused ? .black.opacity(0.45) : .white.opacity(0.40))
                }
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 18)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(isFocused ? Color.white : Color.white.opacity(0.06))
            )
            .scaleEffect(isFocused ? 1.02 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.32 : 0), radius: isFocused ? 16 : 0, y: isFocused ? 8 : 0)
            .animation(.spring(response: 0.24, dampingFraction: 0.80), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

/// 精简「正在播放」悬浮入口胶囊（当有曲目播放时在子页面直达唯一沉浸式全屏播放器）
public struct TVNowPlayingMiniPill: View {
    public let track: Track
    public let isPlaying: Bool
    public let accent: Color
    public let action: () -> Void

    @FocusState private var isFocused: Bool

    public init(track: Track, isPlaying: Bool, accent: Color, action: @escaping () -> Void) {
        self.track = track
        self.isPlaying = isPlaying
        self.accent = accent
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                TVArtworkView(urlString: track.album.imageUrl, size: 40, cornerRadius: 8)
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.name)
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(isFocused ? .black : .white)
                        .lineLimit(1)
                    Text(isPlaying ? I18n.t("Now Playing") : track.artistNames)
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(isFocused ? .black.opacity(0.65) : accent)
                        .lineLimit(1)
                }
                .fixedSize(horizontal: true, vertical: false)
                Image(systemName: isPlaying ? "waveform" : "play.fill")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(isFocused ? .black : accent)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(
                Capsule()
                    .fill(isFocused ? Color.white : Color.white.opacity(0.12))
            )
            .overlay(
                Capsule()
                    .strokeBorder(Color.white.opacity(isFocused ? 0 : 0.18), lineWidth: 1)
            )
            .scaleEffect(isFocused ? 1.05 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.35 : 0.16), radius: isFocused ? 18 : 8, y: isFocused ? 8 : 4)
            .animation(.spring(response: 0.24, dampingFraction: 0.78), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}
