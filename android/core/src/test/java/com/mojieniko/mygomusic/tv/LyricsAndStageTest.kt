package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.PartitaGuideState
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.model.Comment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAndStageTest {
    @Test
    fun parseLrcWithOffsetAndTranslation() {
        val lrc = """
            [offset:500]
            [00:01.00]Hello world
            [00:05.00]你好世界
            [00:15.00]
        """.trimIndent()
        val trans = "[00:01.20]你好世界"
        val lines = LyricsEngine.build(lrc, trans)
        assertEquals(2, lines.size)
        assertEquals(1.5, lines[0].at, 0.01)
        assertEquals("你好世界", lines[0].translation)
        assertTrue(lines[0].words.isNotEmpty())
        assertEquals(0, LyricsEngine.index(lines, 2.0))
        assertEquals(1, LyricsEngine.index(lines, 6.0))
    }

    @Test
    fun displayWordsSplitsCjkAndPreservesEnglish() {
        val line = LyricsEngine.build("[00:00.00]爱上Love").first()
        val display = LyricsEngine.displayWords(line)
        assertEquals(listOf("爱", "上", "Love"), display.map { it.text })
    }

    @Test
    fun quietCommentAndInterludeDetection() {
        val lines = LyricsEngine.build("[00:12.00]First line\n[00:16.00]Second line")
        val intro = LyricsEngine.activeInterlude(lines, 3.0, -1)
        assertNotNull(intro)
        val comments = listOf(Comment(id = "c1", author = "Alice", text = "Great intro!"))
        val quiet = StageMath.activeQuietComment(lines, 180.0, true, true, comments, 4.0)
        assertNotNull(quiet)
        assertEquals("Alice", quiet?.comment?.author)
    }

    @Test
    fun partitaRowsAndMotionWorkAsExpected() {
        val line = LyricsEngine.build("[00:02.00]夜晚的风，轻轻吹过，我的心头\n[00:08.00]Next").first()
        val rows = StageMath.partitaRows(line, height = 560.0)
        assertTrue(rows.isNotEmpty())
        assertEquals(0, rows.first().from)
        assertEquals(line.words.size, rows.last().to)
        val slice = line.words.subList(rows.first().from, rows.first().to)
        val upcoming = StageMath.partitaRowMotion(slice, rows.first(), pos = 0.0)
        assertEquals(PartitaGuideState.UPCOMING, upcoming.guideState)
        assertEquals(0.0, upcoming.opacity, 0.001)
        val singing = StageMath.partitaRowMotion(slice, rows.first(), pos = slice.first().start + 0.05)
        assertEquals(PartitaGuideState.SINGING, singing.guideState)
        assertTrue(singing.guideProgress > 0.0)
        val past = StageMath.partitaRowMotion(slice, rows.first(), pos = slice.last().end + 1.0)
        assertEquals(PartitaGuideState.PAST, past.guideState)
    }

    @Test
    fun tiltLayoutAndCharMotionStayBounded() {
        val line = LyricsEngine.build("[00:03.00]当你望向遥远星辰，愿你记得这一刻的光芒\n[00:10.00]Next").first()
        val layout = StageMath.fitTiltLayout(line, maxWidth = 760.0, baseFontSize = 44.0)
        assertTrue(layout.parts.isNotEmpty())
        assertEquals(0, layout.parts.first().from)
        assertEquals(line.words.size, layout.parts.last().to)
        assertTrue(layout.fontSize in 20.0..44.0)
        val p = layout.parts.first()
        val slice = line.words.subList(p.from, p.to)
        val pm = StageMath.tiltPartMotion(slice, p, pos = slice.first().start + 0.2, size = layout.fontSize)
        assertTrue(pm.opacity in 0.0..1.0)
        val cm = StageMath.tiltCharMotion(
            partSince = 0.3,
            charDuration = 0.25,
            charStart = slice.first().start,
            charOrderIndex = 0,
            part = p,
            size = layout.fontSize,
            pos = slice.first().start + 0.1
        )
        assertTrue(cm.opacity in 0.0..1.0)
        assertTrue(cm.scale >= 1.0)
    }

    @Test
    fun interludeDotsProgressAndPreCue() {
        val mid = StageMath.interludeDotsState(pos = 5.0, from = 2.0, to = 8.0)
        assertEquals(0.5, mid.progress, 0.001)
        assertEquals(3, mid.dotLit.size)
        assertTrue(mid.dotLit[0] >= 0.99)
        assertEquals(0.0, mid.preCuePulse, 0.001)
        val end = StageMath.interludeDotsState(pos = 7.4, from = 2.0, to = 8.0)
        assertTrue(end.preCuePulse > 0.4)
    }
}
