package com.hrvballoon

import com.hrvballoon.core.STAR_SLOT_MS
import com.hrvballoon.core.SessionRecord

/** After a session: another sky ceiling worth trying, because nearly every possible star was earned ([harder]) or none. */
data class LimitAdvice(val harder: Boolean, val ceilingBpm: Int, val stars: Int, val possible: Int) {
    companion object {
        /** Shorter sessions say too little. */
        const val MIN_VALID_MS = 5 * 60_000L
        const val NEARLY_ALL = 0.85
        private const val STEP = 3

        /** Null when the stars fit the ceiling, for a search (its rate varies), or when the ceiling cannot go further. */
        fun of(r: SessionRecord, ceiling: Int): LimitAdvice? {
            if (r.isSearch || r.validMs < MIN_VALID_MS) return null
            val possible = (r.validMs / STAR_SLOT_MS).toInt()   // one star per slot, and only while there is a live estimate
            val stars = r.stars.coerceAtMost(possible)
            val harder = stars >= NEARLY_ALL * possible
            if (!harder && stars > 0) return null
            val next = (if (harder) ceiling + STEP else ceiling - STEP).coerceIn(Settings.MIN_CEILING, Settings.MAX_CEILING)
            return if (next == ceiling) null else LimitAdvice(harder, next, stars, possible)
        }
    }
}
