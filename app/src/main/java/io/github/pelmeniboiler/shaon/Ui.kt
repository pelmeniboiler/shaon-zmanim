package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Two looks, one set of parts. Modern: Android's own Material You colours (the wallpaper's, from
 * Android 12; a fixed blue before), the system's sans for the interface, rounded cards, switches,
 * ripples. E-ink: the site's theme without its windows: two colours, Frank Ruhl for everything,
 * Symbola's monochrome symbols, 2px borders that invert, square checkboxes, no motion at all.
 * The Hebrew text and the hour's letter are Frank Ruhl in both.
 */
object Ui {
    /** The colours a screen is drawn in (Material 3's roles; in e-ink, every one of them ink or paper). */
    class Pal(
        val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
        val secondaryContainer: Int, val onSecondaryContainer: Int,
        val surface: Int, val container: Int, val containerHigh: Int,
        val onSurface: Int, val onSurfaceVariant: Int, val outline: Int, val outlineVariant: Int,
        /** The lunisolar dome's day and night halves. */
        val sky: Int, val night: Int,
    ) {
        /** One UI's touch, in the modern look: the page a soft wash of the accent, the cards on it brighter. */
        var card = surface; var pageTop = surface; var pageBottom = surface
    }

    fun night(c: Context) = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** E-ink: chosen in Settings; until then, whenever Android's "Remove animations" is on. */
    fun eink(c: Context): Boolean {
        val p = Prefs.of(c)
        if (p.contains("eink")) return p.getBoolean("eink", false)
        return android.provider.Settings.Global.getFloat(c.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    private var cached: Pair<String, Pal>? = null
    fun pal(c: Context): Pal {
        val key = "${eink(c)} ${c.resources.configuration}"
        cached?.let { if (it.first == key) return it.second }
        return make(c).also { p ->
            if (!eink(c)) {
                val white = 0xFFFFFFFF.toInt()
                if (!night(c)) {
                    p.card = blend(p.surface, white, .8f)
                    p.pageTop = blend(p.container, p.primaryContainer, .22f)
                    p.pageBottom = blend(p.container, p.secondaryContainer, .5f)
                } else {
                    p.card = p.container
                    p.pageTop = p.surface
                    p.pageBottom = blend(p.surface, p.primaryContainer, .22f)
                }
            }
            cached = key to p
        }
    }

    private fun make(c: Context): Pal {
        val ink = c.getColor(R.color.ink); val paper = c.getColor(R.color.paper)
        val dark = night(c)
        if (eink(c)) return Pal(ink, paper, paper, ink, ink, paper, paper, paper, paper, ink, ink, ink, ink,
            if (dark) ink else paper, if (dark) paper else ink)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            fun s(id: Int) = c.getColor(id)
            val a = android.R.color.system_accent1_0
            return if (!dark) Pal(s(android.R.color.system_accent1_600), s(a), s(android.R.color.system_accent1_100),
                s(android.R.color.system_accent1_900), s(android.R.color.system_accent2_100), s(android.R.color.system_accent2_900),
                s(android.R.color.system_neutral1_10), s(android.R.color.system_neutral2_50), s(android.R.color.system_neutral2_100),
                s(android.R.color.system_neutral1_900), s(android.R.color.system_neutral2_700), s(android.R.color.system_neutral2_500),
                s(android.R.color.system_neutral2_200), s(android.R.color.system_accent1_100), s(android.R.color.system_accent1_900))
            else Pal(s(android.R.color.system_accent1_200), s(android.R.color.system_accent1_800), s(android.R.color.system_accent1_700),
                s(android.R.color.system_accent1_100), s(android.R.color.system_accent2_700), s(android.R.color.system_accent2_100),
                blend(s(android.R.color.system_neutral1_900), 0xFF000000.toInt(), .45f), s(android.R.color.system_neutral1_900),
                s(android.R.color.system_neutral1_800), s(android.R.color.system_neutral1_100), s(android.R.color.system_neutral2_200),
                s(android.R.color.system_neutral2_400), s(android.R.color.system_neutral2_700),
                s(android.R.color.system_accent1_200), s(android.R.color.system_accent1_900))
        }
        fun h(v: Long) = v.toInt()
        return if (!dark) Pal(h(0xFF415F91), h(0xFFFFFFFF), h(0xFFD6E3FF), h(0xFF001B3E), h(0xFFDAE2F9), h(0xFF131C2B),
            h(0xFFF9F9FF), h(0xFFEDEDF4), h(0xFFE2E2E9), h(0xFF191C20), h(0xFF44474E), h(0xFF74777F), h(0xFFC4C6D0),
            h(0xFFD6E3FF), h(0xFF001B3E))
        else Pal(h(0xFFAAC7FF), h(0xFF0A305F), h(0xFF284777), h(0xFFD6E3FF), h(0xFF3E4759), h(0xFFDAE2F9),
            h(0xFF111318), h(0xFF1D2024), h(0xFF282A2F), h(0xFFE2E2E9), h(0xFFC4C6D0), h(0xFF8E9099), h(0xFF44474E),
            h(0xFFAAC7FF), h(0xFF001B3E))
    }

    fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((((a shr s) and 255) * (1 - t) + ((b shr s) and 255) * t).toInt() and 255) shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
    fun alpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a * 255).toInt() shl 24)

    /** The text colour and the background: the onSurface and surface roles. */
    fun ink(c: Context) = pal(c).onSurface
    fun paper(c: Context) = pal(c).surface
    fun dp(c: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics)
    fun dpi(c: Context, v: Int) = dp(c, v.toFloat()).toInt()

    fun frank(c: Context): Typeface = c.resources.getFont(R.font.frank_ruhl)
    fun symbola(c: Context): Typeface = c.resources.getFont(R.font.symbola)
    /** The interface's font: the system's sans, or in e-ink the site's Frank Ruhl. */
    fun face(c: Context): Typeface = if (eink(c)) frank(c) else Typeface.SANS_SERIF
    fun medium(c: Context): Typeface =
        if (eink(c)) Typeface.create(frank(c), Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.NORMAL)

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

    fun text(c: Context, s: CharSequence, size: Float = 16f, bold: Boolean = false, face: Typeface? = null, color: Int? = null) =
        TextView(c).apply {
            text = sym(c, s)
            setTextColor(color ?: ink(c))
            textSize = size
            typeface = if (face == null && bold) medium(c) else Typeface.create(face ?: face(c), if (bold) Typeface.BOLD else Typeface.NORMAL)
            setLinkTextColor(ink(c))
            highlightColor = alpha(pal(c).primary, .3f)
        }
    /** Secondary text, in onSurfaceVariant. */
    fun quiet(c: Context, s: CharSequence, size: Float = 14f) = text(c, s, size, color = pal(c).onSurfaceVariant)

    fun box(c: Context, fill: Int, strokePx: Int = dpi(c, 2), radius: Float = 0f, stroke: Int = ink(c)) = GradientDrawable().apply {
        setColor(fill); if (strokePx > 0) setStroke(strokePx, stroke); cornerRadius = radius
    }

    /** What a press looks like: a ripple (modern), or the whole thing inverted (e-ink). */
    fun pressable(v: View, radius: Float = 0f, fill: Int = 0, borderless: Boolean = false) {
        val c = v.context
        v.isClickable = true; v.isFocusable = true
        if (eink(c)) {
            v.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(alpha(ink(c), .25f)))
                addState(intArrayOf(), if (fill != 0) ColorDrawable(fill) else null)
            }
            return
        }
        val content = if (fill != 0) box(c, fill, 0, radius) else null
        val mask = if (borderless) null else box(c, 0xFF000000.toInt(), 0, radius)
        v.background = RippleDrawable(ColorStateList.valueOf(alpha(ink(c), .12f)), content, mask)
    }

    /** The main action: a filled pill (modern), or the site's 2px button that inverts (e-ink). */
    fun button(c: Context, s: CharSequence, size: Float = 16f, tonal: Boolean = false, onClick: (View) -> Unit) =
        text(c, s, size, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dpi(c, 48)
            setPadding(dpi(c, 24), dpi(c, 10), dpi(c, 24), dpi(c, 10))
            val p = pal(c)
            if (eink(c)) {
                val b = dpi(c, 2)
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), box(c, ink(c), b))
                    addState(intArrayOf(android.R.attr.state_selected), box(c, ink(c), b))
                    addState(intArrayOf(), box(c, paper(c), b))
                }
                setTextColor(ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_selected), intArrayOf()),
                    intArrayOf(paper(c), paper(c), ink(c))))
                isClickable = true; isFocusable = true
            } else {
                setTextColor(if (tonal) p.onSecondaryContainer else p.onPrimary)
                pressable(this, dp(c, 100f), if (tonal) p.secondaryContainer else p.primary)
            }
            stateListAnimator = null
            setOnClickListener(onClick)
        }

    /** A round (modern) or square, bordered (e-ink) button with a drawn icon. */
    fun iconButton(c: Context, icon: Icon.Kind, desc: CharSequence, onClick: (View) -> Unit): View = object : View(c) {
        val d = Icon(c, icon)
        override fun onDraw(cv: Canvas) {
            val s = dpi(c, 24); val l = (width - s) / 2; val t = (height - s) / 2
            d.color = if (isPressed && eink(c)) paper(c) else ink(c)
            d.setBounds(l, t, l + s, t + s); d.draw(cv)
        }
        override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
    }.apply {
        contentDescription = desc
        val size = dpi(c, 48)
        layoutParams = LinearLayout.LayoutParams(size, size)
        if (eink(c)) {
            val b = dpi(c, 2)
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), box(c, ink(c), b))
                addState(intArrayOf(), box(c, paper(c), b))
            }
            isClickable = true; isFocusable = true
        } else pressable(this, borderless = true)
        setOnClickListener(onClick)
    }

    /** A screen's top: back, the title, and its actions. */
    fun topBar(a: Activity, title: CharSequence, actions: List<View> = emptyList()): LinearLayout {
        val c = a
        val e = eink(c)
        val bar = row(c).apply { setPadding(dpi(c, if (e) 12 else 4), dpi(c, 8), dpi(c, 12), dpi(c, 8)); minimumHeight = dpi(c, 64) }
        bar.addView(iconButton(c, Icon.Kind.BACK, c.getString(R.string.back)) { a.finish(); noTransition(a) })
        bar.addView(text(c, title, 22f, bold = e).apply {
            setPadding(dpi(c, if (e) 14 else 8), 0, dpi(c, 8), 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }, weight())
        for ((k, v) in actions.withIndex()) {
            if (k > 0) bar.addView(View(c), LinearLayout.LayoutParams(dpi(c, if (e) 8 else 4), 1))
            bar.addView(v)
        }
        return bar
    }

    /** A card: a rounded tonal surface (modern), or a 2px-bordered box (e-ink). */
    fun card(c: Context) = column(c).apply {
        background = if (eink(c)) box(c, paper(c)) else box(c, pal(c).card, 0, dp(c, 26f))
        clipToOutline = true
    }
    fun cardParams(c: Context) = full().apply { topMargin = dpi(c, 12) }

    /** A section's name: small and in the accent colour (modern), or bold (e-ink). */
    fun header(c: Context, s: CharSequence) = text(c, s, if (eink(c)) 18f else 14f, bold = true, color = pal(c).primary).apply {
        setPadding(dpi(c, 20), dpi(c, 18), dpi(c, 20), dpi(c, 4))
    }

    /** A line between rows: inset and faint (modern), or whole (e-ink). */
    fun divider(c: Context) = View(c).apply {
        setBackgroundColor(if (eink(c)) ink(c) else pal(c).outlineVariant)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(c, 1)).apply {
            if (!eink(c)) { marginStart = dpi(c, 20); marginEnd = dpi(c, 20) }
        }
    }

    fun rule(c: Context) = View(c).apply {
        setBackgroundColor(if (eink(c)) ink(c) else pal(c).outlineVariant)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(c, if (eink(c)) 2 else 1)).apply {
            topMargin = dpi(c, 10); bottomMargin = dpi(c, 10)
        }
    }

    /** A choice among a few: a chip, the chosen one filled. */
    fun chip(c: Context, s: CharSequence, on: Boolean, onClick: (View) -> Unit) = text(c, s, 14f, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = dpi(c, if (eink(c)) 40 else 36); minWidth = dpi(c, 52)
        setPadding(dpi(c, 14), dpi(c, 6), dpi(c, 14), dpi(c, 6))
        chipState(this, on)
        isClickable = true
        setOnClickListener(onClick)
    }

    /** A chip's look, on or off. */
    fun chipState(v: TextView, on: Boolean) {
        val c = v.context; val p = pal(c)
        if (eink(c)) {
            v.background = box(c, if (on) ink(c) else paper(c))
            v.setTextColor(if (on) paper(c) else ink(c))
        } else {
            v.setTextColor(if (on) p.onSecondaryContainer else p.onSurfaceVariant)
            val r = dp(c, 8f)
            val content = if (on) box(c, p.secondaryContainer, 0, r) else box(c, 0, dpi(c, 1), r, p.outline)
            v.background = RippleDrawable(ColorStateList.valueOf(alpha(ink(c), .12f)), content, box(c, 0xFF000000.toInt(), 0, r))
        }
    }

    /** A chip that is on or off by itself. */
    fun toggle(c: Context, s: CharSequence, start: Boolean, onChange: (Boolean) -> Unit): TextView {
        var on = start
        return chip(c, s, on) { v -> on = !on; chipState(v as TextView, on); onChange(on) }
    }

    fun column(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    fun row(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun wrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    fun full() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    /** The window in the look's background, its bars too; in e-ink, no animations. */
    fun window(a: Activity) {
        if (eink(a)) a.window.setWindowAnimations(0)
        val p = pal(a)
        a.window.setBackgroundDrawable(if (eink(a)) ColorDrawable(paper(a)) else
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.pageTop, p.pageBottom)))
        @Suppress("DEPRECATION") run {
            a.window.statusBarColor = p.pageTop
            a.window.navigationBarColor = p.pageBottom
        }
        val lightBars = android.graphics.Color.luminance(p.pageTop) > .5f
        @Suppress("DEPRECATION")
        a.window.decorView.systemUiVisibility = if (!lightBars) 0 else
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

    /** In e-ink, screens change without a transition; in the modern look, as Android moves them. */
    fun noTransition(a: Activity) {
        if (eink(a)) @Suppress("DEPRECATION") a.overridePendingTransition(0, 0)
    }

    fun scroll(c: Context, v: View) = android.widget.ScrollView(c).apply {
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        addView(v)
    }
}

/**
 * The few icons the screens need, drawn as 2dp strokes on a 24dp grid (no icon font, no library);
 * the ones that point mirrored in a right-to-left language.
 */
class Icon(private val c: Context, private val kind: Kind) : Drawable() {
    enum class Kind { CLOCK, BACK, CHEVRON, EXPAND, COLLAPSE, GEAR, BOOK, PIN, SUNRISE, SUNSET, MOON, DOWNLOAD }
    var color = Ui.ink(c)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun draw(cv: Canvas) {
        val b = bounds; val s = b.width() / 24f
        cv.save(); cv.translate(b.left.toFloat(), b.top.toFloat()); cv.scale(s, s)
        val rtl = c.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        if (rtl && (kind == Kind.BACK || kind == Kind.CHEVRON)) { cv.translate(24f, 0f); cv.scale(-1f, 1f) }
        p.color = color; p.strokeWidth = 2f; p.style = Paint.Style.STROKE
        fun l(x1: Float, y1: Float, x2: Float, y2: Float) = cv.drawLine(x1, y1, x2, y2, p)
        fun poly(vararg xy: Float) = cv.drawPath(Path().apply { moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1]) }, p)
        when (kind) {
            Kind.CLOCK -> { cv.drawCircle(12f, 13f, 8f, p); poly(12f, 9f, 12f, 13f, 14.5f, 15f); l(10f, 2.5f, 14f, 2.5f) }
            Kind.BACK -> { l(20f, 12f, 4.5f, 12f); poly(11f, 5f, 4f, 12f, 11f, 19f) }
            Kind.CHEVRON -> poly(9f, 5.5f, 15.5f, 12f, 9f, 18.5f)
            Kind.EXPAND -> poly(5.5f, 9f, 12f, 15.5f, 18.5f, 9f)
            Kind.COLLAPSE -> poly(5.5f, 15f, 12f, 8.5f, 18.5f, 15f)
            Kind.DOWNLOAD -> { l(12f, 3.5f, 12f, 15f); poly(7f, 10.5f, 12f, 15.5f, 17f, 10.5f); l(4.5f, 20f, 19.5f, 20f) }
            Kind.GEAR -> {
                cv.drawCircle(12f, 12f, 3f, p)
                cv.drawCircle(12f, 12f, 6.6f, p)
                p.strokeWidth = 3.2f; p.strokeCap = Paint.Cap.BUTT
                for (k in 0 until 8) {
                    val a = k * Math.PI / 4; val x = Math.cos(a).toFloat(); val y = Math.sin(a).toFloat()
                    l(12 + 6.6f * x, 12 + 6.6f * y, 12 + 9.6f * x, 12 + 9.6f * y)
                }
                p.strokeCap = Paint.Cap.ROUND
            }
            Kind.BOOK -> {
                cv.drawPath(Path().apply {
                    moveTo(12f, 6.5f); cubicTo(9.5f, 4.8f, 6f, 4.5f, 3f, 5f); lineTo(3f, 18.5f); cubicTo(6f, 18f, 9.5f, 18.3f, 12f, 20f)
                    cubicTo(14.5f, 18.3f, 18f, 18f, 21f, 18.5f); lineTo(21f, 5f); cubicTo(18f, 4.5f, 14.5f, 4.8f, 12f, 6.5f); close()
                }, p)
                l(12f, 6.5f, 12f, 20f)
            }
            Kind.PIN -> {
                cv.drawPath(Path().apply {
                    moveTo(12f, 21.5f); cubicTo(9f, 18.5f, 5f, 14f, 5f, 9.5f); arcTo(RectF(5f, 2.5f, 19f, 16.5f), 180f, 180f)
                    cubicTo(19f, 14f, 15f, 18.5f, 12f, 21.5f); close()
                }, p)
                cv.drawCircle(12f, 9.5f, 2.4f, p)
            }
            Kind.SUNRISE, Kind.SUNSET -> {
                l(2.5f, 19f, 21.5f, 19f)
                cv.drawArc(RectF(7f, 12f, 17f, 22f), 180f, 180f, false, p)
                l(12f, 2.5f, 12f, 9f)
                if (kind == Kind.SUNRISE) poly(9f, 5.5f, 12f, 2.5f, 15f, 5.5f) else poly(9f, 6f, 12f, 9f, 15f, 6f)
                l(3.5f, 13f, 5.2f, 14.2f); l(20.5f, 13f, 18.8f, 14.2f)
            }
            Kind.MOON -> cv.drawPath(Path().apply {
                moveTo(20f, 14.5f); cubicTo(15f, 17f, 8f, 13f, 9.5f, 4f); cubicTo(5.5f, 5.5f, 3.5f, 9f, 3.5f, 12.5f)
                cubicTo(3.5f, 17.5f, 7.5f, 21f, 12f, 21f); cubicTo(15.5f, 21f, 18.5f, 18.5f, 20f, 14.5f); close()
            }, p)
        }
        cv.restore()
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth() = Ui.dpi(c, 24)
    override fun getIntrinsicHeight() = Ui.dpi(c, 24)
}

/** An icon as a view, [size] dp square. */
fun iconView(c: Context, k: Icon.Kind, size: Int = 24, color: Int = Ui.ink(c)) = android.widget.ImageView(c).apply {
    setImageDrawable(Icon(c, k).apply { this.color = color })
    layoutParams = LinearLayout.LayoutParams(Ui.dpi(c, size), Ui.dpi(c, size))
}

/**
 * A setting that is on or off. Modern: its words, then Material's switch at the end. E-ink: the
 * site's checkbox (a 2px square, filled with a cut-out tick when on), then its words.
 */
class CheckRow(c: Context, label: CharSequence, var checked: Boolean, summary: CharSequence? = null,
               private val radio: Boolean = false, private val onChange: (Boolean) -> Unit) : LinearLayout(c) {
    private val eink = Ui.eink(c)
    private val pal = Ui.pal(c)
    private val mark = object : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (radio) {
                // One of several: a ring, with a dot in it when chosen.
                val d = Ui.dp(c, 1f)
                p.color = if (eink) Ui.ink(c) else if (checked) pal.primary else pal.onSurfaceVariant
                p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d
                cv.drawCircle(w / 2, h / 2, 9 * d, p)
                if (checked) { p.style = Paint.Style.FILL; cv.drawCircle(w / 2, h / 2, 5 * d, p) }
                return
            }
            if (eink) {
                val i = Ui.dp(c, 1f); p.strokeWidth = Ui.dp(c, 2f); p.strokeCap = Paint.Cap.SQUARE
                p.color = Ui.ink(c)
                p.style = if (checked) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                cv.drawRect(i, i, w - i, h - i, p)
                if (checked) {
                    p.color = Ui.paper(c); p.style = Paint.Style.STROKE
                    cv.drawLine(w * .25f, h * .52f, w * .43f, h * .7f, p)
                    cv.drawLine(w * .43f, h * .7f, w * .77f, h * .3f, p)
                }
                return
            }
            // Material 3's switch: a 52×32 track; its thumb 24 at the end with a tick when on, 16 at the start when off.
            val d = Ui.dp(c, 1f); val r = h / 2
            val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val on = if (rtl) r else w - r; val off = if (rtl) w - r else r
            p.style = Paint.Style.FILL
            p.color = if (checked) pal.primary else pal.containerHigh
            cv.drawRoundRect(0f, 0f, w, h, r, r, p)
            if (!checked) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = pal.outline
                cv.drawRoundRect(d, d, w - d, h - d, r - d, r - d, p)
                p.style = Paint.Style.FILL; cv.drawCircle(off, r, 8 * d, p)
            } else {
                p.color = pal.onPrimary; cv.drawCircle(on, r, 12 * d, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = pal.primary
                val s = 5.5f * d
                cv.drawPath(Path().apply { moveTo(on - s, r); lineTo(on - s * .3f, r + s * .7f); lineTo(on + s, r - s * .75f) }, p)
            }
        }
    }

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        minimumHeight = Ui.dpi(c, 56)
        setPadding(Ui.dpi(c, 20), Ui.dpi(c, 10), Ui.dpi(c, 20), Ui.dpi(c, 10))
        val words = Ui.column(c)
        words.addView(Ui.text(c, label, if (eink) 17f else 16f).apply { setLineSpacing(0f, 1.05f) }, Ui.full())
        if (summary != null) words.addView(Ui.quiet(c, summary), Ui.full())
        if (eink || radio) {
            val size = Ui.dpi(c, if (radio) 24 else 22)
            addView(mark, LayoutParams(size, size).apply { marginEnd = Ui.dpi(c, 14) })
            addView(words, Ui.weight())
        } else {
            addView(words, Ui.weight())
            addView(mark, LayoutParams(Ui.dpi(c, 52), Ui.dpi(c, 32)).apply { marginStart = Ui.dpi(c, 16) })
        }
        Ui.pressable(this)
        setOnClickListener {
            if (radio && checked) return@setOnClickListener
            checked = !checked; mark.invalidate(); onChange(checked)
        }
    }

    /** Set without calling back (for choices that exclude each other). */
    fun set(v: Boolean) { checked = v; mark.invalidate() }
}

/** A setting with a few values: its sentence, the value in it, and a chip for each value. */
class ChoiceRow(c: Context, private val label: (Int) -> CharSequence, private val values: List<Int>, start: Int,
                private val name: (Int) -> CharSequence = { it.toString() }, private val onChange: (Int) -> Unit) : LinearLayout(c) {
    private var value = start
    private val t = Ui.text(c, label(start), if (Ui.eink(c)) 17f else 16f)
    private val strip = Ui.row(c)

    init {
        orientation = VERTICAL
        setPadding(Ui.dpi(c, 20), Ui.dpi(c, 12), Ui.dpi(c, 20), Ui.dpi(c, 14))
        addView(t, Ui.full())
        addView(android.widget.HorizontalScrollView(c).apply {
            isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; addView(strip)
        }, Ui.full().apply { topMargin = Ui.dpi(c, 10) })
        draw()
    }

    private fun draw() {
        strip.removeAllViews()
        for ((k, v) in values.withIndex()) strip.addView(Ui.chip(context, name(v), v == value) {
            value = v; t.text = label(v); draw(); onChange(v)
        }, Ui.wrap().apply { if (k > 0) marginStart = Ui.dpi(context, 8) })
    }
}
