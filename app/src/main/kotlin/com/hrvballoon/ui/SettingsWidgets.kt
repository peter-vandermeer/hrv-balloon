package com.hrvballoon.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.text.util.Linkify
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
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

    /** A page over the whole screen: a title bar with Done, then [cards], scrolling. Not shown yet. */
    fun fullScreen(activity: Activity, title: String, cards: List<View>): Dialog {
        val dialog = Dialog(activity, R.style.AppTheme)
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), 0, px(12), px(16))
            for (card in cards) addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = px(10) })
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Chrome.NAVY)
            addView(titleBar(title, context.getString(R.string.done)) { dialog.dismiss() })
            addView(ScrollView(context).apply { addView(list) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        dialog.setContentView(root)
        dialog.window?.apply {
            setLayout(MATCH_PARENT, MATCH_PARENT)
            setDecorFitsSystemWindows(false)
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsets.CONSUMED
        }
        return dialog
    }

    /** A card that shows its [title] and unfolds [text] on a tap; web addresses in it open in the browser. */
    fun topic(title: String, text: CharSequence): View {
        val body = TextView(context).apply {
            autoLinkMask = Linkify.WEB_URLS
            setLinkTextColor(Chrome.YELLOW)
            this.text = text
            textSize = 15f
            setLineSpacing(0f, 1.15f)
            setPadding(0, 0, px(4), px(12))
            visibility = View.GONE
        }
        val mark = TextView(context).apply { this.text = "+"; textSize = 20f; setTextColor(Chrome.YELLOW); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val head = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(52)
            addView(TextView(context).apply { this.text = title; textSize = 16f }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(mark)
            isAccessibilityHeading = true
            stateDescription = context.getString(R.string.show)
            setOnClickListener {
                val open = body.visibility == View.GONE
                body.visibility = if (open) View.VISIBLE else View.GONE
                mark.text = if (open) "−" else "+"
                stateDescription = context.getString(if (open) R.string.hide else R.string.show)
            }
        }
        return card(head, body)
    }

    /** The circled "i": explains the setting called [name]. */
    private fun infoMark(name: String, onInfo: () -> Unit) = FrameLayout(context).apply {
        contentDescription = context.getString(R.string.info, name)
        setOnClickListener { onInfo() }
        addView(TextView(context).apply {
            setText(R.string.info_glyph)
            textSize = 13f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            setTextColor(Chrome.YELLOW)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(px(1).coerceAtLeast(1), Chrome.YELLOW) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(px(22), px(22), Gravity.CENTER))
    }

    /** A setting: its name, a quieter line on what it does, the [control] at the right or [below] at full width; [onInfo] adds a circled "i". */
    fun setting(name: String, note: String?, control: View? = null, below: View? = null, onInfo: (() -> Unit)? = null) = LinearLayout(context).apply {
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
            if (onInfo != null) addView(infoMark(name, onInfo), LinearLayout.LayoutParams(px(44), px(48)))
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
