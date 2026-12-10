package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The theme: two colours, the site's fonts (EB Garamond, Frank Ruhl Libre), no ripples, no
 * fades, no transitions. A pressed control inverts at once, as on the site.
 */
object Ui {
    fun ink(c: Context) = c.getColor(R.color.ink)
    fun paper(c: Context) = c.getColor(R.color.paper)
    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics)
    fun dpi(c: Context, v: Int) = dp(c, v.toFloat()).toInt()

    fun garamond(c: Context): Typeface = c.resources.getFont(R.font.eb_garamond)
    fun frank(c: Context): Typeface = c.resources.getFont(R.font.frank_ruhl)
    /** Hebrew in Frank Ruhl, everything else in Garamond. */
    fun face(c: Context) = if (Lang.hebrew()) frank(c) else garamond(c)

    fun text(c: Context, s: CharSequence, size: Float = 17f, bold: Boolean = false, face: Typeface? = null) =
        TextView(c).apply {
            text = s
            setTextColor(ink(c))
            textSize = size
            typeface = Typeface.create(face ?: face(c), if (bold) Typeface.BOLD else Typeface.NORMAL)
            setLinkTextColor(ink(c))
            highlightColor = ink(c)
        }

    fun box(c: Context, fill: Int, strokePx: Int = dpi(c, 1)) = GradientDrawable().apply {
        setColor(fill); setStroke(strokePx, ink(c))
    }

    /** A bordered control that inverts while pressed or [selected]. */
    fun button(c: Context, s: CharSequence, size: Float = 17f, onClick: (View) -> Unit) = text(c, s, size).apply {
        val pad = dpi(c, 10)
        setPadding(pad, dpi(c, 6), pad, dpi(c, 6))
        gravity = Gravity.CENTER
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), box(c, ink(c)))
            addState(intArrayOf(android.R.attr.state_selected), box(c, ink(c)))
            addState(intArrayOf(), box(c, paper(c)))
        }
        val colors = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_selected), intArrayOf()),
            intArrayOf(paper(c), paper(c), ink(c)))
        setTextColor(colors)
        isClickable = true; isFocusable = true
        stateListAnimator = null
        setOnClickListener(onClick)
    }

    fun rule(c: Context) = View(c).apply {
        setBackgroundColor(ink(c))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(c, 1)).apply {
            topMargin = dpi(c, 10); bottomMargin = dpi(c, 10)
        }
    }

    fun column(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    fun row(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun wrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    fun full() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    /** No window animations, the bars in the theme's colours. */
    fun window(a: Activity) {
        a.window.setWindowAnimations(0)
        a.window.setBackgroundDrawable(ColorDrawable(paper(a)))
        @Suppress("DEPRECATION") run {
            a.window.statusBarColor = paper(a)
            a.window.navigationBarColor = paper(a)
        }
        val night = (a.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        a.window.decorView.systemUiVisibility = if (night) 0 else
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    fun noTransition(a: Activity) {
        @Suppress("DEPRECATION") a.overridePendingTransition(0, 0)
    }
}

/** A setting that is on or off: its words, and the site's square box, ticked in the text colour. */
class CheckRow(c: Context, label: CharSequence, var checked: Boolean, private val onChange: (Boolean) -> Unit) :
    LinearLayout(c) {
    private val boxView = object : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.ink(c); strokeWidth = Ui.dp(c, 2f) }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val i = Ui.dp(c, 1f)
            p.style = Paint.Style.STROKE
            cv.drawRect(i, i, w - i, w - i, p)
            if (checked) {
                cv.drawLine(w * .22f, w * .52f, w * .42f, w * .72f, p)
                cv.drawLine(w * .42f, w * .72f, w * .8f, w * .28f, p)
            }
        }
    }

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, Ui.dpi(c, 8), 0, Ui.dpi(c, 8))
        addView(Ui.text(c, label), Ui.weight())
        addView(boxView, LayoutParams(Ui.dpi(c, 24), Ui.dpi(c, 24)))
        isClickable = true
        background = null
        setOnClickListener { checked = !checked; boxView.invalidate(); onChange(checked) }
    }
}

/** A setting with a few values: tapping steps to the next. */
class CycleRow(c: Context, private val label: (Int) -> CharSequence, private val values: List<Int>, start: Int,
               private val onChange: (Int) -> Unit) : LinearLayout(c) {
    private var value = start
    private val t = Ui.text(c, label(start))

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, Ui.dpi(c, 8), 0, Ui.dpi(c, 8))
        addView(t, Ui.weight())
        isClickable = true
        setOnClickListener {
            value = values[(values.indexOf(value) + 1) % values.size]
            t.text = label(value); onChange(value)
        }
    }
}
