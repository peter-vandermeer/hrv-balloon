package com.hrvballoon.ui

import com.hrvballoon.core.BalloonLimits
import com.hrvballoon.core.SessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** HRV (RMSSD) in the session HUD, on the results card and in the lists. */
class RmssdDisplayTest {
    private val w = 160
    private val t = TestText.scene

    private fun drawn(px: IntArray, x: Int, y: Int, s: String, color: Int, scale: Int = 1): Boolean {
        var ok = true
        PixelFont.draw(x, y, s, color, scale) { px0, py, c -> if (px[py * w + px0] != c) ok = false }
        return ok
    }
    private fun centred(s: String, scale: Int = 1) = (w - PixelFont.width(s) * scale) / 2

    private fun state(rmssd: HudRmssd?, height: Double = 0.5) = SceneState(
        height, false, 0.5, true, true, false, 5_000, hud = Hud.session(t, Palette.DOT_GREEN, "", 68, 5.5, "07:30", rmssd = rmssd),
    )

    private fun rec(rmssd: Double?, kind: Int = SessionRecord.KIND_TRAINING) =
        SessionRecord(1_761_400_000_000, 300_000, 5.5, 10.0, 0.8, 3, 68.0, 1.0, 280_000, rmssd, 55.0, 330, kind)

    @Test fun theHudShowsTheRoundedValueWithItsCondition() {
        val px = PixelScene(w, 284).render(state(HudRmssd.of(t, 42.4)))
        assertTrue(drawn(px, w - 4 - 18, 16, "42", Palette.HUD_TEXT, 2))
        assertTrue(drawn(px, 12, 23, "DURING PACED BREATHING", Palette.TRACE_DIM))
    }

    @Test fun theHudValueIsDashesUntilThereIsOneAndNeverTouchesItsCaption() {
        assertEquals("--", HudRmssd.of(t, null).value)
        assertEquals("999", HudRmssd.of(t, 1_500.0).value)
        val caption = 12 + maxOf(PixelFont.width(t.hudRmssd), PixelFont.width(t.hudPaced))
        assertTrue(caption < w - 4 - PixelFont.width("999") * 2)
    }

    @Test fun theCeilingHoldsUntilTheBalloonHasLanded() {
        val scene = PixelScene(w, 284)
        scene.render(state(HudRmssd.of(t, 42.0)))
        assertEquals(PixelScene.RMSSD_MARGIN, scene.topMargin)
        scene.render(state(null, height = 0.3))
        assertEquals(PixelScene.RMSSD_MARGIN, scene.topMargin)
        scene.render(state(null, height = 0.0))
        assertEquals(PixelScene.HUD_MARGIN, scene.topMargin)
    }

    @Test fun shortWindowsLeaveItOut() {
        for (h in listOf(40, 120, 199)) {
            val scene = PixelScene(w, h)
            scene.render(state(HudRmssd.of(t, 42.0)))
            assertEquals(PixelScene.HUD_MARGIN, scene.topMargin)
        }
    }

    @Test fun trainingAndSearchCardsShowItWithItsCondition() {
        val scene = RankScene(w, 284, t)
        for ((kind, bottom) in listOf(SessionRecord.KIND_TRAINING to 98, SessionRecord.KIND_RF_INCOMPLETE to 143)) {
            val px = scene.renderResult(rec(46.4, kind), 1, 1, null, 5_000, 3)
            assertTrue(drawn(px, centred("HRV 46 MS", 2), bottom + 6, "HRV 46 MS", RankScene.TEXT, 2))
            assertTrue(drawn(px, centred(t.paced), bottom + 22, "DURING PACED BREATHING", RankScene.DIM))
        }
    }

    @Test fun aCardNamesThePageATapLeadsBackTo() {
        val scene = RankScene(w, 284, t)
        val search = rec(46.4, SessionRecord.KIND_RF_NO_PEAK)
        for (r in listOf(rec(46.4), search)) for ((toRanks, line) in listOf(false to "TAP FOR HISTORY", true to "TAP FOR RANKS")) {
            val px = scene.renderResult(r, 1, 1, null, 5_000, 3, offer = false, toRanks = toRanks)
            assertTrue(line, drawn(px, centred(line), 284 - 20, line, RankScene.DIM))
        }
    }

    @Test fun aTrainingCardNamesTheCeilingUnderTheStarsAndMovesTheRestDown() {
        val scene = RankScene(w, 284, t)
        for ((limits, line) in listOf(BalloonLimits(1, 6) to "CEILING 6", BalloonLimits(3, 12) to "CEILING 12", BalloonLimits(35, 40) to "CEILING 40")) {
            val px = scene.renderResult(rec(46.4).copy(limits = limits), 1, 1, null, 5_000, 3)
            assertTrue(line, drawn(px, centred(line), 38, line, RankScene.TEXT))
            assertTrue(drawn(px, centred(t.firstSession), 48, t.firstSession, RankScene.HIGHLIGHT))
            assertTrue(drawn(px, centred("HRV 46 MS", 2), 98 + 10 + 6, "HRV 46 MS", RankScene.TEXT, 2))
        }
        val search = rec(46.4, SessionRecord.KIND_RF_INCOMPLETE)
        assertTrue(scene.renderResult(search, 1, 1, null, 5_000, 3).copyOf().contentEquals(scene.renderResult(search.copy(limits = BalloonLimits(1, 6)), 1, 1, null, 5_000, 3)))
    }

    @Test fun aCardWithoutRmssdHasNoPlate() {
        val px = RankScene(w, 284, t).renderResult(rec(null), 1, 1, null, 5_000, 3)
        assertTrue(px[110 * w + 8] != RankScene.SURFACE)
    }

    @Test fun theCardDrawsTheRollingValuesWithGapsWhereThereAreNone() {
        val scene = RankScene(w, 284, t)
        val trace = List(61) { i -> if (i < 13 || i in 30..36) null else 40.0 + i % 7 }   // 5 min, a loss from 2:30 to 3:00
        val columns = { r: SessionRecord ->
            val px = scene.renderResult(r, 1, 1, null, 5_000, 3)
            (24..148).filter { x -> (140 until 240).any { px[it * w + x] == RankScene.HIGHLIGHT } }
        }
        val drawn = columns(rec(46.4).copy(rmssdTrace = trace))
        assertEquals(24 + 27, drawn.first())   // 65 s of 300 s over 124 px
        assertEquals(148, drawn.last())
        assertTrue(drawn.none { it in 86..96 })
        assertEquals(emptyList<Int>(), columns(rec(46.4)))
        assertEquals(emptyList<Int>(), columns(rec(46.4).copy(rmssdTrace = listOf(null, 40.0))))
    }

    @Test fun theGraphDrawsAtAnyLengthAndLeavesShortScreensAlone() {
        for (h in listOf(120, 200, 284, 380)) for (ms in listOf(1L, 70_000L, 900_000L, 8 * 3_600_000L)) {
            val n = (ms / 5_000 + 1).toInt().coerceAtLeast(2)
            RankScene(w, h, t).renderResult(rec(46.4).copy(durationMs = ms, rmssdTrace = List(n) { 20.0 + it % 150 }), 1, 1, null, 5_000, 3)
        }
    }

    @Test fun aRankRowShowsRmssdOrDashes() {
        val scene = RankScene(w, 284, t)
        val y = 30 + (RankScene.ROW_H - PixelFont.H) / 2
        for ((v, s) in listOf(46.4 to "46", 131.0 to "131", null to "--")) {
            assertTrue(s, drawn(scene.render(listOf(rec(v)), -1, 5_000), w - 42 - PixelFont.width(s), y, s, RankScene.TEXT))
        }
    }
}
