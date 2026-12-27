package com.hrvballoon.core

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RollingRmssdTest {
    @Test fun needsThirtyDifferences() {
        val r = RollingRmssd()
        for (i in 1..29) r.add(i * 1000.0, 40.0)
        assertNull(r.at(29_000.0))
        r.add(30_000.0, -40.0)
        assertEquals(40.0, r.at(30_000.0)!!, 1e-9)
    }

    @Test fun onlyTheLastMinuteCounts() {
        val r = RollingRmssd()
        for (i in 1..60) r.add(i * 1000.0, 100.0)
        for (i in 61..120) r.add(i * 1000.0, 20.0)
        assertEquals(20.0, r.at(120_000.0)!!, 1e-9)
        assertNull(r.at(151_000.0))   // 29 left
    }

    private fun engine() = SessionEngine(SessionConfig(5.5, 0.5, null, 1.0, 6.0, shapeGate = true, rfSearch = false), SessionCsvWriter(ByteArrayOutputStream()))

    /** One beat a second, RR alternating 980 and 1020 ms: every successive difference is 40 ms. */
    private fun SessionEngine.beats(range: IntRange, rr: (Int) -> Double = { if (it % 2 == 0) 980.0 else 1020.0 }): UiState {
        var s: UiState? = null
        for (i in range) {
            onPacket(i * 1000L, HrsPacket(60, Contact.DETECTED, intArrayOf((rr(i) * 1024 / 1000).toInt())))
            s = tick(i * 1000L)
        }
        return s!!
    }

    @Test fun theLiveValueMatchesTheSessionsOwnRmssd() {
        val e = engine()
        assertNull(e.beats(1..20).rmssd)
        val live = e.beats(21..50).rmssd!!
        assertEquals(e.snapshot(50_000).rmssd!!, live, 1e-9)
        assertEquals(40.0, live, 1.0)
    }

    @Test fun aRejectedBeatAddsNoDifference() {
        val e = engine()
        val live = e.beats(1..50) { if (it == 40) 1600.0 else if (it % 2 == 0) 980.0 else 1020.0 }.rmssd!!
        assertEquals(40.0, live, 1.0)
    }

    @Test fun aLostSignalHidesTheValue() {
        val e = engine()
        e.beats(1..50)
        assertNull(e.tick(56_000).rmssd)
    }
}
