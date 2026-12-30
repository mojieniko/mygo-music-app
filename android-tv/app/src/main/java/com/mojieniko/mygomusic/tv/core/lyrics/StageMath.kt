package com.mojieniko.mygomusic.tv.core.lyrics

import com.mojieniko.mygomusic.tv.core.model.Comment
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Track
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class BackdropRGBColor(
    val r: Double,
    val g: Double,
    val b: Double
) {
    val safeR: Double get() = r.coerceIn(0.0, 1.0)
    val safeG: Double get() = g.coerceIn(0.0, 1.0)
    val safeB: Double get() = b.coerceIn(0.0, 1.0)

    companion object {
        val defaultTint = BackdropRGBColor(120.0 / 255.0, 120.0 / 255.0, 130.0 / 255.0)
    }
}

data class AudioRhythmState(
    val bands: FloatArray,
    val bass: Double,
    val vocal: Double,
    val treble: Double,
    val energy: Double,
    val beatPulse: Double,
    val isRealAudio: Boolean
) {
    fun smoothed(previous: AudioRhythmState, dt: Double): AudioRhythmState {
        val clampedDt = dt.coerceIn(1.0 / 240.0, 0.12)
        fun follow(cur: Double, target: Double, attack: Double, decay: Double): Double {
            val rate = if (target >= cur) attack else decay
            val alpha = 1.0 - exp(-clampedDt * rate)
            return cur + (target - cur) * alpha
        }
        val nextBands = FloatArray(5) { i ->
            val cur = previous.bands.getOrNull(i)?.toDouble() ?: 0.12
            val tgt = bands.getOrNull(i)?.toDouble() ?: 0.12
            follow(cur, tgt, 30.0, 9.5).toFloat()
        }
        return AudioRhythmState(
            bands = nextBands,
            bass = follow(previous.bass, bass, 34.0, 8.8),
            vocal = follow(previous.vocal, vocal, 26.0, 10.5),
            treble = follow(previous.treble, treble, 32.0, 12.0),
            energy = follow(previous.energy, energy, 28.0, 9.5),
            beatPulse = follow(previous.beatPulse, beatPulse, 48.0, 11.5),
            isRealAudio = isRealAudio
        )
    }

    override fun equals(other: Any?): Boolean = other is AudioRhythmState &&
        bands.contentEquals(other.bands) && bass == other.bass && vocal == other.vocal &&
        treble == other.treble && energy == other.energy && beatPulse == other.beatPulse &&
        isRealAudio == other.isRealAudio

    override fun hashCode(): Int = bands.contentHashCode() * 31 + energy.hashCode()

    companion object {
        val idle = AudioRhythmState(
            bands = floatArrayOf(0.12f, 0.12f, 0.12f, 0.12f, 0.12f),
            bass = 0.12, vocal = 0.12, treble = 0.12, energy = 0.12, beatPulse = 0.0, isRealAudio = false
        )
    }
}

data class WordShape(
    val x: Double = 0.0,
    val y: Double = 0.0,
    val rotate: Double = 0.0,
    val scale: Double = 1.0,
    val drift: Double = 0.0,
    var margin: Double = 0.0,
    var last: Boolean = false
)

data class WordRenderState(
    val x: Double,
    val y: Double,
    val scale: Double,
    val rotate: Double,
    val opacity: Double,
    val brightness: Double,
    val glow: Double,
    val sparkSince: Double
)

data class StageFlowPlacement(
    val alignment: Int, // 0: start, 1: center, 2: end
    val verticalShiftRatio: Double
)

data class StageSparkStreak(
    val startX: Double,
    val startY: Double,
    val endX: Double,
    val endY: Double,
    val lineWidth: Double,
    val whiteMix: Double,
    val alpha: Double
)

data class StageQuietCommentResult(
    val comment: Comment,
    val slotIndex: Int,
    val quietIndex: Int
)

/**
 * 云阶（Partita / Steps）单行结构（对照 `StageMath.swift`）。
 */
data class PartitaRow(
    val from: Int,
    val to: Int,
    val x: Double,
    val y: Double,
    val scale: Double,
    val left: Boolean
)

enum class PartitaGuideState {
    UPCOMING,
    SINGING,
    PAST
}

data class StagePartitaRowMotion(
    val offsetX: Double,
    val offsetY: Double,
    val scale: Double,
    val opacity: Double,
    val guideProgress: Double,
    val guideState: PartitaGuideState,
    val guideAlpha: Double
)

/**
 * 倾诉（Tilt）分段结构（对照 `StageMath.swift`）。
 */
data class TiltPart(
    val from: Int,
    val to: Int,
    var lean: Boolean = false,
    var tail: Boolean = false
)

data class StageTiltLayout(
    val parts: List<TiltPart>,
    val fontSize: Double,
    val fittedLineRatio: Double
)

data class StageTiltPartMotion(
    val opacity: Double,
    val riseOffsetY: Double,
    val scale: Double,
    val fontSize: Double,
    val isLightWeight: Boolean,
    val isItalic: Boolean,
    val tracking: Double,
    val spaceWidth: Double,
    val useAccentColor: Boolean
)

data class StageTiltCharMotion(
    val opacity: Double,
    val scale: Double,
    val waveOffsetY: Double,
    val highlightStrength: Double
)

data class StageInterludeDotsState(
    val progress: Double,
    val dotLit: List<Double>,
    val breathScale: Double,
    val preCuePulse: Double
)

/**
 * 1:1 移植自 `StageMath.swift` + `StageVisualizerEngine.swift`。
 */
object StageMath {
    const val SPARK_TIME = 0.6
    const val WORD_LOOKAHEAD = 0.08
    const val LINE_EXIT_DURATION = 0.40
    const val TILT_LEAD = 0.25

    fun lineRandom(seed: Double, offset: Double): Double {
        val x = sin(seed + offset) * 10000.0
        return x - floor(x)
    }

    fun springStep(t: Double): Double {
        if (t <= 0.0) return 0.0
        val e = exp(-10.0 * t)
        return 1.0 - e * (cos(10.0 * t) + sin(10.0 * t))
    }

    fun clamp01(v: Double): Double = v.coerceIn(0.0, 1.0)
    fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t
    fun easeOutCubic(t: Double): Double {
        val inv = 1.0 - clamp01(t)
        return 1.0 - inv * inv * inv
    }

    fun lineExitOpacity(nextLineStart: Double, pos: Double): Double {
        val gone = (pos - nextLineStart) / LINE_EXIT_DURATION
        return if (gone < 0.0 || gone >= 1.0) 0.0 else max(0.0, 1.0 - easeOutCubic(gone))
    }

    fun wordsLength(words: List<LyricWord>): Int = words.sumOf { it.text.trim().length }

    fun wordWidth(text: String, fontSize: Double): Double {
        val isCJK = text.codePoints().anyMatch { v ->
            v in 0x2E80..0xA4CF || v in 0xAC00..0xD7AF || v in 0xF900..0xFAFF || v in 0x20000..0x3134F
        }
        return max(1, text.length) * fontSize * (if (isCJK) 1.0 else 0.56)
    }

    fun stageShapes(line: LyricLine, fontSize: Double, spreadScale: Double = 0.72): List<WordShape> {
        val seed = floor(line.at * 1000.0)
        val widths = line.words.map { wordWidth(it.text, fontSize) }
        val shapes = line.words.mapIndexed { i, _ ->
            val ws = seed + i
            WordShape(
                x = (lineRandom(ws, 1.0) - 0.5) * 36.0,
                y = (lineRandom(ws, 2.0) - 0.5) * 36.0,
                rotate = (lineRandom(ws, 3.0) - 0.5) * 10.0,
                scale = 1.06 + lineRandom(ws, 4.0) * 0.14,
                drift = (lineRandom(ws, 5.0) - 0.5) * 10.0
            )
        }
        val clampedSpread = max(0.25, spreadScale)
        spaceWords(shapes, widths, fontSize * 0.08, clampedSpread)
        if (shapes.isNotEmpty()) shapes.last().last = true
        return shapes
    }

    /**
     * 词间距补偿（防止放大或彼此相向随机偏移时重叠压字）。
     */
    fun spaceWords(shapes: List<WordShape>, widths: List<Double>, gap: Double, spreadScale: Double = 1.0) {
        val clampedSpread = max(0.25, spreadScale)
        for (i in shapes.indices) {
            val grow = widths.getOrElse(i) { 0.0 } * (shapes[i].scale * 1.12 - 1.0) / 2.0
            val next = if (i + 1 < shapes.size) widths.getOrElse(i + 1) { 0.0 } * (shapes[i + 1].scale * 1.12 - 1.0) / 2.0 else 0.0
            val toward = if (i + 1 < shapes.size) (shapes[i].x - shapes[i + 1].x) * clampedSpread else 0.0
            val effective = max(gap * 0.85, grow + next + toward + gap * 0.8)
            shapes[i].margin = if (i == shapes.lastIndex) 0.0 else min(gap * 7.5, effective)
        }
    }

    private fun isPunctuationOrSpace(ch: Char): Boolean {
        if (ch.isWhitespace()) return true
        val type = Character.getType(ch)
        return type == Character.CONNECTOR_PUNCTUATION.toInt() ||
            type == Character.DASH_PUNCTUATION.toInt() ||
            type == Character.START_PUNCTUATION.toInt() ||
            type == Character.END_PUNCTUATION.toInt() ||
            type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.FINAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.OTHER_PUNCTUATION.toInt()
    }

    /**
     * 将歌词行按语义与标点切分为短语单元（对应 `StageMath.swift` `stageUnits`）。
     */
    fun stageUnits(words: List<LyricWord>): List<Pair<Int, Int>> {
        val units = mutableListOf<Pair<Int, Int>>()
        fun addPhrase(from: Int, to: Int) {
            val n = if (to - from <= 6) 1 else (to - from + 3) / 4
            for (k in 0 until n) {
                val start = from + (to - from) * k / n
                val end = from + (to - from) * (k + 1) / n
                units.add(start to end)
            }
        }

        var from = 0
        for ((i, w) in words.withIndex()) {
            val trimmed = w.text.trim { isPunctuationOrSpace(it) }
            if (i == from && units.isNotEmpty() && trimmed.isEmpty()) {
                val last = units.last()
                units[units.lastIndex] = last.first to (i + 1)
                from = i + 1
                continue
            }
            val lastCh = w.text.lastOrNull()
            val isBreak = lastCh != null && isPunctuationOrSpace(lastCh) && lastCh != '\'' && lastCh != '’' && lastCh != '-'
            if (i + 1 == words.size || isBreak) {
                addPhrase(from, i + 1)
                from = i + 1
            }
        }
        return units
    }

    /**
     * 云阶（Partita / Steps）分行算法（1:1 移植自 `StageMath.swift`）。
     */
    fun partitaRows(line: LyricLine, height: Double): List<PartitaRow> {
        val units = stageUnits(line.words)
        if (units.isEmpty()) return emptyList()

        val seed = floor(line.at * 1000.0) / 1000.0
        var k = 0.0
        fun random(): Double {
            k += 1.0
            return lineRandom(seed, k)
        }

        val count = min(units.size, max(1, (height * 0.65 / 100.0).toInt()))
        val rows = ArrayList<PartitaRow>(count)
        var left = units.size
        var unit = 0
        for (i in 0 until count) {
            var n = left
            if (i < count - 1) {
                val avg = left.toDouble() / (count - i).toDouble()
                val jitter = avg + (random() - 0.5) * avg
                n = min(ceil(avg * 1.5).toInt(), max(1, jitter.roundToInt()))
            }
            n = max(1, min(n, left - (count - i - 1)))
            val stagger = 20.0 + random() * 80.0
            val isLeft = (i % 2 == 0)
            rows.add(
                PartitaRow(
                    from = units[unit].first,
                    to = units[unit + n - 1].second,
                    x = if (isLeft) -stagger else stagger,
                    y = (i.toDouble() - (count - 1).toDouble() / 2.0) * 2.5,
                    scale = 0.8 + random() * 0.9,
                    left = isLeft
                )
            )
            unit += n
            left -= n
        }
        return rows
    }

    /**
     * 云阶（Partita / Steps）整排运动与直角导标状态。
     */
    fun partitaRowMotion(
        words: List<LyricWord>,
        row: PartitaRow,
        pos: Double,
        rhythm: AudioRhythmState = AudioRhythmState.idle
    ): StagePartitaRowMotion {
        val first = words.firstOrNull()
        val last = words.lastOrNull()
        if (first == null || last == null) {
            return StagePartitaRowMotion(
                offsetX = row.x,
                offsetY = row.y,
                scale = 1.0,
                opacity = 1.0,
                guideProgress = 0.0,
                guideState = PartitaGuideState.UPCOMING,
                guideAlpha = 0.14
            )
        }

        val since = pos - (first.start - WORD_LOOKAHEAD)
        val lastEnd = max(last.end, last.start + 0.15)
        val endAfter = pos - lastEnd
        val baseX = row.x * 0.62
        val side = if (row.left) -36.0 else 36.0

        var x = baseX + side
        var scale = 0.85
        var opacity = 0.0

        if (since > 0.0) {
            val e = springStep(since)
            x = lerp(baseX + side, baseX, e)
            scale = lerp(0.85, 1.0, e)
            opacity = clamp01(since / 0.10)
        }

        val guideProgress = if (since > 0.0) easeOutCubic(since / 0.40) else 0.0
        val guideState: PartitaGuideState
        val guideAlpha: Double
        if (endAfter > 0.0) {
            guideState = PartitaGuideState.PAST
            guideAlpha = 0.22
        } else if (since > 0.0) {
            guideState = PartitaGuideState.SINGING
            guideAlpha = min(1.0, 0.90 + 0.10 * rhythm.vocal + 0.10 * rhythm.beatPulse)
        } else {
            guideState = PartitaGuideState.UPCOMING
            guideAlpha = 0.0
        }

        val bassLift = if (guideState == PartitaGuideState.SINGING) -2.5 * rhythm.beatPulse else 0.0
        return StagePartitaRowMotion(
            offsetX = x,
            offsetY = row.y + bassLift,
            scale = scale,
            opacity = opacity,
            guideProgress = guideProgress,
            guideState = guideState,
            guideAlpha = guideAlpha
        )
    }

    /**
     * 倾诉（Tilt）自适应拆段与防折行字号缩放（1:1 移植自 `StageVisualizerEngine.swift`）。
     */
    fun fitTiltLayout(
        line: LyricLine,
        maxWidth: Double,
        baseFontSize: Double
    ): StageTiltLayout {
        val units = stageUnits(line.words)
        if (units.isEmpty()) {
            return StageTiltLayout(emptyList(), baseFontSize, 1.0)
        }

        val seed = (line.at * 1000.0).roundToInt().toDouble() / 1000.0
        val chars = wordsLength(line.words)
        val score = ln(chars.toDouble() + 4.0) / ln(24.0) * (lineRandom(seed, 1.0) * 0.6 + 0.7) * 0.75

        var n = 4
        val thresholds = doubleArrayOf(0.45, 1.05, 1.7)
        for (i in thresholds.indices) {
            if (score < thresholds[i]) {
                n = i + 1
                break
            }
        }

        fun estimatePartWidth(part: TiltPart, size: Double): Double {
            if (part.from >= part.to || part.to > line.words.size) return 0.0
            val joined = line.words.subList(part.from, part.to).joinToString("") { it.text }.trim()
            val spacing = if (part.lean) 0.15 else 0.08
            val tailMul = if (part.tail) 1.18 else 1.0
            val effectiveSize = size * tailMul
            return wordWidth(joined, effectiveSize) + joined.length * effectiveSize * spacing + effectiveSize * 0.4
        }

        fun buildParts(count: Int): List<TiltPart> {
            val parts = splitTiltParts(line.words, units, min(count, units.size)).toMutableList()
            val leanCandidates = mutableListOf<Int>()
            for (i in parts.indices) {
                if (lineRandom(seed, 100.0 + i) < 0.35) {
                    leanCandidates.add(i)
                }
            }
            if (leanCandidates.isNotEmpty()) {
                val pickIdx = (lineRandom(seed, 200.0) * leanCandidates.size).toInt().coerceIn(0, leanCandidates.lastIndex)
                parts[leanCandidates[pickIdx]].lean = true
            }
            if (parts.size > 1 && !parts.last().lean) {
                val lastPart = parts.last()
                val prevPart = parts[parts.lastIndex - 1]
                val lastLen = wordsLength(line.words.subList(lastPart.from, lastPart.to))
                val prevLen = wordsLength(line.words.subList(prevPart.from, prevPart.to))
                if (lastLen <= 2 && lastLen * 2 <= prevLen) {
                    parts[parts.lastIndex].tail = true
                }
            }
            return parts
        }

        val safeWidth = max(140.0, maxWidth)
        var chosenParts = buildParts(n)
        while (true) {
            val widest = chosenParts.maxOfOrNull { estimatePartWidth(it, baseFontSize) } ?: 0.0
            if (n >= 4 || n >= units.size || widest <= safeWidth) break
            n += 1
            chosenParts = buildParts(n)
        }

        val widest = chosenParts.maxOfOrNull { estimatePartWidth(it, baseFontSize) } ?: 0.0
        val ratio = if (widest > safeWidth && widest > 0.0) max(0.48, safeWidth / widest) else 1.0
        return StageTiltLayout(chosenParts, baseFontSize * ratio, ratio)
    }

    private fun splitTiltParts(words: List<LyricWord>, units: List<Pair<Int, Int>>, count: Int): List<TiltPart> {
        if (count <= 1 || units.isEmpty()) {
            return listOf(TiltPart(0, words.size))
        }
        val total = wordsLength(words).toDouble()
        val before = DoubleArray(units.size + 1)
        for (i in units.indices) {
            val u = units[i]
            before[i + 1] = before[i] + wordsLength(words.subList(u.first, u.second))
        }
        val parts = ArrayList<TiltPart>(count)
        var from = 0
        for (k in 1 until count) {
            var bestCut = -1
            var bestDist = 0.0
            val maxCut = units.size - (count - k)
            if (from + 1 <= maxCut) {
                for (cut in (from + 1)..maxCut) {
                    var dist = abs(before[cut] - total * k.toDouble() / count.toDouble())
                    val prevLast = words[units[cut - 1].second - 1].text.trim()
                    val lastCh = prevLast.lastOrNull()
                    if (lastCh != null && isPunctuationOrSpace(lastCh)) {
                        dist -= total * 0.15
                    }
                    if (bestCut < 0 || dist < bestDist) {
                        bestCut = cut
                        bestDist = dist
                    }
                }
            }
            val safeCut = max(from + 1, bestCut).coerceAtMost(units.size)
            parts.add(TiltPart(units[from].first, units[safeCut - 1].second))
            from = safeCut
        }
        parts.add(TiltPart(units[from].first, units.last().second))
        return parts
    }

    /**
     * 倾诉（Tilt）单段整体运动与排版样式参数。
     */
    fun tiltPartMotion(
        words: List<LyricWord>,
        part: TiltPart,
        pos: Double,
        size: Double,
        rhythm: AudioRhythmState = AudioRhythmState.idle
    ): StageTiltPartMotion {
        val first = words.firstOrNull() ?: return StageTiltPartMotion(
            opacity = 1.0,
            riseOffsetY = 0.0,
            scale = 1.0,
            fontSize = size,
            isLightWeight = part.lean,
            isItalic = part.lean,
            tracking = size * (if (part.lean) 0.15 else 0.08),
            spaceWidth = size * (if (part.lean) 0.35 else 0.25),
            useAccentColor = part.lean
        )

        val since = pos - (first.start - TILT_LEAD)
        fun easeQuadOut(v: Double): Double {
            val c = clamp01(v)
            return 1.0 - (1.0 - c) * (1.0 - c)
        }

        val duration = if (part.lean) 0.60 else 0.55
        val progress = if (since < 0.0) 0.0 else easeQuadOut(since / duration)
        val rise = (if (part.lean) 24.0 else 20.0) * (1.0 - progress)
        val baseScale = if (part.lean) 0.92 + 0.08 * progress else 1.0
        val beatScale = if (part.tail && since > 0.0) 1.0 + 0.02 * rhythm.beatPulse else 1.0
        val effectiveFont = if (!part.lean && part.tail) size * 1.18 else size

        return StageTiltPartMotion(
            opacity = progress,
            riseOffsetY = rise,
            scale = baseScale * beatScale,
            fontSize = effectiveFont,
            isLightWeight = part.lean,
            isItalic = part.lean,
            tracking = effectiveFont * (if (part.lean) 0.15 else 0.08),
            spaceWidth = effectiveFont * (if (part.lean) 0.35 else 0.25),
            useAccentColor = part.lean
        )
    }

    /**
     * 倾诉（Tilt）单字符逐字波浪形变计算。
     */
    fun tiltCharMotion(
        partSince: Double,
        charDuration: Double,
        charStart: Double,
        charOrderIndex: Int,
        part: TiltPart,
        size: Double,
        pos: Double,
        rhythm: AudioRhythmState = AudioRhythmState.idle
    ): StageTiltCharMotion {
        fun easeQuadOut(v: Double): Double {
            val c = clamp01(v)
            return 1.0 - (1.0 - c) * (1.0 - c)
        }

        val stagger = if (part.lean) 0.05 else 0.04
        val shown = if (partSince < 0.0) 0.0 else easeQuadOut((partSince - charOrderIndex * stagger) / 0.50)

        val d = charDuration.coerceIn(0.20, 0.90)
        val t = pos - charStart
        val swell = when {
            t < 0.0 -> 0.0
            t <= d -> sin((t / d) * PI)
            else -> 0.25 * clamp01((t - d) / (d * 1.2))
        }

        val basePulse = if (part.lean) 0.18 else 0.15
        val audioMod = 1.0 + 0.20 * rhythm.vocal + 0.16 * rhythm.beatPulse
        val scale = 1.0 + swell * basePulse * audioMod

        val waveOffsetY = if (part.lean) {
            val amp = (size / 6.0) * (2.0 - shown)
            val audioRipple = size * 0.015 * rhythm.vocal * sin(pos * 5.0 + charOrderIndex * 0.8)
            (if (charOrderIndex % 2 == 0) -amp else amp) + audioRipple
        } else {
            0.0
        }

        val highlight = if (t in 0.0..d) sin((t / d) * PI) else 0.0
        return StageTiltCharMotion(shown, scale, waveOffsetY, highlight)
    }

    /**
     * 间奏三圆点呼吸充能状态（结合实时节奏脉冲与起唱预提醒）。
     */
    fun interludeDotsState(
        pos: Double,
        from: Double,
        to: Double,
        rhythm: AudioRhythmState = AudioRhythmState.idle
    ): StageInterludeDotsState {
        val span = max(0.1, to - from)
        val progress = clamp01((pos - from) / span)
        val lit = (0 until 3).map { i -> clamp01(progress * 3.0 - i.toDouble()) }
        val wave = 0.06 * sin(pos * 2.4)
        val breathScale = 1.0 + wave + 0.14 * rhythm.bass + 0.10 * rhythm.beatPulse
        val remaining = max(0.0, to - pos)
        val preCue = if (remaining <= 1.2) clamp01(1.0 - remaining / 1.2) else 0.0
        return StageInterludeDotsState(progress, lit, breathScale, preCue)
    }

    fun flowRows(
        line: LyricLine,
        shapes: List<WordShape>,
        fontSize: Double,
        availableWidth: Double,
        marginScale: Double = 0.95
    ): List<List<Int>> {
        if (line.words.isEmpty()) return emptyList()
        val limit = max(availableWidth, fontSize)
        val rows = mutableListOf<MutableList<Int>>()
        var row = mutableListOf<Int>()
        var rowWidth = 0.0
        for (i in line.words.indices) {
            val shape = shapes.getOrNull(i) ?: WordShape()
            val bw = wordWidth(line.words[i].text, fontSize)
            if (row.isNotEmpty() && rowWidth + bw > limit) {
                rows.add(row)
                row = mutableListOf()
                rowWidth = 0.0
            }
            row.add(i)
            rowWidth += bw + shape.margin * marginScale
        }
        if (row.isNotEmpty()) rows.add(row)
        if (rows.size == 2 && rows[0].size >= 4 && rows[1].size <= 2) {
            val targetSecond = max(2, min(rows[0].size / 2, (rows[0].size + rows[1].size) / 2))
            val moveCount = max(0, targetSecond - rows[1].size)
            if (moveCount > 0 && rows[0].size - moveCount >= 2) {
                val moved = rows[0].takeLast(moveCount)
                repeat(moveCount) { rows[0].removeAt(rows[0].lastIndex) }
                rows[1].addAll(0, moved)
            }
        }
        return rows
    }

    fun flowPlacement(line: LyricLine, containerWidth: Double): StageFlowPlacement {
        val ms = max(0L, (line.at * 1000.0).toLong()).toULong()
        val charCount = max(1, wordsLength(line.words)).toULong()
        var h1 = ms * 0x9E3779B97F4A7C15uL
        h1 = h1 xor (charCount * 0xBF58476D1CE4E5B9uL)
        h1 = (h1 xor (h1 shr 30)) * 0xBF58476D1CE4E5B9uL
        h1 = h1 xor (h1 shr 27)
        val firstCp = (line.text.firstOrNull()?.code ?: 0).toULong()
        var h2 = (h1 * 0x94D049BB133111EBuL) xor firstCp
        h2 = h2 xor (h2 shr 31)
        val align = if (containerWidth < 340.0 && charCount > 28uL) 1 else (h1 % 3uL).toInt()
        val vOpts = doubleArrayOf(-0.26, -0.02, 0.22)
        return StageFlowPlacement(align, vOpts[(h2 % 3uL).toInt()])
    }

    fun stageWordState(
        word: LyricWord,
        shape: WordShape,
        pos: Double,
        rhythm: AudioRhythmState = AudioRhythmState.idle,
        spreadScale: Double = 0.72
    ): WordRenderState {
        val start = word.start - WORD_LOOKAHEAD
        val end = max(word.end, word.start + 0.15)
        val since = pos - start
        val after = pos - end
        val singing = max(0.08, end - word.start)
        val spread = max(0.35, spreadScale)

        val waitX = shape.x * spread + sin(shape.y) * 56.0 * spread
        val waitY = shape.y * spread + cos(shape.x) * 32.0 * spread
        var x = waitX
        var y = waitY
        var scale = 0.50
        var rotate = shape.rotate + 20.0
        var opacity = 0.0
        var brightness = 0.50
        var glow = 0.0
        val peakScale = shape.scale * (1.26 + 0.08 * rhythm.vocal + 0.06 * rhythm.beatPulse)

        if (since > 0.0) {
            val e = springStep(since)
            x = lerp(waitX, shape.x * spread, e)
            y = lerp(waitY, shape.y * spread, e)
            scale = lerp(0.50, peakScale, e)
            rotate = lerp(shape.rotate + 20.0, shape.rotate, e)
            opacity = clamp01(since / 0.10)
            brightness = lerp(0.55, 1.0, clamp01(since / singing))
            glow = clamp01(since / max(0.08, 0.30 * singing)) * (0.76 + 0.32 * rhythm.vocal + 0.22 * rhythm.bass)
        }
        if (after > 0.0) {
            val q = easeOutCubic(after / 0.5)
            scale = lerp(peakScale, shape.scale, q)
            opacity = lerp(1.0, 0.82, q)
            rotate = shape.rotate + shape.drift * clamp01(after / 5.0)
            brightness = lerp(1.0, 0.52, easeOutCubic(after / 0.8))
            glow = max(0.0, (1.0 - clamp01(after / 0.9)) * (0.74 + 0.26 * rhythm.bass))
        }
        return WordRenderState(x, y, scale, rotate, opacity, brightness, glow, pos - word.start)
    }

    fun lyricRhythm(pos: Double, lines: List<LyricLine>, isPlaying: Boolean): AudioRhythmState {
        if (!isPlaying) return AudioRhythmState.idle
        val curIdx = LyricsEngine.index(lines, pos)
        var beatPeriod = 0.50
        var onsetImpulse = 0.0
        var phraseEnergy = 0.22
        var vocalActive = false
        if (curIdx in lines.indices) {
            val line = lines[curIdx]
            if (line.words.size >= 3) {
                val avg = max(0.14, (line.words.last().start - line.words.first().start) / (line.words.size - 1))
                beatPeriod = (avg * 2.0).coerceIn(0.42, 0.68)
            }
            if (pos <= line.end + 0.15) {
                vocalActive = true
                for (w in line.words) {
                    val wEnd = max(w.end, w.start + 0.15)
                    val since = pos - w.start
                    if (since >= -0.02 && pos <= wEnd + 0.25) {
                        if (since >= -0.02) onsetImpulse = max(onsetImpulse, exp(-max(0.0, since) * 9.5))
                        val dur = max(0.12, wEnd - w.start)
                        val sustain = 1.0 - clamp01(max(0.0, since) / dur) * 0.35
                        phraseEnergy = max(phraseEnergy, 0.44 + 0.38 * sustain)
                    }
                }
            } else {
                phraseEnergy = 0.18
            }
        }
        val rawPhase = (pos / beatPeriod) % 1.0
        val phase = if (rawPhase < 0.0) rawPhase + 1.0 else rawPhase
        val kick = exp(-phase * 6.8)
        val half = if (phase >= 0.5) phase - 0.5 else phase + 0.5
        val snare = exp(-half * 9.2) * (if (vocalActive) 0.65 else 0.35)
        val bass = min(1.0, (if (vocalActive) 0.24 else 0.15) + 0.48 * kick + 0.18 * onsetImpulse)
        val sub = min(1.0, (if (vocalActive) 0.22 else 0.14) + 0.54 * kick)
        val vocal = min(1.0, phraseEnergy + 0.32 * onsetImpulse)
        val hiMid = min(1.0, (if (vocalActive) 0.26 else 0.14) + 0.38 * snare + 0.22 * onsetImpulse)
        val treble = min(1.0, (if (vocalActive) 0.20 else 0.12) + 0.35 * snare + 0.12 * sin(pos * 4.2))
        val energy = min(1.0, bass * 0.42 + vocal * 0.40 + treble * 0.18)
        val pulse = min(1.0, max(kick * (if (vocalActive) 0.82 else 0.45), onsetImpulse * 0.88))
        return AudioRhythmState(
            bands = floatArrayOf(sub.toFloat(), bass.toFloat(), vocal.toFloat(), hiMid.toFloat(), treble.toFloat()),
            bass = bass, vocal = vocal, treble = treble, energy = energy, beatPulse = pulse, isRealAudio = false
        )
    }

    fun sparkStreaks(
        width: Double,
        height: Double,
        since: Double,
        seed: Double,
        isLastWord: Boolean,
        rhythm: AudioRhythmState = AudioRhythmState.idle
    ): List<StageSparkStreak> {
        if (since < 0.0 || since >= SPARK_TIME || width <= 1.0 || height <= 1.0) return emptyList()
        val t = since / SPARK_TIME
        val count = if (isLastWord) 14 else 8
        val reach = max(width, height) * (if (isLastWord) 1.15 else 0.75) * (1.0 + 0.28 * rhythm.beatPulse + 0.16 * rhythm.bass)
        val inv = 1.0 - t
        val out = 1.0 - inv * inv * inv
        val fade = inv * inv
        val cx = width * 0.5
        val cy = height * 0.5
        val lw = 1.0 + 1.8 * inv * (1.0 + 0.25 * rhythm.beatPulse)
        val whiteMix = 0.65 * inv
        return (0 until count).map { i ->
            val jitter = lineRandom(seed, i.toDouble())
            val angle = 2.0 * PI * (i + jitter * 0.7) / count
            val dx = cos(angle)
            val dy = sin(angle)
            val edge = width * 0.36 * abs(dx) + height * 0.36 * abs(dy)
            val speed = 0.55 + 0.45 * lineRandom(seed, i + 50.0)
            val head = edge + reach * speed * out
            val tail = max(edge, head - reach * 0.34 * inv)
            StageSparkStreak(cx + dx * tail, cy + dy * tail, cx + dx * head, cy + dy * head, lw, whiteMix, min(1.0, (0.9 + 0.1 * rhythm.beatPulse) * fade))
        }
    }

    fun activeQuietComment(
        lines: List<LyricLine>,
        trackDuration: Double,
        lyricsLoaded: Boolean,
        hotCommentsEnabled: Boolean,
        comments: List<Comment>,
        pos: Double
    ): StageQuietCommentResult? {
        if (!hotCommentsEnabled) return null
        val hot = comments.filter { it.text.trim().length in 1..140 }
        if (hot.isEmpty()) return null
        var quiets = LyricsEngine.quiets(lines, trackDuration, 8.0)
        if (lines.isEmpty() && lyricsLoaded && trackDuration >= 8.0) {
            quiets = listOf(LyricQuiet(0.0, trackDuration))
        }
        var shown = 0
        for ((qIdx, q) in quiets.withIndex()) {
            val from = q.from + 1.2
            val to = q.to - 1.0
            if (to <= from) continue
            if (pos < from) return null
            val slots = max(1, ((to - from + 5.0) / 10.0).toInt())
            val each = (to - from) / slots
            if (pos < to) {
                val slot = min(((pos - from) / each).toInt(), slots - 1)
                return StageQuietCommentResult(hot[(shown + slot) % hot.size], shown + slot, qIdx)
            }
            shown += slots
        }
        return null
    }
}

object BackdropFogMath {
    fun rgbToHSV(r: Double, g: Double, b: Double): Triple<Double, Double, Double> {
        val cr = r.coerceIn(0.0, 1.0)
        val cg = g.coerceIn(0.0, 1.0)
        val cb = b.coerceIn(0.0, 1.0)
        val mx = max(cr, max(cg, cb))
        val mn = min(cr, min(cg, cb))
        if (mx == 0.0) return Triple(0.0, 0.0, 0.0)
        val d = mx - mn
        val s = d / mx
        var h = when {
            d == 0.0 -> 0.0
            mx == cr -> ((cg - cb) / d) % 6.0 * 60.0
            mx == cg -> ((cb - cr) / d + 2.0) * 60.0
            else -> ((cr - cg) / d + 4.0) * 60.0
        }
        if (h < 0.0) h += 360.0
        return Triple(h, s, mx)
    }

    fun hsvToRGB(h: Double, s: Double, v: Double): BackdropRGBColor {
        val cs = s.coerceIn(0.0, 1.0)
        val cv = v.coerceIn(0.0, 1.0)
        var hue = h % 360.0
        if (hue < 0.0) hue += 360.0
        val c = cv * cs
        val x = c * (1.0 - abs((hue / 60.0) % 2.0 - 1.0))
        val (r, g, b) = when {
            hue < 60 -> Triple(c, x, 0.0)
            hue < 120 -> Triple(x, c, 0.0)
            hue < 180 -> Triple(0.0, c, x)
            hue < 240 -> Triple(0.0, x, c)
            hue < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val m = cv - c
        return BackdropRGBColor(r + m, g + m, b + m)
    }

    fun backdropColors(tint: BackdropRGBColor): Pair<BackdropRGBColor, BackdropRGBColor> {
        val (h, rawS, _) = rgbToHSV(tint.r, tint.g, tint.b)
        val s = if (rawS > 0.12) (rawS * 1.3).coerceIn(0.45, 0.66) else rawS
        return hsvToRGB(h, s, 0.35) to hsvToRGB(h, min(s * 1.05, 0.70), 0.24)
    }

    fun dailyCardColors(tint: BackdropRGBColor?): Triple<BackdropRGBColor, BackdropRGBColor, BackdropRGBColor> {
        var h = 356.0
        var s = 0.74
        if (tint != null) {
            val (th, ts, _) = rgbToHSV(tint.r, tint.g, tint.b)
            if (ts > 0.15) {
                h = th
                s = (ts * 1.2).coerceIn(0.50, 0.78)
            }
        }
        return Triple(
            hsvToRGB(h, s, 0.24),
            hsvToRGB((h + 16.0) % 360.0, s * 0.90, 0.50),
            hsvToRGB((h + 32.0) % 360.0, s * 0.55, 1.0)
        )
    }
}

object DailyFeatureCardMath {
    fun artistSummary(tracks: List<Track>): String {
        val names = LinkedHashSet<String>()
        for (t in tracks) {
            val first = t.artists?.firstOrNull()?.name?.trim().orEmpty()
            if (first.isNotEmpty()) names.add(first)
            if (names.size >= 3) break
        }
        if (names.isEmpty()) return I18n.songs(tracks.size)
        return if (tracks.size > names.size) {
            I18n.tf("%s and more · %s", names.joinToString(", "), I18n.songs(tracks.size))
        } else {
            "${names.joinToString(", ")} · ${I18n.songs(tracks.size)}"
        }
    }

    fun featuredCoverURLs(tracks: List<Track>, limit: Int = 3): List<String?> {
        if (tracks.isEmpty() || limit <= 0) return emptyList()
        val target = min(limit, tracks.size)
        val result = mutableListOf<String?>()
        val seen = HashSet<String>()
        val used = HashSet<Int>()
        for ((i, t) in tracks.withIndex()) {
            if (result.size >= target) break
            val url = t.album.imageUrl?.trim().orEmpty()
            if (url.isNotEmpty() && seen.add(url)) {
                result.add(url)
                used.add(i)
            }
        }
        if (result.size < target) {
            for ((i, t) in tracks.withIndex()) {
                if (i in used) continue
                if (result.size >= target) break
                result.add(t.album.imageUrl?.trim()?.ifEmpty { null })
            }
        }
        return result
    }

    fun isQueueActive(queue: List<Track>, current: Track?, sectionTracks: List<Track>): Boolean {
        if (current == null || sectionTracks.isEmpty() || queue.size != sectionTracks.size) return false
        return queue.first().compositeKey == sectionTracks.first().compositeKey &&
            queue.last().compositeKey == sectionTracks.last().compositeKey
    }
}
