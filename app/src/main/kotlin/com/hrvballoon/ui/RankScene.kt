package com.hrvballoon.ui

import com.hrvballoon.Difficulty
import com.hrvballoon.core.BalloonLimits
import com.hrvballoon.core.RfSearch
import com.hrvballoon.core.RmssdTrace
import com.hrvballoon.core.SessionRecord
import com.hrvballoon.core.Trend
import com.hrvballoon.core.TrendPeriod
import com.hrvballoon.core.rfFit
import java.time.Instant
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Random
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** All sessions, star rankings, trend and results card: violet night sky with twinkling stars over rolling hills, 4×6 pixel font. */
class RankScene(val w: Int, val h: Int, private val t: SceneText, seed: Long = 11, private val zone: ZoneId? = null) {
    private val background = IntArray(w * h)
    private val frame = IntArray(w * h)
    private var clipTop = 0   // rows [put] may touch: the scrolled list stays inside its panel
    private var clipBottom = h
    internal val twinkles: List<IntArray>   // x, y, phase; internal for the tests
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val fullFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    init {
        val rnd = Random(seed)
        val groundY = (h * 0.86).toInt()
        for (y in 0 until groundY) {
            val f = y.toDouble() / groundY * (NIGHT.size - 1)
            val i = f.toInt().coerceAtMost(NIGHT.size - 2)
            val frac = f - i
            val blend = ((frac - 0.4) * 80).coerceIn(0.0, 16.0)
            for (x in 0 until w) background[y * w + x] = if (blend > BAYER[(y and 3) * 4 + (x and 3)]) NIGHT[i + 1] else NIGHT[i]
        }
        val ridge = ridge(rnd, h * 0.14, groundY - h * 0.10, groundY)
        for (x in 0 until w) for (y in ridge[x] until groundY) background[y * w + x] = if (y == ridge[x]) RIDGE_EDGE else RIDGE
        for (y in groundY until h) for (x in 0 until w) background[y * w + x] = GROUND
        // Sky only: below the text block (never inside letters) and above the ridge. Bounded draw, so a window too
        // short to have such a band simply gets no twinkles.
        val skyBelowText = ((groundY * 0.9).toInt() - TEXT_BOTTOM).coerceAtLeast(1)
        twinkles = (1..2048).asSequence().map { intArrayOf(rnd.nextInt(w), TEXT_BOTTOM + rnd.nextInt(skyBelowText), rnd.nextInt(3)) }
            .filter { it[1] < ridge[it[0]] - 1 }.take(32).toList()
    }

    private val listBottom get() = (h - 36).coerceAtLeast(LIST_TOP)

    /** How far the ALL list of [count] sessions scrolls, in px. */
    fun maxScroll(count: Int) = (count * ROW_H - (listBottom - LIST_TOP)).coerceAtLeast(0)

    /** Which session of the ALL list a logical y hits at [scroll], or -1. */
    fun allRowAt(y: Int, scroll: Int, count: Int): Int =
        if (y !in LIST_TOP until listBottom) -1 else ((y - LIST_TOP + scroll) / ROW_H).takeIf { it in 0 until count } ?: -1

    /** Something to tap on the drawn page: [index] is the tab, the period or the row, by [kind]. Bounds are logical, right and bottom exclusive. */
    class Area(val kind: Kind, val index: Int, val left: Int, val top: Int, val right: Int, val bottom: Int)
    enum class Kind { TAB, PERIOD, SESSION, CARD_HELP }

    /** What can be tapped on a page listing [count] sessions, or on a [card]; the same places as [tabAt], [chipAt], [allRowAt], [rowAt] and [helpAt]. */
    fun areas(tab: Int, card: Boolean, count: Int, scroll: Int): List<Area> {
        if (card) return listOf(Area(Kind.CARD_HELP, 0, w - 28, 0, w, 22))
        val tabs = (0..2).map { Area(Kind.TAB, it, (it * w + 2) / 3, 0, ((it + 1) * w + 2) / 3, 17) }
        fun chipX(i: Int) = 4 + (i * (w - 8) + 3) / 4
        return tabs + when (tab) {
            TREND -> PERIODS.indices.map { Area(Kind.PERIOD, it, chipX(it), 17, chipX(it + 1), 38) }
            HISTORY -> (0 until count).map { it to LIST_TOP + it * ROW_H - scroll }
                .filter { (_, top) -> top + ROW_H > LIST_TOP && top < listBottom }
                .map { (i, top) -> Area(Kind.SESSION, i, 4, maxOf(top, LIST_TOP), w - 4, minOf(top + ROW_H, listBottom)) }
            else -> (0 until minOf(count, MAX_ROWS)).map { Area(Kind.SESSION, it, 4, 30 + it * ROW_H, w - 4, 30 + (it + 1) * ROW_H) }
        }
    }

    /** The ALL page: every session, newest first, scrolled by [scroll] px; a resonance search shows its result in place of HRV and stars. */
    fun renderAll(records: List<SessionRecord>, highlight: Int, scroll: Int, timeMs: Long): IntArray {
        backdrop(timeMs)
        val bottom = minOf(listBottom, LIST_TOP + maxOf(records.size, 3) * ROW_H)
        surface(4, 17, w - 4, bottom, SURFACE)
        clipTop = LIST_TOP
        clipBottom = bottom
        for (i in records.indices) {
            val top = LIST_TOP + i * ROW_H - scroll
            if (top >= bottom) break
            if (top + ROW_H <= LIST_TOP) continue
            val r = records[i]
            val y = top + (ROW_H - PixelFont.H) / 2
            val color = if (i == highlight) HIGHLIGHT else TEXT
            if (i == highlight) surface(5, top, w - 5, top + ROW_H - 1, SELECTION)
            if (r.isSearch) {
                val found = when (r.kind) {
                    SessionRecord.KIND_RF_SEARCH -> String.format(Locale.ROOT, t.resonance, r.rateBpm)
                    SessionRecord.KIND_RF_NO_PEAK -> t.noClearPeak
                    else -> t.unfinished
                }
                rightText(w - 12, y, found, if (r.kind == SessionRecord.KIND_RF_SEARCH) HIGHLIGHT else DIM)
                date(8, y, r, color, w - 12 - PixelFont.width(found))
            } else {
                date(8, y, r, color, w - 42 - HRV_W)
                rightText(w - 12, y, "*${r.stars}", color)
                rightText(w - 42, y, hrv(r), color)
            }
            surface(8, top + ROW_H - 1, w - 8, top + ROW_H, SEPARATOR)
        }
        clipTop = 0
        clipBottom = h
        surface(0, 0, w, 17, SURFACE)
        tabs(HISTORY, timeMs)
        text(8, 20, t.colSession, DIM)
        rightText(w - 42, 20, t.colRmssd, DIM)
        rightText(w - 12, 20, t.colStars, DIM)
        surface(8, 28, w - 8, 29, SEPARATOR)
        val max = maxScroll(records.size)
        if (max > 0) {   // where the list stands, along its right edge
            val track = bottom - LIST_TOP
            val thumb = (track * track / (records.size * ROW_H)).coerceIn(minOf(8, track), track)
            val top = LIST_TOP + (track - thumb) * scroll.coerceIn(0, max) / max
            surface(w - 7, top, w - 5, top + thumb, DIM)
        }
        if (records.isEmpty()) text(centred(t.noSessions), 52, t.noSessions, DIM) else text(centred(t.tapRow), h - 30, t.tapRow, DIM)
        text(centred(t.tapClose), h - 20, t.tapClose, DIM)
        return frame
    }

    private fun at(r: SessionRecord) = Instant.ofEpochMilli(r.startMs).atZone(zone ?: ZoneId.systemDefault())

    /** The session's date, and its time unless a narrow screen has no room for it before [end]. */
    private fun date(x: Int, y: Int, r: SessionRecord, color: Int, end: Int) {
        val whenAt = at(r)
        val day = dateFmt.format(whenAt)
        val time = " " + timeFmt.format(whenAt)
        text(x, y, day, color)
        if (x + PixelFont.width(day + time) + PixelFont.ADVANCE <= end) text(x + day.length * PixelFont.ADVANCE, y, time, DIM)
    }

    private fun hrv(r: SessionRecord) = r.rmssd?.roundToInt()?.coerceAtMost(999)?.toString() ?: "--"

    /**
     * The RANKS page. Returns the scene's reused framebuffer — valid until the next call. [highlight] = index to mark, or -1;
     * a highlighted session below the visible rows is pinned as an extra row. [blink] off honours reduced motion.
     */
    fun render(records: List<SessionRecord>, highlight: Int, timeMs: Long, hasUnranked: Boolean = false, blink: Boolean = true): IntArray {
        backdrop(timeMs)
        surface(0, 0, w, 17, SURFACE)
        tabs(RANKS, timeMs)
        val shown = records.take(MAX_ROWS).withIndex().toMutableList()
        val pinned = highlight >= MAX_ROWS && highlight < records.size
        if (pinned) shown += IndexedValue(highlight, records[highlight])
        val tableBottom = if (shown.isEmpty()) 88 else 30 + (shown.size + if (pinned) 1 else 0) * ROW_H
        surface(4, 17, w - 4, tableBottom + 1, SURFACE)
        text(8, 20, "#", DIM)
        text(30, 20, t.colSession, DIM)
        rightText(w - 42, 20, t.colRmssd, DIM)
        rightText(w - 12, 20, t.colStars, DIM)
        surface(8, 28, w - 8, 29, SEPARATOR)
        if (records.isEmpty()) {
            val msg = if (hasUnranked) t.noRanked else t.noSessions
            text(centred(msg), 60, msg, DIM)
            if (hasUnranked) text(centred(t.minToRank), 70, t.minToRank, DIM)
        }
        val marker = !blink || (timeMs / 400) % 2 == 0L
        if (pinned) text(8, 30 + MAX_ROWS * ROW_H + 5, "...", DIM)
        for ((slot, iv) in shown.withIndex()) {
            val (i, r) = iv
            val rowTop = 30 + (if (slot < MAX_ROWS) slot else slot + 1) * ROW_H
            val y = rowTop + (ROW_H - PixelFont.H) / 2
            val color = if (i == highlight) HIGHLIGHT else TEXT
            if (i == highlight) surface(5, rowTop, w - 5, rowTop + ROW_H - 1, SELECTION)
            if (i == highlight && marker) text(1, y, ">", HIGHLIGHT)
            text(8, y, compactCount(i + 1), color)
            rightText(w - 12, y, "*${r.stars}", color)
            rightText(w - 42, y, hrv(r), color)
            date(30, y, r, DIM, w - 42 - HRV_W)
        }
        if (records.isNotEmpty()) text(centred(t.rmssdNote), tableBottom + 6, t.rmssdNote, DIM)
        text(centred(t.tapRow), h - 30, t.tapRow, DIM)
        text(centred(t.tapClose), h - 20, t.tapClose, DIM)
        return frame
    }

    /**
     * End-of-session card. Training: hero star count (2×), the balloon limits it was played at (when saved), star rank, lifetime total and date.
     * Search: the found rate as hero only when converged, "no clear peak" with the rate the search kept, or an honest "incomplete";
     * then the probe chart. [offer]: the card ends with "tap to use" its rate.
     */
    fun renderResult(
        r: SessionRecord, rankPos: Int, total: Int, best: SessionRecord?, timeMs: Long, lifetimeStars: Int,
        offer: Boolean = r.kind == SessionRecord.KIND_RF_SEARCH,
        week: Trend? = null,
    ): IntArray {
        backdrop(timeMs)
        surface(0, 0, w, 17, SURFACE)
        val limits = r.limits?.takeUnless { r.isSearch }?.let(::limitsLine)
        val dy = if (limits != null) LIMITS_H else 0   // the line pushes the rest of the card down
        surface(4, 18, w - 4, 47 + dy, SURFACE)
        text(centred(t.sessionDone), 8, t.sessionDone, titleColor(timeMs))
        drawQuestion(w - 12, 8, TEXT, SURFACE) { x, y, c -> put(x, y, c) }
        if (r.isSearch) {
            val converged = r.kind == SessionRecord.KIND_RF_SEARCH
            val noPeak = r.kind == SessionRecord.KIND_RF_NO_PEAK
            val hero = when {
                converged -> String.format(Locale.ROOT, t.resonance, r.rateBpm)
                noPeak -> t.noClearPeak
                r.probes.size < 3 -> t.noEstimate
                else -> String.format(Locale.ROOT, t.bestSoFar, r.rateBpm)
            }
            text(centred(hero, 2), 22, hero, if (converged) HIGHLIGHT else DIM, 2)
            // Only what the hero and the chart cannot show: the rate a no-peak search kept and where it came from.
            val sub = when {
                noPeak -> String.format(Locale.ROOT, if (r.rfEstimateBpm != null) t.estimateRate else t.startRate, r.rateBpm)
                r.probes.isEmpty() -> t.noProbes
                else -> null
            }
            sub?.let { text(centred(it), 38, it, DIM) }
            probeChart(r, converged)
            rmssdPanel(r, PANEL_BOTTOM, if (offer) h - 32 else h - 22)
            if (offer) {
                val use = String.format(Locale.ROOT, t.tapToUse, r.rateBpm)
                text(centred(use), h - 30, use, HIGHLIGHT)
                text(centred(t.backToSkip), h - 20, t.backToSkip, DIM)
            } else text(centred(t.tapForRanks), h - 20, t.tapForRanks, DIM)
        } else {
            val stars = String.format(Locale.ROOT, t.stars, r.stars)
            val scale = if (PixelFont.width(stars) * 2 <= w - 8) 2 else 1
            text(centred(stars, scale), 22, stars, HIGHLIGHT, scale)
            val line = when {
                !r.ranked -> t.notRanked
                rankPos == 1 -> if (total > 1) String.format(Locale.ROOT, t.mostStars, total) else t.firstSession
                else -> String.format(Locale.ROOT, t.rankOf, rankPos, total)
            }
            limits?.let { text(centred(it), 38, it, TEXT) }
            text(centred(line), 38 + dy, line, if (!r.ranked) DIM else if (rankPos == 1) HIGHLIGHT else TEXT)
            val stats = r.meanShape?.let { String.format(Locale.ROOT, t.rhythm, (it * 100).roundToInt()) }
            val coherence = r.coherence?.takeIf { week != null }
            val bottom = (if (coherence != null) STRIP_PANEL_BOTTOM else if (stats != null) 98 else 82) + dy
            surface(4, 48 + dy, w - 4, bottom, SURFACE)
            rmssdPanel(r, bottom, h - 22)
            val lifetime = String.format(Locale.ROOT, t.lifetime, lifetimeStars)
            text(centred(lifetime), 54 + dy, lifetime, TEXT)
            val whenAt = fullFmt.format(at(r))
            text(centred(whenAt), 70 + dy, whenAt, DIM)
            stats?.let { text(centred(it), 86 + dy, it, TEXT) }
            if (coherence != null) strip(coherence, week!!, dy)
            text(centred(t.tapForRanks), h - 20, t.tapForRanks, DIM)
        }
        return frame
    }

    /** "EASY:  LIFT 1  CEILING 6", or only the limits when they are no level's. */
    private fun limitsLine(l: BalloonLimits): String {
        val line = String.format(Locale.ROOT, t.limits, l.floorBpm, l.ceilingBpm)
        return Difficulty.of(l.floorBpm, l.ceilingBpm)?.let { String.format(Locale.ROOT, t.limitsLevel, t.levels[it.ordinal], line) } ?: line
    }

    /** The whole session's RMSSD on its own plate under the card, always with the condition it was measured in, then its graph, ending above [limit]; nothing when there is none. */
    private fun rmssdPanel(r: SessionRecord, cardBottom: Int, limit: Int) {
        val line = String.format(Locale.ROOT, t.rmssd, (r.rmssd ?: return).roundToInt())
        val top = cardBottom + 1
        surface(4, top, w - 4, top + 30, SURFACE)
        text(centred(line, 2), top + 5, line, TEXT, 2)
        text(centred(t.paced), top + 21, t.paced, DIM)
        rmssdGraph(r, top + 31, limit)
    }

    /**
     * The rolling 60 s RMSSD against session time, on a scale that fits it (tens, at least 20 ms); the time before the first
     * full window and any signal loss stay empty. Left out without two values, or on a screen too short for it.
     */
    private fun rmssdGraph(r: SessionRecord, top: Int, limit: Int) {
        val values = r.rmssdTrace.filterNotNull()
        val plotTop = top + 14
        val base = minOf(plotTop + RMSSD_PLOT_H, limit - 21)
        if (values.size < 2 || r.durationMs <= 0 || base - plotTop < RMSSD_PLOT_MIN_H) return
        surface(4, top - 1, w - 4, base + 21, SURFACE)
        text(centred(t.rmssdGraph), top + 3, t.rmssdGraph, DIM)
        val lo = floor(values.min() / 10).toInt() * 10
        val hi = maxOf(lo + 20, ceil(values.max() / 10).toInt() * 10)
        val x1 = w - 12
        fun xOf(ms: Long) = PLOT_X + (ms.toDouble() / r.durationMs * (x1 - PLOT_X)).roundToInt().coerceAtMost(x1 - PLOT_X)
        fun yOf(v: Double) = base - ((v - lo) / (hi - lo) * (base - plotTop)).roundToInt()
        for (v in listOf(lo, (lo + hi) / 2, hi)) {
            for (x in PLOT_X..x1) if (v == lo || (x - PLOT_X) % 4 == 0) put(x, yOf(v.toDouble()), SEPARATOR)
            rightText(PLOT_X - 3, yOf(v.toDouble()) - 3, "$v", DIM)
        }
        val minutes = r.durationMs / 60_000
        val step = longArrayOf(1, 2, 5, 10, 15, 30, 60).firstOrNull { minutes / it <= 5 } ?: (minutes / 5)
        for (m in 0..minutes step step) {
            val x = xOf(m * 60_000)
            put(x, base + 1, SEPARATOR); put(x, base + 2, SEPARATOR)
            "$m".let { text(x - PixelFont.width(it) / 2, base + 5, it, DIM) }
        }
        text((PLOT_X + x1 - PixelFont.width(t.axisMinutes)) / 2, base + 14, t.axisMinutes, DIM)
        var prev: Pair<Int, Int>? = null
        for ((i, v) in r.rmssdTrace.withIndex()) {
            val at = v?.let { xOf(i * RmssdTrace.STEP_MS) to yOf(it) }
            val from = prev
            if (at != null) {
                if (from == null || at.first == from.first) surface(at.first, minOf(at.second, from?.second ?: at.second), at.first + 1, maxOf(at.second, from?.second ?: at.second) + 1, HIGHLIGHT)
                else segment(from.first, from.second, at.first, at.second, HIGHLIGHT)
            }
            prev = at
        }
    }

    /** The tab row: ALL, RANKS and TREND, sharing the title bar; the active one in the drifting title colour, underlined. */
    private fun tabs(active: Int, timeMs: Long) {
        for ((i, label) in listOf(t.tabAll, t.tabBest, t.tabTrend).withIndex()) {
            val x = i * w / 3 + (w / 3 - PixelFont.width(label)) / 2
            text(x, 5, label, if (i == active) titleColor(timeMs) else DIM)
            if (i == active) surface(x, 13, x + PixelFont.width(label), 14, titleColor(timeMs))
        }
    }

    /** Training card: the session's coherence, then seven day bars (0-6 scale, the last day highlighted, a dash for no practice), initials and the week's median. */
    private fun strip(coherence: Double, week: Trend, dy: Int) {
        val base = STRIP_BASE + dy
        val line = String.format(Locale.ROOT, t.coherence, coherence)
        text(centred(line), COH_Y + dy, line, TEXT)
        val left = (w - (7 * STRIP_PITCH - STRIP_GAP)) / 2
        for ((i, bin) in week.bins.withIndex()) {
            val x = left + i * STRIP_PITCH
            val today = i == week.bins.lastIndex
            val v = bin.value
            if (v == null) surface(x + 4, base - 1, x + 8, base, DIM)
            else surface(x, base - stripBarHeight(v), x + STRIP_BAR, base, if (today) HIGHLIGHT else BAR)
            val initial = t.dayInitials[bin.start.dayOfWeek.value - 1].toString()
            text(x + (STRIP_BAR - PixelFont.width(initial)) / 2, base + 3, initial, if (today) HIGHLIGHT else DIM)
        }
        week.median?.let { String.format(Locale.ROOT, t.weekMedian, it).let { m -> text(centred(m), base + 13, m, TEXT) } }
    }

    /** Bar height in px for a coherence on the fixed 0-6 scale; a day with practice is at least 2 px, so it never looks like the 1 px dash. */
    internal fun stripBarHeight(v: Double) = maxOf(2, (v.coerceIn(0.0, MAX_COHERENCE) / MAX_COHERENCE * STRIP_H).roundToInt())

    /**
     * The TREND page: tabs, period chips, headline, days practised, the previous period's median when there is one, and the chart
     * on a fixed 0-6 scale (days without practice are gaps). 7D/14D/30D: a mark per day (30D adds the rolling 7-day median as a line);
     * 1Y: 52 weekly bars with month initials.
     */
    fun renderTrend(trend: Trend, period: TrendPeriod, timeMs: Long): IntArray {
        backdrop(timeMs)
        surface(0, 0, w, 17, SURFACE)
        tabs(TREND, timeMs)
        val cell = (w - 8) / 4
        for (i in PERIODS.indices) {
            val p = PERIODS[i]
            val label = t.periods[i]
            if (p == period) surface(4 + i * cell, CHIP_TOP, 4 + (i + 1) * cell, CHIP_BOTTOM, SELECTION)
            text(4 + i * cell + (cell - PixelFont.width(label)) / 2, CHIP_TOP + 5, label, if (p == period) HIGHLIGHT else DIM)
        }
        if (trend.daysPractised == 0) {
            surface(4, 40, w - 4, 70, SURFACE)
            text(centred(t.noCoherence), 52, t.noCoherence, DIM)
        } else {
            surface(4, 40, w - 4, TREND_PANEL_BOTTOM, SURFACE)
            val head = String.format(Locale.ROOT, t.median, trend.median)
            text(centred(head, 2), 44, head, HIGHLIGHT, 2)
            val days = String.format(Locale.ROOT, t.daysOf, trend.daysPractised, period.days)
            text(centred(days), 62, days, TEXT)
            trend.previousMedian?.let { String.format(Locale.ROOT, t.prev, period.days, it).let { s -> text(centred(s), 72, s, DIM) } }
            trendChart(trend, period)
        }
        text(centred(t.tapPeriod), h - 30, t.tapPeriod, DIM)
        text(centred(t.tapClose), h - 20, t.tapClose, DIM)
        return frame
    }

    private fun trendChart(trend: Trend, period: TrendPeriod) {
        val left = PLOT_X
        val pw = w - 10 - left
        fun yOf(v: Double) = TREND_BASE - (v.coerceIn(0.0, MAX_COHERENCE) / MAX_COHERENCE * TREND_H).roundToInt()
        for (g in 0..6 step 2) {
            for (x in left..left + pw) if (g == 0 || (x - left) % 4 == 0) put(x, yOf(g.toDouble()), SEPARATOR)
            rightText(left - 3, yOf(g.toDouble()) - 3, "$g", DIM)
        }
        val bins = trend.bins
        val n = bins.size
        if (period == TrendPeriod.Y1) {
            fun x0(i: Int) = left + i * pw / n
            for ((i, b) in bins.withIndex()) b.value?.let { surface(x0(i), minOf(yOf(it), TREND_BASE - 1), maxOf(x0(i) + 1, x0(i + 1) - 1), TREND_BASE, BAR) }
            for ((i, b) in bins.withIndex()) {
                val month = b.start.monthValue
                val changed = if (i > 0) bins[i - 1].start.monthValue != month else bins[1].start.monthValue == month && bins[2].start.monthValue == month
                if (changed) text(x0(i), TREND_BASE + 5, t.monthInitials[month - 1].toString(), DIM)
            }
            return
        }
        fun cx(i: Int) = left + (2 * i + 1) * pw / (2 * n)
        trend.rolling?.let { r ->
            for (i in r.indices) {
                val v = r[i] ?: continue
                val prev = r.getOrNull(i - 1)
                if (prev == null) put(cx(i), yOf(v), HIGHLIGHT) else segment(cx(i - 1), yOf(prev), cx(i), yOf(v), HIGHLIGHT)
            }
        }
        val mark = if (n <= 14) 3 else 2
        for ((i, b) in bins.withIndex()) {
            b.value?.let { surface(cx(i) - mark / 2, yOf(it) - mark / 2, cx(i) - mark / 2 + mark, yOf(it) - mark / 2 + mark, BAR) }
            if (n <= 14) {
                val initial = t.dayInitials[b.start.dayOfWeek.value - 1].toString()
                text(cx(i) - PixelFont.width(initial) / 2, TREND_BASE + 5, initial, DIM)
            } else if (b.start.dayOfWeek == DayOfWeek.MONDAY) for (y in TREND_BASE + 1..TREND_BASE + 3) put(cx(i), y, SEPARATOR)
        }
    }

    /** One pixel thick line from column [x0] to [x1] (> x0), filling any steep step so it has no gaps. */
    private fun segment(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
        fun at(x: Double) = y0 + (y1 - y0) * ((x - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
        for (x in x0..x1) {
            val a = at(x - 0.5).roundToInt()
            val b = at(x + 0.5).roundToInt()
            for (y in minOf(a, b)..maxOf(a, b)) put(x, y, c)
        }
    }

    /**
     * Score against rate on a fixed 4–7 /min axis: a point per probe (best: diamond, failed: hollow), the bump [rfFit] puts
     * through them with a dithered band of ± [RfSearch.NOISE_SD] in ln score, and a dashed line at the reported rate,
     * [CARET] once converged. The reported rate is the fitted centre pulled toward the start, so it can sit off the curve's top.
     */
    private fun probeChart(r: SessionRecord, converged: Boolean) {
        if (r.probes.isEmpty()) return
        surface(4, 48, w - 4, PANEL_BOTTOM, SURFACE)
        val fit = rfFit(r.probes)
        val rates = r.probes.map { it.first } + r.rateBpm
        val lo = minOf(4.0, floor(rates.min() * 2) / 2)
        val hi = maxOf(7.0, ceil(rates.max() * 2) / 2)
        val x1 = w - 12
        fun xOf(rate: Double) = PLOT_LEFT + ((rate - lo) / (hi - lo) * (x1 - PLOT_LEFT)).roundToInt()
        fun rateAt(x: Int) = lo + (x - PLOT_LEFT).toDouble() / (x1 - PLOT_LEFT) * (hi - lo)
        val span = if (fit == null) IntRange.EMPTY
            else xOf(maxOf(lo, r.probes.minOf { it.first } - 0.5))..xOf(minOf(hi, r.probes.maxOf { it.first } + 0.5))
        val band = exp(RfSearch.NOISE_SD)
        val bestScore = r.probes.maxOf { it.second }
        val top = if (bestScore <= 0) 1.0 else niceTop(maxOf(bestScore, span.maxOfOrNull { fit!!.scoreAt(rateAt(it)) * band } ?: 0.0))
        fun yOf(score: Double) = PLOT_BASE - (score / top * (PLOT_BASE - PLOT_TOP)).roundToInt()
        fun plot(x: Int, y: Int, c: Int) { if (y in PLOT_TOP until PLOT_BASE) put(x, y, c) }

        for (x in PLOT_LEFT..x1) {
            if ((x - PLOT_LEFT) % 4 == 0) { put(x, PLOT_TOP, SEPARATOR); put(x, (PLOT_TOP + PLOT_BASE) / 2, SEPARATOR) }
            put(x, PLOT_BASE, SEPARATOR)
        }
        for (k in 0..((hi - lo) * 2).roundToInt()) xOf(lo + k * 0.5).let { put(it, PLOT_BASE + 1, SEPARATOR); put(it, PLOT_BASE + 2, SEPARATOR) }
        if (fit != null) {
            for (x in span) {
                val s = fit.scoreAt(rateAt(x))
                for (y in yOf(s * band)..yOf(s / band)) if ((x + y) % 2 == 0) plot(x, y, SEPARATOR)
            }
            var prev = 0
            for (x in span) {
                val y = yOf(fit.scoreAt(rateAt(x)))
                // One pixel thick without gaps: a steep step fills the column back to the previous one.
                val run = if (x == span.first) y..y else if (y > prev) prev + 1..y else y..maxOf(y, prev - 1)
                for (yy in run) plot(x, yy, BAR)
                prev = y
            }
            val mx = xOf(r.rateBpm)
            for (y in PLOT_TOP until PLOT_BASE) if ((y - PLOT_TOP) % 4 < 2) put(mx, y, if (converged) CARET else DIM)
        }
        // In probe order, later on top, except that the best probes go last so a revisit cannot hide the best one's diamond.
        for ((rate, score) in r.probes.sortedBy { it.second == bestScore }) {
            val x = xOf(rate)
            val y = yOf(score)
            when {
                score == bestScore -> { diamond(x, y, 3, SURFACE); diamond(x, y, 2, HIGHLIGHT) }
                score < RfSearch.FLOOR * bestScore -> { surface(x - 2, y - 2, x + 3, y + 3, SURFACE); surface(x - 1, y - 1, x + 2, y + 2, DIM); put(x, y, SURFACE) }
                else -> { surface(x - 2, y - 2, x + 3, y + 3, SURFACE); surface(x - 1, y - 1, x + 2, y + 2, TEXT) }
            }
        }

        for (k in ceil(lo).toInt()..floor(hi).toInt()) "$k".let { text(xOf(k.toDouble()) - PixelFont.width(it) / 2, PLOT_BASE + 5, it, DIM) }
        text((PLOT_LEFT + x1 - PixelFont.width(t.axisRate)) / 2, PLOT_BASE + 14, t.axisRate, DIM)
    }

    /** The smallest of 1, 1.5, 2, 3, 4, 5, 6, 8 × 10^k that is at least [v] > 0. */
    internal fun niceTop(v: Double): Double {
        val p = 10.0.pow(floor(log10(v)))
        return doubleArrayOf(1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).first { it * p >= v * (1 - 1e-9) } * p
    }

    private fun diamond(cx: Int, cy: Int, r: Int, c: Int) {
        for (dy in -r..r) for (dx in -r..r) if (kotlin.math.abs(dx) + kotlin.math.abs(dy) <= r) put(cx + dx, cy + dy, c)
    }

    private fun backdrop(timeMs: Long) {
        System.arraycopy(background, 0, frame, 0, frame.size)
        // Three quiet threads below the text block, clipped on short windows.
        for ((k, c) in AURORA.withIndex()) for (x in 0 until w) {
            val y = TEXT_BOTTOM + 4 + k * 10 + (3 * kotlin.math.sin(timeMs / 3000.0 + x / 28.0 + k)).roundToInt()
            if (y in 0 until h && background[y * w + x] in NIGHT) put(x, y, c)
        }
        for (t in twinkles) if ((timeMs / 300 + t[2]) % 3 != 0L) put(t[0], t[1], if (t[2] == 0) STAR_BRIGHT else STAR_DIM)
    }

    /** The title drifts through four dusk hues, one step every two seconds — a drift, not a flicker. */
    private fun titleColor(timeMs: Long) = TITLE_CYCLE[((timeMs / 2000) % TITLE_CYCLE.size).toInt()]

    /** Large counts remain visibly approximate rather than losing their final digits at the edge. */
    internal fun compactCount(n: Int) = when {
        n < 1_000 -> n.toString()
        n < 1_000_000 -> "${n / 1_000}K+"
        else -> "${n / 1_000_000}M+"
    }

    private fun rightText(right: Int, y: Int, s: String, color: Int) = text(right - PixelFont.width(s), y, s, color)

    private fun surface(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
        for (y in maxOf(0, top) until minOf(h, bottom)) for (x in maxOf(0, left) until minOf(w, right)) put(x, y, color)
    }

    private fun centred(s: String, scale: Int = 1) = (w - PixelFont.width(s) * scale) / 2

    private fun text(x: Int, y: Int, s: String, color: Int, scale: Int = 1) = PixelFont.draw(x, y, s, color, scale) { px, py, c -> put(px, py, c) }

    private fun put(x: Int, y: Int, c: Int) {
        if (x in 0 until w && y in clipTop until clipBottom) frame[y * w + x] = c
    }

    private fun ridge(rnd: Random, amp: Double, base: Double, groundY: Int): IntArray {
        val phase = DoubleArray(3) { rnd.nextDouble() * Math.PI * 2 }
        val k = 0.7 + rnd.nextDouble() * 0.25
        return IntArray(w) { x ->
            val u = x.toDouble() / w * Math.PI * 2
            val wave = 0.62 * kotlin.math.sin(u * k + phase[0]) + 0.28 * kotlin.math.sin(u * k * 2 + phase[1]) + 0.1 * kotlin.math.sin(u * k * 3 + phase[2])
            (base + amp * 0.32 * wave).roundToInt().coerceIn(2, groundY - 1)
        }
    }

    companion object {
        const val HISTORY = 0
        const val RANKS = 1
        const val TREND = 2
        private const val LIST_TOP = 30
        /** Rows are 18 logical px (~45 dp on a 1080-wide phone) so each is a comfortable tap target. */
        const val MAX_ROWS = 7
        const val ROW_H = 18
        private const val TEXT_BOTTOM = 192   // below the pinned row (30 + 8 × ROW_H + glyph)
        // Search chart: score 0 at PLOT_BASE, the axis top at PLOT_TOP; the panel ends above TEXT_BOTTOM.
        private const val PLOT_LEFT = 26
        private const val PLOT_TOP = 64
        private const val PLOT_BASE = 120
        private const val PANEL_BOTTOM = 143
        private const val LIMITS_H = 10   // the line with the balloon limits on the results card
        // Results card strip: 7 bars of STRIP_BAR px every STRIP_PITCH px, 0-6 over STRIP_H px up from STRIP_BASE.
        private const val COH_Y = 102
        private const val STRIP_BAR = 12
        private const val STRIP_GAP = 6
        private const val STRIP_PITCH = STRIP_BAR + STRIP_GAP
        private const val STRIP_H = 24
        private const val STRIP_BASE = 138
        private const val STRIP_PANEL_BOTTOM = 161
        private const val MAX_COHERENCE = 6.0
        // TREND page: chips CHIP_TOP until CHIP_BOTTOM (the hit area is a little larger), the plot's 0 at TREND_BASE and 6 TREND_H px above.
        private const val CHIP_TOP = 19
        private const val CHIP_BOTTOM = 35
        private const val PLOT_X = 24
        private const val TREND_H = 72
        private const val TREND_BASE = 172
        private const val TREND_PANEL_BOTTOM = 190
        private const val RMSSD_PLOT_H = 60
        private const val RMSSD_PLOT_MIN_H = 24
        private val PERIODS = TrendPeriod.values()
        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
        val NIGHT = intArrayOf(0xFF100F29.toInt(), 0xFF1A173C.toInt(), 0xFF27204F.toInt(), 0xFF38275F.toInt(), 0xFF4A316C.toInt(), 0xFF5F3A72.toInt())
        const val RIDGE = 0xFF1C193E.toInt()
        const val RIDGE_EDGE = 0xFF37305F.toInt()
        const val GROUND = 0xFF17382F.toInt()
        const val STAR_BRIGHT = 0xFFFFFFFF.toInt()
        const val STAR_DIM = 0xFFC9A6E0.toInt()
        const val TITLE = 0xFFFFD83B.toInt()
        const val TEXT = 0xFFF2E6FA.toInt()
        const val HIGHLIGHT = 0xFFA8F0C6.toInt()
        const val DIM = 0xFFA98FC9.toInt()
        const val BAR = 0xFF9A72D6.toInt()
        const val CARET = 0xFFFF8A5B.toInt()
        const val SURFACE = 0xFF18152E.toInt()
        private val HRV_W = PixelFont.width("999")
        const val SEPARATOR = 0xFF38304F.toInt()
        const val SELECTION = 0xFF253844.toInt()
        val TITLE_CYCLE = intArrayOf(0xFFFFD83B.toInt(), 0xFFF9B07C.toInt(), 0xFFE88A96.toInt(), 0xFFCDB0F0.toInt())
        val AURORA = intArrayOf(0xFF405A78.toInt(), 0xFF426D67.toInt(), 0xFF674A79.toInt())
        val PALETTE = NIGHT + TITLE_CYCLE + AURORA + intArrayOf(RIDGE, RIDGE_EDGE, GROUND, STAR_BRIGHT, STAR_DIM, TITLE, TEXT, HIGHLIGHT, DIM, BAR, CARET, SURFACE, SEPARATOR, SELECTION)

        /** Which tab a logical point hits ([HISTORY], [RANKS], [TREND]), or -1: the title bar, split in thirds. */
        fun tabAt(x: Int, y: Int, w: Int) = if (y !in 0 until 17 || x !in 0 until w) -1 else x * 3 / w

        /** The results card's "?", with a hit area larger than the drawing. */
        fun helpAt(x: Int, y: Int, w: Int) = x >= w - 28 && y < 22

        /** Which period chip a logical point hits, or null; the 4 chips share the width, the hit area spans the row. */
        fun chipAt(x: Int, y: Int, w: Int): TrendPeriod? =
            if (y !in 17 until 38 || x !in 4 until w - 4) null else PERIODS[((x - 4) * 4 / (w - 8)).coerceAtMost(3)]

        /** Which table row (0-based) a logical y hits, or -1. */
        fun rowAt(y: Int, count: Int): Int {
            val i = (y - 30) / ROW_H
            return if (y >= 30 && i < minOf(count, MAX_ROWS)) i else -1
        }
    }
}
