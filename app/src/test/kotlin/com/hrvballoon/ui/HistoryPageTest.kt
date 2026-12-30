package com.hrvballoon.ui

import com.hrvballoon.core.SessionRecord
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ALL page and the results card's "?". */
class HistoryPageTest {
    private val w = 160
    private val t = TestText.scene
    private val scene = RankScene(w, 284, t, zone = ZoneOffset.UTC)
    private val start = 1_798_617_600_000   // 2026-12-30 08:00 UTC
    private fun rec(daysAgo: Int, kind: Int = SessionRecord.KIND_TRAINING, validMs: Long = 280_000) =
        SessionRecord(start - daysAgo * 86_400_000L, 300_000, 5.4, 10.0, 0.8, 7, 68.0, 1.0, validMs, 44.0, 55.0, 330, kind)

    private fun drawn(px: IntArray, x: Int, y: Int, s: String, color: Int): Boolean {
        var ok = true
        PixelFont.draw(x, y, s, color) { px0, py, c -> if (px[py * w + px0] != c) ok = false }
        return ok
    }

    @Test fun rowsShowTheDayHrvAndStarsAndSearchesTheirResult() {
        val px = scene.renderAll(listOf(rec(0), rec(1, SessionRecord.KIND_RF_SEARCH), rec(2, validMs = 1_000), rec(364)), -1, 0, 5_000).copyOf()
        fun y(i: Int) = 30 + i * RankScene.ROW_H + 6
        assertTrue(drawn(px, 8, y(0), "2026-12-30", RankScene.TEXT))
        assertTrue(drawn(px, 63, y(0), "08:00", RankScene.DIM))
        assertTrue(drawn(px, w - 42 - PixelFont.width("44"), y(0), "44", RankScene.TEXT))
        assertTrue(drawn(px, w - 12 - PixelFont.width("*7"), y(0), "*7", RankScene.TEXT))
        assertTrue(drawn(px, w - 12 - PixelFont.width("RESONANCE 5.4"), y(1), "RESONANCE 5.4", RankScene.HIGHLIGHT))
        assertTrue("short sessions are listed too", drawn(px, 8, y(2), "2026-12-28", RankScene.TEXT))
        assertTrue("another year is named", drawn(px, 8, y(3), "2025-12-31", RankScene.TEXT) && drawn(px, 63, y(3), "08:00", RankScene.DIM))
        assertFalse("no room beside a search result here", drawn(px, 63, y(1), "08:00", RankScene.DIM))
    }

    @Test fun datesReadTheSameInBothListsAndGetTheirTimeWhereItFits() {
        for ((width, fits) in listOf(160 to false, 180 to true)) {
            val s = RankScene(width, 380, t, zone = ZoneOffset.UTC)
            fun has(px: IntArray, x: Int, row: Int, text: String, color: Int): Boolean {
                var ok = true
                PixelFont.draw(x, 30 + row * RankScene.ROW_H + 6, text, color) { px0, py, c -> if (px[py * width + px0] != c) ok = false }
                return ok
            }
            val ranks = s.render(listOf(rec(0)), -1, 5_000).copyOf()
            assertTrue(has(ranks, 30, 0, "2026-12-30", RankScene.DIM))
            assertEquals(fits, has(ranks, 85, 0, "08:00", RankScene.DIM))
            val all = s.renderAll(listOf(rec(0, SessionRecord.KIND_RF_SEARCH)), -1, 0, 5_000).copyOf()
            assertTrue(has(all, 8, 0, "2026-12-30", RankScene.TEXT))
            assertEquals(fits, has(all, 63, 0, "08:00", RankScene.DIM))
        }
    }

    @Test fun theListScrollsToItsLastSessionAndTapsFollowIt() {
        val many = List(40) { rec(it) }
        val max = scene.maxScroll(40)
        assertEquals(40 * RankScene.ROW_H - (284 - 36 - 30), max)
        assertEquals(0, scene.maxScroll(3))
        assertEquals(0, scene.allRowAt(31, 0, 40))
        assertEquals(39, scene.allRowAt(284 - 37, max, 40))
        assertEquals(-1, scene.allRowAt(29, max, 40))
        assertEquals(-1, scene.allRowAt(284 - 36, max, 40))
        assertEquals(-1, scene.allRowAt(30 + 3 * RankScene.ROW_H, 0, 3))
        val top = scene.renderAll(many, -1, 0, 5_000).copyOf()
        val end = scene.renderAll(many, -1, max, 5_000).copyOf()
        val palette = RankScene.PALETTE.toSet()
        assertTrue(end.all { it in palette })
        assertFalse(top.contentEquals(end))
        assertTrue("rows never leave the panel", (0 until 30 * w).all { top[it] == end[it] } && ((284 - 36) * w until 284 * w).all { top[it] == end[it] })
    }

    @Test fun theCardHasAQuestionMarkThatExplainsItsNumbers() {
        assertTrue(RankScene.helpAt(w - 12, 8, w))
        assertFalse(RankScene.helpAt(w / 2, 8, w))
        assertFalse(RankScene.helpAt(w - 12, 60, w))
        val px = scene.renderResult(rec(0), 1, 1, null, 5_000, 7)
        assertEquals(RankScene.TEXT, px[2 * w + w - 12])
        val text = TestText.strings.getValue("card_help_text")
        for (word in listOf("Stars", "Rhythm", "Coherence", "HRV", "RMSSD")) assertTrue(word, word in text)
    }

    @Test fun onlyTheHelpTextsSayRmssd() {
        val saying = TestText.strings.filterValues { "RMSSD" in it }.keys
        assertEquals(setOf("about_text", "help_text", "card_help_text", "card_help_search", "guide_measure"), saying)
    }
}
