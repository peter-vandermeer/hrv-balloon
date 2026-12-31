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
    private fun ceiling(stars: Int, ceiling: Int) = LimitAdvice.of(rec(stars), ceiling)?.ceilingBpm

    @Test fun nearlyAllStarsSuggestAHigherCeiling() {
        assertEquals(LimitAdvice(true, 9, 80, 88), LimitAdvice.of(rec(80), 6))
        assertEquals(15, ceiling(80, 12))
        assertEquals(40, ceiling(80, 38))
        assertNull(ceiling(80, 40))
    }

    @Test fun noStarsSuggestALowerCeiling() {
        assertEquals(LimitAdvice(false, 9, 0, 88), LimitAdvice.of(rec(0), 12))
        assertEquals(6, ceiling(0, 9))
        assertEquals(6, ceiling(0, 7))
        assertNull(ceiling(0, 6))
    }

    @Test fun otherSessionsSuggestNothing() {
        assertNull(ceiling(1, 9))
        assertNull(ceiling(74, 9))   // 84% of 88
        assertTrue(LimitAdvice.of(rec(75), 9)!!.harder)
        assertNull(LimitAdvice.of(rec(0, validMs = 299_000), 9))
        assertNull(LimitAdvice.of(rec(0, kind = SessionRecord.KIND_RF_SEARCH), 9))
    }

    @Test fun everySuggestionKeepsTheRulesOfTheSettings() {
        for (ceiling in Settings.MIN_CEILING..Settings.MAX_CEILING) for (stars in listOf(0, 88)) {
            val a = LimitAdvice.of(rec(stars), ceiling) ?: continue
            assertTrue("$ceiling -> $a", a.ceilingBpm in Settings.MIN_CEILING..Settings.MAX_CEILING)
            assertTrue("$ceiling -> $a", if (a.harder) a.ceilingBpm > ceiling else a.ceilingBpm < ceiling)
        }
    }

    @Test fun declinedAdviceStaysAwayUntilTheCeilingChanges() {
        val s = Settings(MapPrefs())
        s.ceilingBpm = 9
        val a = LimitAdvice.of(rec(80), s.ceilingBpm)!!
        assertFalse(s.declined(a))
        s.decline(a)
        assertTrue(s.declined(a))
        assertFalse(s.declined(LimitAdvice.of(rec(0), s.ceilingBpm)!!))
        s.stepCeiling(1)
        assertFalse(s.declined(LimitAdvice.of(rec(80), s.ceilingBpm)!!))
    }

    @Test fun everySourceTheGuideCitesIsListed() {
        val sources = Regex("\\[(\\d+)] ").findAll(TestText.strings.getValue("guide_sources")).map { it.groupValues[1].toInt() }.toList()
        assertEquals((1..19).toList(), sources)
        val cited = TestText.strings.filterKeys { it.startsWith("guide_") }.values.flatMap { t -> Regex("\\[(\\d+)]").findAll(t).map { it.groupValues[1].toInt() } }
        assertTrue(cited.all { it in sources })
    }
}
