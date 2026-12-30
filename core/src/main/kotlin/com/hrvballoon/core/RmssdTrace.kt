package com.hrvballoon.core

/**
 * The live [RollingRmssd] over a session, one value every [STEP_MS] from t = 0; null while the first window is not full yet,
 * the signal is lost, or the app is away. Kept in its own file, one `start_ms,v;v;;v` line per save, the last line of a session counting.
 */
object RmssdTrace {
    const val STEP_MS = 5_000L

    fun row(startMs: Long, values: List<Double?>) = "$startMs," + values.joinToString(";") { it?.let(SessionHistory::f) ?: "" }

    /** Session start to its values; an unreadable line is skipped. */
    fun parse(text: String): Map<Long, List<Double?>> = text.lines().mapNotNull { line ->
        val start = line.substringBefore(",", "").toLongOrNull() ?: return@mapNotNull null
        start to line.substringAfter(",").split(";").map { it.toDoubleOrNull()?.takeIf { v -> v.isFinite() && v >= 0 } }
    }.toMap()
}
