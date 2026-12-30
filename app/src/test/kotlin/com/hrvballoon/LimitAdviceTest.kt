package com.hrvballoon

import com.hrvballoon.core.SessionRecord
import com.hrvballoon.ui.TestText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitAdviceTest {
    private fun rec(stars: Int, validMs: Long = 880_000, kind: Int = SessionRecord.KIND_TRAINING) =
        SessionRecord(1, 900_000, 5.5, 9.0, 0.8, stars, 66.0, 1.0, validMs, 40.0, 50.0, 900, kind)
    private fun limits(stars: Int, floor: Int, ceiling: Int) = LimitAdvice.of(rec(stars), floor, ceiling)?.let { it.floorBpm to it.ceilingBpm }

    @Test fun nearlyAllStarsSuggestTheNextLevelUp() {
        assertEquals(LimitAdvice(true, 2, 9, 80, 88), LimitAdvice.of(rec(80), 1, 6))
        assertEquals(Difficulty.MEDIUM, LimitAdvice.of(rec(80), 1, 6)!!.difficulty)
        assertEquals(3 to 12, limits(80, 2, 9))
        assertEquals(3 to 15, limits(80, 3, 12))
        assertEquals(10 to 40, limits(80, 10, 38))
        assertNull(limits(80, 10, 40))
    }

    @Test fun noStarsSuggestTheNextLevelDown() {
        assertEquals(2 to 9, limits(0, 3, 12))
        assertEquals(1 to 6, limits(0, 2, 9))
        assertEquals(0 to 5, limits(0, 1, 6))
        assertEquals(0 to 6, limits(0, 0, 9))
        assertNull(limits(0, 0, 5))
    }

    @Test fun otherSessionsSuggestNothing() {
        assertNull(limits(1, 1, 6))
        assertNull(limits(74, 1, 6))   // 84% of 88
        assertTrue(LimitAdvice.of(rec(75), 1, 6)!!.harder)
        assertNull(LimitAdvice.of(rec(0, validMs = 299_000), 1, 6))
        assertNull(LimitAdvice.of(rec(0, kind = SessionRecord.KIND_RF_SEARCH), 1, 6))
    }

    @Test fun everySuggestionKeepsTheRulesOfTheSettings() {
        for (floor in 0..35) for (ceiling in floor + Settings.MIN_GAP..Settings.MAX_CEILING) for (stars in listOf(0, 88)) {
            val a = LimitAdvice.of(rec(stars), floor, ceiling) ?: continue
            assertTrue("$floor/$ceiling -> $a", a.floorBpm >= 0 && a.ceilingBpm - a.floorBpm >= Settings.MIN_GAP && a.ceilingBpm <= Settings.MAX_CEILING)
            assertTrue("$floor/$ceiling -> $a", if (a.harder) a.ceilingBpm > ceiling && a.floorBpm >= floor else a.ceilingBpm < ceiling && a.floorBpm <= floor)
        }
    }

    @Test fun declinedAdviceStaysAwayUntilTheLimitsChange() {
        val s = Settings(MapPrefs())
        val a = LimitAdvice.of(rec(80), s.floorBpm, s.ceilingBpm)!!
        assertFalse(s.declined(a))
        s.decline(a)
        assertTrue(s.declined(a))
        assertFalse(s.declined(LimitAdvice.of(rec(0), s.floorBpm, s.ceilingBpm)!!))
        s.difficulty = Difficulty.MEDIUM
        assertFalse(s.declined(LimitAdvice.of(rec(80), s.floorBpm, s.ceilingBpm)!!))
    }

    @Test fun theInfoTextNamesThePresetsAsCoded() {
        val (e, m, h) = Difficulty.entries
        assertTrue("Easy is ${e.floorBpm} and ${e.ceilingBpm}, Medium ${m.floorBpm} and ${m.ceilingBpm}, Hard ${h.floorBpm} and ${h.ceilingBpm}." in TestText.strings.getValue("limits_info"))
    }

    @Test fun everySourceTheGuideCitesIsListed() {
        val sources = Regex("\\[(\\d+)] ").findAll(TestText.strings.getValue("guide_sources")).map { it.groupValues[1].toInt() }.toList()
        assertEquals((1..19).toList(), sources)
        val cited = TestText.strings.filterKeys { it.startsWith("guide_") }.values.flatMap { t -> Regex("\\[(\\d+)]").findAll(t).map { it.groupValues[1].toInt() } }
        assertTrue(cited.all { it in sources })
    }
}
