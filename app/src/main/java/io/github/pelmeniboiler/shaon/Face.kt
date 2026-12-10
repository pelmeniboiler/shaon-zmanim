package io.github.pelmeniboiler.shaon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The modern look's dial as a watch's: after Patek Philippe's guilloché dials, opaline silver by
 * day and deep blue by night. A guilloché centre cut by a rose engine (waved rays, the classic
 * sunburst); a smooth ring for the letters; a snailed chapter ring with applied, faceted batons
 * standing off it on their own shadows; the minutes' track printed at the edge. The subdials are
 * cut into the face and cupped, as on the Speedmaster's and the Marlin's dials, their insides
 * azuré (fine concentric rings), their lips catching the light. The lunisolar aperture is a
 * window with a polished frame, its upper edge shading the sky beneath.
 *
 * All of that is baked once, for the dial's size and colours, into one texture: per pixel, a
 * height field (the grooves of each finish) lit from above and a little to the left. A frame
 * draws that texture, a faint sheen that turns with the light of the hour (a sunburst's bow tie),
 * the hands with their shadows a millimetre beneath (the shadow, baked and blurred once, falls away
 * from the light), and the subdials' hands.
 */
object Face {
    /** The face's colours: base, the letter ring, the cups, the print, the hands' two facets, the batons'. */
    class Colors(val dark: Boolean, val base: Int, val ring: Int, val cup: Int, val print: Int,
                 val handLit: Int, val handShade: Int, val metalLit: Int, val metalShade: Int, val accent: Int)

    fun colors(c: Context): Colors {
        val p = Ui.pal(c)
        return if (!Ui.night(c)) Colors(false,
            Ui.blend(0xFFE9ECEF.toInt(), p.primaryContainer, .12f), Ui.blend(0xFFF3F4F6.toInt(), p.primaryContainer, .06f),
            Ui.blend(0xFFDDE1E6.toInt(), p.primaryContainer, .14f), Ui.blend(0xFF1A2233.toInt(), p.onPrimaryContainer, .35f),
            Ui.blend(p.primary, 0xFFFFFFFF.toInt(), .18f), Ui.blend(p.onPrimaryContainer, 0xFF000000.toInt(), .1f),
            0xFFFFFFFF.toInt(), 0xFF8F99A8.toInt(), p.primary)
        else Colors(true,
            Ui.blend(p.primaryContainer, 0xFF000000.toInt(), .58f), Ui.blend(p.primaryContainer, 0xFF000000.toInt(), .5f),
            Ui.blend(p.primaryContainer, 0xFF000000.toInt(), .7f), 0xFFDCE2EC.toInt(),
            0xFFF4F6F9.toInt(), 0xFF8D96A3.toInt(), 0xFFF4F6F9.toInt(), 0xFF7D8796.toInt(), p.primary)
    }

    // The geometry, in the dial's units (220 across, the centre at 0, 0).
    const val R = 104f
    private const val GUILLOCHE = 66.5f; private const val LETTERS = 82.5f
    val SUBS = listOf(-35f to 30f, 35f to 30f); const val SUB_R = 20f
    const val AP_CY = -26f; const val AP_R = 30f
    /** Toward the light the face is lit by (screen axes, y down): from above, a little left. */
    private const val LX = -.42f; private const val LY = -.91f

    private var cache: Pair<String, Bitmap>? = null

    fun texture(c: Context, size: Int): Bitmap {
        val col = colors(c)
        val px = minOf(size, 1100).coerceAtLeast(64)
        val key = "$px ${col.base} ${col.print} ${col.accent}"
        cache?.let { if (it.first == key) return it.second }
        return bake(c, px, col).also { cache = key to it }
    }

    private fun smooth(a: Float, b: Float, x: Float) = Sky.smooth(a, b, x)

    private fun shadeOf(c: Int, s: Float): Int {
        fun ch(sh: Int) = (((c shr sh) and 255) * s).toInt().coerceIn(0, 255) shl sh
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    private fun bake(c: Context, px: Int, col: Colors): Bitmap {
        val k = px / 220f
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.scale(k, k); cv.translate(110f, 110f)
        // The dial's shadow on the page, soft (One UI's floating disc).
        val sh = shadow(px / 4, 104f / 110f, 6) { p, cvs, s -> cvs.drawCircle(s / 2f, s / 2f, s / 2f * 104f / 110f, p) }
        val sp = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = if (col.dark) 150 else 60 }
        cv.drawBitmap(sh, null, RectF(-110f, -107.5f, 110f, 112.5f), sp)

        // The face, per pixel.
        val pix = IntArray(px * px)
        val ap = AP_R; val acy = AP_CY
        for (yy in 0 until px) for (xx in 0 until px) {
            val x = (xx + .5f) / k - 110; val y = (yy + .5f) / k - 110
            val rho = sqrt(x * x + y * y)
            if (rho > R) continue
            val rx = if (rho > 0) x / rho else 0f; val ry = if (rho > 0) y / rho else 0f
            // The aperture: a hole; its upper rim's shadow falls on the sky.
            val adx = x; val ady = y - acy; val ad = sqrt(adx * adx + ady * ady)
            if (y < acy && ad < ap) {
                val toward = ((-(adx / ad) * LX - (ady / ad) * LY) * .5f + .5f)
                val a = .55f * exp(-(ap - ad) / 1.8f) * (.25f + .75f * toward)
                pix[yy * px + xx] = ((255 * a).toInt() shl 24)
                continue
            }
            var gx = 0f; var gy = 0f; var base = col.base; var amt = 1f; var extra = 1f
            // A subdial's cup?
            var inCup = false
            for ((sx, sy) in SUBS) {
                val dx = x - sx; val dy = y - sy; val d = sqrt(dx * dx + dy * dy)
                if (d < SUB_R + 1.6f) {
                    inCup = true
                    val ux = if (d > 0) dx / d else 0f; val uy = if (d > 0) dy / d else 0f
                    if (d <= SUB_R) {
                        // Cupped: a bowl (higher toward the rim), azuré, its wall toward the light in the rim's shade.
                        val depth = 3.2f
                        val slope = 2 * depth * d / (SUB_R * SUB_R)
                        val az = .09f * cos(2 * PI.toFloat() * d / .75f) * 2 * PI.toFloat() / .75f * smooth(1.5f, 4f, d)
                        gx = ux * (slope + az * .04f); gy = uy * (slope + az * .04f)
                        base = col.cup; amt = .55f
                        val wall = smooth(SUB_R - 7, SUB_R, d) * maxOf(0f, ux * LX + uy * LY)
                        extra = 1 - .28f * wall
                    } else {
                        // The lip: a polished step, convex.
                        gx = -ux * 1.6f; gy = -uy * 1.6f; base = col.cup; amt = .9f
                    }
                }
            }
            // The aperture's frame: a polished ring and the horizon's bar.
            if (!inCup && ((y < acy && ad < ap + 1.7f) || (y >= acy && y < acy + 1.7f && abs(x) < ap + 1.7f))) {
                val ux = if (y < acy) adx / ad else 0f; val uy = if (y < acy) ady / ad else 1f
                gx = -ux * 1.4f; gy = -uy * 1.4f; base = col.cup; amt = .9f
            } else if (!inCup) when {
                rho > R - 1.5f -> { gx = rx * 2.2f; gy = ry * 2.2f; amt = .9f } // the edge, bevelled down
                rho > LETTERS + 1.5f -> {
                    // Snailing: fine concentric grooves.
                    val per = 1.05f
                    val dr = .22f * cos(2 * PI.toFloat() * rho / per) * 2 * PI.toFloat() / per
                    gx = rx * dr; gy = ry * dr; amt = .5f
                }
                rho > LETTERS -> { gx = -rx * 1.5f; gy = -ry * 1.5f; amt = .8f; extra = .9f } // an engraved line
                rho > GUILLOCHE + 1.5f -> { base = col.ring; amt = 0f }
                rho > GUILLOCHE -> { gx = -rx * 1.5f; gy = -ry * 1.5f; amt = .8f; extra = .9f }
                else -> {
                    // The rose engine's waved rays: h = ½·cos(Nθ + A·sin(ωρ)), its slope taken exactly.
                    val n = 110f; val aa = 1.15f; val w = .52f
                    val th = atan2(y, x)
                    val ph = n * th + aa * sin(w * rho)
                    val s = -.5f * sin(ph) * smooth(3f, 14f, rho)
                    val dRho = s * aa * w * cos(w * rho) * .9f
                    val dTh = s * n / maxOf(rho, 1f) * .9f
                    gx = rx * dRho - ry * dTh; gy = ry * dRho + rx * dTh
                    amt = .32f
                }
            }
            val lit = -gx * LX - gy * LY
            var b = (1 + amt * .22f * lit) * extra
            // A little opaline glow toward the centre.
            b *= 1 + .04f * (1 - rho / R)
            pix[yy * px + xx] = shadeOf(base, b)
        }
        val face = Bitmap.createBitmap(pix, px, px, Bitmap.Config.ARGB_8888)
        cv.drawBitmap(face, null, RectF(-110f, -110f, 110f, 110f), Paint(Paint.FILTER_BITMAP_FLAG))

        // The printed minutes' track and the letters.
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT; color = col.print }
        for (i in 0 until 72) {
            if (i % 6 == 0) continue
            val a = ang(i / 6.0)
            ink.strokeWidth = .55f; ink.alpha = 170
            cv.drawLine(x(a, 100.2f), y(a, 100.2f), x(a, 102.6f), y(a, 102.6f), ink)
        }
        ink.alpha = 255
        val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.print; typeface = Ui.frank(c); textAlign = Paint.Align.CENTER; textSize = 14.5f }
        for (i in 0 until 12) {
            val a = ang(i.toDouble())
            cv.drawText(Zmanim.HOUR_LETTERS[i], x(a, 74.5f), y(a, 74.5f) + 5f, letters)
        }
        // The subdials' marks.
        for ((sx, sy) in SUBS) for (i in 0 until 12) {
            val a = ang(i.toDouble()); val major = i % 3 == 0
            ink.strokeWidth = if (major) 1f else .5f
            cv.drawLine(sx + x(a, if (major) 13.5f else 15.5f), sy + y(a, if (major) 13.5f else 15.5f), sx + x(a, 18f), sy + y(a, 18f), ink)
        }

        // The applied batons: a shadow beneath, then two facets meeting in a ridge, the double one at the top.
        val batons = Path()
        fun baton(a: Double, off: Float) = Path().apply {
            val w = 1.9f; val r0 = 86.5f; val r1 = 98.5f
            val px0 = -sin(a).toFloat(); val py0 = cos(a).toFloat()
            fun p(r: Float, s: Float) = floatArrayOf(x(a, r) + px0 * (s + off), y(a, r) + py0 * (s + off))
            val q = listOf(p(r0, -w), p(r1, -w), p(r1, w), p(r0, w))
            moveTo(q[0][0], q[0][1]); for (j in 1..3) lineTo(q[j][0], q[j][1]); close()
        }
        val all = mutableListOf<Pair<Double, Float>>()
        for (i in 0 until 12) { val a = ang(i.toDouble()); if (i == 0) { all += a to -2.6f; all += a to 2.6f } else all += a to 0f }
        for ((a, o) in all) batons.addPath(baton(a, o))
        val bs = shadow(px / 2, 1f, 3) { p, cvs, s -> cvs.save(); cvs.scale(s / 220f, s / 220f); cvs.translate(110f, 110f); cvs.drawPath(batons, p); cvs.restore() }
        cv.drawBitmap(bs, null, RectF(-110f + .7f, -110f + 1.3f, 110f + .7f, 110f + 1.3f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = if (col.dark) 200 else 120 })
        val metal = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((a, o) in all) {
            // Each facet lit as it faces the light: its side's normal against the light's direction.
            val nx = -sin(a).toFloat(); val ny = cos(a).toFloat()
            val lit1 = (nx * LX + ny * LY) * .5f + .5f
            val w = 1.9f; val r0 = 86.5f; val r1 = 98.5f
            fun pt(r: Float, s: Float) = floatArrayOf(x(a, r) + nx * (s + o), y(a, r) + ny * (s + o))
            for ((s0, s1, l) in listOf(Triple(0f, w, lit1), Triple(-w, 0f, 1 - lit1))) {
                val q = listOf(pt(r0, s0), pt(r1, s0), pt(r1, s1), pt(r0, s1))
                metal.color = Ui.blend(col.metalShade, col.metalLit, l)
                cv.drawPath(Path().apply { moveTo(q[0][0], q[0][1]); for (j in 1..3) lineTo(q[j][0], q[j][1]); close() }, metal)
            }
            metal.style = Paint.Style.STROKE; metal.strokeWidth = .3f; metal.color = Ui.alpha(col.metalShade, .9f)
            cv.drawPath(baton(a, o), metal); metal.style = Paint.Style.FILL
        }
        return out
    }

    /** A soft shadow: [draw] a silhouette into a small square bitmap, box-blurred [passes] times. */
    private fun shadow(s: Int, @Suppress("UNUSED_PARAMETER") scale: Float, rad: Int, draw: (Paint, Canvas, Int) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        draw(Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }, Canvas(b), s)
        blur(b, rad)
        return b
    }

    /** Three box blurs, across and down: nearly a Gaussian. */
    fun blur(b: Bitmap, rad: Int) {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val a = FloatArray(w * h) { (px[it] ushr 24) / 255f }
        val t = FloatArray(w * h)
        repeat(3) {
            for (y in 0 until h) { var s = 0f; for (x in -rad..rad) s += a[y * w + x.coerceIn(0, w - 1)]
                for (x in 0 until w) { t[y * w + x] = s / (2 * rad + 1); s += a[y * w + (x + rad + 1).coerceAtMost(w - 1)] - a[y * w + (x - rad).coerceAtLeast(0)] } }
            for (x in 0 until w) { var s = 0f; for (y in -rad..rad) s += t[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = s / (2 * rad + 1); s += t[(y + rad + 1).coerceAtMost(h - 1) * w + x] - t[(y - rad).coerceAtLeast(0) * w + x] } }
        }
        for (i in px.indices) px[i] = ((a[i] * 255).toInt().coerceIn(0, 255) shl 24)
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun ang(h: Double) = Math.toRadians(-h * 30 - 90)
    private fun x(a: Double, r: Float) = (cos(a) * r).toFloat()
    private fun y(a: Double, r: Float) = (sin(a) * r).toFloat()

    // The hands.

    /** The hour hand's outline, pointing up from the centre: a dauphine, widest a little out, a short counterweight. */
    private fun dauphine(half: Int): Path = Path().apply {
        // half: -1 the left facet, 1 the right; 0 the whole.
        val tip = -90f; val wide = -12f; val w = 3.1f; val tail = 16f; val tw = 2f
        when (half) {
            0 -> { moveTo(0f, tip); lineTo(w, wide); lineTo(tw, tail - 2); lineTo(0f, tail); lineTo(-tw, tail - 2); lineTo(-w, wide); close() }
            else -> { moveTo(0f, tip); lineTo(half * w, wide); lineTo(half * tw, tail - 2); lineTo(0f, tail); close() }
        }
    }

    private var handShadow: Bitmap? = null
    private const val HS = 4 // pixels to a unit in the baked shadow

    private fun handShadow(): Bitmap = handShadow ?: run {
        val w = 16 * HS; val h = 116 * HS
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(HS.toFloat(), HS.toFloat()); cv.translate(8f, 98f)
        cv.drawPath(dauphine(0), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() })
        cv.drawCircle(0f, 0f, 4.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() })
        blur(b, 5)
        b
    }.also { handShadow = it }

    private val hp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * The hand at [deg] (screen degrees clockwise from up), its shadow a millimetre below on the dial,
     * falling away from the light at [lightDeg] (counterclockwise from the right, the aperture's way).
     */
    fun hand(cv: Canvas, deg: Float, lightDeg: Double, col: Colors) {
        val la = Math.toRadians(lightDeg)
        val lx = cos(la).toFloat(); val ly = -sin(la).toFloat()
        // The shadow: away from the light, and a little down (the room's light, from above).
        val ox = -lx * 1.5f; val oy = -ly * 1.5f + 1.1f
        cv.save(); cv.translate(ox, oy); cv.rotate(deg)
        hp.alpha = if (col.dark) 190 else 95
        cv.drawBitmap(handShadow(), null, RectF(-8f, -98f, 8f, 18f), hp)
        cv.restore()
        hp.alpha = 255
        cv.save(); cv.rotate(deg)
        // Two facets: the one turned toward the light bright, the other in shade.
        val r = Math.toRadians(deg.toDouble())
        val rightX = cos(r).toFloat(); val rightY = sin(r).toFloat()
        val l = (rightX * lx + rightY * ly) * .5f + .5f
        hp.style = Paint.Style.FILL
        hp.color = Ui.blend(col.handShade, col.handLit, l); cv.drawPath(dauphine(1), hp)
        hp.color = Ui.blend(col.handShade, col.handLit, 1 - l); cv.drawPath(dauphine(-1), hp)
        cv.restore()
        // The cap: polished, a highlight toward the light.
        hp.shader = RadialGradient(lx * 1.4f, ly * 1.4f, 5f, intArrayOf(col.handLit, col.handShade), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 4.6f, hp); hp.shader = null
        hp.color = col.accent; cv.drawCircle(0f, 0f, 1.5f, hp)
    }

    /** A subdial's hand: a fine baton from its centre, with its own small shadow. */
    fun subHand(cv: Canvas, cx: Float, cy: Float, a: Double, len: Float, w: Float, col: Colors) {
        hp.style = Paint.Style.STROKE; hp.strokeCap = Paint.Cap.ROUND; hp.strokeWidth = w
        hp.color = Ui.alpha(0xFF000000.toInt(), if (col.dark) .45f else .22f)
        cv.drawLine(cx + .5f, cy + .8f, cx + .5f + x(a, len), cy + .8f + y(a, len), hp)
        hp.color = col.handShade
        cv.drawLine(cx, cy, cx + x(a, len), cy + y(a, len), hp)
        hp.style = Paint.Style.FILL
        hp.color = col.handShade; cv.drawCircle(cx, cy, w * 1.3f, hp)
    }

    /** The light of the hour on the guilloché: a faint bow tie of sheen along the light, and its colour over the face. */
    fun sheen(cv: Canvas, light: Sky.Light, col: Colors) {
        val la = (-light.dirDeg).toFloat()
        val on = Ui.alpha(light.color, (if (col.dark) .13f else .2f) * light.strength); val off = 0
        cv.save()
        cv.clipPath(Path().apply { addCircle(0f, 0f, GUILLOCHE, Path.Direction.CW) })
        hp.shader = SweepGradient(0f, 0f, intArrayOf(on, off, off, on, off, off, on), floatArrayOf(0f, .12f, .38f, .5f, .62f, .88f, 1f))
            .apply { setLocalMatrix(android.graphics.Matrix().apply { setRotate(la) }) }
        cv.drawCircle(0f, 0f, GUILLOCHE, hp)
        cv.restore()
        // The sky's colour, barely, over the whole face from the aperture.
        hp.shader = RadialGradient(0f, AP_CY - 10, 150f, intArrayOf(Ui.alpha(light.color, .07f * light.strength), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        hp.shader = null
    }
}
