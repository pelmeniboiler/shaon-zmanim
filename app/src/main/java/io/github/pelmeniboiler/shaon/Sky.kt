package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The lunisolar aperture's sky, in the modern look. One sky, lit by where the sun is: no seam
 * between a day half and a night half, but the evening as it comes. By day, blue deepening
 * upward and paling to the horizon, a white glow about the sun. Lower, the golden hour; at the
 * horizon, the sunset's orange under the sun and rose farther off. Past it, the crepuscule:
 * opposite the sun the Earth's shadow rises as a slate band under the pink Belt of Venus, while
 * the glow under the set sun narrows and reddens; then the blue hour, then night, the stars
 * coming out brightest first, the moon lighting the air around it a pale blue as it fills. The
 * morning, the same backwards. The clouds take the light of the hour: white, gold underneath,
 * rose, slate, faintly moonlit.
 *
 * Baked. The sky is drawn per pixel, but into a small texture (128×64) for each 4° of the sun's
 * turn, the first time that moment is needed, and kept; a frame crossfades the two nearest. The
 * clouds (Inigo Quilez's fractal noise, warped, made to tile) and the stars are baked once too.
 * Each frame only samples textures and draws a few gradients, all on the GPU.
 */
object Sky {
    private const val SW = 128; private const val SH = 64; private const val STEP = 4
    private val frames = arrayOfNulls<Bitmap>(360 / STEP)
    private const val CW = 256; private const val CH = 96
    private val clouds: Array<Bitmap> by lazy { arrayOf(bakeClouds(11, .50f), bakeClouds(29, .56f)) }
    /** Bright stars, then faint ones: the bright come out first. */
    private val stars: Array<Bitmap> by lazy { arrayOf(bakeStars(7, 34, 1f), bakeStars(19, 90, .55f)) }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** The sky's light at the dial: its colour and how strong (for the face's sheen and tint). */
    class Light(val color: Int, val strength: Float, val dirDeg: Double)

    /** What lights the dial: by day the sun, warm when low; by night, a little, the moon. */
    fun light(sunDeg: Double, phase: Double): Light {
        val a = sin(Math.toRadians(sunDeg))
        val day = smooth(-.12f, .25f, a.toFloat())
        val golden = exp(-((a - .02) / .16).pow(2)).toFloat()
        val illum = ((1 - cos(phase * 2 * PI)) / 2).toFloat()
        val color = Ui.blend(Ui.blend(0xFF9DB6FF.toInt(), 0xFFFFF4DE.toInt(), day), 0xFFFF9A55.toInt(), golden * .8f)
        return Light(color, day * .9f + (1 - day) * .25f * illum + golden * .2f, if (day > .3f) sunDeg else sunDeg + 180)
    }

    /**
     * The sky in the dome of radius [r] over the horizon at (0, [cy]), already clipped to it: the sun
     * at [sunDeg], the moon at [moonDeg] (counterclockwise from the right of the horizon) and at
     * [phase], [ms] a running clock for the motion.
     */
    /** How far past each end of the slot (in degrees) the sky's texture reaches, to fill its round ends. */
    private const val ARC_PAD = 22.0
    private const val MW = 32; private const val MH = 3
    private val mesh = FloatArray((MW + 1) * (MH + 1) * 2)

    /** The sky's texture bent around the slot: across it, the way along the arc; up it, outward from the ground at [r0] to [r1]. */
    private fun bend(r0: Float, r1: Float) {
        for (j in 0..MH) for (i in 0..MW) {
            val a = Math.toRadians(180 + ARC_PAD - (180 + 2 * ARC_PAD) * i / MW)
            val rr = r1 - (r1 - r0) * j / MH
            val k = (j * (MW + 1) + i) * 2
            mesh[k] = (cos(a) * rr).toFloat(); mesh[k + 1] = -(sin(a) * rr).toFloat()
        }
    }

    /**
     * The sky wheel under the slot (about the dial's centre, from [r0] to [r1], already clipped to
     * it): the horizon along its inner edge, where the ground is; the sun at [sunDeg] and the
     * moon at [moonDeg] (counterclockwise from the right) on a track of radius [track], drawn at
     * [body] their size in the old window; [phase] the moon's, [ms] a running clock.
     */
    fun draw(cv: Canvas, r0: Float, r1: Float, track: Float, body: Float, sunDeg: Double, moonDeg: Double, phase: Double, ms: Long) {
        val deg = Math.floorMod(Math.round(sunDeg * 100), 36000L) / 100.0
        bend(r0 - 1, r1 + 1)
        // The sky: the two nearest baked moments, crossfaded.
        val i = floor(deg / STEP).toInt() % frames.size; val f = ((deg - i * STEP) / STEP).toFloat()
        fill.alpha = 255; cv.drawBitmapMesh(frame(i), MW, MH, mesh, 0, null, 0, fill)
        fill.alpha = (255 * f).toInt(); cv.drawBitmapMesh(frame((i + 1) % frames.size), MW, MH, mesh, 0, null, 0, fill)
        fill.alpha = 255

        val sa = Math.toRadians(sunDeg); val ma = Math.toRadians(moonDeg)
        val sx = (cos(sa) * track).toFloat(); val sy = -(sin(sa) * track).toFloat()
        val mx = (cos(ma) * track).toFloat(); val my = -(sin(ma) * track).toFloat()
        val a = sin(sa).toFloat()
        val day = smooth(-.12f, .25f, a)
        val golden = exp(-((a - .02f) / .16f).pow(2))
        val t = ms / 1000.0
        val illum = ((1 - cos(phase * 2 * PI)) / 2).toFloat()

        // The stars, turning with the wheel: the bright ones from sunset's end, the faint ones in full night.
        val bright = smooth(-.02f, -.3f, a) * (1 - illum * .3f)
        val faint = smooth(-.2f, -.5f, a) * (1 - illum * .55f)
        if (bright > 0) {
            cv.save(); cv.rotate(-(moonDeg - 90).toFloat())
            val field = RectF(-r1, -r1, r1, r1)
            val tw = .8f + .2f * sin(t * 1.3).toFloat()
            fill.alpha = (255 * bright).toInt(); cv.drawBitmap(stars[0], null, field, fill)
            fill.alpha = (255 * faint * tw).toInt(); cv.drawBitmap(stars[1], null, field, fill)
            fill.alpha = 255
            cv.restore()
        }

        // The moon's light in the air, as it is full and the sky is dark.
        val night = 1 - day
        if (night > .02f && my < 6) {
            val glowR = 30f * body * (.55f + .8f * illum)
            fill.shader = RadialGradient(mx, my, glowR, intArrayOf(Ui.alpha(0xFF9DBBFF.toInt(), (.07f + .32f * illum) * night),
                Ui.alpha(0xFF9DBBFF.toInt(), (.03f + .11f * illum) * night), 0), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(mx, my, glowR, fill); fill.shader = null
        }

        // The sun, and the clouds in front of it.
        if (sy < 8) { cv.save(); cv.translate(sx, sy); cv.scale(body, body); sun(cv, 0f, 0f, 0f, golden, a, t); cv.restore() }
        val cloudTint = cloudLight(a, golden, illum)
        cloudLayer(cv, 1, 0f, r1, t, 1.1, .55f * cloudTint.second, cloudTint.first)
        cloudLayer(cv, 0, 0f, r1, t, 2.0, .9f * cloudTint.second, cloudTint.first)

        if (night > .02f) { cv.save(); cv.translate(mx, my); cv.scale(body, body); moon(cv, 0f, 0f, phase, illum, night); cv.restore() }
    }

    /** The clouds' colour and opacity at this hour. */
    private fun cloudLight(a: Float, golden: Float, illum: Float): Pair<Int, Float> {
        val day = smooth(-.12f, .25f, a)
        val blue = smooth(-.5f, -.1f, a) * (1 - day)
        var c = 0xFFFFFFFF.toInt()
        c = Ui.blend(c, 0xFFFFB98A.toInt(), golden * .85f)
        c = Ui.blend(c, 0xFFE38FA6.toInt(), golden * smooth(.05f, -.12f, a) * .7f)
        c = Ui.blend(c, 0xFF56628F.toInt(), blue * (1 - golden))
        c = Ui.blend(c, 0xFF3A4566.toInt(), (1 - day) * (1 - blue) * (1 - golden))
        val alpha = day + (1 - day) * (blue * .8f + (1 - blue) * (.25f + .35f * illum))
        return c to alpha.coerceIn(0f, 1f)
    }

    /** The sun: a glow that breathes, faint rays turning once a minute, a disc; redder and flatter-lit at the horizon. */
    private fun sun(cv: Canvas, x: Float, y: Float, cy: Float, golden: Float, a: Float, t: Double) {
        val warm = Ui.blend(0xFFFFF3C4.toInt(), 0xFFFF9A50.toInt(), golden)
        val glow = 22f * (1 + .05f * sin(t * 2 * PI / 6).toFloat()) * (1 + .5f * golden)
        val up = smooth(-.08f, .05f, a)
        fill.shader = RadialGradient(x, y, glow, intArrayOf(Ui.alpha(warm, .85f * (.35f + .65f * up)), Ui.alpha(warm, .32f * (.4f + .6f * up)),
            Ui.alpha(warm, .08f), 0), floatArrayOf(0f, .18f, .5f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, glow, fill)
        fill.shader = null
        if (up > 0) {
            fill.style = Paint.Style.STROKE; fill.strokeCap = Paint.Cap.ROUND; fill.strokeWidth = 1.1f
            fill.color = Ui.alpha(0xFFFFFFFF.toInt(), .3f * up * (1 - golden * .6f))
            val turn = t * 2 * PI / 60
            for (i in 0 until 12) {
                val ang = turn + i * PI / 6; val long = if (i % 2 == 0) 11.5f else 9.5f
                cv.drawLine(x + 6.5f * cos(ang).toFloat(), y + 6.5f * sin(ang).toFloat(), x + long * cos(ang).toFloat(), y + long * sin(ang).toFloat(), fill)
            }
            fill.style = Paint.Style.FILL
        }
        fill.color = Color.WHITE
        val edge = Ui.blend(0xFFFFD873.toInt(), 0xFFFF6A35.toInt(), golden)
        fill.shader = RadialGradient(x, y, 4.6f, intArrayOf(Ui.blend(Color.WHITE, 0xFFFFE2B0.toInt(), golden), Ui.blend(Color.WHITE, 0xFFFFC88A.toInt(), golden), edge),
            floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, 4.6f, fill)
        fill.shader = null
    }

    private fun cloudLayer(cv: Canvas, k: Int, cy: Float, r: Float, t: Double, speed: Double, alpha: Float, tint: Int) {
        if (alpha <= .01f) return
        val b = clouds[k]
        val scale = 2.6f * r / CW * (if (k == 0) 1f else .8f)
        val span = CW * scale
        val off = ((t * speed) % span).toFloat()
        fill.shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(-r - off, cy - CH * scale * (if (k == 0) .95f else 1.05f)) })
        }
        fill.colorFilter = LightingColorFilter(tint, 0)
        fill.alpha = (255 * alpha).toInt()
        cv.drawRect(-r, cy - r, r, cy, fill)
        fill.alpha = 255; fill.colorFilter = null; fill.shader = null
    }

    private fun moon(cv: Canvas, x: Float, y: Float, phase: Double, illum: Float, night: Float) {
        fill.shader = RadialGradient(x, y, 10f, intArrayOf(Ui.alpha(0xFFE8EEFF.toInt(), (.35f * illum + .05f) * night), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, 10f, fill)
        fill.shader = null
        fill.color = Ui.alpha(0xFF8FA3CF.toInt(), .18f * night); cv.drawCircle(x, y, 6.5f, fill)
        cv.save(); cv.translate(x, y)
        fill.color = Ui.alpha(0xFFF3F5FF.toInt(), .35f + .65f * night); cv.drawPath(Lunisolar.moonPath(phase, 6.5f), fill)
        cv.restore()
    }

    // The bake.

    private fun frame(i: Int): Bitmap = frames[i] ?: bakeSky(i * STEP.toDouble()).also { frames[i] = it }

    private fun mix(a: Int, b: Int, t: Float) = Ui.blend(a, b, t.coerceIn(0f, 1f))

    /**
     * The sky for the sun at [deg]: each pixel's colour from the sun's altitude, the pixel's height
     * above the horizon and its distance from the sun (sideways, and in all).
     */
    private fun bakeSky(deg: Double): Bitmap {
        val px = IntArray(SW * SH)
        val track = .5
        val sa = Math.toRadians(deg)
        // Across the texture, the way along the slot (its left end at -1); up it, the height over the ground at its inner edge.
        val along = if (deg > 270) deg - 360 else deg
        val su = (1 - 2 * (along + ARC_PAD) / (180 + 2 * ARC_PAD)).toFloat(); val se = (sin(sa) * track).toFloat()
        val a = sin(sa).toFloat()
        val day = smooth(-.12f, .25f, a)
        val twi = smooth(-.6f, -.08f, a) * (1 - day)
        val golden = exp(-((a - .02f) / .16f).pow(2))
        val dusk = exp(-((a + .1f) / .14f).pow(2))
        val venus = exp(-((a + .06f) / .1f).pow(2))
        // The set sun's glow narrows and reddens as it sinks.
        val sink = smooth(.05f, -.35f, a)
        val warmNear = mix(0xFFFFC067.toInt(), 0xFFFF6A2E.toInt(), smooth(.18f, -.08f, a))
        val warmDeep = mix(warmNear, 0xFFB8402E.toInt(), sink)
        for (yy in 0 until SH) for (xx in 0 until SW) {
            val u = (xx + .5f) / SW * 2 - 1
            val e = 1 - (yy + .5f) / SH
            val dx = u - su; val dy = e - maxOf(se, -.35f)
            val d = sqrt(dx * dx + dy * dy); val dh = abs(dx)
            var c = mix(0xFF101B36.toInt(), 0xFF040916.toInt(), e.pow(.5f))
            c = mix(c, mix(0xFF2D4382.toInt(), 0xFF101F4A.toInt(), e.pow(.6f)), twi)
            // By day the wheel is the brightest thing on the dial: lit from within, pale at the horizon, a clear blue up high.
            c = mix(c, mix(0xFFD6EBFF.toInt(), 0xFF3F8CF0.toInt(), e.pow(.75f)), day)
            // The golden hour and the sunset: warm along the horizon, warmest under the sun.
            val horizon = exp(-e * (3.2f + 3 * sink))
            val side = exp(-dh * (1.4f + 2.2f * sink))
            c = mix(c, warmDeep, (golden + dusk * .8f) * horizon * (.3f + .7f * side) * .95f)
            // Rose higher up, away from the sun.
            c = mix(c, 0xFFD98FA8.toInt(), (golden * .35f + dusk * .3f) * exp(-e * 1.5f) * (1 - side) * .8f)
            // Opposite the sun: the Belt of Venus over the Earth's shadow.
            val far = smooth(.25f, 1.25f, dh)
            if (venus > .01f && far > 0) {
                val shadowTop = .1f + .25f * smooth(-.02f, -.2f, a)
                c = mix(c, 0xFF2E3A68.toInt(), venus * far * (1 - smooth(shadowTop - .05f, shadowTop + .03f, e)) * .85f)
                val belt = exp(-((e - shadowTop - .11f) / .09f).pow(2))
                c = mix(c, 0xFFE0A2BC.toInt(), venus * far * belt * .7f)
            }
            // About the sun: a white glow by day, golden low down.
            val halo = exp(-d * 4f) * smooth(-.2f, .04f, a)
            c = mix(c, mix(0xFFFFFBEA.toInt(), 0xFFFFD08A.toInt(), golden), halo * (.55f + .35f * golden))
            // A little noise, against banding.
            val n = (hash(xx, yy, 3) - .5f) * 3
            px[yy * SW + xx] = dither(c, n)
        }
        return Bitmap.createBitmap(px, SW, SH, Bitmap.Config.ARGB_8888)
    }

    private fun dither(c: Int, n: Float): Int {
        fun ch(s: Int) = ((((c shr s) and 255) + n).toInt().coerceIn(0, 255)) shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    fun smooth(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 144269504
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
    }

    /** Value noise on a lattice that wraps every [px] cells across (so the texture tiles), smoothly interpolated. */
    fun noise(x: Float, y: Float, px: Int, seed: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val ux = fx * fx * (3 - 2 * fx); val uy = fy * fy * (3 - 2 * fy)
        fun h(i: Int, j: Int) = hash(Math.floorMod(i, px), j, seed)
        val a = h(xi, yi); val b = h(xi + 1, yi); val c = h(xi, yi + 1); val d = h(xi + 1, yi + 1)
        return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
    }

    /** Fractal noise: five octaves, each twice as fine and half as strong. */
    fun fbm(x: Float, y: Float, seed: Int): Float {
        var v = 0f; var amp = .5f; var f = 1f; var period = 6
        for (o in 0 until 5) { v += amp * noise(x * f, y * f, period, seed + o); amp *= .5f; f *= 2f; period *= 2 }
        return v / .97f
    }

    private fun bakeClouds(seed: Int, cover: Float): Bitmap {
        val px = IntArray(CW * CH)
        for (y in 0 until CH) for (x in 0 until CW) {
            val u = x / CW.toFloat() * 6; val v = y / CW.toFloat() * 6
            val w = fbm(u + 3.1f, v + 1.7f, seed + 50) - .5f
            val n = fbm(u + w * .8f, v + w * .5f, seed)
            val edge = smooth(0f, .25f, y / CH.toFloat()) * smooth(1f, .7f, y / CH.toFloat())
            val d = smooth(cover, cover + .22f, n) * edge
            val above = fbm(u + w * .8f, v + w * .5f - .12f, seed)
            val shade = (1f - .22f * smooth(cover, cover + .3f, above)).coerceIn(.72f, 1f)
            val g = (255 * shade).toInt()
            px[y * CW + x] = ((255 * d).toInt() shl 24) or (g shl 16) or (g shl 8) or minOf(255, g + 8)
        }
        return Bitmap.createBitmap(px, CW, CH, Bitmap.Config.ARGB_8888)
    }

    private fun bakeStars(seed: Int, n: Int, gain: Float): Bitmap {
        val s = 256
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until n) {
            val x = hash(i, 1, seed) * s; val y = hash(i, 2, seed) * s
            val dx = x - s / 2f; val dy = y - s / 2f
            if (sqrt(dx * dx + dy * dy) > s / 2f - 3) continue
            val m = hash(i, 3, seed) * gain; val rad = .6f + 1.4f * m * m
            val h = hash(i, 4, seed)
            val tint = if (h < .2f) 0xFFFFE6C8.toInt() else if (h > .85f) 0xFFCFDCFF.toInt() else Color.WHITE
            p.shader = RadialGradient(x, y, rad * 2.2f, intArrayOf(Ui.alpha(tint, .45f + .55f * m), Ui.alpha(tint, .22f * m), 0),
                floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, rad * 2.2f, p)
        }
        return b
    }
}
