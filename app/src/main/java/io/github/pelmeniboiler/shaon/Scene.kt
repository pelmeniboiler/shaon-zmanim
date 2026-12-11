package io.github.pelmeniboiler.shaon

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * What the day is, standing on the lunisolar window's horizon, for a clock left open all year:
 * Shabbat's and Yom Tov's candles from candle lighting until midnight, their flames flickering;
 * the chanukiah, lit with the night's count and the shamash (unlit by day); the sukkah, a lamp
 * inside it at night; Lag BaOmer's bonfire throwing sparks; the almond tree in blossom on Tu
 * BiShvat; the shofar on Rosh Hashana; the seder's cup and matzot on Pesach; sheaves of wheat on
 * Shavuot. Their flames light the dial a little ([glow]).
 */
object Scene {
    enum class Kind { CANDLES, CHANUKIAH, SUKKAH, BONFIRE, ALMOND, SHOFAR, SEDER, MATZAH, WHEAT }
    class Item(val kind: Kind, val lit: Int = 0)
    class Now(val items: List<Item>) {
        /** How much flame there is: the dial's warm light. */
        val flames get() = items.sumOf { when (it.kind) { Kind.CANDLES -> it.lit; Kind.CHANUKIAH -> if (it.lit > 0) it.lit + 1 else 0; Kind.BONFIRE -> 8; Kind.SUKKAH -> it.lit * 2; else -> 0 } }
    }

    /** What stands in the window at [t], for [place] ([candleMin]: minutes before shkia that candles are lit). */
    fun at(place: Place, t: Long, candleMin: Int): Now {
        val zone = ZoneId.of(place.tz)
        val civil = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val cal = HebrewDate(place)
        val sun = Zmanim.sunTimes(cal.noon(civil), place.lat, place.lon) ?: return Now(emptyList())
        val today = Day(civil, place.israel, place.jerusalem)
        val tomorrow = today.next()
        val evening = t >= sun.sunset
        val beforeDawn = t < sun.sunrise
        val night = evening || beforeDawn
        // Lights burn from shkia (or candle lighting) until midnight, when the civil day turns.
        val untilMidnight = evening
        val candleTime = !evening && t >= sun.sunset - candleMin * 60_000L
        val eveOfRest = tomorrow.shabbat || tomorrow.yomTov
        // The Hebrew day this moment belongs to.
        val d = if (evening) tomorrow else today
        val out = mutableListOf<Item>()

        // Chanukah: tonight's lights; on Friday afternoon, before Shabbat's candles.
        val chanukahTonight = tomorrow.chanukah
        when {
            (untilMidnight || (candleTime && today.dow == 5)) && chanukahTonight > 0 -> out += Item(Kind.CHANUKIAH, chanukahTonight)
            d.chanukah > 0 -> out += Item(Kind.CHANUKIAH, 0)
        }
        // Shabbat's and Yom Tov's candles, from candle lighting until midnight.
        if (eveOfRest && (candleTime || untilMidnight)) out += Item(Kind.CANDLES, 2)
        // Sukkot: the sukkah, its lamp lit at night.
        if (d.m == Heb.TISHREI && d.d in 15..21) out += Item(Kind.SUKKAH, if (night) 1 else 0)
        // Lag BaOmer: its night's bonfire.
        if (d.omer == 33 && night) out += Item(Kind.BONFIRE)
        if (d.m == Heb.SHEVAT && d.d == 15) out += Item(Kind.ALMOND)
        if (d.roshHashana) out += Item(Kind.SHOFAR)
        if (d.m == Heb.NISAN && d.d in 15..22) out += Item(if (night && (d.d == 15 || (!place.israel && d.d == 16))) Kind.SEDER else Kind.MATZAH)
        if (d.m == Heb.SIVAN && d.d in 6..(if (place.israel) 6 else 7)) out += Item(Kind.WHEAT)
        return Now(out)
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A flame (or a lamp: [size] 0) found while drawing an item: lit in the light pass, and lighting what is near it. */
    private class Light(val x: Float, val y: Float, val size: Float, val seed: Int)
    private val lights = mutableListOf<Light>()
    /** While true the items draw only their bodies, and their flames are noted in [lights]. */
    private var solid = false
    private val layer = Paint()
    private val fx = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    /** Where the window's light comes from: the sun (or by night the moon), its colour and height, and the sky's. */
    class Env(sunDeg: Double, phase: Double) {
        val a = Math.toRadians(sunDeg)
        /** The sun's height: its sine, and where it stands over the window's horizon. */
        val alt = sin(a).toFloat(); val sx = (cos(a) * Face.SLOT_MID).toFloat(); val sy = -(sin(a) * Face.SLOT_MID).toFloat()
        val day = Sky.smooth(-.12f, .25f, alt)
        val night = 1 - Sky.smooth(-.15f, .12f, alt)
        val golden = kotlin.math.exp(-((alt - .03f) / .17f).let { it * it })
        val illum = ((1 - cos(phase * 2 * PI)) / 2).toFloat()
        /** The light on the side toward it: the sun's, warm when low; the moon's, cold and faint. */
        val key = if (day > .05f) Ui.blend(0xFFFFF6E6.toInt(), 0xFFFFA060.toInt(), golden * .85f) else 0xFFAFC4FF.toInt()
        val keyStrength = if (day > .05f) day * (.6f + .4f * golden) else .35f * illum
        /** Where the key light stands, over the horizon: the sun by day, the moon (opposite) by night. */
        val kx = if (day > .05f) sx else -sx; val ky = if (day > .05f) sy else -sy
        /** The sky's light on everything: a cool day, a warm dusk, a blue night. */
        val ambient = Ui.blend(Ui.blend(0xFF2B3552.toInt(), 0xFFDDE6F2.toInt(), day), 0xFFE7B497.toInt(), golden * day * .5f)
    }

    /**
     * Draws [now] standing on a ground across the window's horizon at (0, [cy]), lit as things
     * are lit: the sky's light over all of them; the sun's (or the moon's) on their sides toward
     * it, the far sides in shade, a bright rim where it is behind them; their shadows thrown
     * along the ground away from it, long when it is low; and their own flames, which light
     * them, the ground and the sky around them.
     */
    fun draw(cv: Canvas, now: Now, sunDeg: Double, phase: Double, ms: Long) {
        val items = now.items.take(3)
        if (items.isEmpty()) return
        val t = ms / 1000.0
        val e = Env(sunDeg, phase)
        // Along the ground at the slot's inner edge, each standing up from it, toward the sky.
        val angs = when (items.size) { 1 -> listOf(90f); 2 -> listOf(107f, 73f); else -> listOf(124f, 90f, 56f) }
        val sc = if (items.size == 1) .78f else .66f
        val r0 = Face.SLOT_R0; val rb = r0 + 2.4f
        val amb = e.ambient
        fun lit(c: Int) = android.graphics.LightingColorFilter(c, 0)
        fun place(k: Int) {
            val a = Math.toRadians(angs[k].toDouble())
            cv.translate((cos(a) * rb).toFloat(), -(sin(a) * rb).toFloat()); cv.rotate(90f - angs[k]); cv.scale(sc, sc)
        }
        /** The key light as the item at [k] sees it: the way to it, in its own upright frame. */
        fun toward(k: Int): FloatArray {
            val a = Math.toRadians(angs[k].toDouble())
            val vx = e.kx - (cos(a) * rb).toFloat(); val vy = e.ky + (sin(a) * rb).toFloat()
            val rot = Math.toRadians(90.0 - angs[k]); val c = cos(rot).toFloat(); val sn = sin(rot).toFloat()
            return floatArrayOf(c * vx + sn * vy, -sn * vx + c * vy)
        }

        // The ground: a cloth on a table for what stands on one, earth for the rest; lit by the sky, a little by the sun.
        val table = items.any { it.kind in setOf(Kind.CANDLES, Kind.CHANUKIAH, Kind.SEDER, Kind.MATZAH, Kind.SHOFAR) }
        val g = if (table) 0xFFF2EEE6.toInt() else if (items.any { it.kind == Kind.BONFIRE }) 0xFF6A5440.toInt() else 0xFF6F8048.toInt()
        val gLit = Ui.blend(amb, Ui.blend(amb, e.key, .5f), e.keyStrength * .5f)
        val far = r0 + 4.2f
        fx.style = Paint.Style.STROKE; fx.strokeWidth = far - r0 + 1
        fx.shader = RadialGradient(0f, 0f, far, intArrayOf(mul(Ui.blend(g, 0xFF000000.toInt(), .3f), gLit), mul(Ui.blend(g, 0xFF000000.toInt(), .3f), gLit), mul(g, gLit), mul(Ui.blend(g, amb, .3f), gLit)),
            floatArrayOf(0f, (r0 - 1) / far, (r0 + 2.6f) / far, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, (r0 - 1 + far) / 2, fx); fx.shader = null
        if (table) { fx.strokeWidth = .3f; fx.color = Ui.alpha(0xFF000000.toInt(), .2f); cv.drawCircle(0f, 0f, far, fx) }
        fx.style = Paint.Style.FILL

        // Their shadows on it, away from the key light, its length the height over the light's slope.
        val shadowA = (if (e.day > .05f) e.day * .55f * Sky.smooth(.0f, .08f, e.alt) else .25f * e.illum * e.night)
        if (shadowA > .01f) {
            for ((k, it) in items.withIndex()) {
                val v = toward(k)
                val skew = (if (v[0] > 0) 1 else -1) * (kotlin.math.abs(v[0]) / max(.05f, -v[1])).coerceAtMost(5f)
                cv.save(); place(k)
                cv.clipRect(-40f, -1.8f / sc, 40f, 2.4f / sc)
                cv.concat(android.graphics.Matrix().apply { setValues(floatArrayOf(1f, skew, 0f, 0f, -.16f, 0f, 0f, 0f, 1f)) })
                // A soft edge: the shadow laid three times, a little apart, as the sun's disc blurs it.
                for (j in -1..1) {
                    cv.save(); cv.translate(j * .5f, 0f)
                    layer.colorFilter = android.graphics.PorterDuffColorFilter(Ui.alpha(0xFF101420.toInt(), shadowA / 3 * (if (j == 0) 1.5f else .75f)), PorterDuff.Mode.SRC_IN)
                    cv.saveLayer(null, layer); solid = true; item(cv, it, t); solid = false; cv.restore()
                    cv.restore()
                }
                layer.colorFilter = null
                cv.restore()
            }
        }

        lights.clear()
        for ((k, it) in items.withIndex()) {
            cv.save(); place(k)
            val from = lights.size
            cv.saveLayer(null, null)
            // The body, in the sky's light (and a haze of it by day, as the air lies between).
            layer.colorFilter = lit(Ui.blend(amb, 0xFFFFFFFF.toInt(), .1f * e.day))
            cv.saveLayer(null, layer); solid = true; item(cv, it, t); solid = false; cv.restore()
            layer.colorFilter = null
            // The key light across it: brighter toward it, shade away from it.
            val v = toward(k)
            val ll = max(1f, kotlin.math.hypot(v[0], v[1])); val ux = v[0] / ll; val uy = v[1] / ll
            fx.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            fx.shader = LinearGradient(ux * 13, -8 + uy * 13, -ux * 13, -8 - uy * 13,
                intArrayOf(Ui.alpha(e.key, .55f * e.keyStrength), 0, Ui.alpha(0xFF05070D.toInt(), .45f * e.keyStrength)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(-20f, -30f, 20f, 2f, fx)
            // The flames' light on what is near them, falling off with distance.
            val mine = lights.subList(from, lights.size).toList()
            for (l in mine) {
                val (_, _, fb) = flick(t, l.seed)
                val rr = if (l.size == 0f) 9f else 6f + l.size * 3f
                fx.shader = RadialGradient(l.x, l.y - 1, rr, intArrayOf(Ui.alpha(0xFFFFB25A.toInt(), .5f * fb * (.35f + .65f * e.night)), Ui.alpha(0xFFFF8A3A.toInt(), .18f * fb), 0),
                    floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
                cv.drawCircle(l.x, l.y - 1, rr, fx)
            }
            fx.shader = null
            // The rim: the edge toward the light, bright where the light is low or behind.
            val rimA = e.keyStrength * (1 - kotlin.math.abs(e.alt) * .6f) * (.5f + .5f * e.night)
            if (rimA > .03f) {
                cv.saveLayer(null, add)
                solid = true; item(cv, it, t)
                fx.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN); fx.color = Ui.alpha(e.key, rimA * .8f); cv.drawPaint(fx)
                cv.saveLayer(null, cut); cv.translate(-ux * .45f, -uy * .45f); item(cv, it, t); cv.restore()
                solid = false
                cv.restore()
            }
            fx.xfermode = null
            lights.subList(from, lights.size).clear(); lights.addAll(mine)
            cv.restore()
            // The flames themselves, and what of their light spills on the ground and into the sky.
            val pool = 1f / sc
            for (l in mine) {
                val (_, _, fb) = flick(t, l.seed)
                fx.shader = RadialGradient(l.x, pool, 9f, intArrayOf(Ui.alpha(0xFFFFB260.toInt(), .3f * fb * e.night), 0), null, Shader.TileMode.CLAMP)
                cv.save(); cv.scale(1f, .3f, 0f, pool); cv.drawCircle(l.x, pool, 9f, fx); cv.restore()
                fx.shader = null
                if (l.size > 0) flame(cv, l.x, l.y, l.size, t, l.seed)
                else lamp(cv, l.x, l.y, t, l.seed)
            }
            if (it.kind == Kind.BONFIRE) sparks(cv, t)
            cv.restore()
        }
    }

    private fun mul(a: Int, b: Int): Int {
        fun ch(s: Int) = (((a shr s) and 255) * ((b shr s) and 255) / 255) shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    private fun max(a: Float, b: Float) = if (a > b) a else b

    private fun item(cv: Canvas, it: Item, t: Double) {
        when (it.kind) {
            Kind.CANDLES -> candles(cv, t, 0f)
            Kind.CHANUKIAH -> chanukiah(cv, it.lit, t, 0f)
            Kind.SUKKAH -> sukkah(cv, it.lit > 0, t, 0f)
            Kind.BONFIRE -> bonfire(cv, t)
            Kind.ALMOND -> almond(cv, 0f, 0f)
            Kind.SHOFAR -> shofar(cv, 0f, 0f)
            Kind.SEDER -> seder(cv, 0f, true)
            Kind.MATZAH -> seder(cv, 0f, false)
            Kind.WHEAT -> wheat(cv, 0f, 0f)
        }
    }

    /** A lamp's light through the sukkah's doorway. */
    private fun lamp(cv: Canvas, x: Float, y: Float, t: Double, seed: Int) {
        val (_, _, b) = flick(t, seed)
        fx.shader = RadialGradient(x, y, 5f, intArrayOf(Ui.alpha(0xFFFFE6B0.toInt(), .9f * b), Ui.alpha(0xFFFFB45A.toInt(), .35f), 0), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, 5f, fx); fx.shader = null
    }

    /** A silhouette's colour: dark against the day, and at night lit warm by flames ([lit] 0 to 1). */
    @Suppress("UNUSED_PARAMETER")
    private fun body(night: Float, lit: Float, base: Int = 0xFF2A2F3A.toInt()) = base

    /** Flicker: a flame's height, sway and brightness at [t], each flame its own [seed]. */
    private fun flick(t: Double, seed: Int): Triple<Float, Float, Float> {
        val s = seed * 1.7
        val h = 1 + .1f * sin(t * 11.3 + s).toFloat() + .07f * sin(t * 6.7 + s * 2.3).toFloat() + .05f * sin(t * 23.1 + s * .7).toFloat()
        val sway = .35f * sin(t * 3.1 + s).toFloat() + .15f * sin(t * 8.9 + s * 1.3).toFloat()
        val b = .85f + .15f * sin(t * 17.0 + s * 3).toFloat()
        return Triple(h, sway, b)
    }

    /** A flame standing at (x, y): its glow, an orange teardrop, a white-yellow heart, a blue foot. */
    private fun flame(cv: Canvas, x: Float, y: Float, size: Float, t: Double, seed: Int) {
        if (solid) { lights += Light(x, y, size, seed); return }
        val (h, sway, b) = flick(t, seed)
        val hh = 3.4f * size * h; val w = 1.05f * size
        p.shader = RadialGradient(x, y - hh * .45f, 9f * size, intArrayOf(Ui.alpha(0xFFFFB050.toInt(), .38f * b), Ui.alpha(0xFFFF8A2A.toInt(), .12f * b), 0),
            floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y - hh * .45f, 9f * size, p)
        fun tear(sc: Float) = Path().apply {
            moveTo(x + sway * sc, y - hh * sc)
            cubicTo(x + w * sc * .9f, y - hh * sc * .5f, x + w * sc, y - hh * sc * .1f, x, y)
            cubicTo(x - w * sc, y - hh * sc * .1f, x - w * sc * .9f, y - hh * sc * .5f, x + sway * sc, y - hh * sc)
            close()
        }
        p.shader = LinearGradient(x, y, x, y - hh, intArrayOf(0xFFFF7A1A.toInt(), 0xFFFFA43A.toInt(), Ui.alpha(0xFFFFD27A.toInt(), .9f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(tear(1f), p)
        p.shader = null; p.color = Ui.alpha(0xFFFFF4C8.toInt(), b); cv.drawPath(tear(.55f), p)
        p.color = Ui.alpha(0xFF6FA0FF.toInt(), .55f); cv.drawOval(RectF(x - w * .35f, y - hh * .15f, x + w * .35f, y + .2f), p)
        p.color = 0xFF1A1A1A.toInt(); p.strokeWidth = .25f; p.style = Paint.Style.STROKE
        cv.drawLine(x, y + .2f, x, y - .5f, p); p.style = Paint.Style.FILL
    }

    /** A candle: wax with a light side, its height [h], a flame if lit. */
    private fun candle(cv: Canvas, x: Float, base: Float, w: Float, h: Float, lit: Boolean, t: Double, seed: Int, night: Float, wax: Int = 0xFFF4EEE2.toInt()) {
        val c = Ui.blend(wax, 0xFF3A3540.toInt(), night * (if (lit) .25f else .7f))
        p.shader = LinearGradient(x - w / 2, 0f, x + w / 2, 0f, intArrayOf(c, Ui.blend(c, 0xFFFFFFFF.toInt(), .3f), Ui.blend(c, 0xFF000000.toInt(), .25f)),
            floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(x - w / 2, base - h, x + w / 2, base, p)
        p.shader = null
        if (lit) flame(cv, x, base - h, w * .7f, t, seed)
    }

    private fun candles(cv: Canvas, t: Double, night: Float) {
        for ((k, x) in listOf(-4.2f, 4.2f).withIndex()) {
            // A silver candlestick: foot, stem, knop, cup.
            val m = body(night, 1f, 0xFF8E96A3.toInt())
            p.shader = LinearGradient(x - 2.2f, 0f, x + 2.2f, 0f, intArrayOf(Ui.blend(m, 0xFFFFFFFF.toInt(), .45f), m, Ui.blend(m, 0xFF000000.toInt(), .35f)), null, Shader.TileMode.CLAMP)
            cv.drawPath(Path().apply {
                moveTo(x - 2.6f, 0f); lineTo(x + 2.6f, 0f); lineTo(x + 1f, -1.2f); lineTo(x + .5f, -6f); lineTo(x + 1f, -6.6f)
                lineTo(x + 1.5f, -7.8f); lineTo(x - 1.5f, -7.8f); lineTo(x - 1f, -6.6f); lineTo(x - .5f, -6f); lineTo(x - 1f, -1.2f); close()
            }, p)
            p.shader = null
            candle(cv, x, -7.8f, 1.5f, 6.5f, true, t, 3 + k, night)
        }
    }

    private fun chanukiah(cv: Canvas, lit: Int, t: Double, night: Float) {
        val m = body(night, if (lit > 0) 1f else 0f, 0xFF9C8A5A.toInt())
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, -9f, 0f, 0f, intArrayOf(Ui.blend(m, 0xFFFFFFFF.toInt(), .35f), m, Ui.blend(m, 0xFF000000.toInt(), .3f)), null, Shader.TileMode.CLAMP)
        // Foot, stem, the bar, and the eight cups in a row, the shamash's raised in the middle.
        cv.drawPath(Path().apply {
            moveTo(-4f, 0f); lineTo(4f, 0f); lineTo(.8f, -1.5f); lineTo(.6f, -7.5f); lineTo(-.6f, -7.5f); lineTo(-.8f, -1.5f); close()
        }, p)
        cv.drawRoundRect(RectF(-15f, -8.4f, 15f, -7.4f), .5f, .5f, p)
        val xs = (0 until 8).map { i -> 13.2f - i * 3.3f - (if (i >= 4) 1.6f else 0f) } // from the right
        for (x in xs) cv.drawRect(x - .9f, -9.4f, x + .9f, -8.2f, p)
        cv.drawRect(-.6f, -12.5f, .6f, -7.5f, p); cv.drawRect(-1f, -13.4f, 1f, -12.3f, p)
        p.shader = null
        // Tonight's lights, added from the right; the shamash lit with them.
        for ((i, x) in xs.withIndex()) candle(cv, x, -9.4f, .9f, 3.2f, i < lit, t, 10 + i, night, 0xFFEFE6D2.toInt())
        candle(cv, 0f, -13.4f, 1f, 3.4f, lit > 0, t, 9, night, 0xFFEFE6D2.toInt())
    }

    private fun sukkah(cv: Canvas, lamp: Boolean, t: Double, night: Float) {
        val wall = body(night, if (lamp) 1f else 0f, 0xFFB8AD95.toInt())
        // Canvas walls, a darker doorway, poles at the corners.
        p.color = wall; cv.drawRect(-11f, -11f, 11f, 0f, p)
        p.color = Ui.blend(wall, 0xFF000000.toInt(), .3f); for (x in listOf(-11f, -3.7f, 3.7f, 11f)) cv.drawRect(x - .45f, -11.5f, x + .45f, 0f, p)
        val door = RectF(-3f, -8.5f, 3f, 0f)
        if (lamp) {
            if (solid) lights += Light(0f, -6.2f, 0f, 21)
            val (_, _, b) = flick(t, 21)
            p.shader = RadialGradient(0f, -6f, 6f, intArrayOf(Ui.blend(0xFFFFD28A.toInt(), 0xFFFFB45A.toInt(), 1 - b), 0xFFB8692E.toInt()), null, Shader.TileMode.CLAMP)
            cv.drawRect(door, p); p.shader = null
            p.color = Ui.alpha(0xFFFFE0A0.toInt(), .9f); cv.drawCircle(0f, -6.2f, .8f, p)
        } else { p.color = Ui.blend(wall, 0xFF000000.toInt(), .45f); cv.drawRect(door, p) }
        // The schach: branches over the top, leaves against the sky.
        val green = body(night, 0f, 0xFF3F6B3A.toInt())
        p.color = green
        for (i in 0 until 26) {
            val x = -12.5f + i; val wob = (Sky.hash(i, 1, 5) - .5f) * 1.6f
            cv.drawOval(RectF(x - 1.4f, -13.2f + wob, x + 1.4f, -10.8f + wob), p)
        }
        // Decorations hanging from the schach.
        for ((x, c) in listOf(-7f to 0xFFC0392B.toInt(), 7f to 0xFFE0A030.toInt(), -1.5f to 0xFF8E44AD.toInt())) {
            p.color = Ui.alpha(0xFF333333.toInt(), .6f); cv.drawLine(x, -11f, x, -9f, p)
            p.color = body(night, if (lamp) 1f else 0f, c); cv.drawCircle(x, -8.6f, .8f, p)
        }
    }

    private fun bonfire(cv: Canvas, t: Double) {
        // Crossed logs, flames, and sparks rising and fading.
        p.color = 0xFF3A2416.toInt()
        cv.save(); cv.rotate(-14f); cv.drawRoundRect(RectF(-8f, -1.6f, 8f, .2f), .8f, .8f, p); cv.restore()
        cv.save(); cv.rotate(14f); cv.drawRoundRect(RectF(-8f, -1.6f, 8f, .2f), .8f, .8f, p); cv.restore()
        for (i in 0 until 5) flame(cv, -4.5f + i * 2.25f, -.8f, 1.7f + .5f * (2 - kotlin.math.abs(i - 2)) / 2f, t, 40 + i)
    }

    private fun sparks(cv: Canvas, t: Double) {
        for (i in 0 until 14) {
            val period = 1.6 + Sky.hash(i, 2, 9) * 1.4
            val ph = ((t + Sky.hash(i, 3, 9) * 10) % period / period).toFloat()
            val x = (Sky.hash(i, 4, 9) - .5f) * 9 + sin(t * 2 + i).toFloat() * 1.2f * ph
            val y = -4f - ph * 22f
            p.color = Ui.alpha(0xFFFFB860.toInt(), (1 - ph) * .9f)
            cv.drawCircle(x, y, .35f * (1 - ph * .5f), p)
        }
    }

    private fun almond(cv: Canvas, night: Float, warm: Float) {
        val bark = body(night, warm, 0xFF4A3A2E.toInt())
        p.color = bark; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        fun branch(x: Float, y: Float, a: Double, len: Float, w: Float, depth: Int) {
            val x2 = x + (cos(a) * len).toFloat(); val y2 = y - (sin(a) * len).toFloat()
            p.strokeWidth = w; cv.drawLine(x, y, x2, y2, p)
            if (depth > 0) { branch(x2, y2, a + .45, len * .72f, w * .7f, depth - 1); branch(x2, y2, a - .4, len * .7f, w * .7f, depth - 1) }
        }
        branch(0f, 0f, PI / 2, 6f, 1.6f, 4)
        p.style = Paint.Style.FILL
        for (i in 0 until 60) {
            val a = Sky.hash(i, 1, 13) * PI; val rr = 5f + Sky.hash(i, 2, 13) * 9f
            val x = (cos(a) * rr * 1.15f).toFloat(); val y = -7f - (sin(a) * rr * .8f).toFloat()
            p.color = Ui.blend(if (Sky.hash(i, 3, 13) < .3f) 0xFFF2B8C6.toInt() else 0xFFFBEFF2.toInt(), 0xFF2A2A40.toInt(), night * .55f)
            cv.drawCircle(x, y, .7f + Sky.hash(i, 4, 13) * .4f, p)
        }
    }

    private fun shofar(cv: Canvas, night: Float, warm: Float) {
        // A ram's horn lying on the horizon, ivory to brown along its curve; a pomegranate beside it.
        val path = Path().apply {
            moveTo(-12f, -1f); cubicTo(-6f, -9f, 4f, -10f, 9f, -5.5f); lineTo(11.5f, -7.5f); lineTo(11f, -3.5f)
            cubicTo(5f, -6.5f, -4f, -5f, -10f, .2f); close()
        }
        p.shader = LinearGradient(-12f, 0f, 11f, -6f, intArrayOf(body(night, warm, 0xFF6B4A2C.toInt()), body(night, warm, 0xFFC9A57A.toInt()), body(night, warm, 0xFFEADBC0.toInt())), null, Shader.TileMode.CLAMP)
        cv.drawPath(path, p); p.shader = null
        p.color = body(night, warm, 0xFFA02C2C.toInt()); cv.drawCircle(13.5f, -2.2f, 2.2f, p)
        p.color = body(night, warm, 0xFF6E1E1E.toInt()); cv.drawRect(13f, -4.9f, 14f, -4.1f, p)
    }

    private fun seder(cv: Canvas, night: Float, cup: Boolean) {
        // Three matzot, stacked, their perforations in rows; and the cup of wine.
        for (i in 0 until 3) {
            val y = -i * 1.3f
            p.color = body(night, 0f, Ui.blend(0xFFD9B57E.toInt(), 0xFFB48A52.toInt(), i / 3f))
            cv.drawRoundRect(RectF(-10f, y - 1.2f, 2f, y), .5f, .5f, p)
        }
        if (cup) {
            val silver = body(night, 0f, 0xFFA9B0BB.toInt())
            p.shader = LinearGradient(4f, 0f, 10f, 0f, intArrayOf(Ui.blend(silver, 0xFFFFFFFF.toInt(), .5f), silver, Ui.blend(silver, 0xFF000000.toInt(), .4f)), null, Shader.TileMode.CLAMP)
            cv.drawPath(Path().apply {
                moveTo(4.5f, 0f); lineTo(9.5f, 0f); lineTo(7.4f, -1f); lineTo(7.3f, -4f); cubicTo(9.6f, -4.5f, 10f, -7f, 10f, -10f)
                lineTo(4f, -10f); cubicTo(4f, -7f, 4.4f, -4.5f, 6.7f, -4f); lineTo(6.6f, -1f); close()
            }, p)
            p.shader = null
            p.color = body(night, 0f, 0xFF7A1530.toInt()); cv.drawRect(4.2f, -9.6f, 9.8f, -8.6f, p)
        }
    }

    private fun wheat(cv: Canvas, night: Float, warm: Float) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 7) {
            val a = PI / 2 + (i - 3) * .13
            val len = 12f + (Sky.hash(i, 1, 17) - .5f) * 3
            val x2 = (cos(a) * len).toFloat(); val y2 = -(sin(a) * len).toFloat()
            p.color = body(night, warm, 0xFF9C8442.toInt()); p.strokeWidth = .4f
            cv.drawLine(0f, 0f, x2, y2, p)
            p.style = Paint.Style.FILL; p.color = body(night, warm, 0xFFD8B45A.toInt())
            for (k in 0 until 5) {
                val f = 1 - k * .09f
                cv.save(); cv.translate(x2 * f, y2 * f); cv.rotate((90 - Math.toDegrees(a)).toFloat())
                cv.drawOval(RectF(-1.05f, -.45f, 0f, .45f), p); cv.drawOval(RectF(0f, -.45f, 1.05f, .45f), p)
                cv.restore()
            }
            p.style = Paint.Style.STROKE
        }
        p.style = Paint.Style.FILL
    }
}
