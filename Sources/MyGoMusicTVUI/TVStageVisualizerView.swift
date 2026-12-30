// TVStageVisualizerView.swift
// Apple TV 1920×1080 客厅影院级 60fps 音律同步律动歌词舞台视图
// 完整复用 MyGoMusicCore 中的 StageMath / StageVisualizerEngine 算法，针对 10-Foot 大屏排版与色彩发光调优

#if canImport(MyGoMusicCore)
import MyGoMusicCore
#endif
import SwiftUI

/// tvOS 60fps 律动歌词舞台宿主
public struct TVStageVisualizerHostView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject public var player: PlayerEngine

    public let track: Track
    public let scrubbingPosition: TimeInterval?
    public let topChromeInset: CGFloat
    public let bottomChromeInset: CGFloat
    public let isSurfaceVisible: Bool
    public let onOpenComments: () -> Void

    @State private var dominantRGB: BackdropRGBColor? = nil

    public init(
        player: PlayerEngine,
        track: Track,
        scrubbingPosition: TimeInterval?,
        topChromeInset: CGFloat = 96,
        bottomChromeInset: CGFloat = 158,
        isSurfaceVisible: Bool = true,
        onOpenComments: @escaping () -> Void
    ) {
        self.player = player
        self.track = track
        self.scrubbingPosition = scrubbingPosition
        self.topChromeInset = topChromeInset
        self.bottomChromeInset = bottomChromeInset
        self.isSurfaceVisible = isSurfaceVisible
        self.onOpenComments = onOpenComments
    }

    public var body: some View {
        let fallbackAccent = TVDesign.accentColor(for: app.settings.accentPreset)
        let stageAccent = TVDesign.brightenedStageAccent(dominantRGB, fallback: fallbackAccent)

        GeometryReader { geo in
            let isPaused = !isSurfaceVisible || (scenePhase != .active) || (!player.isPlaying && scrubbingPosition == nil)
            TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: isPaused)) { timeline in
                TVStageFrameView(
                    frameDate: timeline.date,
                    player: player,
                    track: track,
                    scrubbingPosition: scrubbingPosition,
                    stageAccent: stageAccent,
                    canvasSize: geo.size,
                    topChromeInset: topChromeInset,
                    bottomChromeInset: bottomChromeInset,
                    hotCommentsEnabled: app.settings.hotComments,
                    comments: app.currentTrackComments,
                    stageStyle: app.settings.stageStyle,
                    stageSparks: app.settings.stageSparks,
                    onOpenComments: onOpenComments
                )
            }
        }
        .task(id: track.album.imageUrl ?? track.id) {
            guard let url = track.album.imageUrl, !url.isEmpty else {
                dominantRGB = nil
                return
            }
            if let hit = TVArtworkCache.shared.cachedRGB(rawURLString: url, pixelSize: 220) {
                dominantRGB = hit
                return
            }
            let loaded = await TVArtworkCache.shared.load(
                rawURLString: url,
                pixelSize: 220,
                extractColor: true,
                headersProvider: { u in app.imageHeaders(for: u) }
            )
            dominantRGB = loaded.rgb
        }
    }
}

private struct TVStageFrameView: View {
    let frameDate: Date
    @ObservedObject var player: PlayerEngine
    let track: Track
    let scrubbingPosition: TimeInterval?
    let stageAccent: Color
    let canvasSize: CGSize
    let topChromeInset: CGFloat
    let bottomChromeInset: CGFloat
    let hotCommentsEnabled: Bool
    let comments: [Comment]
    let stageStyle: StageStyle
    let stageSparks: Bool
    let onOpenComments: () -> Void

    var body: some View {
        let _ = frameDate
        let lines = player.lyrics
        let loaded = player.lyricsLoaded
        let rawPos = scrubbingPosition ?? player.acousticLyricPosition()
        let pos = StageMath.stagePosition(
            playbackPosition: rawPos,
            scrubbingPosition: scrubbingPosition,
            syncLead: 0
        )
        let rhythm = player.sampleAudioRhythm(
            at: rawPos,
            lines: lines,
            isScrubbing: scrubbingPosition != nil
        )
        let width = Double(canvasSize.width)
        let height = Double(canvasSize.height)
        let isJapanese = LyricsEngine.lang(of: lines) == "ja"
        let trackDur = player.duration > 0 ? player.duration : track.durationSeconds
        let quietResult = StageMath.activeQuietComment(
            lines: lines,
            trackDuration: trackDur,
            lyricsLoaded: loaded,
            hotCommentsEnabled: hotCommentsEnabled,
            comments: comments,
            at: pos
        )
        let dimAmount: Double = (quietResult != nil) ? 0.92 : 0.0
        let curIdx = LyricsEngine.index(in: lines, at: pos)
        // 针对 1920×1080 大屏定制字号：78~98pt 醒目且不溢出
        let baseFontSize = min(98.0, max(72.0, min(width * 0.056, height * 0.115)))

        ZStack {
            // 1. 音律驱动极光氛围底光（全屏无边界弥散，绝不产生矩形裁切遮罩）
            TVStageAtmosphereView(accent: stageAccent, rhythm: rhythm)
                .ignoresSafeArea()
                .allowsHitTesting(false)

            // 2. 主歌词演艺层
            Group {
                if lines.isEmpty {
                    tvStageEmptyState(loaded: loaded, accent: stageAccent)
                } else {
                    tvStageLyricsLayer(
                        lines: lines,
                        curIdx: curIdx,
                        pos: pos,
                        width: width,
                        height: height,
                        baseFontSize: baseFontSize,
                        accent: stageAccent,
                        rhythm: rhythm
                    )
                }
            }
            .opacity(1.0 - dimAmount)
            .scaleEffect(quietResult != nil ? 0.96 : 1.0)
            .animation(.easeInOut(duration: 0.55), value: quietResult != nil)
            .environment(\.locale, isJapanese ? Locale(identifier: "ja") : Locale.current)

            // 3. 静音 / 间奏热门评论大屏卡片
            if let quietResult {
                TVStageQuietCommentCard(
                    comment: quietResult.comment,
                    accent: stageAccent,
                    rhythm: rhythm,
                    onTap: onOpenComments
                )
                .id("\(quietResult.comment.id)-\(quietResult.slotIndex)")
                .padding(.horizontal, TVDesign.horizontalInset)
                .transition(
                    .asymmetric(
                        insertion: .opacity.combined(with: .offset(y: 22)).combined(with: .scale(scale: 0.97)),
                        removal: .opacity.combined(with: .offset(y: -14))
                    )
                )
            }
        }
        .animation(.spring(response: 0.62, dampingFraction: 0.86), value: quietResult?.comment.id)
        .frame(width: canvasSize.width, height: canvasSize.height)
    }

    @ViewBuilder
    private func tvStageEmptyState(loaded: Bool, accent: Color) -> some View {
        VStack(spacing: 24) {
            Spacer()
            if !loaded {
                TVStageSkeletonView(accent: accent)
            } else {
                Text(I18n.t("No lyrics. Enjoy the music."))
                    .font(.system(size: 38, weight: .bold))
                    .foregroundStyle(.white.opacity(0.48))
                    .multilineTextAlignment(.center)
            }
            Spacer()
        }
        .padding(.horizontal, TVDesign.horizontalInset)
    }

    @ViewBuilder
    private func tvStageLyricsLayer(
        lines: [LyricLine],
        curIdx: Int,
        pos: TimeInterval,
        width: Double,
        height: Double,
        baseFontSize: Double,
        accent: Color,
        rhythm: AudioRhythmState
    ) -> some View {
        let stageContentWidth = max(600.0, width - Double(TVDesign.horizontalInset) * 2.2)
        let stageContentHeight = max(420.0, height * 0.72)

        ZStack {
            ZStack {
                if curIdx > 0 {
                    let exitOpacity = StageMath.lineExitOpacity(nextLineStart: lines[curIdx].at, at: pos)
                    if exitOpacity > 0.01 {
                        tvStageLineView(
                            line: lines[curIdx - 1],
                            pos: pos,
                            style: stageStyle,
                            fade: exitOpacity,
                            width: stageContentWidth,
                            height: stageContentHeight,
                            fontSize: baseFontSize,
                            accent: accent,
                            sparks: false,
                            rhythm: rhythm
                        )
                        .id("tv-exit-\(curIdx - 1)-\(lines[curIdx - 1].id)")
                        .allowsHitTesting(false)
                    }
                }

                if curIdx < 0 {
                    if lines[0].at > 0.35 {
                        TVStageInterludeView(pos: pos, from: 0, to: lines[0].at, accent: accent, rhythm: rhythm)
                    } else {
                        tvStageLineView(
                            line: lines[0],
                            pos: pos,
                            style: stageStyle,
                            fade: 1.0,
                            width: stageContentWidth,
                            height: stageContentHeight,
                            fontSize: baseFontSize,
                            accent: accent,
                            sparks: stageSparks,
                            rhythm: rhythm
                        )
                        .id("tv-active-0-\(lines[0].id)")
                    }
                } else if curIdx + 1 < lines.count,
                          pos > lines[curIdx].end + 1.0,
                          lines[curIdx + 1].at - lines[curIdx].end > 4.0 {
                    TVStageInterludeView(
                        pos: pos,
                        from: lines[curIdx].end,
                        to: lines[curIdx + 1].at,
                        accent: accent,
                        rhythm: rhythm
                    )
                } else {
                    tvStageLineView(
                        line: lines[curIdx],
                        pos: pos,
                        style: stageStyle,
                        fade: 1.0,
                        width: stageContentWidth,
                        height: stageContentHeight,
                        fontSize: baseFontSize,
                        accent: accent,
                        sparks: stageSparks,
                        rhythm: rhythm
                    )
                    .id("tv-active-\(curIdx)-\(lines[curIdx].id)")
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .padding(.top, topChromeInset)
            .padding(.bottom, bottomChromeInset + 72)

            // 底部常驻双语译文与下一句预告带（精准悬停于底部液态玻璃模式栏之上，10-Foot 大屏高对比）
            let previewIdx = curIdx >= 0 ? curIdx : (lines[0].at <= 0.35 ? 0 : -1)
            VStack(spacing: 12) {
                Spacer()
                if previewIdx >= 0 && previewIdx < lines.count && !lines[previewIdx].translation.isEmpty {
                    Text(lines[previewIdx].translation)
                        .id("tv-trans-\(previewIdx)")
                        .font(.system(size: 32, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.88))
                        .multilineTextAlignment(.center)
                        .lineLimit(2)
                        .shadow(color: .black.opacity(0.42), radius: 10, y: 3)
                        .transition(.asymmetric(insertion: .opacity.combined(with: .offset(y: 6)), removal: .identity))
                }
                if previewIdx + 1 < lines.count {
                    Text(lines[previewIdx + 1].text)
                        .id("tv-next-\(previewIdx)")
                        .font(.system(size: 24, weight: .medium))
                        .foregroundStyle(.white.opacity(0.46))
                        .lineLimit(1)
                        .truncationMode(.tail)
                        .transition(.asymmetric(insertion: .opacity.combined(with: .offset(y: 6)), removal: .identity))
                }
            }
            .padding(.horizontal, TVDesign.horizontalInset)
            .padding(.bottom, bottomChromeInset)
            .animation(.easeOut(duration: 0.24), value: previewIdx)
        }
    }

    @ViewBuilder
    private func tvStageLineView(
        line: LyricLine,
        pos: TimeInterval,
        style: StageStyle,
        fade: Double,
        width: Double,
        height: Double,
        fontSize: Double,
        accent: Color,
        sparks: Bool,
        rhythm: AudioRhythmState
    ) -> some View {
        switch style {
        case .flow:
            TVStageFlowLineView(
                line: line,
                pos: pos,
                fade: fade,
                availableWidth: width,
                availableHeight: height,
                fontSize: fontSize,
                accent: accent,
                sparks: sparks,
                rhythm: rhythm
            )
        case .partita:
            TVStagePartitaLineView(
                line: line,
                pos: pos,
                fade: fade,
                availableWidth: width,
                availableHeight: height,
                fontSize: fontSize,
                accent: accent,
                sparks: sparks,
                rhythm: rhythm
            )
        case .tilt:
            TVStageTiltLineView(
                line: line,
                pos: pos,
                fade: fade,
                availableWidth: width,
                accent: accent,
                sparks: sparks,
                rhythm: rhythm
            )
        }
    }
}

// MARK: - 1. 极光音律底光层

private struct TVStageAtmosphereView: View {
    let accent: Color
    let rhythm: AudioRhythmState

    var body: some View {
        Canvas { context, size in
            let w = size.width
            let h = size.height
            guard w > 0, h > 0 else { return }

            let vocalOpacity = 0.06 + 0.12 * rhythm.vocal + 0.07 * rhythm.beatPulse
            let bassOpacity = 0.05 + 0.11 * rhythm.bass + 0.07 * rhythm.beatPulse
            let pulseScale = 0.96 + 0.14 * rhythm.bass + 0.09 * rhythm.beatPulse

            let canvasExtent = Path(CGRect(x: 0, y: 0, width: w, height: h))
            let mainCenter = CGPoint(x: w * 0.5, y: h * 0.46)
            // 半径严格收敛于半屏短边内，确保在触及屏幕边缘前已彻底衰减归零，杜绝硬边矩形轮廓
            let mainRadius = min(w * 0.48, h * 0.45) * (0.94 + 0.06 * rhythm.vocal)
            let mainGrad = Gradient(stops: [
                .init(color: accent.opacity(vocalOpacity), location: 0.0),
                .init(color: accent.opacity(vocalOpacity * 0.46), location: 0.35),
                .init(color: accent.opacity(vocalOpacity * 0.12), location: 0.68),
                .init(color: .clear, location: 1.0)
            ])

            let bassCenter = CGPoint(x: w * 0.5, y: h * 0.54)
            let bassRadius = min(w * 0.44, h * 0.40) * pulseScale
            let bassGrad = Gradient(stops: [
                .init(color: accent.opacity(bassOpacity), location: 0.0),
                .init(color: Color.white.opacity(0.025 * rhythm.beatPulse), location: 0.28),
                .init(color: accent.opacity(bassOpacity * 0.12), location: 0.64),
                .init(color: .clear, location: 1.0)
            ])

            context.drawLayer { ctx in
                ctx.blendMode = .screen
                ctx.fill(
                    canvasExtent,
                    with: .radialGradient(mainGrad, center: mainCenter, startRadius: 0, endRadius: mainRadius)
                )
                ctx.fill(
                    canvasExtent,
                    with: .radialGradient(bassGrad, center: bassCenter, startRadius: 0, endRadius: bassRadius)
                )
            }
        }
    }
}

// MARK: - 2. Flow（流光）模式

private struct TVStageFlowLineView: View {
    let line: LyricLine
    let pos: TimeInterval
    let fade: Double
    let availableWidth: Double
    let availableHeight: Double
    let fontSize: Double
    let accent: Color
    let sparks: Bool
    let rhythm: AudioRhythmState

    var body: some View {
        let charLen = StageMath.wordsLength(line.words[...])
        let adaptiveFontSize: Double = {
            if charLen > 24 { return fontSize * 0.78 }
            if charLen > 14 { return fontSize * 0.88 }
            return fontSize * 0.96
        }()
        let spreadScale = 0.72
        let marginScale = 0.95
        let placement = StageMath.flowPlacement(for: line, containerWidth: availableWidth)
        let rowAlignment: HorizontalAlignment = {
            switch placement.alignment {
            case .leading: return .leading
            case .center: return .center
            case .trailing: return .trailing
            }
        }()
        let frameAlignment: Alignment = {
            switch placement.alignment {
            case .leading: return .leading
            case .center: return .center
            case .trailing: return .trailing
            }
        }()
        let rowWrapWidth = placement.alignment == .center
            ? max(480, availableWidth * 0.94)
            : max(480, availableWidth * 0.82)
        let shapes = StageMath.stageShapes(for: line, fontSize: adaptiveFontSize, spreadScale: spreadScale)
        let rows = StageMath.flowRows(
            for: line,
            shapes: shapes,
            fontSize: adaptiveFontSize,
            availableWidth: rowWrapWidth,
            marginScale: marginScale
        )
        let rawShift = placement.verticalShiftRatio * availableHeight
        let verticalShift = min(84.0, max(-84.0, rawShift * 0.36))
        let exitLift = (1.0 - fade) * -18.0
        let exitScale = 1.0 - (1.0 - fade) * 0.04

        VStack(alignment: rowAlignment, spacing: max(26, adaptiveFontSize * 0.62)) {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, wordIndices in
                HStack(spacing: 0) {
                    ForEach(wordIndices, id: \.self) { idx in
                        if idx < line.words.count, idx < shapes.count {
                            let rawState = StageMath.stageWordState(
                                word: line.words[idx],
                                shape: shapes[idx],
                                pos: pos,
                                rhythm: rhythm,
                                horizontalSpreadScale: spreadScale
                            )
                            let safeState: WordRenderState = {
                                var st = rawState
                                st.y = min(18.0, max(-18.0, st.y))
                                if idx == wordIndices.first { st.x = max(-22.0, st.x) }
                                if idx == wordIndices.last { st.x = min(22.0, st.x) }
                                return st
                            }()
                            TVStageWordNodeView(
                                word: line.words[idx],
                                shape: shapes[idx],
                                state: safeState,
                                fontSize: adaptiveFontSize,
                                accent: accent,
                                sparks: sparks,
                                rhythm: rhythm,
                                trailingMargin: shapes[idx].margin * marginScale
                            )
                        }
                    }
                }
            }
        }
        .frame(maxWidth: availableWidth, alignment: frameAlignment)
        .offset(y: verticalShift + exitLift)
        .scaleEffect(exitScale)
        .opacity(fade)
    }
}

// MARK: - 3. Partita（云阶）模式

private struct TVStagePartitaLineView: View {
    let line: LyricLine
    let pos: TimeInterval
    let fade: Double
    let availableWidth: Double
    let availableHeight: Double
    let fontSize: Double
    let accent: Color
    let sparks: Bool
    let rhythm: AudioRhythmState

    var body: some View {
        let rows = StageMath.partitaRows(for: line, height: max(460, availableHeight * 1.10))
        let totalChars = StageMath.wordsLength(line.words[...])
        let rowFontSize = (totalChars > 40 ? fontSize * 0.78 : fontSize) * 0.80
        let grow = 1.0 + 0.05 * (1.0 - fade)

        VStack(spacing: 8) {
            ForEach(Array(rows.enumerated()), id: \.offset) { rIdx, row in
                if row.from < row.to, row.to <= line.words.count {
                    partitaRowView(row: row, isLastRow: rIdx == rows.count - 1, rowFontSize: rowFontSize)
                }
            }
        }
        .scaleEffect(grow)
        .opacity(fade)
    }

    @ViewBuilder
    private func partitaRowView(row: PartitaRow, isLastRow: Bool, rowFontSize: Double) -> some View {
        let rowWords = line.words[row.from..<row.to]
        let rowMotion = StageMath.partitaRowMotion(words: rowWords, row: row, pos: pos, rhythm: rhythm)
        let seed = (rowWords[row.from].start * 1000.0).rounded() / 1000.0
        let built = buildRowWordShapes(
            words: rowWords,
            rowScale: row.scale,
            seed: seed,
            fontSize: rowFontSize,
            isLastRow: isLastRow
        )
        let rowShapes = built.shapes
        let rowPad = max(4.0, rowFontSize * (built.effectiveScale * 1.28 - 1.0) / 2.0)

        HStack(spacing: 0) {
            ForEach(Array(rowWords.enumerated()), id: \.offset) { localIdx, word in
                var st = StageMath.stageWordState(
                    word: word,
                    shape: rowShapes[localIdx],
                    pos: pos,
                    rhythm: rhythm,
                    horizontalSpreadScale: 0.44
                )
                let _ = { st.y = min(10.0, max(-10.0, st.y)) }()
                TVStageWordNodeView(
                    word: word,
                    shape: rowShapes[localIdx],
                    state: st,
                    fontSize: rowFontSize,
                    accent: accent,
                    sparks: sparks,
                    rhythm: rhythm,
                    trailingMargin: rowShapes[localIdx].margin * 0.85
                )
            }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 8)
        .background {
            TVPartitaGuideCornerOverlay(isLeft: row.left, motion: rowMotion, accent: accent)
        }
        .offset(
            x: min(max(rowMotion.offsetX, -availableWidth * 0.22), availableWidth * 0.22),
            y: rowMotion.offsetY
        )
        .scaleEffect(rowMotion.scale)
        .opacity(rowMotion.opacity)
        .padding(.top, rowPad)
        .padding(.bottom, rowPad + 8.0)
    }

    private func buildRowWordShapes(
        words: ArraySlice<LyricWord>,
        rowScale: Double,
        seed: Double,
        fontSize: Double,
        isLastRow: Bool
    ) -> (shapes: [WordShape], effectiveScale: Double) {
        let baseWidths = words.map { StageMath.wordWidth($0.text, fontSize: fontSize) }
        let sumBaseWidth = baseWidths.reduce(0.0, +)
        let desiredScale = min(1.48, max(0.76, rowScale * 0.90))
        let maxSafeWidth = max(420.0, availableWidth * 0.86)
        let estGap = Double(max(words.count - 1, 0)) * fontSize * 0.14
        let estScaledWidth = sumBaseWidth * desiredScale + estGap + 36.0
        let effectiveScale = (estScaledWidth > maxSafeWidth && estScaledWidth > 0)
            ? max(0.62, desiredScale * (maxSafeWidth / estScaledWidth))
            : desiredScale

        var shapes: [WordShape] = []
        var scaledWidths: [Double] = []
        for (i, _) in words.enumerated() {
            let ws = seed + Double(i) * 7.13
            scaledWidths.append(baseWidths[i] * effectiveScale)
            shapes.append(
                WordShape(
                    x: (StageMath.lineRandom(seed: ws, offset: 1) - 0.5) * 14,
                    y: (StageMath.lineRandom(seed: ws, offset: 2) - 0.5) * 14,
                    rotate: (StageMath.lineRandom(seed: ws, offset: 3) - 0.5) * 6,
                    scale: effectiveScale,
                    drift: (StageMath.lineRandom(seed: ws, offset: 8) - 0.5) * 18,
                    margin: 0,
                    last: false
                )
            )
        }
        StageMath.spaceWords(&shapes, widths: scaledWidths, gap: fontSize * 0.1, spreadScale: 0.44)
        if !shapes.isEmpty {
            shapes[shapes.count - 1].margin = 0
            shapes[shapes.count - 1].last = isLastRow
        }
        return (shapes, effectiveScale)
    }
}

private struct TVPartitaGuideCornerOverlay: View {
    let isLeft: Bool
    let motion: StagePartitaRowMotion
    let accent: Color
    private static let bleed: CGFloat = 28

    var body: some View {
        Canvas { context, size in
            let g = motion.guideProgress
            guard g > 0.01, size.width > Self.bleed * 2 + 4, size.height > Self.bleed * 2 + 4 else { return }

            let baseColor: Color = (motion.guideState == .singing) ? accent : .white
            let strokeColor = baseColor.opacity(motion.guideAlpha)
            let r = CGRect(
                x: Double(Self.bleed),
                y: Double(Self.bleed),
                width: Double(size.width - Self.bleed * 2),
                height: Double(size.height - Self.bleed * 2)
            )
            let vertLen = 42.0 * g
            let horizLen = (r.width + 42.0) * g
            let lineWidth: CGFloat = (motion.guideState == .singing) ? 2.0 : 1.4

            var path = Path()
            if isLeft {
                let vx = r.minX - 10.0
                let vStartY = r.maxY + 18.0
                path.move(to: CGPoint(x: vx, y: vStartY))
                path.addLine(to: CGPoint(x: vx, y: vStartY - vertLen))
                let hx = r.minX - 18.0
                let hy = r.maxY + 8.0
                path.move(to: CGPoint(x: hx, y: hy))
                path.addLine(to: CGPoint(x: hx + horizLen, y: hy))
            } else {
                let vx = r.maxX + 10.0
                let vStartY = r.maxY + 18.0
                path.move(to: CGPoint(x: vx, y: vStartY))
                path.addLine(to: CGPoint(x: vx, y: vStartY - vertLen))
                let hx = r.maxX + 18.0
                let hy = r.maxY + 8.0
                path.move(to: CGPoint(x: hx, y: hy))
                path.addLine(to: CGPoint(x: hx - horizLen, y: hy))
            }

            if motion.guideState == .singing {
                context.drawLayer { layer in
                    layer.addFilter(.shadow(color: accent.opacity(0.6), radius: 6))
                    layer.stroke(path, with: .color(strokeColor), lineWidth: lineWidth)
                }
            } else {
                context.stroke(path, with: .color(strokeColor), lineWidth: lineWidth)
            }
        }
        .padding(-Self.bleed)
        .allowsHitTesting(false)
    }
}

// MARK: - 4. Tilt（倾诉）模式

private struct TVStageTiltLineView: View {
    let line: LyricLine
    let pos: TimeInterval
    let fade: Double
    let availableWidth: Double
    let accent: Color
    let sparks: Bool
    let rhythm: AudioRhythmState

    var body: some View {
        let rawBase = min(availableWidth * 0.068, 72.0)
        let layout = StageMath.fitTiltLayout(
            for: line,
            maxWidth: max(480.0, availableWidth - 32.0),
            baseFontSize: rawBase
        )
        let exitRise = -16.0 * (1.0 - fade)

        VStack(spacing: max(14, layout.fontSize * 0.34)) {
            ForEach(Array(layout.parts.enumerated()), id: \.offset) { pIdx, part in
                if part.from < part.to, part.to <= line.words.count {
                    TVStageTiltPartRowView(
                        words: line.words[part.from..<part.to],
                        part: part,
                        pos: pos,
                        size: layout.fontSize,
                        accent: accent,
                        sparks: sparks,
                        isLastPart: pIdx == layout.parts.count - 1,
                        rhythm: rhythm
                    )
                }
            }
        }
        .padding(.horizontal, 28)
        .offset(y: exitRise)
        .opacity(fade)
    }
}

private struct TVItalicShearEffect: GeometryEffect {
    let isItalic: Bool
    func effectValue(size: CGSize) -> ProjectionTransform {
        guard isItalic else { return ProjectionTransform(.identity) }
        let shear: CGFloat = -0.212
        return ProjectionTransform(
            CGAffineTransform(a: 1, b: 0, c: shear, d: 1, tx: -shear * size.height * 0.5, ty: 0)
        )
    }
}

private struct TVStageTiltPartRowView: View {
    let words: ArraySlice<LyricWord>
    let part: TiltPart
    let pos: TimeInterval
    let size: Double
    let accent: Color
    let sparks: Bool
    let isLastPart: Bool
    let rhythm: AudioRhythmState

    private struct CharToken: Identifiable {
        let id: String
        let text: String
        let isSpace: Bool
        let charStart: TimeInterval
        let charDuration: TimeInterval
        let charOrderIndex: Int
        let sparkWordStart: TimeInterval?
        let isFinalWord: Bool
    }

    var body: some View {
        let motion = StageMath.tiltPartMotion(words: words, part: part, pos: pos, size: size, rhythm: rhythm)
        let firstWordStart = words.first?.start ?? pos
        let partSince = pos - (firstWordStart - StageMath.tiltLead)
        let tokens = buildTokens()
        let baseColor: Color = motion.useAccentColor ? accent : .white

        HStack(spacing: 0) {
            ForEach(tokens) { token in
                if token.isSpace {
                    Color.clear.frame(width: motion.spaceWidth, height: 1)
                } else {
                    let chMotion = StageMath.tiltCharMotion(
                        partSince: partSince,
                        charDuration: token.charDuration,
                        charStart: token.charStart,
                        charOrderIndex: token.charOrderIndex,
                        part: part,
                        size: motion.fontSize,
                        pos: pos,
                        rhythm: rhythm
                    )
                    let seed = ((token.sparkWordStart ?? 0) * 1000.0).rounded()
                    let sparkSince = token.sparkWordStart.map { pos - $0 } ?? -1
                    let sparkVisible = sparks && token.sparkWordStart != nil
                        && sparkSince >= 0 && sparkSince < StageMath.sparkTime

                    let charView = Text(token.text)
                        .font(.system(size: motion.fontSize, weight: motion.isLightWeight ? .light : .regular))
                        .italic(motion.isItalic)
                        .foregroundStyle(baseColor.opacity(chMotion.opacity))
                        .shadow(
                            color: chMotion.highlightStrength > 0.04 ? accent.opacity(0.42 * chMotion.highlightStrength) : .clear,
                            radius: chMotion.highlightStrength > 0.04 ? (6 + 6 * chMotion.highlightStrength) : 0
                        )
                        .modifier(TVItalicShearEffect(isItalic: motion.isItalic))
                        .padding(.trailing, motion.tracking)
                        .scaleEffect(chMotion.scale)
                        .offset(y: chMotion.waveOffsetY)

                    if sparkVisible {
                        charView.overlay {
                            TVStageSparkCanvasOverlay(
                                since: sparkSince,
                                seed: seed,
                                accent: accent,
                                isLastWord: token.isFinalWord,
                                rhythm: rhythm
                            )
                        }
                    } else {
                        charView
                    }
                }
            }
        }
        .offset(y: motion.riseOffsetY)
        .scaleEffect(motion.scale)
        .opacity(motion.opacity)
    }

    private func buildTokens() -> [CharToken] {
        var result: [CharToken] = []
        var orderIdx = 0
        let allWords = Array(words)
        for (wIdx, word) in allWords.enumerated() {
            var trimmedRight = word.text
            while let last = trimmedRight.last, last.isWhitespace { trimmedRight.removeLast() }
            let hadTrailingSpace = trimmedRight.count < word.text.count
            let charCount = max(1, trimmedRight.count)
            let eachDur = max(0.05, (word.end - word.start) / Double(charCount))
            var localIdx = 0
            var hasEmittedWordSpark = false

            for ch in trimmedRight {
                let s = String(ch)
                if ch.isWhitespace {
                    result.append(CharToken(
                        id: "\(wIdx)-\(localIdx)-sp",
                        text: " ",
                        isSpace: true,
                        charStart: word.start + Double(localIdx) * eachDur,
                        charDuration: eachDur,
                        charOrderIndex: orderIdx,
                        sparkWordStart: nil,
                        isFinalWord: false
                    ))
                } else {
                    let isSparkAnchor = !hasEmittedWordSpark
                    hasEmittedWordSpark = true
                    result.append(CharToken(
                        id: "\(wIdx)-\(localIdx)-\(s)",
                        text: s,
                        isSpace: false,
                        charStart: word.start + Double(localIdx) * eachDur,
                        charDuration: eachDur,
                        charOrderIndex: orderIdx,
                        sparkWordStart: isSparkAnchor ? word.start : nil,
                        isFinalWord: isLastPart && wIdx == allWords.count - 1
                    ))
                    orderIdx += 1
                }
                localIdx += 1
            }
            if hadTrailingSpace && wIdx < allWords.count - 1 {
                result.append(CharToken(
                    id: "\(wIdx)-tail-sp",
                    text: " ",
                    isSpace: true,
                    charStart: word.end,
                    charDuration: 0.05,
                    charOrderIndex: orderIdx,
                    sparkWordStart: nil,
                    isFinalWord: false
                ))
            }
        }
        return result
    }
}

// MARK: - 5. 单词发光节点、火花射线、间奏与热评卡

private struct TVStageWordNodeView: View {
    let word: LyricWord
    let shape: WordShape
    let state: WordRenderState
    let fontSize: Double
    let accent: Color
    let sparks: Bool
    let rhythm: AudioRhythmState
    let trailingMargin: Double

    var body: some View {
        let glowBlur = fontSize * (0.18 + 0.08 * rhythm.bass)

        Group {
            if state.opacity <= 0.002 {
                Text(word.text)
                    .font(.system(size: fontSize, weight: .heavy))
                    .opacity(0)
                    .fixedSize(horizontal: true, vertical: true)
            } else {
                ZStack {
                    if state.glow > 0.015 {
                        Text(word.text)
                            .font(.system(size: fontSize, weight: .heavy))
                            .foregroundStyle(accent.opacity(min(1.0, 0.90 * state.glow)))
                            .blur(radius: glowBlur)
                    }
                    Text(word.text)
                        .font(.system(size: fontSize, weight: .heavy))
                        .foregroundStyle(.white.opacity(state.brightness))
                        .blur(radius: state.blur * 0.50)
                }
                .fixedSize(horizontal: true, vertical: true)
                .overlay {
                    if sparks && state.sparkSince >= 0 && state.sparkSince < StageMath.sparkTime {
                        TVStageSparkCanvasOverlay(
                            since: state.sparkSince,
                            seed: (word.start * 1000.0).rounded(),
                            accent: accent,
                            isLastWord: shape.last,
                            rhythm: rhythm
                        )
                    }
                }
                .scaleEffect(state.scale)
                .rotationEffect(.degrees(state.rotate))
                .offset(x: state.x, y: state.y)
                .opacity(state.opacity)
            }
        }
        .padding(.trailing, trailingMargin)
    }
}

private struct TVStageSparkCanvasOverlay: View {
    let since: TimeInterval
    let seed: Double
    let accent: Color
    let isLastWord: Bool
    let rhythm: AudioRhythmState
    private static let bleedPadding: CGFloat = 72

    var body: some View {
        Canvas { context, canvasSize in
            let targetSize = CGSize(
                width: max(8, canvasSize.width - Self.bleedPadding * 2),
                height: max(8, canvasSize.height - Self.bleedPadding * 2)
            )
            let streaks = StageMath.sparkStreaks(
                size: targetSize,
                since: since,
                seed: seed,
                isLastWord: isLastWord,
                rhythm: rhythm
            )
            guard !streaks.isEmpty else { return }

            let ox = Double(Self.bleedPadding)
            let oy = Double(Self.bleedPadding)
            for streak in streaks {
                let p0 = CGPoint(x: ox + streak.startX, y: oy + streak.startY)
                let p1 = CGPoint(x: ox + streak.endX, y: oy + streak.endY)
                var path = Path()
                path.move(to: p0)
                path.addLine(to: p1)

                context.stroke(
                    path,
                    with: .color(accent.opacity(streak.alpha * 0.48)),
                    style: StrokeStyle(lineWidth: streak.lineWidth * 2.6, lineCap: .round)
                )
                let gradient = Gradient(stops: [
                    .init(color: accent.opacity(streak.alpha * 0.85), location: 0),
                    .init(color: .white.opacity(streak.alpha * (0.45 + 0.55 * streak.whiteMix)), location: 1)
                ])
                context.stroke(
                    path,
                    with: .linearGradient(gradient, startPoint: p0, endPoint: p1),
                    style: StrokeStyle(lineWidth: streak.lineWidth * 1.25, lineCap: .round)
                )
            }
        }
        .padding(-Self.bleedPadding)
        .allowsHitTesting(false)
    }
}

private struct TVStageInterludeView: View {
    let pos: TimeInterval
    let from: TimeInterval
    let to: TimeInterval
    let accent: Color
    let rhythm: AudioRhythmState

    var body: some View {
        let state = StageMath.interludeDotsState(pos: pos, from: from, to: to, rhythm: rhythm)
        HStack(spacing: 32) {
            ForEach(0..<3, id: \.self) { idx in
                let lit = state.dotLit[idx]
                let phaseScale = 1.0 + 0.16 * lit * rhythm.beatPulse
                let preCueGlow = (idx == 2 ? state.preCuePulse : 0.0)
                ZStack {
                    if lit > 0.08 {
                        Circle()
                            .fill(accent.opacity(0.42 * lit + 0.28 * rhythm.bass))
                            .frame(width: 38, height: 38)
                            .blur(radius: 10 + 6 * rhythm.beatPulse)
                    }
                    Circle()
                        .fill(Color.white.opacity(0.22 + 0.72 * lit + 0.08 * preCueGlow))
                        .frame(width: 22, height: 22)
                }
                .scaleEffect(state.breathScale * phaseScale)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct TVStageQuietCommentCard: View {
    let comment: Comment
    let accent: Color
    let rhythm: AudioRhythmState
    let onTap: () -> Void
    @FocusState private var isFocused: Bool

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 20) {
                HStack(spacing: 10) {
                    Image(systemName: "text.bubble.fill")
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundStyle(accent)
                    Text(I18n.t("Top Comment"))
                        .font(.system(size: 20, weight: .bold))
                        .tracking(0.6)
                        .foregroundStyle(.white.opacity(0.64))
                    Spacer()
                }

                Text(comment.text.trimmingCharacters(in: .whitespacesAndNewlines))
                    .font(.system(size: 32, weight: .semibold))
                    .lineSpacing(10)
                    .foregroundStyle(.white.opacity(0.95))
                    .multilineTextAlignment(.leading)
                    .lineLimit(5)

                HStack(spacing: 14) {
                    TVArtworkView(urlString: comment.avatarUrl, size: 40, cornerRadius: 20, circular: true)
                    Text(comment.author)
                        .font(.system(size: 22, weight: .medium))
                        .foregroundStyle(.white.opacity(0.70))
                        .lineLimit(1)
                    if let likes = comment.likes, likes > 0 {
                        HStack(spacing: 6) {
                            Image(systemName: "hand.thumbsup")
                                .font(.system(size: 20))
                            Text("\(likes)")
                                .font(.system(size: 20).monospacedDigit())
                        }
                        .foregroundStyle(.white.opacity(0.54))
                        .padding(.leading, 8)
                    }
                    Spacer()
                }
            }
            .padding(34)
            .frame(maxWidth: 880, alignment: .leading)
            .tvGlassSurface(cornerRadius: 28, strokeOpacity: isFocused ? 0.55 : (0.16 + 0.08 * rhythm.vocal))
            .overlay(
                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .stroke(isFocused ? Color.white.opacity(0.88) : .clear, lineWidth: 2.5)
            )
            .scaleEffect(isFocused ? 1.035 : 1.0)
            .shadow(color: .black.opacity(isFocused ? 0.45 : 0.0), radius: isFocused ? 24 : 0, y: isFocused ? 12 : 0)
            .animation(.spring(response: 0.28, dampingFraction: 0.8), value: isFocused)
        }
        .tvCleanFocusButton()
        .focused($isFocused)
    }
}

private struct TVStageSkeletonView: View {
    let accent: Color
    @State private var pulse = false

    var body: some View {
        VStack(spacing: 24) {
            RoundedRectangle(cornerRadius: 12)
                .fill(.white.opacity(pulse ? 0.16 : 0.07))
                .frame(width: 640, height: 38)
            RoundedRectangle(cornerRadius: 12)
                .fill(accent.opacity(pulse ? 0.22 : 0.08))
                .frame(width: 460, height: 38)
            RoundedRectangle(cornerRadius: 12)
                .fill(.white.opacity(pulse ? 0.14 : 0.06))
                .frame(width: 360, height: 32)
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 1.0).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}
