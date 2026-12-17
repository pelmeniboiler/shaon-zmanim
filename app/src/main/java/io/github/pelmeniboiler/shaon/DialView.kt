package io.github.pelmeniboiler.shaon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The site's dial (#zman-dial, viewBox -110 -110 220 220): counterclockwise, Hebrew letters, א at
 * the top; dots at the day's zmanim; two inverted subdials, the chalakim (a coarse hand over 12
 * marks of 90, a fine hand within them) and the regaim; the hand and the hub. Where the site draws
 * the sun or the moon, an aperture: a lunisolar wheel. A 24-hour wheel turns behind a dome: its
 * day half light, with the sun, rising at the right of the horizon at netz and setting at the left
 * at shkia; its night half dark, with the moon opposite the sun. Each half of the turn is twelve
 * sha'ot zmaniyot (a watch's wheel would turn evenly: this one can follow the day). By day the sun
 * is up, by night the moon, at its phase: its lit part light on the dark half, so the new moon is
 * dark on dark. Redrawn, never animated.
 */
class DialView(c: Context) : View(c) {
    var now: Zmanim.Now? = null
    var t: Long = 0

    private val pal = Ui.pal(c)
    private val eink = Ui.eink(c)
    private val ink = pal.onSurface
    private val paper = pal.surface
    /** The face, its marks and letters, the zman dots and the hand: in e-ink the two colours; modern, Material's roles. */
    private val face = if (eink) paper else pal.card
    private val rim = if (eink) ink else pal.outlineVariant
    private val tick = if (eink) ink else pal.onSurfaceVariant
    private val hand = if (eink) ink else pal.primary
    /** The subdials, inverted: a filled disc, their marks cut out of it. */
    private val sub = if (eink) ink else pal.secondaryContainer
    private val subMark = if (eink) paper else pal.onSecondaryContainer
    /** The aperture's day half and the moon's light; its night half and the sun. */
    private val light = pal.sky
    private val darkC = pal.night
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; typeface = Ui.frank(c); textAlign = Paint.Align.CENTER; textSize = 15f
    }

    companion object {
        private const val R_FACE = 79f
        /** How tall the view is for its width: the e-ink dial a circle; the watch, its lugs running out above and below. */
        fun aspect(c: Context) = if (Ui.eink(c)) 1f else Face.HEAD_H / 228f
    }

    override fun onMeasure(w: Int, h: Int) {
        // As wide as it may be (upright, the screen's width), but never taller than most of the screen.
        val dm = resources.displayMetrics
        val a = aspect(context)
        val size = minOf(MeasureSpec.getSize(w), (dm.heightPixels * 0.72f / a).toInt(), Ui.dpi(context, 520))
        setMeasuredDimension(size, (size * a).toInt())
    }

    /** Hour h (counterclockwise from the top), as an angle on the screen. */
    private fun ang(h: Double) = Math.toRadians(-h * 30 - 90)
    private fun x(a: Double, r: Double) = (cos(a) * r).toFloat()
    private fun y(a: Double, r: Double) = (sin(a) * r).toFloat()

    private fun line(cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, color: Int) {
        stroke.strokeWidth = w; stroke.color = color; cv.drawLine(x1, y1, x2, y2, stroke)
    }

    override fun onDraw(cv: Canvas) {
        if (!eink) { watch(cv); return }
        val s = width / 220f
        cv.save(); cv.translate(width / 2f, height / 2f); cv.scale(s, s)
        if (eink) {
            // The rim (.zman-rim: the background, a 2.5 stroke), the ticks (2) and the letters (15px).
            fill.color = face; cv.drawCircle(0f, 0f, 104f, fill)
            stroke.strokeWidth = 2.5f; stroke.color = rim; cv.drawCircle(0f, 0f, 104f, stroke)
            for (i in 0 until 12) {
                val a = ang(i.toDouble())
                line(cv, x(a, 96.0), y(a, 96.0), x(a, 88.0), y(a, 88.0), 2f, tick)
                cv.drawText(Zmanim.HOUR_LETTERS[i], x(a, 74.0), y(a, 74.0) + 5f, letters)
            }
        } else {
            // One UI's stopwatch, a little: a bright disc floating on a soft shadow, a ring of fine
            // ticks around it (six to a sha'ah, one for every ten of its minutes), the letters within.
            fill.color = face
            fill.setShadowLayer(7f, 0f, 2.5f, Ui.alpha(0xFF000000.toInt(), if (Ui.night(context)) .5f else .13f))
            cv.drawCircle(0f, 0f, R_FACE, fill)
            fill.clearShadowLayer()
            for (i in 0 until 72) {
                val a = ang(i / 6.0); val major = i % 6 == 0
                line(cv, x(a, if (major) 87.0 else 90.0), y(a, if (major) 87.0 else 90.0), x(a, 100.0), y(a, 100.0),
                    if (major) 2.4f else 1.1f, if (major) tick else Ui.alpha(tick, .45f))
            }
            for (i in 0 until 12) {
                val a = ang(i.toDouble())
                cv.drawText(Zmanim.HOUR_LETTERS[i], x(a, 64.0), y(a, 64.0) + 5f, letters)
            }
        }
        val n = now
        fill.color = hand
        if (n != null && n.period.day) for (z in Zmanim.Zman.entries) {
            if (z.hours <= 0 || z.hours >= 12) continue
            val a = ang(z.hours)
            cv.drawCircle(x(a, if (eink) 83.0 else 83.5), y(a, if (eink) 83.0 else 83.5), if (z == Zmanim.Zman.CHATZOT) 3f else 2.1f, fill)
        }
        if (n != null) {
            // Within the modern face, the aperture and the subdials a little smaller.
            cv.save(); if (!eink) cv.scale(.8f, .8f)
            aperture(cv, n)
            // Chalakim (left): coarse hand by the hour's 1080, fine hand by the 90 within.
            subdial(cv, -35f) {
                for (i in 0 until 12) {
                    val a = ang(i.toDouble()); val r2 = if (i % 6 == 0) 13.0 else 16.0
                    line(cv, x(a, 19.0), y(a, 19.0), x(a, r2), y(a, r2), 1f, subMark)
                }
                val fine = ang((n.chalakim % 90) / 90 * 12)
                line(cv, 0f, 0f, x(fine, 16.0), y(fine, 16.0), 1.2f, subMark)
                val coarse = ang(n.chalakim / 1080 * 12)
                line(cv, 0f, 0f, x(coarse, 9.0), y(coarse, 9.0), 2.5f, subMark)
            }
            // Regaim (right): one turn a chelek.
            subdial(cv, 35f) {
                val a = ang(n.regaim / 76 * 12)
                line(cv, 0f, 0f, x(a, 15.0), y(a, 15.0), 2f, subMark)
            }
            cv.restore()
            val a = ang(n.hourF)
            if (eink) {
                // The hand (3, round, to 78) and the hub (4).
                line(cv, 0f, 0f, x(a, 78.0), y(a, 78.0), 3f, hand)
                fill.color = hand; cv.drawCircle(0f, 0f, 4f, fill)
            } else {
                // A long, fine hand through the hub, out over the ticks; the hub a ring.
                val back = a + Math.PI
                line(cv, x(back, 14.0), y(back, 14.0), x(a, 101.0), y(a, 101.0), 2.2f, hand)
                fill.color = hand; cv.drawCircle(0f, 0f, 5f, fill)
                fill.color = face; cv.drawCircle(0f, 0f, 1.8f, fill)
            }
        }
        cv.restore()
    }

    private val col = Face.colors(c)

    /**
     * The phone's tilt, in radians about the dial's x and y axes, from where it has rested the last few seconds: so
     * turning it in the hand swings the light across the dial as turning a wrist does, and held still it settles.
     */
    internal val tilt = floatArrayOf(0f, 0f)
    private val rest = FloatArray(3); private var rested = false
    private val gravity = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            val g = e.values
            if (!rested) { g.copyInto(rest, 0, 0, 3); rested = true }
            for (i in 0..2) rest[i] += (g[i] - rest[i]) * .015f
            // Device x is the screen's right, y its top: a top tipped away, the light seems to come from lower down.
            val dx = (g[0] - rest[0]) / 9.81f; val dy = (g[1] - rest[1]) / 9.81f
            tilt[1] = tilt[1] + ((-dx * 1.4f).coerceIn(-.45f, .45f) - tilt[1]) * .3f
            tilt[0] = tilt[0] + ((dy * 1.4f).coerceIn(-.45f, .45f) - tilt[0]) * .3f
        }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (eink || android.os.Build.VERSION.SDK_INT < 33) return
        val sm = context.getSystemService(android.hardware.SensorManager::class.java) ?: return
        val s = sm.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(gravity, s, android.hardware.SensorManager.SENSOR_DELAY_GAME)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.getSystemService(android.hardware.SensorManager::class.java)?.unregisterListener(gravity)
        rested = false
    }
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG)
    /** Where the clock is, for its calendar and what the day is. */
    var place: Place? = null

    /** The calendar's wheels and the day's scene, worked out once a minute, not every frame. */
    private class Cal(val minute: Long, val day: java.time.LocalDate?, val dow: Int, val date: Int, val month: Int, val months: List<String>,
                      val year: String, val scene: Scene.Now)
    private var cal: Cal? = null
    /** Each wheel's place as it turns: where it was, where it is going, and when it set off. */
    private class Wheel(var from: Float = Float.NaN, var to: Float = 0f, var at: Long = 0L) {
        fun go(v: Float, size: Int, ms: Long) {
            if (from.isNaN()) { from = v; to = v; return }
            if (v == Math.floorMod(to.toInt(), size).toFloat()) return
            // Always forward, as a calendar's wheels turn.
            val cur = Math.floorMod(to.toInt(), size); var steps = v.toInt() - cur; if (steps <= 0) steps += size
            from = pos(ms); to = to.toInt() + steps.toFloat(); at = ms
        }
        /** Eased out, a slight overshoot as it clicks home. */
        fun pos(ms: Long): Float {
            if (from.isNaN()) return to
            val u = ((ms - at) / DUR.toFloat()).coerceIn(0f, 1f)
            val c = 1.7f; val e = 1 + (c + 1) * (u - 1) * (u - 1) * (u - 1) + c * (u - 1) * (u - 1)
            return from + (to - from) * e
        }
        companion object { const val DUR = 900L }
    }
    private val dayW = Wheel(); private val unitsW = Wheel(); private val tensW = Wheel(); private val monthW = Wheel()

    private fun calendar(t: Long): Cal {
        val min = t / 60_000
        cal?.let { if (it.minute == min) return it }
        val p = place ?: return Cal(min, null, 0, 1, 1, listOf(""), "", Scene.Now(emptyList())).also { cal = it }
        val day = HebrewDate(p).torahDay(t)
        val d = Day(day, p.israel, p.jerusalem)
        val months = (1..13).map { HebNum.month(it, d.leap) }
        val scene = runCatching { Scene.at(p, t, Prefs.Settings(context).candleMinutes(p)) }.getOrElse { Scene.Now(emptyList()) }
        return Cal(min, day, d.dow, d.d, d.m, months, HebNum.year(d.y), scene).also { cal = it }
    }

    /**
     * The big date's discs. The units: blank and א to ט, ten letters as a big date's units are ten figures. The tens: a
     * star of six arms, blank, י, ט, י, כ, ל, so that it only ever steps forward: 15 and 16 are טו and טז, never
     * the Name, so their tens is a ט between two arms of י. The letters bare, as the hours' are (יא, יב) and as a
     * luach prints its days.
     */
    private val unitsL = listOf("", "א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט")
    private val tensL = listOf("", "י", "ט", "י", "כ", "ל")
    private fun units(d: Int) = if (d % 10 == 0) 0 else unitsL.indexOf(HebNum.letters(d).last().toString())
    private fun tens(d: Int) = when { d < 10 -> 0; d < 15 -> 1; d < 17 -> 2; d < 20 -> 3; d < 30 -> 4; else -> 5 }

    /** The modern look: the sky and the day's scene in the window, the wheels under theirs, the plate, its light, the hands. */
    private fun watch(cv: Canvas) {
        // The dial's 220 units and a little more about them, for the case's shadow on the page.
        val s = width / 228f
        val px = (width * 220f / 228f).toInt()
        cv.save(); cv.translate(width / 2f, height / 2f); cv.scale(s, s)
        val n = now
        val ms = android.os.SystemClock.uptimeMillis()
        val sun = n?.let { Lunisolar.sun(it) } ?: 270.0
        val phase = Zmanim.moonPhase(t)
        val k = calendar(t)
        val night = (1 - Sky.smooth(-.15f, .12f, sin(Math.toRadians(sun)).toFloat()))
        val light = Sky.light(sun, phase)
        val warm = k.scene.flames.coerceAtMost(9) / 9f * night
        val lit = if (warm > 0) Sky.Light(Ui.blend(light.color, 0xFFFFA24A.toInt(), warm), light.strength + warm * .35f, light.dirDeg) else light
        Face.lights(lit, col, tilt)
        // The enamel sky disc under its window, and the day's scene before it.
        // Each layer under the dial slides against its openings as the phone is tipped, the deeper the further.
        val skyShift = Face.parallax(Face.SKY_DEPTH, tilt); val discShift = Face.parallax(Face.DISC_DEPTH, tilt)
        val dayShift = Face.parallax(Face.DAY_DEPTH, tilt); val yearShift = Face.parallax(Face.YEAR_DEPTH, tilt)
        cv.save()
        cv.clipPath(Face.slotPath(1.2f))
        cv.translate(skyShift[0], skyShift[1])
        Enamel.draw(cv, px, sun, phase, cv.isHardwareAccelerated)
        Scene.draw(cv, k.scene, sun, phase, ms)
        cv.restore()
        // The wheels, under the plate.
        if (k.day != null) {
            dayW.go(k.dow.toFloat(), 7, ms)
            unitsW.go(units(k.date).toFloat(), 10, ms); tensW.go(tens(k.date).toFloat(), 6, ms)
            monthW.go((k.month - 1).toFloat(), 13, ms)
            Face.dayWheel(cv, context, dayW.pos(ms), col, dayShift)
            // The big date: the units' ring and the tens' star on one arbor to the right of the pair (docs/DIAL.md).
            val ua = Face.DATE_ARBOR + Face.TENS[0] - Face.UNITS[0]
            Face.drum(cv, context, Face.UNITS, unitsL, unitsW.pos(ms), col, 13.5f, 1f, ua, shift = discShift)
            Face.drum(cv, context, Face.TENS, tensL, tensW.pos(ms), col, 13.5f, 1f, Face.DATE_ARBOR, arms = 6, shift = discShift)
            // The month's disc, thirteen names, on an arbor to the window's left.
            Face.drum(cv, context, Face.MONTH, k.months, monthW.pos(ms), col, 7f, -1f, 25f, shift = discShift)
            Face.drum(cv, context, Face.YEAR, listOf(k.year), 0f, col, 7f, shift = yearShift)
        }
        Face.under(cv, context, px)
        val shaded = Face.plate(cv, context, px, lit, col, bmp, tilt)
        Face.sheen(cv, context, px, lit, col, shaded)
        val la = Math.toRadians(lit.dirDeg)
        val lx = cos(la).toFloat(); val ly = -sin(la).toFloat()
        if (!shaded) Face.gems(cv, col, lit, ms)
        if (n != null) {
            val (lx0, ly0) = Face.SUBS[0]; val (rx, ry) = Face.SUBS[1]
            Face.subHand(cv, lx0, ly0, ang(n.chalakim / 1080 * 12), 10f, 1.8f, col)
            Face.subHand(cv, lx0, ly0, ang((n.chalakim % 90) / 90 * 12), 16.5f, .8f, col)
            Face.subHand(cv, rx, ry, ang(n.regaim / 76 * 12), 16.5f, 1f, col)
            Face.hand(cv, (-n.hourF * 30).toFloat(), lx, ly, col)
        }
        Face.crystal(cv, lit, col, tilt)
        Face.case(cv, col, Ui.pal(context).pageTop)
        Face.film(cv, s)
        cv.restore()
    }

    /** An inverted subdial at (dx, 30), r 20: a filled disc, its marks and hands cut out in the background colour. */
    private inline fun subdial(cv: Canvas, dx: Float, draw: () -> Unit) {
        cv.save(); cv.translate(dx, 30f)
        fill.color = sub; cv.drawCircle(0f, 0f, 20f, fill)
        stroke.strokeWidth = 1.5f; stroke.color = sub; cv.drawCircle(0f, 0f, 20f, stroke)
        draw()
        cv.restore()
    }

    /** The lunisolar aperture: a dome over a horizon, at (0, -26), radius 30. */
    private fun aperture(cv: Canvas, n: Zmanim.Now) {
        val cy = -26f; val r = 30f
        val dome = RectF(-r, cy - r, r, cy + r)
        val window = Path().apply { moveTo(-r, cy); arcTo(dome, 180f, 180f); close() }
        // The wheel, in degrees counterclockwise from the right of the horizon: the day's half above it.
        val sun = Lunisolar.sun(n)
        val phase = Zmanim.moonPhase(t)
        val moon = Lunisolar.moon(sun)
        val track = 19.0
        cv.save(); cv.clipPath(window)
        run {
            fill.color = light; cv.drawPath(window, fill)
            // The night half: the half-turn centred on the moon (on the screen y runs down, so angles turn the other way).
            fill.color = darkC
            cv.drawArc(RectF(-2 * r, cy - 2 * r, 2 * r, cy + 2 * r), (-moon - 90).toFloat(), 180f, true, fill)
            body(cv, sun, track, cy) { sunDisc(cv) }
            body(cv, moon, track, cy) { moonDisc(cv, phase, 6.5f) }
        }
        cv.restore()
        stroke.color = if (eink) ink else pal.outline; stroke.strokeWidth = 1.5f
        cv.drawArc(dome, 180f, 180f, false, stroke)
        cv.drawLine(-r, cy, r, cy, stroke)
    }

    private inline fun body(cv: Canvas, deg: Double, r: Double, cy: Float, draw: () -> Unit) {
        val a = Math.toRadians(deg)
        cv.save(); cv.translate((cos(a) * r).toFloat(), cy - (sin(a) * r).toFloat()); draw(); cv.restore()
    }

    /** .dn-sun, three quarters of the site's size: a disc and eight rays, dark on the day half. */
    private fun sunDisc(cv: Canvas) {
        fill.color = darkC; cv.drawCircle(0f, 0f, 4.1f, fill)
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            line(cv, x(a, 6.0), y(a, 6.0), x(a, 8.3), y(a, 8.3), 1.1f, darkC)
        }
    }

    /** .dn-moon, the site's moonPath: only its lit part is drawn, light on the night half; the rest is the dark. */
    private fun moonDisc(cv: Canvas, phase: Double, r: Float) {
        fill.color = light
        cv.drawPath(Lunisolar.moonPath(phase, r), fill)
    }
}

/**
 * The lunisolar wheel's geometry, in degrees counterclockwise from the right of the horizon (0:
 * rising, 90: at the top, 180: setting; above the horizon between 0 and 180).
 */
object Lunisolar {
    /** The sun: netz at 0, chatzot at 90, shkia at 180, each half of the turn twelve sha'ot zmaniyot. */
    fun sun(day: Boolean, hourF: Double) = if (day) hourF / 12 * 180 else 180 + hourF / 12 * 180
    fun sun(n: Zmanim.Now) = sun(n.period.day, n.hourF)

    /** The moon: on the night half, opposite the sun (up when the sun is down); its phase is drawn, not placed. */
    fun moon(sun: Double) = sun + 180

    /** The moon's lit part at [phase], radius [r], about (0, 0): the site's moonPath. */
    fun moonPath(phase: Double, r: Float): Path {
        val waxing = phase < 0.5
        val k = cos(phase * 2 * Math.PI)
        val rx = (abs(k) * r).toFloat()
        return Path().apply {
            moveTo(0f, -r)
            arcTo(RectF(-r, -r, r, r), -90f, if (waxing) 180f else -180f)
            arcTo(RectF(-rx, -r, rx, r), 90f, if (waxing == (k > 0)) -180f else 180f)
            close()
        }
    }

    /** Whether a body at [deg] is above the horizon. */
    fun up(deg: Double) = Math.floorMod(Math.round(deg * 1000), 360_000L).let { it in 1 until 180_000 }
}
