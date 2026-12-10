package io.github.pelmeniboiler.shaon

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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

    /**
     * Draws [now] on the horizon at (0, [cy]) of the window (radius [r]); [night] 0 by day to 1 at
     * night (by day they stand against the sky, dark; at night their own flames light them).
     */
    fun draw(cv: Canvas, now: Now, cy: Float, r: Float, night: Float, ms: Long) {
        val items = now.items
        if (items.isEmpty()) return
        val t = ms / 1000.0
        // Placed side by side across the window: one in the middle; two, either side.
        val xs = when (items.size) { 1 -> listOf(0f); 2 -> listOf(-11f, 11f); else -> listOf(-15f, 0f, 15f) }
        val warm = now.flames.coerceAtMost(9) / 9f
        for ((k, it) in items.take(3).withIndex()) {
            cv.save(); cv.translate(xs[k], cy)
            val s = if (items.size == 1) 1f else .85f
            cv.scale(s, s)
            when (it.kind) {
                Kind.CANDLES -> candles(cv, t, night)
                Kind.CHANUKIAH -> chanukiah(cv, it.lit, t, night)
                Kind.SUKKAH -> sukkah(cv, it.lit > 0, t, night)
                Kind.BONFIRE -> bonfire(cv, t)
                Kind.ALMOND -> almond(cv, night, warm)
                Kind.SHOFAR -> shofar(cv, night, warm)
                Kind.SEDER -> seder(cv, night, true)
                Kind.MATZAH -> seder(cv, night, false)
                Kind.WHEAT -> wheat(cv, night, warm)
            }
            cv.restore()
        }
    }

    /** A silhouette's colour: dark against the day, and at night lit warm by flames ([lit] 0 to 1). */
    private fun body(night: Float, lit: Float, base: Int = 0xFF2A2F3A.toInt()) =
        Ui.blend(Ui.blend(base, 0xFF0B0F1A.toInt(), night * .6f), 0xFFB87A45.toInt(), lit * night * .55f)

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
