package com.hrvballoon

import com.hrvballoon.core.TrendPeriod
import com.hrvballoon.ui.RankScene

/** TalkBack's way to the pages and periods the touch UI reaches with tabs and chips: the actions per page, and what each does. */
object RankActions {
    const val SHOW_TREND = 0x0A110001
    const val SHOW_BEST = 0x0A110002
    const val SHOW_ALL = 0x0A110003
    /** On a results card: what its numbers mean (the "?"). */
    const val CARD_HELP = 0x0A110004
    private const val PERIOD_BASE = 0x0A110010   // + the period's ordinal

    private val periodLabels = listOf(R.string.a11y_action_7d, R.string.a11y_action_14d, R.string.a11y_action_30d, R.string.a11y_action_1y)

    private val PAGES = mapOf(
        RankScene.HISTORY to (SHOW_ALL to R.string.a11y_action_all),
        RankScene.RANKS to (SHOW_BEST to R.string.a11y_action_best),
        RankScene.TREND to (SHOW_TREND to R.string.a11y_action_trend),
    )

    /** The name of a drawn tab or period chip. */
    fun name(a: RankScene.Area): Int =
        if (a.kind == RankScene.Kind.PERIOD) periodLabels[a.index]
        else when (a.index) { RankScene.HISTORY -> R.string.a11y_tab_all; RankScene.RANKS -> R.string.a11y_tab_ranks; else -> R.string.a11y_tab_trend }

    /** (action id, label string) offered on [tab]: the other pages, and on TREND the four periods. */
    fun available(tab: Int): List<Pair<Int, Int>> =
        PAGES.filterKeys { it != tab }.values.toList() +
            if (tab == RankScene.TREND) TrendPeriod.values().map { PERIOD_BASE + it.ordinal to periodLabels[it.ordinal] } else emptyList()

    /** A tap on [tapped] while [shown] is on screen: the page to switch to, or null = close (the shown tab acts like the title bar did in 2.7). */
    fun tabTap(tapped: Int, shown: Int): Int? = tapped.takeIf { it != shown }

    /** The (tab, period) after performing [id] on [tab], or null when [id] is not offered there. */
    fun perform(id: Int, tab: Int, period: TrendPeriod): Pair<Int, TrendPeriod>? = when {
        available(tab).none { it.first == id } -> null
        id < PERIOD_BASE -> PAGES.entries.first { it.value.first == id }.key to period
        else -> RankScene.TREND to TrendPeriod.values()[id - PERIOD_BASE]
    }
}
