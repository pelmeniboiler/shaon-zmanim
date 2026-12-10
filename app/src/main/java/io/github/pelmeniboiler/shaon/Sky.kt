package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The lunisolar aperture's sky, in the modern look: by day a blue that deepens upward (Rayleigh's
 * light, paler at the horizon), the sun with a breathing glow and slowly turning rays, warming to
 * orange as it nears the horizon, and two layers of cloud drifting at their own speeds; by night a
 * dark blue full of stars that turn with the wheel and twinkle a little, the moon lighting the sky
 * around it a pale blue as much as it is full. The two halves meet in a soft terminator.
 *
 * Baked, as games and Shadertoy's cloud scenes do it when they must be cheap: the clouds are
 * fractal noise (Inigo Quilez's fbm, made to tile) and the stars a scatter, each drawn once into a
 * small texture the first time it is needed. Every frame then only samples those textures and a
 * few gradients, all shaders Android runs on the GPU: no noise is computed while it moves.
 */
object Sky {
    private const val CW = 256; private const val CH = 96

    /** Two cloud layers: white, a little grey beneath (lit from above), their alpha the cloud's density. */
    private val clouds: Array<Bitmap> by lazy { arrayOf(bakeClouds(11, .50f), bakeClouds(29, .56f)) }
    /** Two star fields, the second for twinkling. */
    private val stars: Array<Bitmap> by lazy { arrayOf(bakeStars(7, 70), bakeStars(19, 45)) }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }

    // The sky's colours: day's zenith and horizon, sunset's horizon, night's zenith and horizon, moonlight.
    private const val ZENITH = 0xFF2F6FD0.toInt(); private const val HORIZON = 0xFFA9D3F5.toInt()
    private const val DUSK = 0xFFF5A25D.toInt(); private const val DUSK_ZENITH = 0xFF4E6FB0.toInt()
    private const val NIGHT_TOP = 0xFF050A1A.toInt(); private const val NIGHT_LOW = 0xFF121D38.toInt()
    private const val MOONLIT = 0xFF1C3263.toInt(); private const val MOONGLOW = 0xFF9DBBFF.toInt()

    /**
     * The sky in the dome of radius [r] over the horizon at (0, [cy]), already clipped to it: the sun
     * at [sunDeg] and the moon at [moonDeg] (counterclockwise from the right of the horizon), the moon
     * at [phase], [ms] a running clock for the motion.
     */
    fun draw(cv: Canvas, cy: Float, r: Float, sunDeg: Double, moonDeg: Double, phase: Double, ms: Long) {
        val track = 19.0
        val sa = Math.toRadians(sunDeg); val ma = Math.toRadians(moonDeg)
        val sx = (cos(sa) * track).toFloat(); val sy = cy - (sin(sa) * track).toFloat()
        val mx = (cos(ma) * track).toFloat(); val my = cy - (sin(ma) * track).toFloat()
        // How low the sun is (1 at the horizon, 0 from 25° up), for the warm light of its rising and setting.
        val alt = sin(sa)
        val low = (1 - (alt / sin(Math.toRadians(25.0))).coerceIn(0.0, 1.0)).toFloat()
        // Below the horizon, the day half still showing is twilight: warm at first, then fading into the night.
        val dusk = smooth(0f, .6f, (-alt).toFloat()) * .85f
        val t = ms / 1000.0
        val box = RectF(-r, cy - r, r, cy + 1)

        // Day.
        fill.shader = LinearGradient(0f, cy - r, 0f, cy, Ui.blend(Ui.blend(ZENITH, DUSK_ZENITH, low * .6f), NIGHT_TOP, dusk),
            Ui.blend(Ui.blend(HORIZON, DUSK, low * .85f), NIGHT_LOW, dusk * .8f), Shader.TileMode.CLAMP)
        cv.drawRect(box, fill)
        sun(cv, sx, sy, low, t)
        cloudLayer(cv, 1, cy, r, t, 1.1, .55f * (1 - dusk), low)
        cloudLayer(cv, 0, cy, r, t, 2.0, .9f * (1 - dusk), low)

        // Night, over the half-turn centred on the moon, fading into the day across a narrow band.
        val illum = ((1 - cos(phase * 2 * PI)) / 2).toFloat()
        cv.saveLayer(box, null)
        fill.shader = LinearGradient(0f, cy - r, 0f, cy, NIGHT_TOP, Ui.blend(NIGHT_LOW, MOONLIT, illum * .5f), Shader.TileMode.CLAMP)
        cv.drawRect(box, fill)
        // The stars turn with the wheel; the second field breathes in and out.
        fill.shader = null; fill.colorFilter = null
        cv.save(); cv.rotate(-(moonDeg - 90).toFloat(), 0f, cy)
        val field = RectF(-2 * r, cy - 2 * r, 2 * r, cy + 2 * r)
        fill.alpha = (255 * (1 - illum * .35f)).toInt()
        cv.drawBitmap(stars[0], null, field, fill)
        fill.alpha = (255 * (1 - illum * .35f) * (.45f + .4f * sin(t * 1.7).toFloat().let { it * it })).toInt()
        cv.drawBitmap(stars[1], null, field, fill)
        fill.alpha = 255
        cv.restore()
        // Moonlight scattered in the air: a pale blue around the moon, wider and brighter as it fills.
        val glowR = r * (.55f + .75f * illum)
        fill.shader = RadialGradient(mx, my, glowR, intArrayOf(Ui.alpha(MOONGLOW, .08f + .34f * illum),
            Ui.alpha(MOONGLOW, .04f + .12f * illum), 0), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(mx, my, glowR, fill)
        fill.shader = null
        moon(cv, mx, my, phase, illum)
        // The terminator: keep the night only on its own side of the line through the horizon's centre.
        val nx = cos(ma).toFloat(); val ny = -sin(ma).toFloat()
        mask.shader = LinearGradient(-nx * 7f, cy - ny * 7f, nx * 7f, cy + ny * 7f, 0, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        cv.drawRect(box, mask)
        cv.restore()
        fill.shader = null
    }

    /** The sun: a wide glow that breathes (a 6-second cycle, ±5%), faint rays turning once a minute, a bright disc. */
    private fun sun(cv: Canvas, x: Float, y: Float, low: Float, t: Double) {
        val warm = Ui.blend(0xFFFFF3C4.toInt(), 0xFFFFB46A.toInt(), low)
        val glow = 24f * (1 + .05f * sin(t * 2 * PI / 6).toFloat()) * (1 + .4f * low)
        fill.shader = RadialGradient(x, y, glow, intArrayOf(Ui.alpha(warm, .9f), Ui.alpha(warm, .38f), Ui.alpha(warm, .1f), 0),
            floatArrayOf(0f, .18f, .5f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, glow, fill)
        fill.shader = null
        fill.style = Paint.Style.STROKE; fill.strokeCap = Paint.Cap.ROUND; fill.strokeWidth = 1.1f
        fill.color = Ui.alpha(0xFFFFFFFF.toInt(), .35f)
        val turn = t * 2 * PI / 60
        for (i in 0 until 12) {
            val a = turn + i * PI / 6; val long = if (i % 2 == 0) 11.5f else 9.5f
            cv.drawLine(x + 6.5f * cos(a).toFloat(), y + 6.5f * sin(a).toFloat(), x + long * cos(a).toFloat(), y + long * sin(a).toFloat(), fill)
        }
        fill.style = Paint.Style.FILL; fill.color = Color.WHITE
        fill.shader = RadialGradient(x, y, 4.6f, intArrayOf(Color.WHITE, Color.WHITE, Ui.blend(0xFFFFD873.toInt(), 0xFFFF9A4A.toInt(), low)),
            floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, 4.6f, fill)
        fill.shader = null
    }

    /** A cloud layer, tiled sideways and drifting at [speed] units a second; reddened by a low sun. */
    private fun cloudLayer(cv: Canvas, k: Int, cy: Float, r: Float, t: Double, speed: Double, alpha: Float, low: Float) {
        val b = clouds[k]
        val scale = 2.6f * r / CW * (if (k == 0) 1f else .8f)
        val span = CW * scale
        val off = ((t * speed) % span).toFloat()
        fill.shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(-r - off, cy - CH * scale * (if (k == 0) .95f else 1.05f)) })
        }
        fill.colorFilter = LightingColorFilter(Ui.blend(0xFFFFFFFF.toInt(), 0xFFFFC09A.toInt(), low * .9f), 0)
        fill.alpha = (255 * alpha).toInt()
        cv.drawRect(-r, cy - r, r, cy, fill)
        fill.alpha = 255; fill.colorFilter = null; fill.shader = null
    }

    /** The moon: its lit part (the dial's own phase), pale, with a small halo. */
    private fun moon(cv: Canvas, x: Float, y: Float, phase: Double, illum: Float) {
        fill.shader = RadialGradient(x, y, 10f, intArrayOf(Ui.alpha(0xFFE8EEFF.toInt(), .35f * illum + .05f), 0),
            null, Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, 10f, fill)
        fill.shader = null
        // The dark part faintly (earthshine), the lit part bright.
        fill.color = Ui.alpha(0xFF8FA3CF.toInt(), .18f); cv.drawCircle(x, y, 6.5f, fill)
        cv.save(); cv.translate(x, y)
        fill.color = 0xFFF3F5FF.toInt(); cv.drawPath(Lunisolar.moonPath(phase, 6.5f), fill)
        cv.restore()
    }

    // The bake.

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 144269504
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
    }

    /** Value noise on a lattice that wraps every [px] cells across (so the texture tiles), smoothly interpolated. */
    private fun noise(x: Float, y: Float, px: Int, seed: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val ux = fx * fx * (3 - 2 * fx); val uy = fy * fy * (3 - 2 * fy)
        fun h(i: Int, j: Int) = hash(Math.floorMod(i, px), j, seed)
        val a = h(xi, yi); val b = h(xi + 1, yi); val c = h(xi, yi + 1); val d = h(xi + 1, yi + 1)
        return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
    }

    /** Fractal noise: five octaves, each twice as fine and half as strong. */
    private fun fbm(x: Float, y: Float, seed: Int): Float {
        var v = 0f; var amp = .5f; var f = 1f; var period = 6
        for (o in 0 until 5) { v += amp * noise(x * f, y * f, period, seed + o); amp *= .5f; f *= 2f; period *= 2 }
        return v / .97f
    }

    private fun smooth(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun bakeClouds(seed: Int, cover: Float): Bitmap {
        val px = IntArray(CW * CH)
        for (y in 0 until CH) for (x in 0 until CW) {
            val u = x / CW.toFloat() * 6; val v = y / CW.toFloat() * 6
            // A little domain warping, for shapes that billow rather than blot.
            val w = fbm(u + 3.1f, v + 1.7f, seed + 50) - .5f
            val n = fbm(u + w * .8f, v + w * .5f, seed)
            // Thinner toward the texture's top and bottom edges, so the clamped rows are clear.
            val edge = smooth(0f, .25f, y / CH.toFloat()) * smooth(1f, .7f, y / CH.toFloat())
            val d = smooth(cover, cover + .22f, n) * edge
            // Lit from above: darker where the cloud is denser just above this point.
            val above = fbm(u + w * .8f, v + w * .5f - .12f, seed)
            val shade = (1f - .22f * smooth(cover, cover + .3f, above)).coerceIn(.72f, 1f)
            val g = (255 * shade).toInt()
            px[y * CW + x] = ((255 * d).toInt() shl 24) or (g shl 16) or (g shl 8) or minOf(255, g + 8)
        }
        return Bitmap.createBitmap(px, CW, CH, Bitmap.Config.ARGB_8888)
    }

    private fun bakeStars(seed: Int, n: Int): Bitmap {
        val s = 256
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until n) {
            val x = hash(i, 1, seed) * s; val y = hash(i, 2, seed) * s
            // Fewer near the wheel's centre (the horizon line), none in its corners outside the turn.
            val dx = x - s / 2f; val dy = y - s / 2f
            if (sqrt(dx * dx + dy * dy) > s / 2f - 3 || abs(dy) < 6 && abs(dx) < 20) continue
            val m = hash(i, 3, seed); val rad = .7f + 1.3f * m * m
            val tint = if (hash(i, 4, seed) < .2f) 0xFFFFE6C8.toInt() else if (hash(i, 4, seed) > .85f) 0xFFCFDCFF.toInt() else Color.WHITE
            p.shader = RadialGradient(x, y, rad * 2.2f, intArrayOf(Ui.alpha(tint, .55f + .45f * m), Ui.alpha(tint, .25f * m), 0),
                floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, rad * 2.2f, p)
        }
        return b
    }
}
