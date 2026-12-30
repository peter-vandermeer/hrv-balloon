package com.hrvballoon.core

/**
 * RMSSD over the last [WINDOW_MS], for the live display. It is fed the successive differences [SummaryAccumulator] accepts,
 * so the artifact filter and the chain breaks are those of the session's own RMSSD.
 */
class RollingRmssd {
    private val diffs = ArrayList<DoubleArray>()   // end time of the later beat, difference in ms
    private var firstMs = Double.NaN

    fun add(tMs: Double, diffMs: Double) {
        if (firstMs.isNaN()) firstMs = tMs
        diffs += doubleArrayOf(tMs, diffMs)
    }

    /** Null until [MIN_DIFFS] differences lie in the window ending at [nowMs]: fewer cover too few breaths. */
    fun at(nowMs: Double): Double? {
        diffs.removeAll { it[0] <= nowMs - WINDOW_MS }   // a re-anchored clock can stamp beats out of order, so not only the head
        return if (diffs.size < MIN_DIFFS) null else rmssdOf(diffs.sumOf { it[1] * it[1] }, diffs.size)
    }

    /** A whole window has passed since the first difference: before that, [at] covers less than its 60 s. */
    fun fullAt(nowMs: Double) = nowMs - firstMs >= WINDOW_MS

    companion object {
        const val WINDOW_MS = 60_000.0
        const val MIN_DIFFS = 30
    }
}
