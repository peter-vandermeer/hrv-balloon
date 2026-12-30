package com.hrvballoon

import com.hrvballoon.core.STAR_SLOT_MS
import com.hrvballoon.core.SessionRecord

/** After a session: other balloon limits worth trying, because nearly every possible star was earned ([harder]) or none. */
data class LimitAdvice(val harder: Boolean, val floorBpm: Int, val ceilingBpm: Int, val stars: Int, val possible: Int) {
    val difficulty get() = Difficulty.entries.firstOrNull { it.floorBpm == floorBpm && it.ceilingBpm == ceilingBpm }

    companion object {
        /** Shorter sessions say too little. */
        const val MIN_VALID_MS = 5 * 60_000L
        const val NEARLY_ALL = 0.85
        private const val STEP = 3
        private const val MIN_CEILING = Settings.MIN_GAP
        private const val MAX_CEILING = Settings.MAX_CEILING

        /** Null when the stars fit the limits, for a search (its rate varies), or when the limits cannot go further. */
        fun of(r: SessionRecord, floor: Int, ceiling: Int): LimitAdvice? {
            if (r.isSearch || r.validMs < MIN_VALID_MS) return null
            val possible = (r.validMs / STAR_SLOT_MS).toInt()   // one star per slot, and only while there is a live estimate
            val stars = r.stars.coerceAtMost(possible)
            return when {
                stars >= NEARLY_ALL * possible -> harder(floor, ceiling)?.let { (f, c) -> LimitAdvice(true, f, c, stars, possible) }
                stars == 0 -> easier(floor, ceiling)?.let { (f, c) -> LimitAdvice(false, f, c, stars, possible) }
                else -> null
            }
        }

        /** The next preset up, or beyond them a higher ceiling. */
        private fun harder(floor: Int, ceiling: Int): Pair<Int, Int>? =
            Difficulty.entries.firstOrNull { it.ceilingBpm > ceiling && it.floorBpm >= floor }?.let { it.floorBpm to it.ceilingBpm }
                ?: (floor to minOf(ceiling + STEP, MAX_CEILING)).takeIf { it.second > ceiling }

        /** The next preset down, or below them a lower ceiling, taking the lift with it to keep their gap. */
        private fun easier(floor: Int, ceiling: Int): Pair<Int, Int>? =
            Difficulty.entries.lastOrNull { it.ceilingBpm < ceiling && it.floorBpm <= floor }?.let { it.floorBpm to it.ceilingBpm }
                ?: maxOf(ceiling - STEP, MIN_CEILING).takeIf { it < ceiling }?.let { minOf(floor, it - Settings.MIN_GAP) to it }
    }
}
