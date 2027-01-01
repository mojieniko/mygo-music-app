package com.mojieniko.mygomusic.tv.ui.nowplaying

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.lyrics.AudioRhythmState
import com.mojieniko.mygomusic.tv.core.lyrics.LyricLine
import com.mojieniko.mygomusic.tv.core.lyrics.LyricWord
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.PartitaGuideState
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.lyrics.TiltPart
import com.mojieniko.mygomusic.tv.core.lyrics.WordRenderState
import com.mojieniko.mygomusic.tv.core.lyrics.WordShape
import com.mojieniko.mygomusic.tv.core.model.Comment
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.rememberArtworkBackdropData
import com.mojieniko.mygomusic.tv.ui.theme.LocalReducedEffects
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 1:1 对标 Apple tvOS `TVStageVisualizerView` 的 60fps 三风格影院级律动舞台：
 * - 流光（Flow）：九宫格随机落位 + 平衡多行 + 弹簧散落飞入 + 原生霓虹柔光 + 火花光束
 * - 云阶（Partita / Steps）：奇偶左右错落阶梯行 + L 型直角引导角标
 * - 倾诉（Tilt）：自适应拆段 + 细斜体主色强调 + 逐字一高一低交替正弦波浪
 * 兼容 Android 7.1.2（API 25）与 Android 9（API 28），零 RenderScript / 软件模糊。
 */
@Composable
fun StageVisualizerCanvas(
    appState: AppState,
    track: Track,
    bottomBarFocus: FocusRequester? = null,
    onQuietCommentVisibleChanged: (Boolean) -> Unit = {},
    onOpenComments: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settings by appState.settings.collectAsState()
    val lines by appState.player.lyrics.collectAsState()
    val lyricsLoaded by appState.player.lyricsLoaded.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val comments by appState.comments.collectAsState()
    val duration by appState.player.durationSec.collectAsState()
    val fallbackPos by appState.player.positionSec.collectAsState()

    val fallbackAccent = TVDesign.accentColor(settings.accentPreset)
    val (dominantRgb, _) = rememberArtworkBackdropData(track.album.imageUrl)
    val targetAccent = remember(dominantRgb, fallbackAccent) {
        TVDesign.brightenedStageAccent(dominantRgb, fallbackAccent)
    }
    val stageAccent by animateColorAsState(targetAccent, tween(600), label = "stageAccent")

    val reducedEffects = LocalReducedEffects.current
    val throttleTo30Fps = reducedEffects || Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1
    var livePos by remember(track.compositeKey) { mutableDoubleStateOf(appState.player.livePlaybackPosition()) }
    LaunchedEffect(fallbackPos, isPlaying) {
        val fresh = appState.player.livePlaybackPosition()
        if (!isPlaying || abs(fresh - livePos) > 0.35) {
            livePos = fresh
        }
    }
    LaunchedEffect(isPlaying, track.compositeKey, throttleTo30Fps) {
        livePos = appState.player.livePlaybackPosition()
        if (!isPlaying) return@LaunchedEffect
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (!throttleTo30Fps || nowNs - lastFrameNs >= 32_000_000L) {
                    lastFrameNs = nowNs
                    livePos = appState.player.livePlaybackPosition()
                }
            }
        }
    }

    val rhythm = appState.player.sampleAudioRhythm(livePos, isPlaying)
    val curIdx = remember(lines, livePos) { LyricsEngine.index(lines, livePos) }
    var lastStableIdx by remember(track.compositeKey) { mutableIntStateOf(-1) }
    var prevIdx by remember(track.compositeKey) { mutableIntStateOf(-1) }
    LaunchedEffect(curIdx) {
        if (curIdx != lastStableIdx) {
            prevIdx = lastStableIdx
            lastStableIdx = curIdx
        }
    }

    val trackDur = if (duration > 0) duration else track.durationSeconds
    val quietComment = remember(lines, trackDur, lyricsLoaded, settings.hotComments, comments, (livePos / 2).toInt()) {
        StageMath.activeQuietComment(lines, trackDur, lyricsLoaded, settings.hotComments, comments, livePos)
    }
    LaunchedEffect(quietComment != null) {
        onQuietCommentVisibleChanged(quietComment != null)
    }
    DisposableEffect(Unit) {
        onDispose { onQuietCommentVisibleChanged(false) }
    }
    val quietAlpha by animateFloatAsState(if (quietComment != null) 1f else 0f, tween(420), label = "quietAlpha")
    val stageContentAlpha by animateFloatAsState(if (quietComment != null) 0.08f else 1f, tween(420), label = "stageContentAlpha")
    val enableSparks = settings.stageSparks && !settings.reducedEffects

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 双层 Screen 极光音律氛围底光
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val vocalOp = (0.09f + 0.16f * rhythm.vocal.toFloat() + 0.10f * rhythm.beatPulse.toFloat()).coerceIn(0f, 0.48f)
            val bassOp = (0.06f + 0.14f * rhythm.bass.toFloat() + 0.09f * rhythm.beatPulse.toFloat()).coerceIn(0f, 0.42f)
            val r1 = min(w * 0.50f, h * 0.50f) * (0.94f + 0.08f * rhythm.vocal.toFloat())
            val r2 = min(w * 0.44f, h * 0.44f) * (0.96f + 0.14f * rhythm.bass.toFloat() + 0.09f * rhythm.beatPulse.toFloat())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(stageAccent.copy(alpha = vocalOp), stageAccent.copy(alpha = vocalOp * 0.35f), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.44f),
                    radius = r1
                ),
                radius = r1,
                center = Offset(w * 0.50f, h * 0.44f),
                blendMode = BlendMode.Screen
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(stageAccent.copy(alpha = bassOp), Color.White.copy(alpha = 0.04f * rhythm.beatPulse.toFloat()), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.56f),
                    radius = r2
                ),
                radius = r2,
                center = Offset(w * 0.50f, h * 0.56f),
                blendMode = BlendMode.Screen
            )
        }

        // 2. 主演艺舞台（静音热评切入时平滑淡暗，消除硬切）
        Box(modifier = Modifier.fillMaxSize().alpha(stageContentAlpha)) {
        if (lines.isEmpty()) {
            if (!lyricsLoaded) {
                StageSkeletonView(accent = stageAccent)
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        I18n.t("No lyrics. Enjoy the music."),
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            val interlude = LyricsEngine.activeInterlude(lines, livePos, curIdx)
            val activeLine = if (curIdx in lines.indices) lines[curIdx] else if (lines[0].at <= 0.35) lines[0] else null

            if (activeLine == null || interlude != null) {
                val from = interlude?.from ?: 0.0
                val to = interlude?.to ?: max(from + 2.0, lines[0].at)
                StageInterludeDots(stageAccent, livePos, from, to, rhythm)
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 44.dp, end = 44.dp, top = 52.dp, bottom = 114.dp)
                ) {
                    val availW = maxWidth.value.toDouble()
                    val availH = maxHeight.value.toDouble()

                    // 上一句柔和淡出上浮交叠（消除切句硬闪）
                    if (prevIdx in lines.indices && prevIdx != curIdx && curIdx in lines.indices) {
                        val exitOp = StageMath.lineExitOpacity(lines[curIdx].at, livePos)
                        if (exitOp > 0.01) {
                            StageLineRenderer(
                                line = lines[prevIdx],
                                style = settings.stageStyle,
                                pos = livePos,
                                fade = exitOp.toFloat(),
                                availW = availW,
                                availH = availH,
                                accent = stageAccent,
                                sparks = false,
                                rhythm = rhythm
                            )
                        }
                    }

                    // 当前句主演艺
                    StageLineRenderer(
                        line = activeLine,
                        style = settings.stageStyle,
                        pos = livePos,
                        fade = 1f,
                        availW = availW,
                        availH = availH,
                        accent = stageAccent,
                        sparks = enableSparks,
                        rhythm = rhythm
                    )
                }

                // 3. 底部译文与下一句预告（距悬浮底栏与主歌词均留足呼吸安全带）
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 56.dp, end = 56.dp, bottom = 78.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (activeLine.translation.isNotBlank()) {
                        val transBaseStyle = TVDesign.cleanTextStyle(
                            LocalTextStyle.current,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 10f)
                        )
                        Text(
                            activeLine.translation,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            style = transBaseStyle
                        )
                    }
                    val nextIdx = (if (curIdx >= 0) curIdx else 0) + 1
                    if (nextIdx < lines.size) {
                        Text(
                            lines[nextIdx].text,
                            color = Color.White.copy(alpha = 0.44f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        }
        if (quietComment != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 64.dp)
                    .alpha(quietAlpha),
                contentAlignment = Alignment.Center
            ) {
                StageQuietCommentCard(
                    comment = quietComment.comment,
                    accent = stageAccent,
                    rhythm = rhythm,
                    bottomBarFocus = bottomBarFocus,
                    onClick = onOpenComments
                )
            }
        }
    }
}

@Composable
private fun StageLineRenderer(
    line: LyricLine,
    style: StageStyle,
    pos: Double,
    fade: Float,
    availW: Double,
    availH: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    when (style) {
        StageStyle.FLOW -> StageFlowLineView(line, pos, fade, availW, accent, sparks, rhythm)
        StageStyle.PARTITA -> StagePartitaLineView(line, pos, fade, availW, availH, accent, sparks, rhythm)
        StageStyle.TILT -> StageTiltLineView(line, pos, fade, availW, accent, sparks, rhythm)
    }
}

/**
 * 1. 流光（Flow）模式：平衡预排行 + 九宫格落位 + 每字独立弹簧位移/旋转/发光 + 火花光束
 */
@Composable
private fun StageFlowLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    availW: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    val totalChars = remember(line.id) { line.text.trim().length.coerceAtLeast(1) }
    val fontSize = remember(line.id, availW) {
        val raw = when {
            totalChars > 30 -> 30.0
            totalChars > 20 -> 36.0
            totalChars > 12 -> 42.0
            else -> 48.0
        }
        min(raw, availW * 0.068)
    }
    val shapes = remember(line.id, fontSize) { StageMath.stageShapes(line, fontSize, spreadScale = 0.56) }
    val rows = remember(line.id, fontSize, availW) {
        StageMath.flowRows(line, shapes, fontSize, availableWidth = max(280.0, availW - 48.0), marginScale = 0.90)
    }
    val placement = remember(line.id, availW) { StageMath.flowPlacement(line, availW) }
    val hAlign = when (placement.alignment) {
        0 -> Alignment.Start
        2 -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val boxAlign = when (placement.alignment) {
        0 -> Alignment.CenterStart
        2 -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    val vShiftDp = (placement.verticalShiftRatio * 48.0).toFloat()
    val exitRiseDp = -12f * (1f - fade)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = fade
                translationY = (vShiftDp + exitRiseDp).dp.toPx()
            },
        contentAlignment = boxAlign
    ) {
        Column(
            horizontalAlignment = hAlign,
            verticalArrangement = Arrangement.spacedBy((fontSize * 0.24).dp)
        ) {
            rows.forEach { rowIndices ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowIndices.forEachIndexed { colIdx, idx ->
                        val word = line.words.getOrNull(idx) ?: return@forEachIndexed
                        val shape = shapes.getOrNull(idx) ?: WordShape()
                        val st = StageMath.stageWordState(word, shape, pos, rhythm, spreadScale = 0.56)
                        val isRowLast = (colIdx == rowIndices.lastIndex)
                        val hasLatinOrSpace = word.text.any { it.isWhitespace() || (it.code < 0x2E80 && it.isLetterOrDigit()) }
                        val trailing = if (isRowLast) 0f else {
                            max(if (hasLatinOrSpace) fontSize * 0.28 else 0.0, shape.margin * 0.42).toFloat()
                        }
                        StageWordNode(
                            word = word,
                            shape = shape,
                            state = st,
                            fontSize = fontSize,
                            accent = accent,
                            sparks = sparks,
                            rhythm = rhythm,
                            trailingDp = trailing,
                            horizontalJitterScale = if (hasLatinOrSpace) 0.18f else 0.55f
                        )
                    }
                }
            }
        }
    }
}

/**
 * 2. 云阶（Partita / Steps）模式：奇偶左右错落阶梯 + L 型直角引导角标
 */
@Composable
private fun StagePartitaLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    availW: Double,
    availH: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    val rows = remember(line.id, availH) { StageMath.partitaRows(line, availH * 1.6) }
    val baseFont = remember(line.id, availW) { min(availW * 0.058, 42.0) }
    val exitRiseDp = -14f * (1f - fade)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = fade
                translationY = exitRiseDp.dp.toPx()
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            rows.forEachIndexed { rIdx, row ->
                val slice = if (row.from < row.to && row.to <= line.words.size) {
                    line.words.subList(row.from, row.to)
                } else emptyList()
                if (slice.isEmpty()) return@forEachIndexed

                val motion = StageMath.partitaRowMotion(slice, row, pos, rhythm)
                val rowFont = (baseFont * row.scale.coerceIn(0.84, 1.26))
                val rowShapes = remember(line.id, rIdx, rowFont) {
                    val tempLine = line.copy(words = slice)
                    StageMath.stageShapes(tempLine, rowFont, spreadScale = 0.36)
                }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = (motion.offsetX * 0.65).dp.toPx()
                            translationY = motion.offsetY.dp.toPx()
                            scaleX = motion.scale.toFloat()
                            scaleY = motion.scale.toFloat()
                            alpha = motion.opacity.toFloat().coerceIn(0f, 1f)
                        }
                        .drawWithContent {
                            drawContent()
                            val g = motion.guideProgress.toFloat().coerceIn(0f, 1f)
                            if (g <= 0.01f) return@drawWithContent
                            val baseColor = if (motion.guideState == PartitaGuideState.SINGING) accent else Color.White
                            val strokeColor = baseColor.copy(alpha = motion.guideAlpha.toFloat().coerceIn(0f, 1f))
                            val strokeW = if (motion.guideState == PartitaGuideState.SINGING) 2.2.dp.toPx() else 1.4.dp.toPx()
                            val vertLen = 22.dp.toPx() * g
                            val horizLen = (size.width + 22.dp.toPx()) * g
                            val path = Path().apply {
                                if (row.left) {
                                    val vx = -7.dp.toPx()
                                    val vStartY = size.height + 10.dp.toPx()
                                    moveTo(vx, vStartY)
                                    lineTo(vx, vStartY - vertLen)
                                    val hx = -11.dp.toPx()
                                    val hy = size.height + 5.dp.toPx()
                                    moveTo(hx, hy)
                                    lineTo(hx + horizLen, hy)
                                } else {
                                    val vx = size.width + 7.dp.toPx()
                                    val vStartY = size.height + 10.dp.toPx()
                                    moveTo(vx, vStartY)
                                    lineTo(vx, vStartY - vertLen)
                                    val hx = size.width + 11.dp.toPx()
                                    val hy = size.height + 5.dp.toPx()
                                    moveTo(hx, hy)
                                    lineTo(hx - horizLen, hy)
                                }
                            }
                            if (motion.guideState == PartitaGuideState.SINGING) {
                                drawPath(path, accent.copy(alpha = 0.32f * g), style = Stroke(width = strokeW * 2.8f, cap = StrokeCap.Round))
                            }
                            drawPath(path, strokeColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))
                        }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        slice.forEachIndexed { wIdx, word ->
                            val shape = rowShapes.getOrNull(wIdx) ?: WordShape()
                            val st = StageMath.stageWordState(word, shape, pos, rhythm, spreadScale = 0.36)
                            StageWordNode(
                                word = word,
                                shape = shape,
                                state = st,
                                fontSize = rowFont,
                                accent = accent,
                                sparks = sparks,
                                rhythm = rhythm,
                                trailingDp = (shape.margin * 0.16).toFloat()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3. 倾诉（Tilt）模式：自适应拆段 + 细斜体主色 + 逐字一高一低波浪韵律
 */
@Composable
private fun StageTiltLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    availW: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    val rawBase = min(availW * 0.064, 44.0)
    val layout = remember(line.id, availW) {
        StageMath.fitTiltLayout(line, maxWidth = max(320.0, availW - 36.0), baseFontSize = rawBase)
    }
    val exitRiseDp = -12f * (1f - fade)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = fade
                translationY = exitRiseDp.dp.toPx()
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(max(10.0, layout.fontSize * 0.32).dp)
        ) {
            layout.parts.forEachIndexed { pIdx, part ->
                if (part.from >= part.to || part.to > line.words.size) return@forEachIndexed
                val slice = line.words.subList(part.from, part.to)
                val motion = StageMath.tiltPartMotion(slice, part, pos, layout.fontSize, rhythm)
                val firstStart = slice.firstOrNull()?.start ?: pos
                val partSince = pos - (firstStart - StageMath.TILT_LEAD)
                val baseColor = if (motion.useAccentColor) accent else Color.White

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.graphicsLayer {
                        translationY = (motion.riseOffsetY * 0.55).dp.toPx()
                        scaleX = motion.scale.toFloat()
                        scaleY = motion.scale.toFloat()
                        alpha = motion.opacity.toFloat().coerceIn(0f, 1f)
                    }
                ) {
                    var charOrder = 0
                    slice.forEach { word ->
                        val text = word.text
                        val trimmed = text.trimEnd()
                        val hasTailSpace = trimmed.length < text.length
                        val charCount = max(1, trimmed.length)
                        val eachDur = max(0.05, (word.end - word.start) / charCount.toDouble())
                        var sparkEmitted = false

                        trimmed.forEachIndexed { localIdx, ch ->
                            if (ch.isWhitespace()) {
                                Spacer(Modifier.width((motion.spaceWidth * 0.55).dp))
                            } else {
                                val chStart = word.start + localIdx * eachDur
                                val chMotion = StageMath.tiltCharMotion(
                                    partSince = partSince,
                                    charDuration = eachDur,
                                    charStart = chStart,
                                    charOrderIndex = charOrder,
                                    part = part,
                                    size = motion.fontSize,
                                    pos = pos,
                                    rhythm = rhythm
                                )
                                val showSpark = sparks && !sparkEmitted &&
                                    (pos - word.start) in 0.0..StageMath.SPARK_TIME
                                if (!sparkEmitted) sparkEmitted = true
                                val hi = chMotion.highlightStrength.toFloat().coerceIn(0f, 1f)

                                Box(
                                    modifier = Modifier
                                        .padding(end = (motion.tracking * 0.35).dp)
                                        .graphicsLayer {
                                            scaleX = chMotion.scale.toFloat()
                                            scaleY = chMotion.scale.toFloat()
                                            translationY = (chMotion.waveOffsetY * 0.55).dp.toPx()
                                        }
                                        .drawWithContent {
                                            if (motion.isItalic) {
                                                // 中文无独立斜体 TTF，通过原生 Canvas skewX(-0.212) 实现真实 12° 倾斜
                                                val canvas = drawContext.canvas.nativeCanvas
                                                val saved = canvas.save()
                                                runCatching { canvas.skew(-0.212f, 0f) }
                                                drawContent()
                                                canvas.restoreToCount(saved)
                                            } else {
                                                drawContent()
                                            }
                                            if (showSpark) {
                                                drawSparks(
                                                    since = pos - word.start,
                                                    seed = (word.start * 1000.0).roundToInt().toDouble(),
                                                    accent = accent,
                                                    isLastWord = (pIdx == layout.parts.lastIndex),
                                                    rhythm = rhythm
                                                )
                                            }
                                        }
                                ) {
                                    val chWeight = if (motion.isLightWeight) FontWeight.Light else FontWeight.SemiBold
                                    val chStyle = if (motion.isItalic) FontStyle.Italic else FontStyle.Normal
                                    val chBase = TVDesign.cleanTextStyle(
                                        LocalTextStyle.current,
                                        fontSize = motion.fontSize.sp,
                                        fontWeight = chWeight,
                                        fontStyle = chStyle,
                                        shadow = if (hi > 0.04f) {
                                            Shadow(
                                                color = accent.copy(alpha = 0.55f * hi),
                                                offset = Offset.Zero,
                                                blurRadius = 10f + 10f * hi
                                            )
                                        } else null
                                    )
                                    Text(
                                        text = ch.toString(),
                                        color = baseColor.copy(alpha = chMotion.opacity.toFloat().coerceIn(0f, 1f)),
                                        fontSize = motion.fontSize.sp,
                                        fontWeight = chWeight,
                                        fontStyle = chStyle,
                                        style = chBase
                                    )
                                }
                                charOrder++
                            }
                        }
                        if (hasTailSpace) {
                            Spacer(Modifier.width((motion.spaceWidth * 0.55).dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个舞台发光词节点：使用原生 TextStyle Shadow 打造通透霓虹柔光，graphicsLayer 零重排 60fps 渲染。
 */
@Composable
private fun StageWordNode(
    word: LyricWord,
    shape: WordShape,
    state: WordRenderState,
    fontSize: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState,
    trailingDp: Float,
    horizontalJitterScale: Float = 0.55f
) {
    val glow = state.glow.toFloat().coerceIn(0f, 1f)
    val glowBlur = (fontSize * (0.28 + 0.14 * rhythm.bass)).toFloat()
    val sparkActive = sparks && state.sparkSince >= 0.0 && state.sparkSince < StageMath.SPARK_TIME

    Box(
        modifier = Modifier
            .padding(end = trailingDp.dp)
            .graphicsLayer {
                translationX = (state.x * horizontalJitterScale).dp.toPx()
                translationY = (state.y * 0.55).dp.toPx()
                scaleX = state.scale.toFloat().coerceIn(0.45f, 1.55f)
                scaleY = state.scale.toFloat().coerceIn(0.45f, 1.55f)
                rotationZ = state.rotate.toFloat().coerceIn(-22f, 22f)
                alpha = state.opacity.toFloat().coerceIn(0f, 1f)
            }
            .drawWithContent {
                drawContent()
                if (sparkActive) {
                    drawSparks(
                        since = state.sparkSince,
                        seed = (word.start * 1000.0).roundToInt().toDouble(),
                        accent = accent,
                        isLastWord = shape.last,
                        rhythm = rhythm
                    )
                }
            }
    ) {
        val nodeStyle = TVDesign.cleanTextStyle(
            LocalTextStyle.current,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Black,
            shadow = if (glow > 0.02f) {
                Shadow(
                    color = accent.copy(alpha = min(1f, 0.90f * glow)),
                    offset = Offset.Zero,
                    blurRadius = glowBlur
                )
            } else null
        )
        Text(
            text = word.text,
            color = Color.White.copy(alpha = state.brightness.toFloat().coerceIn(0.2f, 1f)),
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Black,
            style = nodeStyle
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparks(
    since: Double,
    seed: Double,
    accent: Color,
    isLastWord: Boolean,
    rhythm: AudioRhythmState
) {
    val streaks = StageMath.sparkStreaks(
        width = size.width.toDouble(),
        height = size.height.toDouble(),
        since = since,
        seed = seed,
        isLastWord = isLastWord,
        rhythm = rhythm
    )
    for (s in streaks) {
        val p0 = Offset(s.startX.toFloat(), s.startY.toFloat())
        val p1 = Offset(s.endX.toFloat(), s.endY.toFloat())
        val a = s.alpha.toFloat().coerceIn(0f, 1f)
        drawLine(
            color = accent.copy(alpha = a * 0.45f),
            start = p0,
            end = p1,
            strokeWidth = (s.lineWidth * 2.5).toFloat(),
            cap = StrokeCap.Round
        )
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = a * 0.85f),
                    Color.White.copy(alpha = (a * (0.45 + 0.55 * s.whiteMix)).toFloat().coerceIn(0f, 1f))
                ),
                start = p0,
                end = p1
            ),
            start = p0,
            end = p1,
            strokeWidth = (s.lineWidth * 1.25).toFloat(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun StageInterludeDots(
    accent: Color,
    pos: Double,
    from: Double,
    to: Double,
    rhythm: AudioRhythmState
) {
    val state = StageMath.interludeDotsState(pos, from, to, rhythm)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { idx ->
                val lit = state.dotLit.getOrElse(idx) { 0.0 }.toFloat().coerceIn(0f, 1f)
                val phaseScale = 1f + 0.16f * lit * rhythm.beatPulse.toFloat()
                val preCueGlow = if (idx == 2) state.preCuePulse.toFloat() else 0f
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .scale(state.breathScale.toFloat() * phaseScale),
                    contentAlignment = Alignment.Center
                ) {
                    if (lit > 0.08f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(accent.copy(alpha = (0.48f * lit + 0.25f * rhythm.bass.toFloat()).coerceIn(0f, 0.8f)), Color.Transparent)
                                ),
                                radius = size.minDimension * 0.55f
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = (0.22f + 0.72f * lit + 0.08f * preCueGlow).coerceIn(0f, 1f)))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun StageQuietCommentCard(
    comment: Comment,
    accent: Color,
    rhythm: AudioRhythmState,
    bottomBarFocus: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.035f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "quietCardScale"
    )
    val shape = RoundedCornerShape(18.dp)
    val borderAlpha = (0.18f + 0.10f * rhythm.vocal.toFloat()).coerceIn(0.18f, 0.42f)

    DisposableEffect(Unit) {
        onDispose {
            if (focused && bottomBarFocus != null) {
                runCatching { bottomBarFocus.requestFocus() }
            }
        }
    }

    Column(
        modifier = Modifier
            .width(560.dp)
            .scale(scale)
            .shadow(if (focused) 18.dp else 8.dp, shape)
            .focusProperties {
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                if (bottomBarFocus != null) down = bottomBarFocus
            }
            .clip(shape)
            .background(TVDesign.GlassCapsuleFill)
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = borderAlpha),
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(TVIcons.TextBubbleFill, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Text(I18n.t("Top Comment"), color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            comment.text.trim(),
            color = Color.White.copy(alpha = 0.96f),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TVArtworkImage(comment.avatarUrl, size = 28.dp, cornerRadius = 14.dp, circular = true)
            Text(comment.author, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            val likes = comment.likes ?: 0
            if (likes > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(TVIcons.HandThumbsUp, contentDescription = null, tint = Color.White.copy(alpha = 0.56f), modifier = Modifier.size(13.dp))
                    Text("$likes", color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun StageSkeletonView(accent: Color) {
    val transition = rememberInfiniteTransition(label = "stageSkel")
    val pulse by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "stageSkelPulse"
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(340.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = pulse))
            )
            Box(
                modifier = Modifier
                    .width(240.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = pulse * 1.25f))
            )
            Box(
                modifier = Modifier
                    .width(190.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = pulse * 0.85f))
            )
        }
    }
}
