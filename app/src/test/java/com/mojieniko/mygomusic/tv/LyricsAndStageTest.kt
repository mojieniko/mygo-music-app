package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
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
}
