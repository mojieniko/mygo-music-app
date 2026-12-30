// ContentProvider.swift
// MyGo Music Apple tvOS 电影级动态 Top Shelf 扩展
// 全面支持用户在「设置 → 主屏幕 Top Shelf」中自由规定的三大苹果原生展示模式：
// 1. 专辑与歌曲画廊（TVTopShelfSectionedContent）：Apple Music 经典大封面画廊，直通账号推荐歌曲、专辑与歌单
// 2. 电影全屏轮播（TVTopShelfCarouselContent）：Apple TV+ 全幅 16:9 流光海报轮播，配曲名、简介与一键播放按钮
// 3. 纯净艺术壁纸（TVTopShelfInsetContent）：基于新版 Apple Music 棱镜液态玻璃 / 暗夜棱镜 / MyGo 绯红黑胶或当前播放流光的高定横幅
// 无 App Group（如 7 天个人免费签名）或尚未同步数据时，自动呈现高定纯净艺术大片，彻底告别纯色占位方块。

import Foundation
import TVServices

public final class ContentProvider: TVTopShelfContentProvider {
    public override func loadTopShelfContent(
        completionHandler: @escaping ((any TVTopShelfContent)?) -> Void
    ) {
        completionHandler(resolveTopShelfContent())
    }

    private func resolveTopShelfContent() -> (any TVTopShelfContent)? {
        guard let loaded = TVTopShelfSnapshotStore.loadSnapshot() else {
            // 7 天个人免费账号（无 App Group）或首次未启动过 App：
            // 遵循 TVServices 官方契约直接返回 nil，由 tvOS 主屏幕原生渲染 Assets.car 中无 Alpha 的 4K 全屏静态 Top Shelf Image Wide，
            // 彻底规避真机跨进程沙箱读取扩展包内 file:// 大图失败或阻断系统静态图回退导致的空白问题。
            return nil
        }

        let snapshot = loaded.snapshot
        let coversDir = loaded.coversDir

        switch snapshot.style {
        case .wallpaper:
            return buildWallpaperContentOrStaticFallback(
                preset: snapshot.wallpaper,
                customWallpaperFileName: snapshot.customWallpaperFileName,
                coversDir: coversDir
            )

        case .carousel:
            let items = buildCarouselItems(snapshot: snapshot, coversDir: coversDir)
            if !items.isEmpty {
                return TVTopShelfCarouselContent(style: .actions, items: items)
            }
            return buildWallpaperContentOrStaticFallback(
                preset: snapshot.wallpaper,
                customWallpaperFileName: snapshot.customWallpaperFileName,
                coversDir: coversDir
            )

        case .gallery:
            let liveSections = buildLiveSections(snapshot: snapshot, coversDir: coversDir)
            if !liveSections.isEmpty {
                return TVTopShelfSectionedContent(sections: liveSections)
            }
            return buildWallpaperContentOrStaticFallback(
                preset: snapshot.wallpaper,
                customWallpaperFileName: snapshot.customWallpaperFileName,
                coversDir: coversDir
            )
        }
    }

    // MARK: - 模式 1：纯净艺术壁纸（默认亮瓷白棱镜直接走系统 4K 全屏静态图，其余走 TVTopShelfInsetContent）

    private func buildWallpaperContentOrStaticFallback(
        preset: TVTopShelfWallpaperPreset,
        customWallpaperFileName: String?,
        coversDir: URL?
    ) -> TVTopShelfInsetContent? {
        // 默认 Apple Music 棱镜光影与静态 Top Shelf Image Wide 完全一致，直接返回 nil 可享受 tvOS 原生全屏满幅大片（无黑边圆角框）
        if preset == .prismLight {
            return nil
        }

        let item = TVTopShelfItem(identifier: "wallpaper-\(preset.rawValue)")
        let fm = FileManager.default
        var hasImage = false

        if preset == .nowPlayingArtwork,
           let fileName = customWallpaperFileName,
           let coversDir {
            let localURL = coversDir.appendingPathComponent(fileName)
            if fm.fileExists(atPath: localURL.path) {
                item.setImageURL(localURL, for: .screenScale1x)
                item.setImageURL(localURL, for: .screenScale2x)
                hasImage = true
            } else {
                hasImage = applyBundledImage(baseName: preset.bundledWideBaseName, to: item)
            }
        } else {
            hasImage = applyBundledImage(baseName: preset.bundledWideBaseName, to: item)
        }

        // 若未成功绑定任何有效图片 URL，绝不返回空壳 Inset 对象阻断系统静态图回退
        guard hasImage else { return nil }

        if let playURL = TVTopShelfRoute.resumePlayback.toURL() {
            item.playAction = TVTopShelfAction(url: playURL)
        }
        if let displayURL = TVTopShelfRoute.openTab(tab: "home", section: nil).toURL() {
            item.displayAction = TVTopShelfAction(url: displayURL)
        }
        return TVTopShelfInsetContent(items: [item])
    }

    // MARK: - 模式 2：Apple TV+ 电影全屏轮播（TVTopShelfCarouselContent）

    private func buildCarouselItems(
        snapshot: TVTopShelfSnapshot,
        coversDir: URL
    ) -> [TVTopShelfCarouselItem] {
        let fm = FileManager.default
        var seenIDs = Set<String>()
        var result: [TVTopShelfCarouselItem] = []

        for sec in snapshot.sections {
            for entry in sec.items {
                guard seenIDs.insert(entry.id).inserted else { continue }
                let item = TVTopShelfCarouselItem(identifier: "carousel-\(entry.id)")
                item.title = entry.title
                item.contextTitle = entry.contextTitle ?? "\(sec.title) · \(snapshot.sourceName)"
                if let sub = entry.subtitle, !sub.isEmpty {
                    item.summary = sub
                }
                if let dur = entry.durationSeconds, dur > 0 {
                    item.duration = dur
                }

                // 优先使用主 App 实时合成的 16:9 影院级流光海报，确保完整无裁切高清呈现
                if let heroName = entry.heroImageFileName {
                    let heroURL = coversDir.appendingPathComponent(heroName)
                    if fm.fileExists(atPath: heroURL.path) {
                        item.setImageURL(heroURL, for: .screenScale1x)
                        item.setImageURL(heroURL, for: .screenScale2x)
                    } else {
                        applyBundledImage(baseName: snapshot.wallpaper.bundled16x9BaseName, to: item)
                    }
                } else {
                    applyBundledImage(baseName: snapshot.wallpaper.bundled16x9BaseName, to: item)
                }

                if let playStr = entry.playURL, let playURL = URL(string: playStr) {
                    item.playAction = TVTopShelfAction(url: playURL)
                }
                if let displayStr = entry.displayURL, let displayURL = URL(string: displayStr) {
                    item.displayAction = TVTopShelfAction(url: displayURL)
                }

                result.append(item)
                if result.count >= 6 {
                    return result
                }
            }
        }
        return result
    }

    // MARK: - 模式 3：Apple Music 经典专辑与歌曲画廊（TVTopShelfSectionedContent）

    private func buildLiveSections(
        snapshot: TVTopShelfSnapshot,
        coversDir: URL
    ) -> [TVTopShelfItemCollection<TVTopShelfSectionedItem>] {
        var result: [TVTopShelfItemCollection<TVTopShelfSectionedItem>] = []
        let fm = FileManager.default

        for sec in snapshot.sections {
            var shelfItems: [TVTopShelfSectionedItem] = []
            for entry in sec.items {
                let item = TVTopShelfSectionedItem(identifier: entry.id)
                item.imageShape = .square
                if let sub = entry.subtitle, !sub.isEmpty {
                    item.title = "\(entry.title) · \(sub)"
                } else {
                    item.title = entry.title
                }
                if let progress = entry.playbackProgress, progress > 0 {
                    item.playbackProgress = min(1.0, max(0.0, progress))
                }

                // 封面优先级：共享容器本地缓存高清图 > 远程 HTTPS URL > 高定兜底图
                if let fileName = entry.coverFileName {
                    let localURL = coversDir.appendingPathComponent(fileName)
                    if fm.fileExists(atPath: localURL.path) {
                        item.setImageURL(localURL, for: .screenScale1x)
                        item.setImageURL(localURL, for: .screenScale2x)
                    } else if let remoteStr = entry.remoteCoverURL,
                              let remoteURL = URL(string: remoteStr),
                              let scheme = remoteURL.scheme?.lowercased(),
                              scheme == "https" || scheme == "http" {
                        item.setImageURL(remoteURL, for: .screenScale1x)
                        item.setImageURL(remoteURL, for: .screenScale2x)
                    } else {
                        applyBundledImage(baseName: "ts_fallback_vinyl", to: item)
                    }
                } else if let remoteStr = entry.remoteCoverURL,
                          let remoteURL = URL(string: remoteStr),
                          let scheme = remoteURL.scheme?.lowercased(),
                          scheme == "https" || scheme == "http" {
                    item.setImageURL(remoteURL, for: .screenScale1x)
                    item.setImageURL(remoteURL, for: .screenScale2x)
                } else {
                    applyBundledImage(baseName: "ts_fallback_vinyl", to: item)
                }

                if let playStr = entry.playURL, let playURL = URL(string: playStr) {
                    item.playAction = TVTopShelfAction(url: playURL)
                }
                if let displayStr = entry.displayURL, let displayURL = URL(string: displayStr) {
                    item.displayAction = TVTopShelfAction(url: displayURL)
                } else if let playAction = item.playAction {
                    item.displayAction = playAction
                }
                shelfItems.append(item)
            }

            if !shelfItems.isEmpty {
                let collection = TVTopShelfItemCollection(items: shelfItems)
                collection.title = sec.title
                result.append(collection)
            }
        }
        return result
    }

    // MARK: - 扩展内置资源图片绑定辅助

    @discardableResult
    private func applyBundledImage(baseName: String, to item: TVTopShelfItem) -> Bool {
        let bundle = Bundle(for: ContentProvider.self)
        let url1x = bundle.url(forResource: "\(baseName)@1x", withExtension: "jpg")
            ?? bundle.url(forResource: "\(baseName)@1x", withExtension: "jpg", subdirectory: "Resources")
        let url2x = bundle.url(forResource: "\(baseName)@2x", withExtension: "jpg")
            ?? bundle.url(forResource: "\(baseName)@2x", withExtension: "jpg", subdirectory: "Resources")
            ?? url1x
        if let url1x {
            item.setImageURL(url1x, for: .screenScale1x)
        }
        if let url2x {
            item.setImageURL(url2x, for: .screenScale2x)
        }
        return url1x != nil || url2x != nil
    }
}
