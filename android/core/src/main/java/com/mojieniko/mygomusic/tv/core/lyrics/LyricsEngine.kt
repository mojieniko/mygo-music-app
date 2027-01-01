package com.mojieniko.mygomusic.tv.core.lyrics

import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class LyricWord(
    val text: String,
    val start: Double,
    val end: Double
)

data class LyricLine(
    val at: Double,
    val end: Double = 0.0,
    val text: String,
    val translation: String = "",
    val words: List<LyricWord> = emptyList()
) {
    val id: String get() = "${(at * 1000).toLong()}-$text"
}

data class LyricQuiet(
    val from: Double,
    val to: Double
)

enum class LyricHighlightTier {
    CURRENT, NEAR1, NEAR2, FAR
}

data class LyricWordMotion(
    val wipeProgress: Double,
    val liftY: Double,
    val scale: Double,
    val glowIntensity: Double,
    val isActive: Boolean
)

data class LyricLinePresentation(
    val tier: LyricHighlightTier,
    val scale: Double,
    val primaryOpacity: Double,
    val translationOpacity: Double,
    val blurRadius: Double = 0.0
)

data class LyricInterludeWindow(
    val insertAfterLineIndex: Int,
    val from: Double,
    val to: Double,
    val progress: Double
)

/**
 * 1:1 移植自 Apple 端 `LyricsEngine.swift`。
 */
object LyricsEngine {
    private val LRC_TIME_REGEX = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?\]""")
    private val LRC_OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\]""", RegexOption.IGNORE_CASE)

    val creditNames: List<String> = listOf(
        "作词", "作曲", "编曲", "制作", "监制", "混音", "录音", "母带", "和声",
        "吉他", "贝斯", "鼓", "键盘", "弦乐", "出品", "发行", "OP", "SP", "词", "曲",
        "Lyrics", "Music", "Composer", "Arranger", "Producer"
    )

    fun parseLRC(lrc: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        val rawLines = lrc.split("\n")

        var offsetSec = 0.0
        for (raw in rawLines) {
            val m = LRC_OFFSET_REGEX.find(raw)
            if (m != null) {
                val ms = m.groupValues[1].toDoubleOrNull()
                if (ms != null) offsetSec = ms / 1000.0
                break
            }
        }

        for (raw in rawLines) {
            val matches = LRC_TIME_REGEX.findAll(raw).toList()
            if (matches.isEmpty()) continue
            fun timestamp(match: MatchResult): Double {
                val minutes = match.groupValues[1].toDoubleOrNull() ?: 0.0
                val seconds = match.groupValues[2].toDoubleOrNull() ?: 0.0
                val fracStr = match.groupValues.getOrNull(3).orEmpty()
                val frac = if (fracStr.isNotEmpty()) {
                    (fracStr.toDoubleOrNull() ?: 0.0) / 10.0.pow(fracStr.length.toDouble())
                } else 0.0
                return max(0.0, minutes * 60.0 + seconds + frac + offsetSec)
            }

            val starts = mutableListOf<Double>()
            for ((index, match) in matches.withIndex()) {
                starts.add(timestamp(match))
                val textStart = match.range.last + 1
                val next = matches.getOrNull(index + 1)
                val textEnd = next?.range?.first ?: raw.length
                val text = if (textEnd >= textStart) raw.substring(textStart, textEnd).trim() else ""
                if (text.isNotEmpty() || next == null) {
                    val end = next?.let { timestamp(it) } ?: 0.0
                    for (start in starts) {
                        out.add(LyricLine(at = start, end = end, text = text))
                    }
                    starts.clear()
                }
            }
        }
        return out.withIndex()
            .sortedWith(compareBy({ it.value.at }, { it.index }))
            .map { it.value }
    }

    fun fromSource(raw: RawLyrics?): List<LyricLine> {
        if (raw == null) return emptyList()
        val rawLines = raw.lines
        if (rawLines.isNullOrEmpty()) {
            return build(raw.lrc.orEmpty(), raw.translation.orEmpty())
        }
        val out = rawLines.map { sl ->
            val words = sl.words.orEmpty().map { w ->
                LyricWord(w.text, max(0.0, w.start / 1000.0), max(0.0, w.end / 1000.0))
            }
            var text = sl.text.orEmpty().trim()
            if (text.isEmpty() && words.isNotEmpty()) {
                text = words.joinToString("") { it.text }.trim()
            }
            LyricLine(
                at = max(0.0, sl.start / 1000.0),
                end = max(0.0, (sl.end ?: 0L) / 1000.0),
                text = text,
                translation = sl.translation.orEmpty(),
                words = words
            )
        }.withIndex()
            .sortedWith(compareBy({ it.value.at }, { it.index }))
            .map { it.value }
            .toMutableList()

        val finalized = finalizeTimeline(out).toMutableList()
        val rawTrans = raw.translation.orEmpty()
        return if (rawTrans.isNotBlank()) applyTranslationLRC(finalized, rawTrans) else finalized
    }

    fun build(lrc: String, translation: String = ""): List<LyricLine> {
        val parsed = parseLRC(lrc).toMutableList()
        val lines = finalizeTimeline(parsed).toMutableList()
        return if (translation.isNotBlank()) applyTranslationLRC(lines, translation) else lines
    }

    private fun applyTranslationLRC(lines: MutableList<LyricLine>, translation: String): List<LyricLine> {
        for (tr in parseLRC(translation)) {
            if (tr.text.isEmpty()) continue
            var best = -1
            var bestGap = 1.5
            for (i in lines.indices) {
                val gap = abs(lines[i].at - tr.at)
                if (gap < bestGap) {
                    best = i
                    bestGap = gap
                }
            }
            if (best >= 0 && lines[best].translation.isEmpty()) {
                lines[best] = lines[best].copy(translation = tr.text)
            }
        }
        return lines
    }

    private fun finalizeTimeline(ordered: MutableList<LyricLine>): List<LyricLine> {
        val eps = 0.005
        val result = ArrayList<LyricLine>(ordered.size)
        for (i in ordered.indices) {
            val cur = ordered[i]
            val start = cur.at
            var nextDistinctAt: Double? = null
            var j = i + 1
            while (j < ordered.size) {
                if (ordered[j].at - start > eps) {
                    nextDistinctAt = ordered[j].at
                    break
                }
                j++
            }
            var end = cur.end
            if (end <= start) {
                end = start + 6.0
                if (nextDistinctAt != null) end = min(end, nextDistinctAt)
                end = max(start, end)
            } else if (nextDistinctAt != null && end > nextDistinctAt) {
                end = nextDistinctAt
            }

            if (cur.text.isEmpty()) continue

            val lineEnd = max(start, end)
            val words = if (cur.words.isEmpty()) {
                spreadWords(cur.text, start, lineEnd)
            } else {
                var cursor = start
                cur.words.map { w ->
                    val cs = max(cursor, min(w.start, lineEnd))
                    val ce = max(cs, min(w.end, lineEnd))
                    cursor = ce
                    LyricWord(w.text, cs, ce)
                }
            }
            result.add(cur.copy(end = lineEnd, words = words))
        }
        return result
    }

    fun spreadWords(text: String, start: Double, end: Double): List<LyricWord> {
        val words = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() {
            if (cur.isNotEmpty()) {
                words.add(cur.toString())
                cur.setLength(0)
            }
        }

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val chStr = text.substring(i, i + charCount)
            when {
                Character.isWhitespace(cp) -> {
                    if (cur.isNotEmpty()) {
                        cur.append(' ')
                        flush()
                    }
                }
                isCJK(cp) -> {
                    flush()
                    words.add(chStr)
                }
                else -> cur.append(chStr)
            }
            i += charCount
        }
        flush()

        if (words.isEmpty()) return emptyList()
        val total = words.sumOf { it.trim().length }.coerceAtLeast(1)
        val span = max(0.0, (end - start) * 0.85)
        var at = start
        return words.map { w ->
            val d = span * w.trim().length / total.toDouble()
            LyricWord(w, at, at + d).also { at += d }
        }
    }

    fun isCJK(cp: Int): Boolean =
        cp in 0x4E00..0x9FFF ||
            cp in 0x3400..0x4DBF ||
            cp in 0x20000..0x2A6DF ||
            cp in 0x3040..0x309F ||
            cp in 0x30A0..0x30FF ||
            cp in 0xAC00..0xD7AF ||
            cp in 0x1100..0x11FF ||
            cp in 0x3130..0x318F

    fun lang(lines: List<LyricLine>): String {
        for (line in lines) {
            for (ch in line.text) {
                val v = ch.code
                val isKana = v in 0x3040..0x309F || v in 0x30A0..0x30FF
                if (isKana && ch != 'ー' && ch != '・') return "ja"
            }
        }
        return ""
    }

    fun index(lines: List<LyricLine>, pos: Double): Int {
        var low = 0
        var high = lines.size
        while (low < high) {
            val mid = (low + high) / 2
            if (lines[mid].at > pos) high = mid else low = mid + 1
        }
        var idx = low - 1
        while (idx > 0 && abs(lines[idx].at - lines[idx - 1].at) <= 0.005) {
            idx--
        }
        return idx
    }

    fun isCredit(text: String): Boolean {
        val colonIdx = text.indexOfFirst { it == ':' || it == '：' }
        if (colonIdx <= 0 || colonIdx > 12) return false
        val head = text.substring(0, colonIdx).trim()
        return creditNames.any { name -> head == name || (name.length > 1 && head.startsWith(name)) }
    }

    fun quiets(lines: List<LyricLine>, trackLength: Double, least: Double): List<LyricQuiet> {
        val out = mutableListOf<LyricQuiet>()
        fun add(from: Double, to: Double) {
            if (to - from >= least) out.add(LyricQuiet(from, to))
        }
        var at = 0.0
        var sung = false
        for (line in lines) {
            if (isCredit(line.text)) continue
            add(at, line.at)
            at = max(at, line.end)
            sung = true
        }
        if (sung && trackLength > 0) add(at, trackLength)
        return out
    }

    fun splitWordTrailingWhitespace(text: String): Pair<String, String> {
        if (text.isEmpty()) return "" to ""
        var end = text.length
        while (end > 0 && text[end - 1].isWhitespace()) end--
        return text.substring(0, end) to text.substring(end)
    }

    fun displayWords(line: LyricLine): List<LyricWord> {
        val base = line.words.ifEmpty { spreadWords(line.text, line.at, line.end) }
        val result = ArrayList<LyricWord>(base.size * 2)
        for (word in base) {
            val (core, trailing) = splitWordTrailingWhitespace(word.text)
            if (core.isEmpty()) {
                if (trailing.isNotEmpty()) result.add(word)
                continue
            }
            val containsCJK = core.codePoints().anyMatch { isCJK(it) }
            if (!containsCJK || core.length <= 1) {
                result.add(word)
                continue
            }
            val segments = mutableListOf<String>()
            val buf = StringBuilder()
            fun flush() {
                if (buf.isNotEmpty()) {
                    segments.add(buf.toString())
                    buf.setLength(0)
                }
            }
            for (ch in core) {
                when {
                    ch.isWhitespace() -> {
                        if (buf.isNotEmpty()) {
                            buf.append(ch)
                            flush()
                        } else if (segments.isNotEmpty()) {
                            segments[segments.lastIndex] = segments.last() + ch
                        }
                    }
                    isCJK(ch.code) -> {
                        flush()
                        segments.add(ch.toString())
                    }
                    else -> buf.append(ch)
                }
            }
            flush()
            if (trailing.isNotEmpty() && segments.isNotEmpty()) {
                segments[segments.lastIndex] = segments.last() + trailing
            }
            if (segments.size <= 1) {
                result.add(word)
                continue
            }
            val weights = segments.map { max(1, it.trim().length).toDouble() }
            val totalWeight = weights.sum().coerceAtLeast(1.0)
            val span = max(0.0, word.end - word.start)
            var cursor = word.start
            for ((idx, seg) in segments.withIndex()) {
                val segEnd = if (idx == segments.lastIndex) max(cursor, word.end)
                else cursor + span * (weights[idx] / totalWeight)
                result.add(LyricWord(seg, cursor, segEnd))
                cursor = segEnd
            }
        }
        return result
    }

    fun wordMotion(word: LyricWord, position: Double, reduceMotion: Boolean = false): LyricWordMotion {
        fun clamp01(v: Double) = v.coerceIn(0.0, 1.0)
        if (word.end <= word.start) {
            if (position < word.start) return LyricWordMotion(0.0, 0.0, 1.0, 0.0, false)
            val after = position - word.start
            return if (after < 0.24) {
                val fade = 1.0 - after / 0.24
                LyricWordMotion(1.0, if (reduceMotion) 0.0 else -1.25 * fade, if (reduceMotion) 1.0 else 1.0 + 0.025 * fade, 0.65 * fade, true)
            } else {
                LyricWordMotion(1.0, 0.0, 1.0, 0.0, false)
            }
        }
        if (position < word.start) {
            val pre = word.start - position
            if (!reduceMotion && pre < 0.03) {
                val warm = 1.0 - pre / 0.03
                return LyricWordMotion(0.0, -0.25 * warm, 1.0, 0.12 * warm, false)
            }
            return LyricWordMotion(0.0, 0.0, 1.0, 0.0, false)
        }
        val duration = max(0.06, word.end - word.start)
        if (position < word.end) {
            val raw = clamp01((position - word.start) / duration)
            val smooth = raw * raw * (3.0 - 2.0 * raw)
            val wipe = clamp01(0.35 * raw + 0.65 * smooth)
            val env = sin(raw.pow(0.82) * Math.PI)
            return LyricWordMotion(
                wipeProgress = wipe,
                liftY = if (reduceMotion) 0.0 else -1.65 * env,
                scale = if (reduceMotion) 1.0 else 1.0 + 0.032 * env,
                glowIntensity = 0.35 + 0.65 * env,
                isActive = true
            )
        }
        val after = position - word.end
        if (after < 0.22) {
            val tail = 1.0 - after / 0.22
            return LyricWordMotion(1.0, 0.0, 1.0, 0.35 * tail, false)
        }
        return LyricWordMotion(1.0, 0.0, 1.0, 0.0, false)
    }

    fun linePresentation(
        index: Int,
        currentIndex: Int,
        isCredit: Boolean = false,
        reduceMotion: Boolean = false
    ): LyricLinePresentation {
        val tier = when {
            currentIndex < 0 -> when (index) {
                0 -> LyricHighlightTier.NEAR1
                1 -> LyricHighlightTier.NEAR2
                else -> LyricHighlightTier.FAR
            }
            else -> when (kotlin.math.abs(index - currentIndex)) {
                0 -> LyricHighlightTier.CURRENT
                1 -> LyricHighlightTier.NEAR1
                2 -> LyricHighlightTier.NEAR2
                else -> LyricHighlightTier.FAR
            }
        }
        if (currentIndex < 0) {
            return when (index) {
                0 -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.94, if (isCredit) 0.52 else 0.68, 0.52, blurRadius = if (reduceMotion) 0.0 else 0.8)
                1 -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.90, if (isCredit) 0.38 else 0.46, 0.34, blurRadius = if (reduceMotion) 0.0 else 1.8)
                else -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.87, if (isCredit) 0.24 else 0.28, 0.20, blurRadius = if (reduceMotion) 0.0 else 3.2)
            }
        }
        val delta = index - currentIndex
        return when (delta) {
            0 -> LyricLinePresentation(tier, if (isCredit && !reduceMotion) 0.92 else 1.0, if (isCredit) 0.88 else 1.0, 0.86, blurRadius = 0.0)
            1 -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.91, if (isCredit) 0.36 else 0.46, 0.36, blurRadius = if (reduceMotion) 0.0 else 1.2)
            -1 -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.89, if (isCredit) 0.30 else 0.38, 0.30, blurRadius = if (reduceMotion) 0.0 else 1.4)
            2, -2 -> LyricLinePresentation(
                tier,
                if (reduceMotion) 1.0 else 0.87,
                if (delta > 0) (if (isCredit) 0.25 else 0.30) else 0.24,
                if (delta > 0) 0.23 else 0.18,
                blurRadius = if (reduceMotion) 0.0 else 2.4
            )
            else -> LyricLinePresentation(tier, if (reduceMotion) 1.0 else 0.85, if (delta > 0) 0.20 else 0.14, 0.13, blurRadius = if (reduceMotion) 0.0 else 3.8)
        }
    }

    fun activeInterlude(lines: List<LyricLine>, pos: Double, currentIndex: Int): LyricInterludeWindow? {
        if (lines.isEmpty()) return null
        if (currentIndex < 0) {
            val firstAt = lines[0].at
            if (firstAt < 2.2 || pos < 0.0 || pos >= firstAt - 0.12) return null
            return LyricInterludeWindow(-1, 0.0, firstAt, (pos / max(0.1, firstAt)).coerceIn(0.0, 1.0))
        }
        if (currentIndex + 1 >= lines.size) return null
        val curEnd = lines[currentIndex].end
        val nextAt = lines[currentIndex + 1].at
        val gap = nextAt - curEnd
        val leadIn = curEnd + 0.65
        if (gap < 4.0 || pos < leadIn || pos >= nextAt - 0.12) return null
        return LyricInterludeWindow(currentIndex, leadIn, nextAt, ((pos - leadIn) / max(0.1, nextAt - leadIn)).coerceIn(0.0, 1.0))
    }
}
