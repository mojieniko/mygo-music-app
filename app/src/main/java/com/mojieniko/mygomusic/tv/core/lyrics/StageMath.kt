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
 * 1:1 移植自 `StageMath.swift` + `StageVisualizerEngine.swift`。
 */
object StageMath {
    const val SPARK_TIME = 0.6
    const val WORD_LOOKAHEAD = 0.08
    const val LINE_EXIT_DURATION = 0.40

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
        val gap = fontSize * 0.08
        for (i in shapes.indices) {
            val grow = widths[i] * (shapes[i].scale * 1.12 - 1.0) / 2.0
            val next = if (i + 1 < shapes.size) widths[i + 1] * (shapes[i + 1].scale * 1.12 - 1.0) / 2.0 else 0.0
            val toward = if (i + 1 < shapes.size) (shapes[i].x - shapes[i + 1].x) * clampedSpread else 0.0
            val effective = max(gap * 0.85, grow + next + toward + gap * 0.8)
            shapes[i].margin = if (i == shapes.lastIndex) 0.0 else min(gap * 7.5, effective)
        }
        if (shapes.isNotEmpty()) shapes.last().last = true
        return shapes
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
