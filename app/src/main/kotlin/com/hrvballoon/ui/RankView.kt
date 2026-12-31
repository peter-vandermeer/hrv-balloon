package com.hrvballoon.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.Button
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

    /** What a tappable place is called; the drawing itself has no names. */
    var nameOf: ((RankScene.Area) -> String)? = null

    private val areas get() = scene?.areas(tab, result != null, if (tab == RankScene.HISTORY) all.size else records.size, (scroll / scale).toInt()) ?: emptyList()

    /** Offers each tappable place as a named button to TalkBack and to anything else that looks for buttons by name. */
    private val names = object : AccessibilityNodeProvider() {
        private var focused = HOST_VIEW_ID

        // obtain() also works on phones older than its replacement.
        @Suppress("DEPRECATION")
        override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
            val shown = areas
            if (id == HOST_VIEW_ID) return AccessibilityNodeInfo.obtain(this@RankView).also { info ->
                onInitializeAccessibilityNodeInfo(info)
                if (nameOf != null) for (i in shown.indices) info.addChild(this@RankView, i)
            }
            val a = shown.getOrNull(id) ?: return null
            val here = when (a.kind) {
                RankScene.Kind.TAB -> a.index == tab
                RankScene.Kind.PERIOD -> a.index == period.ordinal
                else -> false
            }
            return AccessibilityNodeInfo.obtain(this@RankView, id).apply {
                packageName = context.packageName
                className = Button::class.java.name
                contentDescription = nameOf?.invoke(a)
                setParent(this@RankView)
                val at = IntArray(2).also { getLocationOnScreen(it) }
                setBoundsInScreen(Rect(a.left * scale, a.top * scale, a.right * scale, a.bottom * scale).apply { offset(at[0] + offsetX, at[1] + offsetY) })
                isEnabled = true
                isVisibleToUser = isShown
                isSelected = here
                isFocusable = true
                // The shown tab closes the page when tapped, which its name does not say: not offered.
                if (!(here && a.kind == RankScene.Kind.TAB)) {
                    isClickable = true
                    addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                }
                isAccessibilityFocused = focused == id
                addAction(if (focused == id) AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
            }
        }

        override fun performAction(id: Int, action: Int, args: android.os.Bundle?): Boolean {
            if (id == HOST_VIEW_ID) return performAccessibilityAction(action, args)
            val a = areas.getOrNull(id) ?: return false
            when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> {
                    if (a.kind == RankScene.Kind.TAB && a.index == tab) return false
                    onTap?.invoke(offsetX + (a.left + a.right) * scale / 2f, offsetY + (a.top + a.bottom) * scale / 2f)
                }
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { if (focused == id) return false; focused = id; tell(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) }
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { if (focused != id) return false; focused = HOST_VIEW_ID; tell(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) }
                else -> return false
            }
            return true
        }

        @Suppress("DEPRECATION")
        private fun tell(id: Int, type: Int) {
            val event = AccessibilityEvent.obtain(type)
            event.packageName = context.packageName
            event.className = Button::class.java.name
            event.setSource(this@RankView, id)
            parent?.requestSendAccessibilityEvent(this@RankView, event)
        }
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = names

    /** The page changed, so its named places did too. */
    fun namesChanged() {
        parent?.notifySubtreeAccessibilityStateChanged(this, this, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
    }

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
        val px = result?.let { s.renderResult(it, rankPos, total, best, timeMs, lifetimeStars, offer, week, toRanks = tab == RankScene.RANKS) }
            ?: trend?.takeIf { tab == RankScene.TREND }?.let { s.renderTrend(it, period, timeMs) }
            ?: if (tab == RankScene.HISTORY) s.renderAll(all, highlightAll, (scroll / scale).toInt(), timeMs) else s.render(records, highlight, timeMs, hasUnranked, blink)
        b.setPixels(px, 0, s.w, 0, 0, s.w, s.h)
        c.drawColor(RankScene.NIGHT[0])
        c.drawBitmap(b, null, dst, paint)
    }
}
