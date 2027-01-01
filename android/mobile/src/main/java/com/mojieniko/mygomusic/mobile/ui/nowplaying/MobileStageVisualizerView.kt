package com.mojieniko.mygomusic.mobile.ui.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.theme.MobileDesign
import com.mojieniko.mygomusic.tv.core.lyrics.AudioRhythmState
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropFogMath
import com.mojieniko.mygomusic.tv.core.lyrics.LyricLine
import com.mojieniko.mygomusic.tv.core.lyrics.LyricWord
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.PartitaGuideState
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 60fps 三风格律动舞台（1:1 对齐 ios26-stage.jpg & StageVisualizerViews.swift）：
 * - 流光（Flow）：随机错落占位 + 弹簧飞入 + 外发光 + Canvas 双层放射光束轨迹火花 + 0.4s 叠化退场
 * - 云阶（Partita）：奇偶错落阶梯行 + 直角 L 形引导角标
 * - 倾诉（Tilt）：自适应拆段 + 斜体强调主色 + 逐字正弦波浪
 * - 底部固定居中展示当前句双语译文 + 下一句歌词预告（风格切换已移入播放页顶部「流光 ∨」菜单）。
 */
@Composable
fun MobileStageVisualizerView(
    appState: AppState,
    stageAccent: Color? = null,
    seekPreviewSec: Double? = null,
    onOpenComments: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val settings by appState.settings.collectAsState()
    val lines by appState.player.lyrics.collectAsState()
    val lyricsLoaded by appState.player.lyricsLoaded.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val durationSec by appState.player.durationSec.collectAsState()
    val comments by appState.comments.collectAsState()

    var livePos by remember { mutableDoubleStateOf(appState.player.livePlaybackPosition()) }
    var rhythm by remember { mutableStateOf(AudioRhythmState.idle) }

    DisposableEffect(Unit) {
        appState.player.setStageAnalysisEnabled(true)
        onDispose { appState.player.setStageAnalysisEnabled(false) }
    }

    LaunchedEffect(isPlaying, lines, seekPreviewSec) {
        val currentP = seekPreviewSec ?: appState.player.livePlaybackPosition()
        livePos = currentP
        rhythm = appState.player.sampleAudioRhythm(currentP, isPlaying && seekPreviewSec == null)
        if (!isPlaying || seekPreviewSec != null) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                val p = appState.player.livePlaybackPosition()
                livePos = p
                rhythm = appState.player.sampleAudioRhythm(p, true)
            }
        }
    }

    val activeIdx = remember(lines, livePos) { LyricsEngine.index(lines, livePos) }
    val activeLine: LyricLine? = lines.getOrNull(activeIdx)
    val nextLine: LyricLine? = when {
        activeIdx < 0 -> lines.firstOrNull()
        activeIdx + 1 < lines.size -> lines[activeIdx + 1]
        else -> null
    }

    val quietResult = remember(lines, durationSec, lyricsLoaded, settings.hotComments, comments, livePos) {
        StageMath.activeQuietComment(
            lines = lines,
            trackDuration = durationSec,
            lyricsLoaded = lyricsLoaded,
            hotCommentsEnabled = settings.hotComments,
            comments = comments,
            pos = livePos
        )
    }

    val resolvedAccent by animateColorAsState(
        targetValue = stageAccent ?: colors.accent,
        animationSpec = tween(500),
        label = "stageAccent"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = maxWidth.value.toDouble()
        val stageH = maxHeight.value.toDouble()
        val baseFontSize = min(38.0, max(25.0, min(stageW * 0.088, stageH * 0.072)))

        // 背景柔和律动光晕
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glowAlpha = (0.10f + (rhythm.bass * 0.14f + rhythm.beatPulse * 0.10f).toFloat()).coerceIn(0.08f, 0.34f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(resolvedAccent.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.minDimension * 0.65f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.42f),
                radius = size.minDimension * 0.65f
            )
        }

        // 中央主舞台演艺区
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = 86.dp)
                .alpha(if (quietResult != null) 0.06f else 1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                !lyricsLoaded -> {
                    Text(
                        text = I18n.t("Loading lyrics..."),
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                lines.isEmpty() -> {
                    Text(
                        text = I18n.t("No lyrics. Enjoy the music."),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                activeIdx < 0 -> {
                    val first = lines[0]
                    if (first.at > 0.35) {
                        StageRhythmInterludeDots(
                            pos = livePos,
                            from = 0.0,
                            to = first.at,
                            accent = resolvedAccent,
                            rhythm = rhythm
                        )
                    } else {
                        StageLineRenderer(
                            line = first,
                            pos = livePos,
                            style = settings.stageStyle,
                            fade = 1.0,
                            widthDp = (stageW - 48.0).coerceAtLeast(200.0),
                            heightDp = (stageH * 0.62).coerceAtLeast(200.0),
                            fontSize = baseFontSize,
                            accent = resolvedAccent,
                            sparks = settings.stageSparks,
                            rhythm = rhythm
                        )
                    }
                }

                activeIdx + 1 < lines.size &&
                    livePos > lines[activeIdx].end + 1.0 &&
                    lines[activeIdx + 1].at - lines[activeIdx].end > 4.0 -> {
                    StageRhythmInterludeDots(
                        pos = livePos,
                        from = lines[activeIdx].end,
                        to = lines[activeIdx + 1].at,
                        accent = resolvedAccent,
                        rhythm = rhythm
                    )
                }

                activeLine != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        // 旧句 0.4s 叠化退场
                        if (activeIdx > 0) {
                            val exitOpacity = StageMath.lineExitOpacity(activeLine.at, livePos)
                            if (exitOpacity > 0.01) {
                                StageLineRenderer(
                                    line = lines[activeIdx - 1],
                                    pos = livePos,
                                    style = settings.stageStyle,
                                    fade = exitOpacity,
                                    widthDp = (stageW - 48.0).coerceAtLeast(200.0),
                                    heightDp = (stageH * 0.62).coerceAtLeast(200.0),
                                    fontSize = baseFontSize,
                                    accent = resolvedAccent,
                                    sparks = false,
                                    rhythm = rhythm
                                )
                            }
                        }

                        StageLineRenderer(
                            line = activeLine,
                            pos = livePos,
                            style = settings.stageStyle,
                            fade = 1.0,
                            widthDp = (stageW - 48.0).coerceAtLeast(200.0),
                            heightDp = (stageH * 0.62).coerceAtLeast(200.0),
                            fontSize = baseFontSize,
                            accent = resolvedAccent,
                            sparks = settings.stageSparks,
                            rhythm = rhythm
                        )
                    }
                }
            }
        }

        // 长间奏热评浮层卡片
        if (quietResult != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .padding(bottom = 72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenComments)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "“${quietResult.comment.text}”",
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "— ${quietResult.comment.author}",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 底部固定居中双语译文 + 下一句预告（1:1 复刻 ios26-stage.jpg 下半区）
        if (lines.isNotEmpty() && quietResult == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val translation = activeLine?.translation?.trim().orEmpty()
                if (translation.isNotEmpty()) {
                    Text(
                        text = translation,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 15.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val previewText = nextLine?.text?.trim().orEmpty()
                if (previewText.isNotEmpty()) {
                    Text(
                        text = previewText,
                        color = Color.White.copy(alpha = 0.40f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StageLineRenderer(
    line: LyricLine,
    pos: Double,
    style: StageStyle,
    fade: Double,
    widthDp: Double,
    heightDp: Double,
    fontSize: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    val words = remember(line.id, line.text) { LyricsEngine.displayWords(line) }
    val prepared = remember(line.id, words) { line.copy(words = words) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            StageStyle.FLOW -> {
                val len = line.text.length
                val adaptedFontSize = when {
                    len > 22 -> (fontSize * 0.78).coerceAtLeast(20.0)
                    len > 12 -> (fontSize * 0.88).coerceAtLeast(22.0)
                    else -> fontSize
                }
                StageFlowLineView(
                    line = prepared,
                    pos = pos,
                    fade = fade.toFloat().coerceIn(0f, 1f),
                    widthDp = widthDp,
                    heightDp = heightDp,
                    fontSize = adaptedFontSize,
                    accent = accent,
                    sparks = sparks,
                    rhythm = rhythm
                )
            }

            StageStyle.PARTITA -> StagePartitaLineView(
                line = prepared,
                pos = pos,
                fade = fade.toFloat().coerceIn(0f, 1f),
                heightDp = heightDp,
                fontSize = (fontSize * 0.78).coerceIn(22.0, 30.0),
                accent = accent,
                rhythm = rhythm
            )

            StageStyle.TILT -> StageTiltLineView(
                line = prepared,
                pos = pos,
                fade = fade.toFloat().coerceIn(0f, 1f),
                widthDp = widthDp,
                baseFontSize = (fontSize * 0.84).coerceIn(23.0, 32.0),
                accent = accent,
                rhythm = rhythm
            )
        }
    }
}

/**
 * 流光（Flow）风格（1:1 复刻 ios26-stage.jpg）：
 * 零离屏裁剪 + 无边界径向柔光 + 弹簧飞入 + 璀璨放射火花（彻底杜绝 API 29 单字方框伪影）。
 */
@Composable
private fun StageFlowLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    widthDp: Double,
    heightDp: Double,
    fontSize: Double,
    accent: Color,
    sparks: Boolean,
    rhythm: AudioRhythmState
) {
    val spreadScale = 0.62
    val sparkColor = remember(accent) { vividSparkColor(accent) }
    val shapes = remember(line.id, fontSize) {
        StageMath.stageShapes(line, fontSize, spreadScale)
    }
    val placement = remember(line.id, widthDp) {
        StageMath.flowPlacement(line, widthDp)
    }
    val rows = remember(line.id, shapes, fontSize, widthDp) {
        StageMath.flowRows(line, shapes, fontSize, availableWidth = widthDp * 0.92, marginScale = 0.95)
    }

    val horizontalAlign = when (placement.alignment) {
        0 -> Alignment.Start
        2 -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val verticalShiftPx = (heightDp * placement.verticalShiftRatio * 0.42).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = verticalShiftPx),
        horizontalAlignment = horizontalAlign,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowIndices ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowIndices.forEach { wordIdx ->
                    val word = line.words.getOrNull(wordIdx) ?: return@forEach
                    val shape = shapes.getOrNull(wordIdx) ?: return@forEach
                    val state = StageMath.stageWordState(
                        word = word,
                        shape = shape,
                        pos = pos,
                        rhythm = rhythm,
                        spreadScale = spreadScale
                    )
                    val trailingDp = if (shape.last) 0.dp else shape.margin.coerceIn(fontSize * 0.08, fontSize * 0.55).dp
                    val wordAlpha = (state.opacity * fade).toFloat().coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier.padding(end = trailingDp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (wordAlpha <= 0.004f) {
                            Text(
                                text = word.text,
                                style = TextStyle(
                                    fontFamily = MobileDesign.AppFontFamily,
                                    fontSize = fontSize.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Transparent,
                                    platformStyle = MobileDesign.CleanPlatformTextStyle
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            val textAlpha = (wordAlpha * state.brightness.toFloat().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                            val glowAlpha = (state.glow * wordAlpha * (0.42 + 0.16 * rhythm.bass)).toFloat().coerceIn(0f, 0.65f)
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationX = (state.x * 0.55).dp.toPx()
                                        translationY = state.y.dp.toPx()
                                        scaleX = state.scale.toFloat()
                                        scaleY = state.scale.toFloat()
                                        rotationZ = state.rotate.toFloat()
                                        // 绝不设 alpha < 1f，避免 API 29 分配单字离屏 FBO 裁剪矩形
                                        alpha = 1f
                                        clip = false
                                    }
                                    .drawBehind {
                                        if (glowAlpha > 0.015f) {
                                            val glowRadius = size.maxDimension * (0.95f + 0.25f * rhythm.bass.toFloat())
                                            val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    0.0f to sparkColor.copy(alpha = glowAlpha),
                                                    0.45f to sparkColor.copy(alpha = glowAlpha * 0.42f),
                                                    1.0f to Color.Transparent,
                                                    center = center,
                                                    radius = glowRadius
                                                ),
                                                radius = glowRadius,
                                                center = center
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = word.text,
                                    style = TextStyle(
                                        fontFamily = MobileDesign.AppFontFamily,
                                        fontSize = fontSize.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White.copy(alpha = textAlpha),
                                        platformStyle = MobileDesign.CleanPlatformTextStyle
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )

                                // 外扩不裁剪的双层璀璨放射光束火花（alpha 已直接乘入线条色）
                                if (sparks && state.sparkSince >= 0.0 && state.sparkSince < StageMath.SPARK_TIME) {
                                    StageSparkOverlay(
                                        since = state.sparkSince,
                                        seed = (word.start * 1000.0).roundToInt().toDouble(),
                                        accent = sparkColor,
                                        opacityScale = fade,
                                        isLastWord = shape.last,
                                        rhythm = rhythm,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 将暗沉封面主色提亮提饱和至璀璨霓虹火花色（避免棕灰封面下出现「小灰棍」）。
 */
private fun vividSparkColor(base: Color): Color {
    val (h, rawS, _) = BackdropFogMath.rgbToHSV(base.red.toDouble(), base.green.toDouble(), base.blue.toDouble())
    if (rawS < 0.14) return Color(0xFF8CD0FF)
    val rgb = BackdropFogMath.hsvToRGB(h, rawS.coerceIn(0.55, 0.85), 0.96)
    return Color(rgb.safeR.toFloat(), rgb.safeG.toFloat(), rgb.safeB.toFloat())
}

@Composable
private fun StageSparkOverlay(
    since: Double,
    seed: Double,
    accent: Color,
    opacityScale: Float = 1f,
    isLastWord: Boolean,
    rhythm: AudioRhythmState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val innerW = size.width.coerceAtLeast(16f).toDouble()
        val innerH = size.height.coerceAtLeast(16f).toDouble()
        val streaks = StageMath.sparkStreaks(
            width = innerW,
            height = innerH,
            since = since,
            seed = seed,
            isLastWord = isLastWord,
            rhythm = rhythm
        )
        if (streaks.isEmpty()) return@Canvas

        streaks.forEach { s ->
            val p0 = Offset(s.startX.toFloat(), s.startY.toFloat())
            val p1 = Offset(s.endX.toFloat(), s.endY.toFloat())
            val a = (s.alpha.toFloat() * opacityScale).coerceIn(0f, 1f)
            if (a <= 0.01f) return@forEach
            val lw = s.lineWidth.toFloat().coerceAtLeast(1.1f) * density * 0.68f

            // 外圈高亮霓虹光晕
            drawLine(
                color = accent.copy(alpha = a * 0.62f),
                start = p0,
                end = p1,
                strokeWidth = lw * 3.0f,
                cap = StrokeCap.Round
            )
            // 核心白热渐变射线
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = a * 0.92f),
                        Color.White.copy(alpha = (a * (0.65f + 0.35f * s.whiteMix.toFloat())).coerceIn(0f, 1f))
                    ),
                    start = p0,
                    end = p1
                ),
                start = p0,
                end = p1,
                strokeWidth = lw * 1.1f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * 云阶（Partita / Steps）风格：奇偶左右错落阶梯 + 随人声点亮的 L 形导标角标 + 无方框柔光。
 */
@Composable
private fun StagePartitaLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    heightDp: Double,
    fontSize: Double,
    accent: Color,
    rhythm: AudioRhythmState
) {
    val rows = remember(line.id, heightDp) {
        StageMath.partitaRows(line, heightDp)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            val slice = line.words.subList(
                row.from.coerceIn(0, line.words.size),
                row.to.coerceIn(0, line.words.size)
            )
            val motion = StageMath.partitaRowMotion(slice, row, pos, rhythm)
            val rowText = slice.joinToString("") { it.text }.trim()
            val rowAlpha = (motion.opacity * fade).toFloat().coerceIn(0f, 1f)
            val isSinging = motion.guideState == PartitaGuideState.SINGING
            val guideColor = if (isSinging) accent.copy(alpha = (motion.guideAlpha.toFloat() * fade).coerceIn(0f, 1f))
            else Color.White.copy(alpha = 0.25f * rowAlpha)
            val textColor = if (motion.guideState == PartitaGuideState.PAST) {
                Color.White.copy(alpha = 0.55f * rowAlpha)
            } else {
                Color.White.copy(alpha = rowAlpha)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = motion.offsetX.dp.toPx() * 0.45f
                        translationY = motion.offsetY.dp.toPx()
                        scaleX = motion.scale.toFloat()
                        scaleY = motion.scale.toFloat()
                        alpha = 1f
                        clip = false
                    },
                horizontalArrangement = if (row.left) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (row.left) {
                    Canvas(modifier = Modifier.size(width = 10.dp, height = 22.dp)) {
                        drawLine(guideColor, Offset(1.5f, 0f), Offset(1.5f, size.height), strokeWidth = 3f, cap = StrokeCap.Round)
                        drawLine(guideColor, Offset(1.5f, size.height), Offset(size.width, size.height), strokeWidth = 2.5f, cap = StrokeCap.Round)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = rowText,
                    style = TextStyle(
                        fontFamily = MobileDesign.AppFontFamily,
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textColor,
                        platformStyle = MobileDesign.CleanPlatformTextStyle
                    ),
                    modifier = Modifier.drawBehind {
                        if (isSinging && rowAlpha > 0.02f) {
                            val center = Offset(size.width * 0.5f, size.height * 0.5f)
                            val radius = (size.width * 0.45f).coerceAtLeast(size.height * 1.1f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to accent.copy(alpha = 0.30f * rowAlpha),
                                    0.6f to accent.copy(alpha = 0.12f * rowAlpha),
                                    1.0f to Color.Transparent,
                                    center = center,
                                    radius = radius
                                ),
                                radius = radius,
                                center = center
                            )
                        }
                    },
                    textAlign = if (row.left) TextAlign.Start else TextAlign.End
                )
                if (!row.left) {
                    Spacer(Modifier.width(10.dp))
                    Canvas(modifier = Modifier.size(width = 10.dp, height = 22.dp)) {
                        drawLine(guideColor, Offset(size.width - 1.5f, 0f), Offset(size.width - 1.5f, size.height), strokeWidth = 3f, cap = StrokeCap.Round)
                        drawLine(guideColor, Offset(size.width - 1.5f, size.height), Offset(0f, size.height), strokeWidth = 2.5f, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/**
 * 倾诉（Tilt）风格：自适应拆段 + 中文 GPU 倾斜矩阵（skewX=-0.212f）+ 逐字波浪无方框柔光。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageTiltLineView(
    line: LyricLine,
    pos: Double,
    fade: Float,
    widthDp: Double,
    baseFontSize: Double,
    accent: Color,
    rhythm: AudioRhythmState
) {
    val layout = remember(line.id, widthDp, baseFontSize) {
        StageMath.fitTiltLayout(line, widthDp, baseFontSize)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        layout.parts.forEach { part ->
            val slice = line.words.subList(
                part.from.coerceIn(0, line.words.size),
                part.to.coerceIn(0, line.words.size)
            )
            if (slice.isEmpty()) return@forEach
            val partMotion = StageMath.tiltPartMotion(slice, part, pos, layout.fontSize, rhythm)
            val partSince = pos - (slice.first().start - StageMath.TILT_LEAD)
            val partAlpha = (partMotion.opacity * fade).toFloat().coerceIn(0f, 1f)
            var charOrder = 0

            FlowRow(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.graphicsLayer {
                    translationY = partMotion.riseOffsetY.dp.toPx() * 0.55f
                    scaleX = partMotion.scale.toFloat()
                    scaleY = partMotion.scale.toFloat()
                    alpha = 1f
                    clip = false
                }
            ) {
                slice.forEach { w: LyricWord ->
                    val dur = (w.end - w.start).coerceAtLeast(0.18)
                    val charCm = StageMath.tiltCharMotion(
                        partSince = partSince,
                        charDuration = dur,
                        charStart = w.start,
                        charOrderIndex = charOrder++,
                        part = part,
                        size = partMotion.fontSize,
                        pos = pos,
                        rhythm = rhythm
                    )
                    val charAlpha = (partAlpha * charCm.opacity.toFloat().coerceIn(0f, 1f)).coerceIn(0f, 1f)
                    val baseColor = if (partMotion.useAccentColor) accent else Color.White
                    val glowAlpha = (charCm.highlightStrength * charAlpha * 0.45f).toFloat().coerceIn(0f, 0.55f)
                    Text(
                        text = w.text,
                        style = TextStyle(
                            fontFamily = MobileDesign.AppFontFamily,
                            fontSize = partMotion.fontSize.sp,
                            fontWeight = if (partMotion.isLightWeight) FontWeight.Medium else FontWeight.ExtraBold,
                            fontStyle = if (partMotion.isItalic) FontStyle.Italic else FontStyle.Normal,
                            letterSpacing = (partMotion.tracking * 0.25).sp,
                            color = baseColor.copy(alpha = charAlpha),
                            platformStyle = MobileDesign.CleanPlatformTextStyle
                        ),
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = 1f
                                clip = false
                                scaleX = charCm.scale.toFloat()
                                scaleY = charCm.scale.toFloat()
                                translationY = charCm.waveOffsetY.dp.toPx() * 0.45f
                            }
                            .drawBehind {
                                if (glowAlpha > 0.02f) {
                                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                    val radius = size.maxDimension * 0.95f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            0.0f to baseColor.copy(alpha = glowAlpha),
                                            0.5f to baseColor.copy(alpha = glowAlpha * 0.35f),
                                            1.0f to Color.Transparent,
                                            center = center,
                                            radius = radius
                                        ),
                                        radius = radius,
                                        center = center
                                    )
                                }
                            }
                            .drawWithContent {
                                if (partMotion.isItalic) {
                                    drawIntoCanvas { canvas ->
                                        canvas.save()
                                        canvas.nativeCanvas.skew(-0.212f, 0f)
                                        drawContent()
                                        canvas.restore()
                                    }
                                } else {
                                    drawContent()
                                }
                            }
                    )
                }
            }
        }
    }
}

/**
 * 间奏呼吸充能三圆点（对齐 StageMath.interludeDotsState）。
 */
@Composable
private fun StageRhythmInterludeDots(
    pos: Double,
    from: Double,
    to: Double,
    accent: Color,
    rhythm: AudioRhythmState
) {
    val state = StageMath.interludeDotsState(pos, from, to, rhythm)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        state.dotLit.forEach { lit ->
            val scale = (0.85 + 0.35 * lit + 0.14 * state.preCuePulse).toFloat() * state.breathScale.toFloat().coerceIn(0.92f, 1.18f)
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(
                        if (lit > 0.6) Color.White.copy(alpha = 0.95f)
                        else accent.copy(alpha = (0.28 + 0.65 * lit).toFloat())
                    )
            )
        }
    }
}
