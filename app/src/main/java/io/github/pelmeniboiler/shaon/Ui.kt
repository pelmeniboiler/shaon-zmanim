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
 * The site's theme without its windows: two colours, its body font (Frank Ruhl Libre, for Latin
 * too), its symbols in monochrome Symbola (never the system's colour emoji), its 2px buttons that
 * invert, its square checkboxes; no ripples, no fades, no transitions. Sizes are the site's, in
 * dp, times [K]: the site's window is 340px wide, a phone's screen about 1.2 times that.
 */
object Ui {
    fun ink(c: Context) = c.getColor(R.color.ink)
    fun paper(c: Context) = c.getColor(R.color.paper)
    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics)
    fun dpi(c: Context, v: Int) = dp(c, v.toFloat()).toInt()

    const val K = 1.2f
    fun frank(c: Context): Typeface = c.resources.getFont(R.font.frank_ruhl)
    fun symbola(c: Context): Typeface = c.resources.getFont(R.font.symbola)
    /** --font-body: Frank Ruhl, in every language. */
    fun face(c: Context) = frank(c)

    /** The site's symbols (📍 🌅 🌇 🕰 ⋯ ‣) in Symbola, as its --font-emoji draws them: monochrome. */
    private val SYMBOLS = setOf(0x1F4CD, 0x1F305, 0x1F307, 0x1F570, 0x22EF, 0x2023, 0x2713)
    fun sym(c: Context, s: CharSequence): CharSequence {
        val out = android.text.SpannableString(s)
        val tf = symbola(c)
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i); val n = Character.charCount(cp)
            if (cp in SYMBOLS) out.setSpan(object : android.text.style.MetricAffectingSpan() {
                override fun updateMeasureState(p: android.text.TextPaint) { p.typeface = tf }
                override fun updateDrawState(p: android.text.TextPaint) { p.typeface = tf }
            }, i, i + n, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            i += n
        }
        return out
    }

    fun text(c: Context, s: CharSequence, size: Float = 17f, bold: Boolean = false, face: Typeface? = null) =
        TextView(c).apply {
            text = sym(c, s)
            setTextColor(ink(c))
            textSize = size
            typeface = Typeface.create(face ?: face(c), if (bold) Typeface.BOLD else Typeface.NORMAL)
            setLinkTextColor(ink(c))
            highlightColor = ink(c)
        }

    fun box(c: Context, fill: Int, strokePx: Int = dpi(c, 1)) = GradientDrawable().apply {
        setColor(fill); setStroke(strokePx, ink(c))
    }

    /** .normal-btn: a 2px border, 6px by 12px, inverted while pressed or [selected]. */
    fun button(c: Context, s: CharSequence, size: Float = 17f, onClick: (View) -> Unit) = text(c, s, size).apply {
        setPadding(dpi(c, 12), dpi(c, 6), dpi(c, 12), dpi(c, 6))
        gravity = Gravity.CENTER
        val b = dpi(c, 2)
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), box(c, ink(c), b))
            addState(intArrayOf(android.R.attr.state_selected), box(c, ink(c), b))
            addState(intArrayOf(), box(c, paper(c), b))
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
        // Android 15 draws every app under the status and navigation bars (and the camera's cut-out):
        // the page keeps clear of them.
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            a.findViewById<View>(android.R.id.content).setOnApplyWindowInsetsListener { v, w ->
                val i = w.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom)
                w
            }
        }
    }

    fun noTransition(a: Activity) {
        @Suppress("DEPRECATION") a.overridePendingTransition(0, 0)
    }
}

/** A setting that is on or off: the site's checkbox (a 2px square, filled with a cut-out tick when on), then its words. */
class CheckRow(c: Context, label: CharSequence, var checked: Boolean, private val onChange: (Boolean) -> Unit) :
    LinearLayout(c) {
    private val boxView = object : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = Ui.dp(c, 2f); strokeCap = Paint.Cap.SQUARE }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val i = Ui.dp(c, 1f)
            p.color = Ui.ink(c)
            p.style = if (checked) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
            cv.drawRect(i, i, w - i, w - i, p)
            if (checked) {
                p.color = Ui.paper(c); p.style = Paint.Style.STROKE
                cv.drawLine(w * .27f, w * .52f, w * .44f, w * .69f, p)
                cv.drawLine(w * .44f, w * .69f, w * .75f, w * .3f, p)
            }
        }
    }

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, Ui.dpi(c, 8), 0, Ui.dpi(c, 8))
        val size = Ui.dpi(c, 19)
        addView(boxView, LayoutParams(size, size).apply { marginEnd = Ui.dpi(c, 8) })
        addView(Ui.text(c, label).apply { setLineSpacing(0f, 1.05f) }, Ui.weight())
        isClickable = true
        background = null
        setOnClickListener { checked = !checked; boxView.invalidate(); onChange(checked) }
    }

    /** Set without calling back (for choices that exclude each other). */
    fun set(v: Boolean) { checked = v; boxView.invalidate() }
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
