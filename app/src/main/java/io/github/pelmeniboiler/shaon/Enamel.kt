package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The sky wheel under the wedge-shaped window: a disc of grand feu enamel, turning once a day about the dial's
 * centre, painted all round as the sky goes round the sun. About the sun, day's blue, pale at the window's inner
 * edge (the horizon) and deeper outward; either side of it the golden hour, then twilight's rose and violet, then the
 * blue hour; across from it, night, a deep blue with stars of gold foil (paillons) fired into the enamel. The sun is
 * applied: 18k gold, stamped, its rays wedges with a ridge down each, polished. The moon, always across from the sun,
 * is a sphere on its own arbor through the disc, half gold and half blued, turned by the lunar train so that as much
 * of its gold faces up as the moon shows.
 *
 * Painted once into a picture in the disc's own frame; each frame turns it. On the GPU an AGSL shader lights it as a
 * glass over its pigment, and the gold as metal, by the dial's own studio (Plate); else the picture as it is.
 */
object Enamel {
    /** The painting reaches [EXT] units from the centre; the sun on the track at [TRACK]. */
    private const val EXT = 64f
    private const val SUN_R = 2.4f
    const val MOON_R = 4f

    private var painted: Bitmap? = null; private var gilt: Bitmap? = null; private var at = 0

    private fun mix(a: Int, b: Int, t: Float) = Ui.blend(a, b, t.coerceIn(0f, 1f))
    private fun s(a: Float, b: Float, x: Float) = Sky.smooth(a, b, x)

    /**
     * The enamel's colour at [phi] degrees round from the sun (0 at it, 180 across) and [h], 0 at the inner edge to
     * 1 at the outer: as an enameller would lay the sky, in bands of fired colour softened into each other.
     */
    private fun sky(phi: Float, h: Float, grain: Float): Int {
        val a = abs(phi)
        // Day: pale toward the horizon, cerulean above.
        val day = mix(0xFFD6E5F1.toInt(), 0xFF3F7DC6.toInt(), Math.pow(h.toDouble(), .8).toFloat())
        // The golden hour and the sunset: warm low, violet high.
        val dusk = mix(mix(0xFFF2B27C.toInt(), 0xFFE5949E.toInt(), s(.1f, .45f, h)), 0xFF6D63A8.toInt(), s(.35f, 1f, h))
        // The blue hour.
        val blue = mix(0xFF4A4F8E.toInt(), 0xFF262C66.toInt(), h)
        // Night.
        val night = mix(0xFF1A2257.toInt(), 0xFF0C1238.toInt(), h)
        var c = day
        c = mix(c, dusk, s(58f, 92f, a))
        c = mix(c, blue, s(98f, 120f, a))
        c = mix(c, night, s(118f, 140f, a))
        // Fired enamel is a mineral colour, never a screen's: a fifth of the way to grey.
        val lum = ((c shr 16 and 255) * .3f + (c shr 8 and 255) * .59f + (c and 255) * .11f).toInt()
        c = mix(c, (0xFF shl 24) or (lum shl 16) or (lum shl 8) or lum, .18f)
        // The enamel is never quite even: a little mottled where it was laid and fired.
        val k = 1 + grain * .04f
        fun ch(v: Int) = ((v and 255) * k).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(c shr 16) shl 16) or (ch(c shr 8) shl 8) or ch(c)
    }

    /** Value noise, smoothly between its cells (unsmoothed, the cells show as squares): -.5 to .5. */
    private fun noise(x: Float, y: Float, seed: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        val fx = x - ix; val fy = y - iy
        val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy)
        fun h(i: Int, j: Int) = Sky.hash(ix + i, iy + j, seed)
        return h(0, 0) + (h(1, 0) - h(0, 0)) * u + (h(0, 1) - h(0, 0)) * v + (h(0, 0) - h(1, 0) - h(0, 1) + h(1, 1)) * u * v - .5f
    }

    private fun bake(px: Int) {
        if (painted != null && at == px) return
        val n = px
        val k = n / (2 * EXT)
        val pix = IntArray(n * n); val gold = IntArray(n * n)
        val r0 = Face.SLOT_R0 - 1.5f; val r1 = Face.SLOT_R1 + 1.5f
        val sx = 0f; val sy = -Face.SLOT_MID
        for (yy in 0 until n) for (xx in 0 until n) {
            val x = (xx + .5f) / k - EXT; val y = (yy + .5f) / k - EXT
            val r = hypot(x, y)
            // Round from the sun at the top: the disc's angle from straight up.
            val phi = Math.toDegrees(atan2(x.toDouble(), -y.toDouble())).toFloat()
            val h = ((r - r0) / (r1 - r0)).coerceIn(0f, 1f)
            // The mottle is broad, where the powder lay thicker or thinner and fired a shade apart; fine noise reads as a filter.
            val grain = noise(x * 1.3f, y * 1.3f, 3) + noise(x * 3.5f, y * 3.5f, 5) * .2f
            pix[yy * n + xx] = sky(phi, h, grain)
            // The applied sun: a flat boss, frosted (sablé: blasted with fine sand, so it glows and never glints), its
            // edge a narrow polished bevel; and twelve wedge rays, long and short, each two polished facets meeting at
            // a ridge. Blue says the finish: 255 polished, 160 frosted, 0 the foil under the enamel.
            val dx = x - sx; val dy = y - sy; val d = hypot(dx, dy)
            var nx = 0f; var ny = 0f; var cov = 0f; var fin = 255
            if (d < SUN_R + .3f) {
                cov = ((SUN_R + .3f - d) / .3f).coerceIn(0f, 1f)
                val bev = ((d - (SUN_R - .45f)) / .45f).coerceIn(0f, 1f)
                nx = dx / max(d, .001f) * bev * .6f; ny = dy / max(d, .001f) * bev * .6f
                if (bev <= 0f) fin = 160
            } else if (d < 6.6f) {
                for (j in 0 until 12) {
                    val ang = j * PI / 6; val ax = sin(ang).toFloat(); val ay = -cos(ang).toFloat()
                    val along = dx * ax + dy * ay; val across = -dx * ay + dy * ax
                    val len = if (j % 2 == 0) 6.4f else 4.9f
                    if (along < SUN_R - .2f || along > len) continue
                    val half = .62f * (len - along) / (len - SUN_R + .2f)
                    val e = half - abs(across)
                    if (e <= -.12f) continue
                    cov = max(cov, ((e + .12f) / .24f).coerceIn(0f, 1f))
                    val side = if (across >= 0) 1f else -1f
                    // The facet's normal: tipped sideways off the ridge (in the disc's frame, x and y).
                    nx = -ay * side * .42f; ny = ax * side * .42f
                    break
                }
            }
            if (cov > 0f) {
                gold[yy * n + xx] = ((cov * 255).toInt() shl 24) or ((((nx * .5f + .5f) * 255).toInt().coerceIn(0, 255)) shl 16) or
                    ((((ny * .5f + .5f) * 255).toInt().coerceIn(0, 255)) shl 8) or fin
            }
        }
        val g = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).apply { setPixels(gold, 0, n, 0, 0, n, n) }
        // The paillons: little stars of gold foil, laid on the night and fired under a last clear coat.
        val cv = Canvas(g); cv.scale(k, k); cv.translate(EXT, EXT)
        val foil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF808000.toInt() }
        for (i in 0 until 160) {
            val ang = Sky.hash(i, 1, 41) * 360f; val rr = r0 + 1.2f + Sky.hash(i, 2, 41) * (r1 - r0 - 2.4f)
            if (abs(((ang + 540) % 360) - 180) < 132) continue
            val star = .35f + Sky.hash(i, 3, 41).let { it * it } * .75f
            cv.save(); cv.rotate(ang); cv.translate(0f, -rr); cv.rotate(Sky.hash(i, 4, 41) * 72f)
            cv.drawPath(Path().apply {
                for (p in 0 until 10) {
                    val a = p * PI / 5; val rad = if (p % 2 == 0) star else star * .42f
                    val px0 = (sin(a) * rad).toFloat(); val py0 = (-cos(a) * rad).toFloat()
                    if (p == 0) moveTo(px0, py0) else lineTo(px0, py0)
                }
                close()
            }, foil)
            cv.restore()
        }
        painted = Bitmap.createBitmap(pix, n, n, Bitmap.Config.ARGB_8888); gilt = g; at = px
    }

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var shader: RuntimeShader? = null

    /**
     * The disc turned so the sun stands at [sunDeg] (counterclockwise from the right, as Lunisolar has it), and the
     * moon across from it at [phase]; for a dial [size] pixels across. Lit by the plate's shader when [gpu].
     */
    fun draw(cv: Canvas, size: Int, sunDeg: Double, phase: Double, gpu: Boolean) {
        val px = min(1600, max(256, (size * 2 * EXT / 220f).toInt()))
        bake(px)
        val pb = painted ?: return; val gb = gilt ?: return
        val rot = (90 - sunDeg).toFloat()
        val dst = RectF(-EXT, -EXT, EXT, EXT)
        if (gpu && android.os.Build.VERSION.SDK_INT >= 33) {
            val s = shader ?: RuntimeShader(Plate.ENAMEL).also { shader = it }
            fun bs(b: Bitmap) = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
                setLocalMatrix(Matrix().apply { setScale(2 * EXT / b.width, 2 * EXT / b.height); postTranslate(-EXT, -EXT) })
            }
            s.setInputShader("paint", bs(pb)); s.setInputShader("goldm", bs(gb))
            Plate.light(s)
            s.setFloatUniform("rot", Math.toRadians(rot.toDouble()).toFloat())
            s.setFloatUniform("r0", Face.SLOT_R0); s.setFloatUniform("r1", Face.SLOT_R1)
            s.setFloatUniform("texel", 2 * EXT / gb.width)
            paint.shader = s
            cv.drawCircle(0f, 0f, Face.SLOT_R1 + 3.5f, paint)
            paint.shader = null
        } else {
            cv.save(); cv.rotate(rot)
            cv.drawBitmap(pb, null, dst, paint)
            paint.colorFilter = PorterDuffColorFilter(0xFFD9B45E.toInt(), PorterDuff.Mode.SRC_IN)
            cv.drawBitmap(gb, null, dst, paint)
            paint.colorFilter = null
            cv.restore()
        }
        moon(cv, sunDeg + 180, phase)
    }

    /**
     * The moon: a sphere [MOON_R] units across its radius (1.5 mm through), half 18k gold and half blued steel,
     * standing on the disc across from the sun, turned so its gold shows as the moon's lit part does.
     */
    private fun moon(cv: Canvas, deg: Double, phase: Double) {
        val a = Math.toRadians(deg)
        val x = (cos(a) * Face.SLOT_MID).toFloat(); val y = -(sin(a) * Face.SLOT_MID).toFloat()
        if (y > Face.SLOT_R1) return
        val r = MOON_R
        cv.save(); cv.translate(x, y)
        // Its shadow on the enamel, a little down and right of it (the room's light is from the upper left).
        paint.shader = RadialGradient(.7f, 1.1f, r * 1.35f, intArrayOf(0x66000000, 0), floatArrayOf(.6f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(.7f, 1.1f, r * 1.35f, paint)
        // The blued half, all over first: a dark mirror, a little of the room on its upper side.
        paint.shader = RadialGradient(-r * .35f, -r * .45f, r * 1.3f, intArrayOf(0xFF33457F.toInt(), 0xFF141B3D.toInt(), 0xFF070A18.toInt()),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, r, paint)
        // The gold, as much as is lit.
        paint.shader = RadialGradient(-r * .35f, -r * .45f, r * 1.3f, intArrayOf(0xFFFFF2C2.toInt(), 0xFFE2B655.toInt(), 0xFF8C6420.toInt()),
            floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(Lunisolar.moonPath(phase, r), paint)
        // A sphere's rim falls off; its polish shows the softbox as a spot toward the light.
        paint.shader = RadialGradient(0f, 0f, r, intArrayOf(0, 0, 0x55000000), floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, r, paint)
        paint.shader = RadialGradient(-r * .38f, -r * .46f, r * .32f, intArrayOf(0xDDFFFFFF.toInt(), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(-r * .38f, -r * .46f, r * .32f, paint)
        paint.shader = null
        cv.restore()
    }

}
