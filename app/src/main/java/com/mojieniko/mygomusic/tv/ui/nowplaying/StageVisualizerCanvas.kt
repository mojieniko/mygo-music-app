package com.mojieniko.mygomusic.tv.ui.nowplaying

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 60fps 全屏流光律动舞台（零软件模糊，兼容 Android 7.1.2 Mali-450 与 Android 9）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StageVisualizerCanvas(
    appState: AppState,
    track: Track,
    modifier: Modifier = Modifier
) {
    val settings by appState.settings.collectAsState()
    val lines by appState.player.lyrics.collectAsState()
    val lyricsLoaded by appState.player.lyricsLoaded.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val comments by appState.comments.collectAsState()
    val duration by appState.player.durationSec.collectAsState()

    val fallbackAccent = TVDesign.accentColor(settings.accentPreset)
    val dominantRgb = remember(track.album.imageUrl) { ArtworkLoader.cachedRGB(track.album.imageUrl) }
    val stageAccent = remember(dominantRgb, fallbackAccent) {
        TVDesign.brightenedStageAccent(dominantRgb, fallbackAccent)
    }

    var livePos by remember { mutableDoubleStateOf(appState.player.livePlaybackPosition()) }
    LaunchedEffect(isPlaying, track.compositeKey) {
        while (true) {
            withFrameNanos {
                livePos = appState.player.livePlaybackPosition()
            }
            if (!isPlaying) break
        }
    }

    val rhythm = appState.player.sampleAudioRhythm(livePos, isPlaying)
    val curIdx = remember(lines, livePos) { LyricsEngine.index(lines, livePos) }
    val trackDur = if (duration > 0) duration else track.durationSeconds
    val quietComment = remember(lines, trackDur, lyricsLoaded, settings.hotComments, comments, (livePos / 2).toInt()) {
        StageMath.activeQuietComment(lines, trackDur, lyricsLoaded, settings.hotComments, comments, livePos)
    }

    val enableSparks = settings.stageSparks && !settings.reducedEffects

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 极光音律氛围底光（半径严格收敛于短边半宽内，无矩形裁切硬边）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val vocalOp = (0.07f + 0.14f * rhythm.vocal.toFloat() + 0.08f * rhythm.beatPulse.toFloat()).coerceIn(0f, 0.45f)
            val bassOp = (0.05f + 0.12f * rhythm.bass.toFloat() + 0.08f * rhythm.beatPulse.toFloat()).coerceIn(0f, 0.4f)
            val r1 = min(w * 0.48f, h * 0.46f) * (0.94f + 0.08f * rhythm.vocal.toFloat())
            val r2 = min(w * 0.44f, h * 0.42f) * (0.96f + 0.14f * rhythm.bass.toFloat() + 0.09f * rhythm.beatPulse.toFloat())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(stageAccent.copy(alpha = vocalOp), stageAccent.copy(alpha = vocalOp * 0.35f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.45f),
                    radius = r1
                ),
                radius = r1,
                center = Offset(w * 0.5f, h * 0.45f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(stageAccent.copy(alpha = bassOp), Color.White.copy(alpha = 0.03f * rhythm.beatPulse.toFloat()), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.55f),
                    radius = r2
                ),
                radius = r2,
                center = Offset(w * 0.5f, h * 0.55f)
            )
        }

        // 2. 主歌词舞台层
        if (quietComment == null) {
            if (lines.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (!lyricsLoaded) I18n.t("Loading lyrics…") else I18n.t("No lyrics. Enjoy the music."),
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                val displayLine = if (curIdx >= 0) lines[curIdx] else if (lines[0].at <= 0.35) lines[0] else null
                if (displayLine == null) {
                    // 前奏三圆点呼吸
                    InterludeDots(stageAccent, livePos, rhythm.beatPulse)
                } else if (curIdx >= 0 && curIdx + 1 < lines.size &&
                    livePos > lines[curIdx].end + 1.0 && lines[curIdx + 1].at - lines[curIdx].end > 4.0
                ) {
                    InterludeDots(stageAccent, livePos, rhythm.beatPulse)
                } else {
                    val isTilt = settings.stageStyle == StageStyle.TILT
                    val shapes = remember(displayLine.id) { StageMath.stageShapes(displayLine, 42.0, 0.65) }
                    val words = remember(displayLine.id) { LyricsEngine.displayWords(displayLine) }
                    val placement = remember(displayLine.id) { StageMath.flowPlacement(displayLine, 800.0) }
                    val alignment = when (placement.alignment) {
                        0 -> Alignment.CenterStart
                        2 -> Alignment.CenterEnd
                        else -> Alignment.Center
                    }
                    val vShift = (placement.verticalShiftRatio * 56.0).roundToInt()

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 64.dp, vertical = 76.dp),
                        contentAlignment = alignment
                    ) {
                        FlowRow(
                            modifier = Modifier.offset { IntOffset(0, vShift) },
                            horizontalArrangement = Arrangement.spacedBy(
                                if (settings.stageStyle == StageStyle.PARTITA) 6.dp else 2.dp,
                                when (placement.alignment) {
                                    0 -> Alignment.Start
                                    2 -> Alignment.End
                                    else -> Alignment.CenterHorizontally
                                }
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            words.forEachIndexed { idx, word ->
                                val shape = shapes.getOrNull(idx) ?: return@forEachIndexed
                                val st = StageMath.stageWordState(word, shape, livePos, rhythm, 0.65)
                                val alpha = st.opacity.toFloat().coerceIn(0f, 1f)
                                val scale = st.scale.toFloat().coerceIn(0.5f, 1.45f)
                                val rot = if (isTilt) -6f else st.rotate.toFloat().coerceIn(-12f, 12f)
                                val wordGlow = st.glow.toFloat().coerceIn(0f, 1f)

                                Box(contentAlignment = Alignment.Center) {
                                    if (enableSparks && st.sparkSince in 0.0..StageMath.SPARK_TIME) {
                                        Canvas(modifier = Modifier.size(64.dp)) {
                                            val streaks = StageMath.sparkStreaks(
                                                size.width.toDouble(), size.height.toDouble(),
                                                st.sparkSince, (word.start * 1000.0), shape.last, rhythm
                                            )
                                            for (s in streaks) {
                                                drawLine(
                                                    color = stageAccent.copy(alpha = s.alpha.toFloat().coerceIn(0f, 1f)),
                                                    start = Offset(s.startX.toFloat(), s.startY.toFloat()),
                                                    end = Offset(s.endX.toFloat(), s.endY.toFloat()),
                                                    strokeWidth = s.lineWidth.toFloat(),
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                        }
                                    }
                                    if (wordGlow > 0.08f) {
                                        Text(
                                            word.text,
                                            color = stageAccent.copy(alpha = wordGlow * 0.48f),
                                            fontSize = if (words.size > 16) 28.sp else 38.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontStyle = if (isTilt) FontStyle.Italic else FontStyle.Normal,
                                            modifier = Modifier
                                                .scale(scale * 1.06f)
                                                .rotate(rot)
                                                .alpha(alpha)
                                        )
                                    }
                                    Text(
                                        word.text,
                                        color = Color.White.copy(alpha = st.brightness.toFloat().coerceIn(0.2f, 1f)),
                                        fontSize = if (words.size > 16) 28.sp else 38.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontStyle = if (isTilt) FontStyle.Italic else FontStyle.Normal,
                                        modifier = Modifier
                                            .scale(scale)
                                            .rotate(rot)
                                            .alpha(alpha)
                                    )
                                }
                            }
                        }
                    }

                    // 底部译文与下一句预告
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (displayLine.translation.isNotBlank()) {
                            Text(
                                displayLine.translation,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                        val nextIdx = (if (curIdx >= 0) curIdx else 0) + 1
                        if (nextIdx < lines.size) {
                            Text(
                                lines[nextIdx].text,
                                color = Color.White.copy(alpha = 0.46f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            // 3. 静音 / 间奏热门评论大屏卡片
            val c = quietComment.comment
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 80.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(TVDesign.GlassSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(I18n.t("Top Comment"), color = stageAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(c.text.trim(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 4)
                    Text("— ${c.author}", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun InterludeDots(accent: Color, pos: Double, beatPulse: Double) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val pulse = (0.5 + 0.5 * sin(pos * 2.8 - i * 0.9)).toFloat()
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .scale(0.92f + 0.22f * pulse + 0.14f * beatPulse.toFloat())
                        .clip(CircleShape)
                        .background(if (pulse > 0.65f) accent else Color.White.copy(alpha = 0.35f + 0.55f * pulse))
                )
            }
        }
    }
}
