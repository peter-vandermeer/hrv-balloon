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

    @Test fun theTraceStartsWithTheFirstFullWindowAndFollowsTheLiveValue() {
        val e = engine()
        val live = e.beats(1..100).rmssd!!
        val trace = e.snapshot(100_000).rmssdTrace
        assertEquals(21, trace.size)   // t = 0, 5, ... 100 s
        val first = trace.indexOfFirst { it != null }
        assertEquals(true, first * RmssdTrace.STEP_MS in 60_000..65_000)
        assertEquals(true, trace.drop(first).all { it != null })
        assertEquals(live, trace.last()!!, 1e-9)
    }

    @Test fun theTraceIsEmptyWhileTheSignalIsLostOrTheAppIsAway() {
        val e = engine()
        e.beats(1..80)
        e.tick(90_000)
        assertNull(e.snapshot(90_000).rmssdTrace.last())
        val away = engine()
        away.beats(1..80)
        away.pause(80_500)
        away.beats(81..90)
        val trace = away.snapshot(90_000).rmssdTrace
        assertEquals(listOf(true, false, false), trace.takeLast(3).map { it != null })
    }

    @Test fun aTraceSurvivesItsFileAndTheLastSaveCounts() {
        val text = RmssdTrace.row(7, listOf(null, 41.5)) + "\n" + "garbage\n" + RmssdTrace.row(8, listOf(30.0)) + "\n" + RmssdTrace.row(7, listOf(null, 41.5, null, 44.25))
        assertEquals(mapOf(7L to listOf(null, 41.5, null, 44.25), 8L to listOf(30.0)), RmssdTrace.parse(text))
        assertEquals(emptyMap<Long, List<Double?>>(), RmssdTrace.parse(""))
    }

    @Test fun aLostSignalHidesTheValue() {
        val e = engine()
        e.beats(1..50)
        assertNull(e.tick(56_000).rmssd)
    }
}
