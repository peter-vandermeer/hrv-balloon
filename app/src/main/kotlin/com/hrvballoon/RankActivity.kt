package com.hrvballoon

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings as SysSettings
import android.text.format.DateUtils
import android.view.Choreographer
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.hrvballoon.core.SessionRecord
import com.hrvballoon.core.Trend
import com.hrvballoon.core.TrendPeriod
import com.hrvballoon.core.TrendPoint
import com.hrvballoon.core.coherenceTrend
import com.hrvballoon.core.offersRate
import com.hrvballoon.core.rankSessions
import com.hrvballoon.ui.RankScene
import com.hrvballoon.ui.RankView
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Past sessions on three pages: ALL (newest first), RANKS (by stars) and TREND. With [EXTRA_RESULT] it first shows the results card for the
 * session whose start is [EXTRA_START]. Tapping a row opens that session's card; tapping a card or Back returns to
 * the page; tapping elsewhere on the page closes. The card of a search that just converged is the offer itself: a tap
 * returns [EXTRA_USE_RATE], Back skips.
 */
class RankActivity : Activity() {
    private var currentRate = 0.0
    private lateinit var view: RankView
    private lateinit var ranked: List<SessionRecord>
    private lateinit var points: List<TrendPoint>
    private lateinit var settings: Settings
    private var backGuard: Any? = null   // OnBackInvokedCallback on Android 13+, set while a card opened from a list shows

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            Choreographer.getInstance().postFrameCallbackDelayed(this, FRAME_DELAY_MS)
            view.timeMs = SystemClock.elapsedRealtime()
            view.invalidate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val all = SessionStore(filesDir).load().sortedByDescending { it.startMs }
        ranked = rankSessions(all)
        points = all.map { TrendPoint(it.startMs, it.validMs, it.coherence) }
        val start = intent.getLongExtra(EXTRA_START, -1)
        val mine = all.firstOrNull { it.startMs == start }
        val pos = ranked.indexOfFirst { it.startMs == start }
        settings = Settings(AndroidPrefs(this))
        currentRate = settings.rateBpm
        view = RankView(this).apply {
            this.all = all
            highlightAll = all.indexOfFirst { it.startMs == start }
            records = ranked
            highlight = pos
            hasUnranked = all.any { !it.ranked }
            lifetimeStars = settings.lifetimeStars
            blink = SysSettings.Global.getFloat(contentResolver, SysSettings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
            nameOf = ::name
            var touch: Pair<Float, Float>? = null
            onTap = { x, y -> touch = x to y; performClick() }
            @SuppressLint("ClickableViewAccessibility")   // onTap above performs the click
            setOnTouchListener { _, ev -> onTouch(ev) }
            // A touch clicks at its y; an accessibility click (TalkBack double-tap) has none: act on the card, or open your own or the first session.
            setOnClickListener {
                val at = touch.also { touch = null }
                if (at != null) tap(at.first, at.second) else if (view.result != null) closeCard()
                else (mine ?: if (tab == RankScene.RANKS) ranked.firstOrNull() else all.firstOrNull())?.let { show(it, fromList = true) } ?: finish()
            }
        }
        // After the assignment: show() reads `view`, which is still unset inside the apply block above.
        if (intent.getBooleanExtra(EXTRA_RESULT, false) && mine != null) show(mine, fromList = false) else describe()
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                val actions = if (view.result == null) RankActions.available(view.tab) else listOf(RankActions.CARD_HELP to R.string.card_help_title)
                for ((id, label) in actions) info.addAction(AccessibilityNodeInfo.AccessibilityAction(id, getString(label)))
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                if (action == RankActions.CARD_HELP && view.result != null) { showCardHelp(); return true }
                val next = if (view.result == null) RankActions.perform(action, view.tab, settings.trendPeriod) else null
                if (next == null) return super.performAccessibilityAction(host, action, args)
                settings.trendPeriod = next.second
                showTab(next.first)
                return true
            }
        }
        val root = android.widget.FrameLayout(this).apply { addView(view) }   // padded for the system bars; the view keeps its own coordinates
        setContentView(root)
        edgeToEdge(root)
    }

    /** [fromList]: opened to look back at, so Back returns to the list and a search no longer offers its rate (Settings still does). */
    private fun show(r: SessionRecord, fromList: Boolean) {
        view.result = r
        view.rankPos = ranked.indexOfFirst { it.startMs == r.startMs } + 1
        view.total = ranked.size
        view.best = ranked.firstOrNull()
        view.offer = !fromList && offersRate(r.kind, r.rateBpm, currentRate)
        guardBack(fromList)
        view.week = r.coherence?.let { coherenceTrend(points, r.startMs, ZoneId.systemDefault(), TrendPeriod.D7) }
        view.invalidate()
        describe()
    }

    private fun tap(x: Float, y: Float) {
        if (view.result != null) { if (view.helpAtView(x, y)) showCardHelp() else closeCard(); return }
        val tab = view.tabAtView(x, y)
        if (tab >= 0) { RankActions.tabTap(tab, view.tab)?.let { showTab(it) } ?: finish(); return }
        if (view.tab == RankScene.TREND) {
            view.chipAtView(x, y)?.let { settings.trendPeriod = it; showTab(RankScene.TREND) } ?: finish()
            return
        }
        view.sessionAtViewY(y)?.let { show(it, fromList = true) } ?: finish()
    }

    /** A tap on the card: takes its offer, or goes to the list. */
    private fun closeCard() {
        val r = view.result ?: return
        if (view.offer) { setResult(RESULT_OK, Intent().putExtra(EXTRA_USE_RATE, r.rateBpm)); finish(); return }
        view.result = null
        guardBack(false)
        view.invalidate()
        describe()
    }

    /** The "?" on the card. */
    private fun showCardHelp() {
        AlertDialog.Builder(this).setTitle(R.string.card_help_title)
            .setMessage(getText(if (view.result?.isSearch == true) R.string.card_help_search else R.string.card_help_text))
            .setPositiveButton(R.string.ok, null).show()
    }

    /** Android 13+: Back on a card opened from a list goes back to that list. */
    private fun guardBack(on: Boolean) {
        backFromCard = on
        if (Build.VERSION.SDK_INT < 33) return
        (backGuard as OnBackInvokedCallback?)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        backGuard = if (!on) null else OnBackInvokedCallback { closeCard() }.also {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it)
        }
    }

    private var backFromCard = false

    @SuppressLint("GestureBackNavigation")   // reached on Android 12 only; 13+ use the OnBackInvokedCallback
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (backFromCard) closeCard() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /** Switches the page; the TREND page is read afresh, for the saved period. */
    private fun showTab(tab: Int) {
        view.tab = tab
        view.period = settings.trendPeriod
        view.trend = coherenceTrend(points, System.currentTimeMillis(), ZoneId.systemDefault(), view.period)
        view.invalidate()
        describe()
    }

    private fun sessionName(s: SessionRecord) =
        DateUtils.formatDateTime(this, s.startMs, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME) + ", " +
            if (s.isSearch) getString(R.string.find_resonance) else resources.getQuantityString(R.plurals.a11y_stars, s.stars, s.stars)

    private fun name(a: RankScene.Area): String = when (a.kind) {
        RankScene.Kind.TAB, RankScene.Kind.PERIOD -> getString(RankActions.name(a))
        RankScene.Kind.CARD_HELP -> getString(R.string.a11y_card_help)
        RankScene.Kind.SESSION ->
            if (view.tab == RankScene.RANKS) getString(R.string.a11y_ranked, a.index + 1, sessionName(ranked[a.index]))
            else getString(if (a.index == 0) R.string.a11y_newest else R.string.a11y_session, sessionName(view.all[a.index]))
    }

    /** The bitmap is opaque to TalkBack, so the description carries what it says. */
    private fun describe() {
        val r = view.result
        val graph = r?.rmssdTrace?.filterNotNull()?.takeIf { it.size >= 2 }
            ?.let { getString(R.string.a11y_rmssd_graph, it.min().roundToInt(), it.max().roundToInt()) } ?: ""
        val rmssd = (r?.rmssd?.let { getString(R.string.a11y_rmssd, it.roundToInt()) } ?: "") + graph
        view.contentDescription = when {
            r == null && view.tab == RankScene.TREND -> trendDescription({ getString(it) }, view.trend!!, view.period, Locale.getDefault())
            r == null && view.tab == RankScene.HISTORY -> if (view.all.isEmpty()) getString(R.string.a11y_none) else getString(R.string.a11y_all, view.all.take(7).joinToString(". ") { s ->
                sessionName(s)
            })
            r == null && ranked.isEmpty() -> getString(R.string.a11y_no_ranked)
            r == null -> getString(R.string.a11y_best, ranked.take(7).mapIndexed { i, s ->
                resources.getQuantityString(R.plurals.a11y_rank_item, s.stars, i + 1, s.stars)
            }.joinToString(". "))
            r.kind == SessionRecord.KIND_RF_SEARCH -> getString(R.string.a11y_rf_done, r.rateBpm) + rmssd
            r.kind == SessionRecord.KIND_RF_NO_PEAK ->
                getString(R.string.a11y_rf_no_peak, r.rateBpm, getString(if (view.offer) R.string.a11y_use_or_skip else R.string.a11y_for_table)) + rmssd
            r.isSearch -> resources.getQuantityString(R.plurals.a11y_rf_incomplete, r.probes.size, r.probes.size) + rmssd
            else -> getString(
                R.string.a11y_session_done,
                resources.getQuantityString(R.plurals.a11y_stars, r.stars, r.stars) +
                    (r.limits?.let { getString(R.string.a11y_limits, it.floorBpm, it.ceilingBpm) } ?: ""),
                if (view.rankPos > 0) getString(R.string.a11y_rank, view.rankPos, ranked.size) else getString(R.string.a11y_not_ranked),
                resources.getQuantityString(R.plurals.a11y_lifetime, view.lifetimeStars, view.lifetimeStars),
                (r.meanShape?.let { (it * 100).roundToInt().let { pct -> resources.getQuantityString(R.plurals.a11y_rhythm, pct, pct) } } ?: "") + rmssd,
            )
        }
        view.namesChanged()
    }

    override fun onResume() {
        super.onResume()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    override fun onPause() {
        Choreographer.getInstance().removeFrameCallback(frame)
        super.onPause()
    }

    companion object {
        const val EXTRA_START = "start"
        const val EXTRA_RESULT = "result"
        const val EXTRA_USE_RATE = "useRate"
    }
}

/** TalkBack's one sentence for the TREND page; numbers follow [locale], the device's. */
internal fun trendDescription(text: (Int) -> String, trend: Trend, period: TrendPeriod, locale: Locale): String {
    fun n(v: Double) = String.format(locale, "%.1f", v)
    if (trend.daysPractised == 0) return String.format(locale, text(R.string.a11y_trend_none), period.days)
    val prev = trend.previousMedian?.let { String.format(locale, text(R.string.a11y_trend_prev), period.days, n(it)) } ?: ""
    return String.format(locale, text(R.string.a11y_trend), period.days, n(trend.median!!), trend.daysPractised, prev)
}
