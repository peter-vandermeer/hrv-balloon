package com.hrvballoon

import com.hrvballoon.core.TrendPeriod
import com.hrvballoon.ui.RankScene
import com.hrvballoon.ui.TestText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RankActionsTest {
    private fun labels(tab: Int) = RankActions.available(tab).map { TestText.get(it.second) }

    @Test fun eachPageOffersTheOtherPageAndTrendAlsoThePeriods() {
        assertEquals(listOf("Show ranks", "Show trend"), labels(RankScene.HISTORY))
        assertEquals(listOf("Show all sessions", "Show trend"), labels(RankScene.RANKS))
        assertEquals(listOf("Show all sessions", "Show ranks", "Last 7 days", "Last 14 days", "Last 30 days", "Last year"), labels(RankScene.TREND))
        assertEquals(6, RankActions.available(RankScene.TREND).map { it.first }.toSet().size)
    }

    @Test fun performingSwitchesPageOrPeriod() {
        assertEquals(RankScene.TREND to TrendPeriod.D14, RankActions.perform(RankActions.SHOW_TREND, RankScene.HISTORY, TrendPeriod.D14))
        assertEquals(RankScene.RANKS to TrendPeriod.D14, RankActions.perform(RankActions.SHOW_BEST, RankScene.TREND, TrendPeriod.D14))
        assertEquals(RankScene.HISTORY to TrendPeriod.D14, RankActions.perform(RankActions.SHOW_ALL, RankScene.RANKS, TrendPeriod.D14))
        for ((i, p) in TrendPeriod.values().withIndex())
            assertEquals(RankScene.TREND to p, RankActions.perform(RankActions.available(RankScene.TREND)[i + 2].first, RankScene.TREND, TrendPeriod.D30))
    }

    @Test fun tappingTheShownTabClosesAndTheOtherSwitches() {
        assertEquals(1, RankActions.tabTap(1, 0))
        assertEquals(0, RankActions.tabTap(0, 1))
        assertNull(RankActions.tabTap(0, 0))
        assertNull(RankActions.tabTap(1, 1))
    }

    @Test fun anActionNotOfferedOnThePageDoesNothing() {
        assertNull(RankActions.perform(RankActions.SHOW_BEST, RankScene.RANKS, TrendPeriod.D30))
        assertNull(RankActions.perform(RankActions.SHOW_TREND, RankScene.TREND, TrendPeriod.D30))
        assertNull(RankActions.perform(RankActions.available(RankScene.TREND)[2].first, RankScene.HISTORY, TrendPeriod.D30))
    }
}
