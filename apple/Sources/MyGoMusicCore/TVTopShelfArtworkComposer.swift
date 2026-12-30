// TVTopShelfArtworkComposer.swift
// Apple TV Top Shelf 电影级流光宽幅海报合成器：
// - 为 16:9 电影全屏轮播（TVTopShelfCarouselContent）将 1:1 专辑封面无裁切合成为流光暗幕影院背景，杜绝强裁削脸
// - 为「当前播放流光壁纸」模式将当前播放专辑封面实时合成 2320×720 超宽黑胶流光横幅

import Foundation
#if canImport(CoreGraphics) && canImport(CoreImage) && canImport(ImageIO)
import CoreGraphics
import CoreImage
import ImageIO
import UniformTypeIdentifiers
#endif

public enum TVTopShelfArtworkComposer {
    #if canImport(CoreGraphics) && canImport(CoreImage) && canImport(ImageIO)
    private static let sharedCIContext = CIContext(options: [.useSoftwareRenderer: false])
    private static let colorSpace = CGColorSpace(name: CGColorSpace.sRGB) ?? CGColorSpaceCreateDeviceRGB()

    /// 将 1:1 专辑封面合成为 16:9 Apple TV+ 影院级流光海报（默认 1920×1080）：
    /// - 底层：深邃柔光虚化封面流光氛围 + 左侧平滑深暗渐隐（保障原生白色歌名与「播放」按钮极高对比度）
    /// - 右侧：完整无裁切高清圆角封套 + 柔和投影 + 微探精致黑胶碟片 + 1.5px 液态玻璃高光边
    public static func composeCarouselHero(
        from coverData: Data,
        width: Int = 1920,
        height: Int = 1080
    ) -> Data? {
        guard let sourceImage = decodeCGImage(from: coverData) else { return nil }
        return renderComposite(
            cover: sourceImage,
            width: width,
            height: height,
            sleeveRatio: 0.56,
            centerXRatio: 0.72,
            centerYRatio: 0.53,
            showVinylPeek: true,
            darkLeftStop: 0.56
        )
    }

    /// 将当前播放专辑封面合成为 3.22:1 Apple TV Top Shelf 超宽流光壁纸（默认 2320×720）
    public static func composeNowPlayingWideWallpaper(
        from coverData: Data,
        width: Int = 2320,
        height: Int = 720
    ) -> Data? {
        guard let sourceImage = decodeCGImage(from: coverData) else { return nil }
        return renderComposite(
            cover: sourceImage,
            width: width,
            height: height,
            sleeveRatio: 0.68,
            centerXRatio: 0.74,
            centerYRatio: 0.50,
            showVinylPeek: true,
            darkLeftStop: 0.48
        )
    }

    private static func decodeCGImage(from data: Data) -> CGImage? {
        guard let src = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        return CGImageSourceCreateImageAtIndex(src, 0, nil)
    }

    private static func renderComposite(
        cover: CGImage,
        width: Int,
        height: Int,
        sleeveRatio: CGFloat,
        centerXRatio: CGFloat,
        centerYRatio: CGFloat,
        showVinylPeek: Bool,
        darkLeftStop: CGFloat
    ) -> Data? {
        let tw = CGFloat(width)
        let th = CGFloat(height)

        // 1. 生成强柔化流光氛围底图（先缩到 360px 加速高斯模糊且色彩更均匀丝滑）
        let blurredBackdrop: CGImage? = {
            let smallW = 360
            let smallH = max(120, Int(round(360.0 * (th / tw))))
            guard let smallCtx = CGContext(
                data: nil,
                width: smallW,
                height: smallH,
                bitsPerComponent: 8,
                bytesPerRow: 0,
                space: colorSpace,
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) else { return nil }
            smallCtx.interpolationQuality = .medium
            let sw = CGFloat(cover.width), sh = CGFloat(cover.height)
            let fillScale = max(CGFloat(smallW) / sw, CGFloat(smallH) / sh) * 1.15
            let dw = sw * fillScale, dh = sh * fillScale
            smallCtx.draw(cover, in: CGRect(x: (CGFloat(smallW) - dw) * 0.5, y: (CGFloat(smallH) - dh) * 0.5, width: dw, height: dh))
            guard let smallImg = smallCtx.makeImage() else { return nil }

            let ci = CIImage(cgImage: smallImg)
                .clampedToExtent()
                .applyingFilter("CIColorControls", parameters: [
                    kCIInputSaturationKey: 1.32,
                    kCIInputBrightnessKey: -0.10,
                    kCIInputContrastKey: 1.06
                ])
                .applyingFilter("CIGaussianBlur", parameters: [kCIInputRadiusKey: 26.0])
                .cropped(to: CGRect(x: 0, y: 0, width: smallW, height: smallH))
            return sharedCIContext.createCGImage(ci, from: ci.extent)
        }()

        guard let ctx = CGContext(
            data: nil,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: 0,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else {
            return nil
        }
        ctx.interpolationQuality = .high

        // 深邃午夜底幕
        ctx.setFillColor(red: 0.045, green: 0.05, blue: 0.075, alpha: 1.0)
        ctx.fill(CGRect(x: 0, y: 0, width: tw, height: th))

        if let blurredBackdrop {
            ctx.saveGState()
            ctx.setAlpha(0.76)
            ctx.draw(blurredBackdrop, in: CGRect(x: 0, y: 0, width: tw, height: th))
            ctx.restoreGState()
        }

        // 左侧平滑暗幕渐隐（确保左下角原生标题、简介与播放按钮极高对比度）
        if let leftGrad = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                CGColor(red: 0.035, green: 0.04, blue: 0.06, alpha: 0.88),
                CGColor(red: 0.035, green: 0.04, blue: 0.06, alpha: 0.56),
                CGColor(red: 0.035, green: 0.04, blue: 0.06, alpha: 0.14)
            ] as CFArray,
            locations: [0.0, darkLeftStop, 1.0]
        ) {
            ctx.drawLinearGradient(
                leftGrad,
                start: CGPoint(x: 0, y: th * 0.5),
                end: CGPoint(x: tw, y: th * 0.5),
                options: []
            )
        }

        // 底部轻柔收暗托底（Apple TV 顶部架下方边缘自然过渡）
        if let bottomGrad = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                CGColor(red: 0.02, green: 0.025, blue: 0.04, alpha: 0.72),
                CGColor(red: 0.02, green: 0.025, blue: 0.04, alpha: 0.0)
            ] as CFArray,
            locations: [0.0, 0.42]
        ) {
            ctx.drawLinearGradient(
                bottomGrad,
                start: CGPoint(x: tw * 0.5, y: 0),
                end: CGPoint(x: tw * 0.5, y: th),
                options: []
            )
        }

        // 2. 计算右侧高清完整专辑封套与黑胶圆盘几何位置
        let sleeveSize = round(th * sleeveRatio)
        let sleeveX = round(tw * centerXRatio - sleeveSize * 0.5)
        let sleeveY = round(th * centerYRatio - sleeveSize * 0.5)
        let sleeveRect = CGRect(x: sleeveX, y: sleeveY, width: sleeveSize, height: sleeveSize)
        let cornerRadius = round(sleeveSize * 0.065)

        // 右侧柔和径向氛围背光
        let glowCenter = CGPoint(x: sleeveRect.midX + sleeveSize * 0.12, y: sleeveRect.midY)
        if let radial = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                CGColor(red: 1.0, green: 1.0, blue: 1.0, alpha: 0.14),
                CGColor(red: 1.0, green: 1.0, blue: 1.0, alpha: 0.0)
            ] as CFArray,
            locations: [0.0, 1.0]
        ) {
            ctx.drawRadialGradient(
                radial,
                startCenter: glowCenter,
                startRadius: sleeveSize * 0.15,
                endCenter: glowCenter,
                endRadius: sleeveSize * 0.95,
                options: []
            )
        }

        // 3. 右侧半探出的精雕黑胶唱片
        if showVinylPeek {
            let discDiameter = round(sleeveSize * 0.92)
            let discCenter = CGPoint(x: sleeveRect.midX + sleeveSize * 0.34, y: sleeveRect.midY)
            let discRect = CGRect(
                x: discCenter.x - discDiameter * 0.5,
                y: discCenter.y - discDiameter * 0.5,
                width: discDiameter,
                height: discDiameter
            )
            ctx.saveGState()
            ctx.setShadow(
                offset: CGSize(width: 0, height: -18),
                blur: 38,
                color: CGColor(red: 0, green: 0, blue: 0, alpha: 0.58)
            )
            ctx.setFillColor(red: 0.055, green: 0.058, blue: 0.068, alpha: 1.0)
            ctx.fillEllipse(in: discRect)
            ctx.restoreGState()

            // 细腻同心音轨微纹
            ctx.saveGState()
            var r = discDiameter * 0.22
            var idx = 0
            while r < discDiameter * 0.48 {
                let alpha: CGFloat = (idx % 3 == 0) ? 0.085 : 0.036
                ctx.setStrokeColor(red: 1, green: 1, blue: 1, alpha: alpha)
                ctx.setLineWidth(1.2)
                ctx.strokeEllipse(in: CGRect(x: discCenter.x - r, y: discCenter.y - r, width: r * 2, height: r * 2))
                r += max(4.0, discDiameter * 0.015)
                idx += 1
            }
            ctx.setStrokeColor(red: 1, green: 1, blue: 1, alpha: 0.16)
            ctx.setLineWidth(1.6)
            ctx.strokeEllipse(in: discRect.insetBy(dx: 1, dy: 1))

            // 唱片中心封套小标
            let labelD = discDiameter * 0.34
            let labelRect = CGRect(x: discCenter.x - labelD * 0.5, y: discCenter.y - labelD * 0.5, width: labelD, height: labelD)
            ctx.addEllipse(in: labelRect)
            ctx.clip()
            drawAspectFill(cover, in: labelRect, ctx: ctx)
            ctx.restoreGState()

            let holeD = discDiameter * 0.068
            ctx.setFillColor(red: 0.06, green: 0.06, blue: 0.075, alpha: 1.0)
            ctx.fillEllipse(in: CGRect(x: discCenter.x - holeD * 0.5, y: discCenter.y - holeD * 0.5, width: holeD, height: holeD))
        }

        // 4. 完整高清 1:1 专辑封套 + 柔和影院投影 + 细腻液态玻璃高光边框
        let sleevePath = CGPath(
            roundedRect: sleeveRect,
            cornerWidth: cornerRadius,
            cornerHeight: cornerRadius,
            transform: nil
        )
        ctx.saveGState()
        ctx.setShadow(
            offset: CGSize(width: 0, height: -22),
            blur: 48,
            color: CGColor(red: 0, green: 0, blue: 0, alpha: 0.65)
        )
        ctx.setFillColor(red: 0.08, green: 0.08, blue: 0.10, alpha: 1.0)
        ctx.addPath(sleevePath)
        ctx.fillPath()
        ctx.restoreGState()

        ctx.saveGState()
        ctx.addPath(sleevePath)
        ctx.clip()
        drawAspectFill(cover, in: sleeveRect, ctx: ctx)

        // 封套左上微弱玻璃折光高光
        if let sheen = CGGradient(
            colorsSpace: colorSpace,
            colors: [
                CGColor(red: 1, green: 1, blue: 1, alpha: 0.16),
                CGColor(red: 1, green: 1, blue: 1, alpha: 0.0),
                CGColor(red: 0, green: 0, blue: 0, alpha: 0.14)
            ] as CFArray,
            locations: [0.0, 0.45, 1.0]
        ) {
            ctx.drawLinearGradient(
                sheen,
                start: CGPoint(x: sleeveRect.minX, y: sleeveRect.maxY),
                end: CGPoint(x: sleeveRect.maxX, y: sleeveRect.minY),
                options: []
            )
        }
        ctx.restoreGState()

        // 封套 1.6px 精细亮边
        ctx.saveGState()
        ctx.addPath(sleevePath)
        ctx.setStrokeColor(red: 1, green: 1, blue: 1, alpha: 0.24)
        ctx.setLineWidth(1.6)
        ctx.strokePath()
        ctx.restoreGState()

        guard let outImage = ctx.makeImage() else { return nil }
        let outData = NSMutableData()
        guard let dest = CGImageDestinationCreateWithData(outData, UTType.jpeg.identifier as CFString, 1, nil) else {
            return nil
        }
        let props: [CFString: Any] = [kCGImageDestinationLossyCompressionQuality: 0.86]
        CGImageDestinationAddImage(dest, outImage, props as CFDictionary)
        guard CGImageDestinationFinalize(dest) else { return nil }
        return outData as Data
    }

    private static func drawAspectFill(_ img: CGImage, in rect: CGRect, ctx: CGContext) {
        let sw = CGFloat(img.width), sh = CGFloat(img.height)
        guard sw > 0, sh > 0 else { return }
        let scale = max(rect.width / sw, rect.height / sh)
        let dw = sw * scale
        let dh = sh * scale
        let drawRect = CGRect(
            x: rect.midX - dw * 0.5,
            y: rect.midY - dh * 0.5,
            width: dw,
            height: dh
        )
        ctx.draw(img, in: drawRect)
    }
    #else
    public static func composeCarouselHero(from coverData: Data, width: Int = 1920, height: Int = 1080) -> Data? { nil }
    public static func composeNowPlayingWideWallpaper(from coverData: Data, width: Int = 2320, height: Int = 720) -> Data? { nil }
    #endif
}
