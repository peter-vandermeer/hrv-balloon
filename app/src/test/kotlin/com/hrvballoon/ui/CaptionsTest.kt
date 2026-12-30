package com.hrvballoon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "?" and the names of the breath bar and the trace. */
class CaptionsTest {
    private val w = 160
    private val t = TestText.scene

    private fun render(scene: PixelScene, running: Boolean, frozen: Boolean = false) = scene.render(
        SceneState(
            0.5, false, 0.5, true, running, frozen, 5_000,
            hud = Hud.session(t, Palette.DOT_GREEN, "", 68, 5.5, "07:30", rmssd = if (running) HudRmssd.of(t, 42.0) else null, captions = HudCaptions.of(t)),
        ),
    )

    private fun guideDrawn(scene: PixelScene, px: IntArray): Boolean {
        var ok = true
        PixelFont.draw(0, 0, "BREATH GUIDE", 0) { x, y, _ -> if (px[(scene.groundY - 11 - x) * w + w - 20 + y] != Palette.HUD_TEXT) ok = false }
        return ok
    }

    private fun traceDrawn(scene: PixelScene, px: IntArray): Boolean {
        var ok = true
        PixelFont.draw(10, scene.groundY + 2, "HR - LAST 30S", 0) { x, y, _ -> if (px[y * w + x] != Palette.TRACE_DIM) ok = false }
        return ok
    }

    @Test fun aSessionNamesTheBarAndTheTraceEvenWhileTheSignalIsLost() {
        for (frozen in listOf(false, true)) {
            val scene = PixelScene(w, 284)
            val px = render(scene, running = true, frozen = frozen)
            assertTrue(guideDrawn(scene, px))
            assertTrue(traceDrawn(scene, px))
        }
    }

    @Test fun theIdleScreenHasOnlyTheQuestionMark() {
        val scene = PixelScene(w, 284)
        val px = render(scene, running = false)
        assertFalse(guideDrawn(scene, px))
        assertFalse(traceDrawn(scene, px))
        assertEquals(Palette.HUD_TEXT, px[(scene.helpCy + 3) * w + scene.helpCx])
    }

    @Test fun theQuestionMarkIsClearOfTheBandAndTheBar() {
        for (running in listOf(false, true)) {
            val scene = PixelScene(w, 284)
            render(scene, running)
            assertTrue(scene.helpCy - 6 >= scene.topMargin)
            if (running) assertTrue(scene.helpCx + 6 < w - 11)
        }
    }

    @Test fun theQuestionMarkSitsInTheCornerUnlessTheBarIsThere() {
        val scene = PixelScene(w, 284)
        for (running in listOf(false, true, false)) {
            render(scene, running)
            assertEquals(if (running) w - 26 else w - 11, scene.helpCx)
        }
    }

    @Test fun shortWindowsHaveNoQuestionMark() = assertFalse(PixelScene(w, 119).helpShown)

    @Test fun theExplanationSaysTheStrapDoesNotTrackBreaths() {
        val text = TestText.strings.getValue("about_text")
        for (word in listOf("balloon", "stars", "does not track your breaths", "RMSSD", "Find resonance", "18-minute", "shift slowly over time")) assertTrue(word, word in text)
    }
}
