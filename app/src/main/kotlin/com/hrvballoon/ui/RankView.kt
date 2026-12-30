package com.hrvballoon.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.OverScroller
import com.hrvballoon.core.SessionRecord
import com.hrvballoon.core.Trend
import com.hrvballoon.core.TrendPeriod

class RankView(context: Context) : View(context) {
    /** Every session, newest first, for the ALL page; [records] are the ranked ones. */
    var all: List<SessionRecord> = emptyList()
    var highlightAll = -1
    var records: List<SessionRecord> = emptyList()
    var highlight = -1
    var timeMs = 0L

    /** When set, the results card for this session is drawn instead of the table. */
    var result: SessionRecord? = null
    var rankPos = 0
    var total = 0
    var best: SessionRecord? = null
    /** The 7 days up to the shown session's day, for the results card's coherence strip. */
    var week: Trend? = null

    /** [RankScene.HISTORY], [RankScene.RANKS] or [RankScene.TREND] (drawn from [trend] and [period]). */
    var tab = RankScene.HISTORY
    var trend: Trend? = null
    var period = TrendPeriod.D30
    var lifetimeStars = 0
    /** The shown card ends with "tap to use" its rate. */
    var offer = false
    var hasUnranked = false
    var blink = true
    private var scale = 1
    private var offsetX = 0
    private var offsetY = 0

    private fun lx(x: Float) = ((x - offsetX) / scale).toInt()
    private fun ly(y: Float) = ((y - offsetY) / scale).toInt()

    /** The tab under a view-space point, or -1. */
    fun tabAtView(x: Float, y: Float) = RankScene.tabAt(lx(x), ly(y), scene?.w ?: 0)

    /** The period chip under a view-space point, or null. */
    fun chipAtView(x: Float, y: Float) = RankScene.chipAt(lx(x), ly(y), scene?.w ?: 0)

    fun helpAtView(x: Float, y: Float) = RankScene.helpAt(lx(x), ly(y), scene?.w ?: 0)

    /** The session under a view-space y on the shown list, or null. */
    fun sessionAtViewY(y: Float): SessionRecord? =
        if (tab == RankScene.HISTORY) scene?.allRowAt(ly(y), (scroll / scale).toInt(), all.size)?.let(all::getOrNull)
        else records.getOrNull(RankScene.rowAt(ly(y), records.size))

    // The ALL list scrolls by drag and fling; everything else only takes taps.
    private var scroll = 0f
    private val scroller = OverScroller(context)
    private val scrolls get() = result == null && tab == RankScene.HISTORY
    private val maxScroll get() = (scene?.maxScroll(all.size) ?: 0) * scale

    /** A finished tap; a tap that only stops a moving list is none. */
    var onTap: ((Float, Float) -> Unit)? = null

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        private var stopped = false
        override fun onDown(e: MotionEvent): Boolean {
            stopped = scrolls && !scroller.isFinished
            scroller.forceFinished(true)
            return true
        }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scrolls) scroll = (scroll + dy).coerceIn(0f, maxScroll.toFloat())
            return true
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (scrolls) scroller.fling(0, scroll.toInt(), 0, -vy.toInt(), 0, 0, 0, maxScroll)
            return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (!stopped) onTap?.invoke(e.x, e.y)
            return true
        }
    }).apply { setIsLongpressEnabled(false) }   // a slow press is still a tap

    fun onTouch(e: MotionEvent) = gestures.onTouchEvent(e)

    private var scene: RankScene? = null
    private var bitmap: Bitmap? = null
    private val dst = Rect()
    private val paint = Paint().apply { isFilterBitmap = false; isAntiAlias = false; isDither = false }

    override fun performClick() = super.performClick()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        scale = maxOf(1, w / 160)
        val lw = w / scale
        val lh = h / scale
        scene = RankScene(lw, lh, SceneText { resources.getString(it) })
        bitmap = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888)
        offsetX = (w - lw * scale) / 2
        val ox = offsetX
        offsetY = (h - lh * scale) / 2
        dst.set(ox, offsetY, ox + lw * scale, offsetY + lh * scale)
    }

    override fun onDraw(c: Canvas) {
        val s = scene ?: return
        val b = bitmap ?: return
        if (scroller.computeScrollOffset() && scrolls) scroll = scroller.currY.toFloat()
        scroll = scroll.coerceIn(0f, maxScroll.toFloat())
        val px = result?.let { s.renderResult(it, rankPos, total, best, timeMs, lifetimeStars, offer, week) }
            ?: trend?.takeIf { tab == RankScene.TREND }?.let { s.renderTrend(it, period, timeMs) }
            ?: if (tab == RankScene.HISTORY) s.renderAll(all, highlightAll, (scroll / scale).toInt(), timeMs) else s.render(records, highlight, timeMs, hasUnranked, blink)
        b.setPixels(px, 0, s.w, 0, 0, s.w, s.h)
        c.drawColor(RankScene.NIGHT[0])
        c.drawBitmap(b, null, dst, paint)
    }
}
