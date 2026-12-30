package com.hrvballoon.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.hrvballoon.R

/**
 * Builders for the Settings screen, one idiom throughout: cards of rows, each a name with a line on what it does and its
 * control (stepper, segmented choice, switch); [row] is the plain label-and-control row of the small dialogs. Controls register how to re-read their value; [refresh] re-reads all.
 */
class SettingsWidgets(private val context: Context, private val main: Handler) {
    private val dp = context.resources.displayMetrics.density
    private val refreshers = ArrayList<() -> Unit>()

    fun px(v: Int) = (v * dp).toInt()

    fun refresh() = refreshers.forEach { it() }

    /** Runs with every [refresh], for a control that depends on another one's value. */
    fun onRefresh(block: () -> Unit) { refreshers += block }

    fun titleBar(title: String, done: String, onDone: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(24), px(10), px(12), px(10))
        addView(TextView(context).apply { text = title; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; isAccessibilityHeading = true }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(small(done).apply { setOnClickListener { onDone() } })
    }

    /** Rows on a rounded plate; nulls are left out. */
    fun card(vararg rows: View?) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(Chrome.CARD); cornerRadius = 14 * dp }
        setPadding(px(16), px(4), px(12), px(4))
        rows.filterNotNull().forEach { addView(it) }
    }

    /** A setting: its name, a quieter line on what it does, the [control] at the right or [below] at full width. */
    fun setting(name: String, note: String?, control: View? = null, below: View? = null) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, px(8), 0, px(8))
        if (control is Switch) control.contentDescription = name
        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, px(10), 0)
            addView(TextView(context).apply { text = name; textSize = 16f })
            if (note != null) addView(TextView(context).apply { text = note; textSize = 13f; setTextColor(Chrome.QUIET) })
        }
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(48)
            addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (control != null) addView(control, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        })
        if (below != null) addView(below, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun row(label: String, control: View) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = px(52)
        if (control is Switch) control.contentDescription = label   // read as "<label>, switch, on", not "ON, on"
        addView(TextView(context).apply { text = label; textSize = 15f }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(control, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    fun small(label: String) = Button(context).apply { text = label; isAllCaps = false; secondary(); minWidth = px(48); minimumWidth = px(48) }

    /** Tap steps once; holding repeats every 120 ms after 400 ms. */
    private fun repeating(label: String, step: () -> Unit) = small(label).apply {
        var repeat: Runnable? = null
        setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    step(); refresh()
                    repeat = object : Runnable { override fun run() { step(); refresh(); main.postDelayed(this, 120) } }
                    main.postDelayed(repeat!!, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { repeat?.let { main.removeCallbacks(it) }; v.performClick() }
            }
            true
        }
    }

    fun stepper(label: String, value: () -> String, onMinus: () -> Unit, onPlus: () -> Unit): View {
        val v = TextView(context).apply { textSize = 16f; gravity = Gravity.CENTER; minWidth = px(44) }
        refreshers += { v.text = value() }
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(repeating("−", onMinus).apply { contentDescription = context.getString(R.string.a11y_decrease, label) })
            addView(v)
            addView(repeating("+", onPlus).apply { contentDescription = context.getString(R.string.a11y_increase, label) })
        }
    }

    /** One of [options], the chosen one in yellow; -1 marks none. [wide]: the options share the full width. */
    fun choice(options: List<String>, selected: () -> Int, wide: Boolean = false, onSelect: (Int) -> Unit): View {
        val buttons = options.mapIndexed { i, o -> small(o).apply { minWidth = px(60); setOnClickListener { onSelect(i); refresh() } } }
        refreshers += {
            buttons.forEachIndexed { i, b ->
                val on = i == selected()
                b.backgroundTintList = ColorStateList.valueOf(if (on) Chrome.YELLOW else 0xFF1E2C66.toInt())
                b.setTextColor(if (on) Chrome.NAVY else Chrome.PALE)
                b.isSelected = on   // TalkBack says "selected"
            }
        }
        return LinearLayout(context).apply { buttons.forEach { if (wide) addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) else addView(it) } }
    }

    fun onOff(initial: Boolean, onChange: (Boolean) -> Unit) = Switch(context).apply {
        val checked = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(checked, intArrayOf(Chrome.YELLOW, 0xFF8AA0C0.toInt()))
        trackTintList = ColorStateList(checked, intArrayOf(0xFF8A7420.toInt(), 0xFF3A4660.toInt()))
        isChecked = initial
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }
}
