package com.hrvballoon

import com.hrvballoon.ui.RankScene
import com.hrvballoon.ui.RankScene.Kind
import com.hrvballoon.ui.TestText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The named places must be exactly where taps land, on every page and at every width. */
class RankAreasTest {
    private fun hit(s: RankScene, tab: Int, card: Boolean, count: Int, scroll: Int, x: Int, y: Int): Pair<Kind, Int>? {
        if (card) return if (RankScene.helpAt(x, y, s.w)) Kind.CARD_HELP to 0 else null
        RankScene.tabAt(x, y, s.w).let { if (it >= 0) return Kind.TAB to it }
        if (tab == RankScene.TREND) return RankScene.chipAt(x, y, s.w)?.let { Kind.PERIOD to it.ordinal }
        val row = if (tab == RankScene.HISTORY) s.allRowAt(y, scroll, count) else RankScene.rowAt(y, count)
        return if (row >= 0) Kind.SESSION to row else null
    }

    @Test fun everyCornerOfANamedPlaceIsATapOnIt() {
        for (w in listOf(160, 161, 180, 203)) for (card in listOf(false, true)) for (tab in 0..2) for (count in listOf(0, 1, 5, 60)) for (scroll in listOf(0, 7, 200)) {
            if (scroll > 0 && count < 60) continue
            val s = RankScene(w, 380, TestText.scene)
            val areas = s.areas(tab, card, count, scroll)
            for (a in areas) for (x in listOf(a.left, a.right - 1)) for (y in listOf(a.top, a.bottom - 1))
                assertEquals("w=$w tab=$tab count=$count scroll=$scroll", a.kind to a.index, hit(s, tab, card, count, scroll, x, y))
            // and nothing tappable is left without a name
            for (y in 0 until s.h) hit(s, tab, card, count, scroll, w - 5, y)?.let { h -> assertTrue("$h at $y", areas.any { it.kind to it.index == h }) }
        }
    }

    @Test fun tabsAndPeriodsAreCalledWhatTheyShow() {
        val s = RankScene(160, 284, TestText.scene)
        val names = s.areas(RankScene.TREND, false, 0, 0).map { TestText.get(RankActions.name(it)) }
        assertEquals(listOf("All", "Ranks", "Trend", "Last 7 days", "Last 14 days", "Last 30 days", "Last year"), names)
    }
}
