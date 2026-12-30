package com.hrvballoon.core

/**
 * The limits a session was played at: the heart-rate swing (bpm) that lifts the balloon and the one that takes it to the top.
 * Kept in their own file, one `start_ms,floor,ceiling` line per save, the last line of a session counting.
 */
data class BalloonLimits(val floorBpm: Int, val ceilingBpm: Int) {
    companion object {
        fun row(startMs: Long, l: BalloonLimits) = "$startMs,${l.floorBpm},${l.ceilingBpm};"

        /** Session start to its limits; a line that is unreadable or lacks its closing `;` (cut off) is skipped. */
        fun parse(text: String): Map<Long, BalloonLimits> = text.lines().mapNotNull { line ->
            val v = line.takeIf { it.endsWith(";") }?.dropLast(1)?.split(",")?.takeIf { it.size == 3 } ?: return@mapNotNull null
            val start = v[0].toLongOrNull() ?: return@mapNotNull null
            val floor = v[1].toIntOrNull() ?: return@mapNotNull null
            val ceiling = v[2].toIntOrNull() ?: return@mapNotNull null
            if (floor < 0 || ceiling <= floor) null else start to BalloonLimits(floor, ceiling)
        }.toMap()
    }
}
