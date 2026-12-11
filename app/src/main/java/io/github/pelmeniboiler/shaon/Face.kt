package io.github.pelmeniboiler.shaon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The modern look's dial, built as a dial is built.
 *
 * The plate: a metal blank cut on a rose engine, its grooves a few tenths of a millimetre wide and
 * three or four hundredths deep (Patek Philippe's figures). By day it is silvered: an opaline,
 * fine-grained silver. At night it is flinqué: translucent lacquer over the cut metal, which pools
 * deeper, and so darker and richer, in the grooves and thins over the crests, where the metal
 * shows through; its colour is the phone's own (Material You). The centre is cut in waved rays; a
 * plain ring carries the numerals; the chapter ring is snailed (fine concentric grooves).
 *
 * Openings are cut through the plate, each with a plain reserve around it and a polished chamfer
 * down into it, so the plate's edge, nearer the light, shades what lies beneath: the lunisolar
 * sky, the day wheel, the date, month and year drums.
 *
 * The subdials are pressed into the plate as cups (the Speedmaster's recessed counters, the Marlin
 * Jet's concave dial), azuré inside: their walls toward the light in the rim's shadow, the far
 * walls lit, the rim's edge catching a line of light. Their little applied batons stand proud of
 * the cup's floor and run into its wall where the curve rises past them.
 *
 * The numerals are applied: the Hebrew letters cut from white gold (Patek's markers are 18k gold),
 * set on the plate with flat polished tops and bevelled edges, standing on their shadows; so are
 * the batons.
 *
 * Baked: the plate (every pixel's relief, finish and the room's light from above) once for the
 * dial's size and colours, with maps of where the grooves' crests are. A frame adds only what
 * moves with the light of the hour: the grooves' glints (a crest map lit through a sweep turned
 * to the light: a sunburst's rays catch it across the light, a snailed ring's circles along it),
 * the lacquer's gloss, the applied pieces' bevels, the hands and their shadows.
 */
object Face {
    class Colors(val dark: Boolean, val base: Int, val metal: Int, val print: Int, val disc: Int, val discPrint: Int,
                 val handLit: Int, val handShade: Int, val goldLit: Int, val goldMid: Int, val goldShade: Int, val accent: Int)

    fun colors(c: Context): Colors {
        val p = Ui.pal(c)
        return if (!Ui.night(c)) Colors(false,
            base = Ui.blend(0xFFE3E1DB.toInt(), p.primaryContainer, .06f), metal = 0xFFF2F1EE.toInt(), print = 0xFF1A1E28.toInt(),
            disc = 0xFFF7F5F0.toInt(), discPrint = 0xFF14161C.toInt(),
            // Heat-blued steel.
            handLit = 0xFF5A86E8.toInt(), handShade = 0xFF101C52.toInt(),
            // Polished white gold mirrors the room: dark on a silver plate, bright at its bevels.
            goldLit = 0xFFFFFFFF.toInt(), goldMid = 0xFF7D8696.toInt(), goldShade = 0xFF2E3542.toInt(), accent = 0xFF1D3F9E.toInt())
        else Colors(true,
            base = Ui.blend(Ui.blend(p.primaryContainer, p.primary, .25f), 0xFF000000.toInt(), .42f), metal = 0xFFC9D0DA.toInt(),
            print = 0xFFE9EDF3.toInt(), disc = 0xFF16191F.toInt(), discPrint = 0xFFE8ECF2.toInt(),
            // Rhodium-plated white gold.
            handLit = 0xFFF8FAFD.toInt(), handShade = 0xFF7C8594.toInt(),
            goldLit = 0xFFFFFFFF.toInt(), goldMid = 0xFFC3C9D2.toInt(), goldShade = 0xFF5E6776.toInt(), accent = p.primary)
    }

    // The geometry, in the dial's units (220 across, the centre at 0, 0, y down).
    const val R = 104f
    private const val GUILLOCHE = 66.5f; private const val LETTERS = 82.5f
    val SUBS = listOf(-35f to 30f, 35f to 30f); const val SUB_R = 20f; private const val CUP = 3.2f
    const val AP_CY = -26f; const val AP_R = 30f
    /** The windows: date (right), month (left), year (below the centre): centre, half-width, half-height. */
    val DATE = floatArrayOf(50f, -4f, 7.5f, 5.2f); val MONTH = floatArrayOf(-48.5f, -4f, 12.5f, 5.2f)
    val YEAR = floatArrayOf(0f, 37.5f, 11.5f, 4.8f)
    /** The day wheel's arc window at the bottom: radii and half its span. */
    const val DAY_R0 = 50f; const val DAY_R1 = 60f; const val DAY_SPAN = .3f
    /** The room's light: from above, a little to the left (toward the light, y down). */
    const val LX = -.38f; const val LY = -.925f

    private class Baked(val key: String, val plate: Bitmap, val rays: Bitmap, val rings: Bitmap)
    private var cache: Baked? = null

    private fun baked(c: Context, size: Int): Baked {
        val col = colors(c)
        val px = min(size, 1100).coerceAtLeast(64)
        val key = "$px ${col.base} ${col.print}"
        cache?.let { if (it.key == key) return it }
        return bake(c, px, col).also { cache = it }
    }

    fun texture(c: Context, size: Int) = baked(c, size).plate

    private fun smooth(a: Float, b: Float, x: Float) = Sky.smooth(a, b, x)

    private fun shade(c: Int, s: Float): Int {
        fun ch(sh: Int) = (((c shr sh) and 255) * s).toInt().coerceIn(0, 255) shl sh
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    // The openings, as signed distances (negative inside).
    private fun sdBox(x: Float, y: Float, b: FloatArray, r: Float = 1.6f): Float {
        val qx = abs(x - b[0]) - b[2] + r; val qy = abs(y - b[1]) - b[3] + r
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }
    private fun sdDome(x: Float, y: Float) = max(hypot(x, y - AP_CY) - AP_R, y - AP_CY)
    private fun sdDay(x: Float, y: Float): Float {
        val rho = hypot(x, y); val a = abs(atan2(y, x) - (PI / 2).toFloat())
        return max(abs(rho - (DAY_R0 + DAY_R1) / 2) - (DAY_R1 - DAY_R0) / 2, (a - DAY_SPAN) * rho)
    }
    fun sdHoles(x: Float, y: Float) = min(min(sdDome(x, y), sdDay(x, y)), min(sdBox(x, y, DATE), min(sdBox(x, y, MONTH), sdBox(x, y, YEAR))))

    /** The cup's floor height at [d] from a subdial's centre: the rim at the plate (0), the middle [CUP] below. */
    fun cupH(d: Float) = -CUP * (1 - (d / SUB_R) * (d / SUB_R))

    private fun bake(c: Context, px: Int, col: Colors): Baked {
        val k = px / 220f
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.scale(k, k); cv.translate(110f, 110f)
        // The dial's shadow on the page.
        val sh = silhouette(px / 4, 5) { p, cvs, s -> cvs.drawCircle(s / 2f, s / 2f, s / 2f * R / 110f, p) }
        cv.drawBitmap(sh, null, RectF(-110f, -107f, 110f, 113f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = if (col.dark) 160 else 70 })

        val pix = IntArray(px * px); val rays = IntArray(px * px); val rings = IntArray(px * px)
        val tau = (2 * PI).toFloat()
        val o = IntArray(3)
        // One sample of the plate at (x, y): its colour, and its crests for the glints (o[1] rays, o[2] rings).
        fun sample(x: Float, y: Float, xx: Int, yy: Int) {
            val rho = sqrt(x * x + y * y)
            if (rho > R) return
            val rx = if (rho > 0) x / rho else 0f; val ry = if (rho > 0) y / rho else 0f
            val grain = (Sky.hash(xx, yy, 77) - .5f) * (if (col.dark) .02f else .035f)

            // The subdials' cups.
            var cup = -1
            for ((j, s) in SUBS.withIndex()) if (hypot(x - s.first, y - s.second) < SUB_R) cup = j
            if (cup >= 0) {
                val (sx, sy) = SUBS[cup]; val dx = x - sx; val dy = y - sy; val d = sqrt(dx * dx + dy * dy)
                val ux = if (d > 0) dx / d else 0f; val uy = if (d > 0) dy / d else 0f
                // Azurage: concentric grooves stamped into the floor.
                val az = .5f + .5f * cos(tau * d / .7f)
                var gx = ux * 2 * CUP * d / (SUB_R * SUB_R); var gy = uy * 2 * CUP * d / (SUB_R * SUB_R)
                val azs = -.06f * sin(tau * d / .7f) * tau / .7f * smooth(1f, 3f, d)
                gx += ux * azs * .25f; gy += uy * azs * .25f
                var b = 1 + .55f * (-gx * LX - gy * LY)
                // The wall toward the light lies in the rim's shadow.
                b *= 1 - .32f * smooth(SUB_R - 8, SUB_R - .5f, d) * max(0f, ux * LX + uy * LY)
                // The rim: a sharp edge, its inside chamfer catching the light where it faces it.
                if (d > SUB_R - .7f) b = 1.1f + .45f * (ux * LX + uy * LY)
                b *= .97f + .05f * az
                o[0] = shade(if (col.dark) Ui.blend(col.base, 0xFF000000.toInt(), .18f) else Ui.blend(col.base, 0xFF000000.toInt(), .03f), b + grain)
                o[2] = (((az * az * az) * 160 * smooth(2f, 5f, d)).toInt() shl 24) or 0xFFFFFF
                return
            }

            val s = sdHoles(x, y)
            if (s < 0) {
                // Beneath an opening: the plate above, toward the light, shades what is under it.
                val toward = sdHoles(x + LX * 1.7f, y + LY * 1.7f)
                val a = .42f * smooth(-.7f, .9f, toward) + .22f * exp(s / .7f)
                o[0] = ((255 * a.coerceIn(0f, .85f)).toInt() shl 24)
                return
            }
            if (s < .9f) {
                // The chamfer: polished metal sloping down into the opening.
                val e = .2f
                val gx = (sdHoles(x + e, y) - sdHoles(x - e, y)) / (2 * e); val gy = (sdHoles(x, y + e) - sdHoles(x, y - e)) / (2 * e)
                val lit = -(-gx * LX - gy * LY)
                o[0] = shade(col.metal, .78f + .42f * lit)
                return
            }
            val reserve = s < 2.6f
            var crest: Float
            var gx = 0f; var gy = 0f; var amt: Float
            when {
                rho > R - 1.2f -> { gx = rx * 2.4f; gy = ry * 2.4f; amt = .9f; crest = .7f }
                rho > LETTERS + 1.2f -> {
                    val per = 1.05f
                    crest = .5f + .5f * cos(tau * rho / per)
                    val dr = -.5f * sin(tau * rho / per) * tau / per * .14f
                    gx = rx * dr; gy = ry * dr; amt = .5f
                    o[2] = ((crest * crest * crest * crest * 255).toInt() shl 24) or 0xFFFFFF
                }
                rho > LETTERS -> { gx = -rx * 1.6f; gy = -ry * 1.6f; amt = .7f; crest = .2f }
                rho > GUILLOCHE + 1.2f || reserve -> { amt = 0f; crest = .65f }
                rho > GUILLOCHE -> { gx = -rx * 1.6f; gy = -ry * 1.6f; amt = .7f; crest = .2f }
                else -> {
                    // The rose engine's waved rays: h = ½·cos(Nθ + A·sin(ωρ)), its slope taken exactly.
                    val n = 120f; val aa = 1.1f; val w = .55f
                    val th = atan2(y, x)
                    val ph = n * th + aa * sin(w * rho)
                    val fade = smooth(4f, 16f, rho)
                    crest = .5f + .5f * cos(ph) * fade
                    val sl = -.5f * sin(ph) * fade * .7f
                    val dRho = sl * aa * w * cos(w * rho)
                    val dTh = sl * n / max(rho, 1f)
                    gx = rx * dRho - ry * dTh; gy = ry * dRho + rx * dTh
                    amt = .3f
                    val c4 = crest * crest; o[1] = ((c4 * c4 * 255 * fade).toInt() shl 24) or 0xFFFFFF
                }
            }
            val lit = -gx * LX - gy * LY
            val b = 1 + amt * .2f * lit
            val base = if (!col.dark) shade(col.base, .955f + .07f * crest)
            else Ui.blend(shade(col.base, .62f), Ui.blend(col.base, col.metal, .2f), crest * .85f)
            // A slight warmth toward the middle, as opaline and lacquer both hold the light.
            o[0] = shade(base, (b + grain) * (1 + .035f * (1 - rho / R)))
        }
        // Each pixel the average of four samples (premultiplied), so the fine grooves do not alias into moiré.
        val off = floatArrayOf(.25f, .75f)
        for (yy in 0 until px) for (xx in 0 until px) {
            var a = 0f; var r = 0f; var g = 0f; var bl = 0f; var ra = 0; var ri = 0
            for (sy in off) for (sx in off) {
                o[0] = 0; o[1] = 0; o[2] = 0
                sample((xx + sx) / k - 110, (yy + sy) / k - 110, xx, yy)
                val c = o[0]; val ca = (c ushr 24) / 255f
                a += ca; r += ca * ((c shr 16) and 255); g += ca * ((c shr 8) and 255); bl += ca * (c and 255)
                ra += o[1] ushr 24; ri += o[2] ushr 24
            }
            if (a <= 0f) continue
            val i = yy * px + xx
            pix[i] = ((a / 4 * 255).toInt().coerceIn(0, 255) shl 24) or ((r / a).toInt().coerceIn(0, 255) shl 16) or
                ((g / a).toInt().coerceIn(0, 255) shl 8) or (bl / a).toInt().coerceIn(0, 255)
            rays[i] = ((ra / 4) shl 24) or 0xFFFFFF; rings[i] = ((ri / 4) shl 24) or 0xFFFFFF
        }
        val plate = Bitmap.createBitmap(pix, px, px, Bitmap.Config.ARGB_8888)
        cv.drawBitmap(plate, null, RectF(-110f, -110f, 110f, 110f), Paint(Paint.FILTER_BITMAP_FLAG))

        // Printed: the minutes' track at the edge; the counters' scales on their cups (the ink follows the azurage).
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT; color = col.print }
        for (j in 0 until 72) {
            if (j % 6 == 0) continue
            val a = ang(j / 6.0)
            ink.strokeWidth = .5f; ink.alpha = 190
            cv.drawLine(x(a, 100.4f), y(a, 100.4f), x(a, 102.7f), y(a, 102.7f), ink)
        }
        ink.alpha = 230
        for ((sx, sy) in SUBS) for (j in 0 until 36) {
            if (j % 9 == 0) continue
            val a = ang(j / 3.0); val major = j % 3 == 0
            ink.strokeWidth = if (major) .7f else .35f
            cv.drawLine(sx + x(a, if (major) 15.6f else 17f), sy + y(a, if (major) 15.6f else 17f), sx + x(a, 18.6f), sy + y(a, 18.6f), ink)
        }
        ink.alpha = 255

        // The applied pieces' shadows, soft, cast by the room's light.
        val sil = silhouette(px / 2, 3) { p, cvs, s ->
            cvs.save(); cvs.scale(s / 220f, s / 220f); cvs.translate(110f, 110f)
            for (path in applied(c)) cvs.drawPath(path, p)
            cvs.restore()
        }
        cv.drawBitmap(sil, null, RectF(-110f - LX * 1.1f, -110f - LY * 1.1f, 110f - LX * 1.1f, 110f - LY * 1.1f),
            Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = if (col.dark) 210 else 120 })
        // The counters' batons cast short shadows on their floors, and none where they have gone into the wall.
        for ((sx, sy) in SUBS) {
            cv.save(); cv.clipPath(Path().apply { addCircle(sx, sy, buried(), Path.Direction.CW) })
            ink.color = 0; ink.alpha = if (col.dark) 140 else 70
            for (path in subBatons(sx, sy)) { cv.save(); cv.translate(-LX * .7f, -LY * .7f); cv.drawPath(path, ink); cv.restore() }
            cv.restore()
        }

        return Baked("$px ${col.base} ${col.print}", out,
            Bitmap.createBitmap(rays, px, px, Bitmap.Config.ARGB_8888).extractAlpha(),
            Bitmap.createBitmap(rings, px, px, Bitmap.Config.ARGB_8888).extractAlpha())
    }

    /** A soft silhouette: [draw] in black into a small square, box-blurred. */
    private fun silhouette(s: Int, rad: Int, draw: (Paint, Canvas, Int) -> Unit): Bitmap {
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

    // The applied pieces.

    private var appliedPaths: List<Path>? = null
    private var letterPaths: List<Path>? = null

    /** The Hebrew numerals as outlines, set on the plain ring, upright. */
    private fun letters(c: Context): List<Path> = letterPaths ?: run {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.frank(c); textSize = 15.5f; textAlign = Paint.Align.CENTER }
        (0 until 12).map { i ->
            val a = ang(i.toDouble())
            Path().also { p.getTextPath(Zmanim.HOUR_LETTERS[i], 0, Zmanim.HOUR_LETTERS[i].length, x(a, 74.5f), y(a, 74.5f) + 5.4f, it) }
        }
    }.also { letterPaths = it }

    /** The batons: two at the top, one at each other hour, on the chapter ring. */
    private fun batons(): List<Path> = (0 until 12).flatMap { i ->
        val a = ang(i.toDouble())
        (if (i == 0) listOf(-2.4f, 2.4f) else listOf(0f)).map { o ->
            val nx = -sin(a).toFloat(); val ny = cos(a).toFloat(); val w = 1.75f
            fun p(r: Float, s: Float) = floatArrayOf(x(a, r) + nx * (s + o), y(a, r) + ny * (s + o))
            val q = listOf(p(86.5f, -w), p(98.5f, -w), p(98.5f, w), p(86.5f, w))
            Path().apply { moveTo(q[0][0], q[0][1]); for (j in 1..3) lineTo(q[j][0], q[j][1]); close() }
        }
    }

    private fun applied(c: Context): List<Path> = appliedPaths ?: (letters(c) + batons()).also { appliedPaths = it }

    /** Where a counter's baton, its top a little above the cup's floor where it starts, runs into the rising wall. */
    private const val SUB_IN = 11.5f; private const val SUB_TALL = .95f
    fun buried(): Float = SUB_R * sqrt(1 - (-(cupH(SUB_IN) + SUB_TALL)) / CUP)

    private fun subBatons(sx: Float, sy: Float): List<Path> = (0 until 4).map { j ->
        val a = ang(j * 3.0); val nx = -sin(a).toFloat(); val ny = cos(a).toFloat(); val w = .75f
        fun p(r: Float, s: Float) = floatArrayOf(sx + x(a, r) + nx * s, sy + y(a, r) + ny * s)
        val q = listOf(p(SUB_IN, -w), p(19f, -w), p(19f, w), p(SUB_IN, w))
        Path().apply { moveTo(q[0][0], q[0][1]); for (i in 1..3) lineTo(q[i][0], q[i][1]); close() }
    }

    private val hp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * The applied pieces in the light: each flat, polished top reflecting the room (darker away
     * from the light), its bevelled edges bright on the side toward the light at [lx], [ly] and
     * dark on the other.
     */
    fun appliedPieces(cv: Canvas, c: Context, col: Colors, lx: Float, ly: Float, tint: Int, strength: Float) {
        val lit = Ui.blend(col.goldLit, tint, .25f * strength)
        fun piece(path: Path, bounds: RectF, edge: Float) {
            hp.style = Paint.Style.STROKE; hp.strokeJoin = Paint.Join.ROUND; hp.strokeWidth = edge
            cv.save(); cv.translate(-lx * .22f, -ly * .22f); hp.color = col.goldShade; cv.drawPath(path, hp); cv.restore()
            cv.save(); cv.translate(lx * .22f, ly * .22f); hp.color = lit; cv.drawPath(path, hp); cv.restore()
            hp.style = Paint.Style.FILL
            val cx = bounds.centerX(); val cy = bounds.centerY(); val half = max(bounds.width(), bounds.height()) / 2 + 1
            hp.shader = LinearGradient(cx + lx * half, cy + ly * half, cx - lx * half, cy - ly * half,
                intArrayOf(lit, col.goldMid, Ui.blend(col.goldMid, col.goldShade, .55f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            cv.drawPath(path, hp); hp.shader = null
        }
        val b = RectF()
        for (path in letters(c)) { path.computeBounds(b, true); piece(path, b, .55f) }
        for (path in batons()) { path.computeBounds(b, true); piece(path, b, .4f) }
        // The counters' batons: only as far as they stand out of the cup.
        for ((sx, sy) in SUBS) {
            cv.save(); cv.clipPath(Path().apply { addCircle(sx, sy, buried(), Path.Direction.CW) })
            for (path in subBatons(sx, sy)) { path.computeBounds(b, true); piece(path, b, .3f) }
            cv.restore()
            // Where each meets the wall, a dark line: the cup's surface closing over it.
            hp.style = Paint.Style.STROKE; hp.strokeWidth = .35f; hp.color = Ui.alpha(0xFF000000.toInt(), .45f)
            for (j in 0 until 4) {
                val a = ang(j * 3.0); val deg = Math.toDegrees(a).toFloat()
                cv.drawArc(RectF(sx - buried(), sy - buried(), sx + buried(), sy + buried()), deg - 4.5f, 9f, false, hp)
            }
            hp.style = Paint.Style.FILL
        }
    }

    /** The grooves' glints in the light of the hour, and the lacquer's gloss. */
    fun sheen(cv: Canvas, c: Context, size: Int, light: Sky.Light, col: Colors) {
        val bk = baked(c, size)
        val la = (-light.dirDeg).toFloat()
        val glint = Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .5f), (if (col.dark) .5f else .7f) * light.strength)
        fun lit(mask: Bitmap, turn: Float) {
            val m = BitmapShader(mask, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(220f / mask.width, 220f / mask.height); postTranslate(-110f, -110f) })
            }
            val sweep = SweepGradient(0f, 0f, intArrayOf(glint, 0, 0, glint, 0, 0, glint), floatArrayOf(0f, .1f, .4f, .5f, .6f, .9f, 1f))
                .apply { setLocalMatrix(Matrix().apply { setRotate(la + turn) }) }
            hp.shader = ComposeShader(m, sweep, PorterDuff.Mode.SRC_IN)
            cv.drawCircle(0f, 0f, R, hp)
            hp.shader = null
        }
        // Radial grooves catch the light where they run across it; concentric ones where they run along it.
        lit(bk.rays, 90f)
        lit(bk.rings, 0f)
        // The finish's broad reflection, toward the light.
        val la2 = Math.toRadians(light.dirDeg)
        val gx = (cos(la2) * 40).toFloat(); val gy = (-sin(la2) * 40).toFloat()
        hp.shader = RadialGradient(gx, gy, 95f, intArrayOf(Ui.alpha(0xFFFFFFFF.toInt(), if (col.dark) .07f else .05f), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        hp.shader = RadialGradient(0f, AP_CY, 150f, intArrayOf(Ui.alpha(light.color, .08f * light.strength), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        hp.shader = null
    }

    /**
     * The crystal over it all, a shallow sapphire dome: it darkens toward its edge, where it bends
     * the light; it reflects the room as a soft, broad window of light on the side toward the light
     * (an anti-reflective coating keeps it faint and a little blue); and the light that enters on
     * that side leaves bright at the edge across from it.
     */
    fun crystal(cv: Canvas, light: Sky.Light, col: Colors) {
        val clip = Path().apply { addCircle(0f, 0f, R, Path.Direction.CW) }
        cv.save(); cv.clipPath(clip)
        hp.style = Paint.Style.FILL
        hp.shader = RadialGradient(0f, 0f, R, intArrayOf(0, 0, Ui.alpha(0xFF000000.toInt(), if (col.dark) .28f else .14f)), floatArrayOf(0f, .82f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        // The room's window, reflected: an ellipse off toward the light, its edge soft.
        val wx = LX * 70; val wy = LY * 70
        cv.save(); cv.rotate(Math.toDegrees(atan2(LY.toDouble(), LX.toDouble())).toFloat() + 90f, wx, wy)
        hp.shader = RadialGradient(wx, wy + 30f, 95f, intArrayOf(Ui.alpha(0xFFEFF4FF.toInt(), if (col.dark) .09f else .13f), Ui.alpha(0xFFDCE6FF.toInt(), .05f), 0),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        cv.scale(1f, .42f, wx, wy); cv.drawCircle(wx, wy + 30f, 95f, hp)
        cv.restore()
        hp.shader = null
        // The edge: a dark line where the crystal meets the bezel, and the caustic across from the light.
        hp.style = Paint.Style.STROKE
        hp.strokeWidth = 1.2f; hp.color = Ui.alpha(0xFF000000.toInt(), if (col.dark) .5f else .25f); cv.drawCircle(0f, 0f, R - .5f, hp)
        val deg = Math.toDegrees(atan2(-LY.toDouble(), -LX.toDouble())).toFloat()
        hp.strokeWidth = 1.6f
        hp.shader = SweepGradient(0f, 0f, intArrayOf(0, Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .3f), .55f), 0), floatArrayOf(.0f, .06f, .12f))
            .apply { setLocalMatrix(Matrix().apply { setRotate(deg - 21.6f) }) }
        cv.drawCircle(0f, 0f, R - 2.2f, hp)
        hp.shader = null; hp.style = Paint.Style.FILL
        cv.restore()
    }

    // The wheels and drums under the windows.

    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A drum seen through a window [w]: its labels rolling past at [pos] (an index, fractional while it turns). */
    fun drum(cv: Canvas, c: Context, w: FloatArray, labels: List<String>, pos: Float, col: Colors, size: Float) {
        val r = RectF(w[0] - w[2] - 1, w[1] - w[3] - 1, w[0] + w[2] + 1, w[1] + w[3] + 1)
        cv.save(); cv.clipRect(r)
        tp.color = col.disc; cv.drawRect(r, tp)
        tp.typeface = Ui.frank(c); tp.textAlign = Paint.Align.CENTER; tp.textSize = size; tp.color = col.discPrint
        tp.isFakeBoldText = true
        val step = w[3] * 2.3f
        val base = kotlin.math.floor(pos).toInt()
        for (k in base - 1..base + 2) {
            val label = labels[Math.floorMod(k, labels.size)]
            val yy = w[1] + (k - pos) * step
            cv.drawText(label, w[0], yy + size * .36f, tp)
        }
        tp.isFakeBoldText = false
        // The drum's curve: darker as it turns away, top and bottom.
        tp.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Ui.alpha(0xFF000000.toInt(), .22f), 0, 0, Ui.alpha(0xFF000000.toInt(), .16f)),
            floatArrayOf(0f, .3f, .7f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(r, tp); tp.shader = null
        cv.restore()
    }

    /** The day wheel under its arc: the weekdays around a ring, [pos] the one at the window (fractional while it jumps). */
    fun dayWheel(cv: Canvas, c: Context, pos: Float, col: Colors) {
        cv.save()
        // Only what shows under its own window at the bottom: the rest of the wheel lies hidden under the plate.
        cv.clipRect(-DAY_R1 - 2, DAY_R0 * .6f, DAY_R1 + 2, DAY_R1 + 2)
        val mid = (DAY_R0 + DAY_R1) / 2
        cv.clipPath(Path().apply {
            addCircle(0f, 0f, DAY_R1 + 1, Path.Direction.CW); addCircle(0f, 0f, DAY_R0 - 1, Path.Direction.CCW)
            fillType = Path.FillType.WINDING
        })
        tp.style = Paint.Style.STROKE; tp.strokeWidth = DAY_R1 - DAY_R0 + 2; tp.color = col.disc
        cv.drawCircle(0f, 0f, mid, tp); tp.style = Paint.Style.FILL
        tp.typeface = Ui.frank(c); tp.textAlign = Paint.Align.CENTER; tp.textSize = 8f; tp.color = col.discPrint; tp.isFakeBoldText = true
        val each = 360f / 7
        for (k in 0 until 7) {
            val deg = (k - pos) * each
            val dd = ((deg % 360) + 360) % 360
            if (min(dd, 360 - dd) > 60) continue
            cv.save(); cv.rotate(-deg); cv.drawText(HebNum.WEEKDAYS[k], 0f, mid + 2.8f, tp); cv.restore()
        }
        tp.isFakeBoldText = false
        // The ring's curve across its width.
        tp.shader = RadialGradient(0f, 0f, DAY_R1 + 1, intArrayOf(0, 0, Ui.alpha(0xFF000000.toInt(), .16f)),
            floatArrayOf(0f, (DAY_R0 - 1) / (DAY_R1 + 1), 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, DAY_R1 + 1, tp); tp.shader = null
        cv.restore()
    }

    // The hands.

    /** The hour hand, pointing up from the centre: a dauphine, a ridge down its middle, a short counterweight. */
    private fun dauphine(half: Int): Path = Path().apply {
        val tip = -90f; val wide = -12f; val w = 3.1f; val tail = 16f; val tw = 2f
        when (half) {
            0 -> { moveTo(0f, tip); lineTo(w, wide); lineTo(tw, tail - 2); lineTo(0f, tail); lineTo(-tw, tail - 2); lineTo(-w, wide); close() }
            else -> { moveTo(0f, tip); lineTo(half * w, wide); lineTo(half * tw, tail - 2); lineTo(0f, tail); close() }
        }
    }

    private var handShadow: Bitmap? = null
    private const val HS = 4

    private fun handShadow(): Bitmap = handShadow ?: run {
        val w = 16 * HS; val h = 116 * HS
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(HS.toFloat(), HS.toFloat()); cv.translate(8f, 98f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
        cv.drawPath(dauphine(0), p); cv.drawCircle(0f, 0f, 4.6f, p)
        blur(b, 5)
        b
    }.also { handShadow = it }

    /**
     * The hand at [deg] (clockwise from up), a millimetre above the plate: its shadow falls away
     * from the light at [lx], [ly] and down from the room's; its two facets lit as they face it.
     */
    fun hand(cv: Canvas, deg: Float, lx: Float, ly: Float, col: Colors) {
        val ox = -lx * 1.2f - LX * 1.6f; val oy = -ly * 1.2f - LY * 1.6f
        cv.save(); cv.translate(ox, oy); cv.rotate(deg)
        hp.alpha = if (col.dark) 200 else 105
        cv.drawBitmap(handShadow(), null, RectF(-8f, -98f, 8f, 18f), hp)
        cv.restore()
        hp.alpha = 255
        cv.save(); cv.rotate(deg)
        val r = Math.toRadians(deg.toDouble())
        val rightX = cos(r).toFloat(); val rightY = sin(r).toFloat()
        val l = (rightX * (lx + LX) + rightY * (ly + LY)) * .35f + .5f
        hp.style = Paint.Style.FILL
        // Each facet a little brighter toward the tip, where it rises to meet the light.
        for ((side, f) in listOf(1 to l, -1 to 1 - l)) {
            val c0 = Ui.blend(col.handShade, col.handLit, f.coerceIn(0f, 1f))
            hp.shader = LinearGradient(0f, 16f, 0f, -90f, intArrayOf(Ui.blend(c0, 0xFF000000.toInt(), .15f), c0, Ui.blend(c0, 0xFFFFFFFF.toInt(), .12f)),
                null, Shader.TileMode.CLAMP)
            cv.drawPath(dauphine(side), hp)
        }
        hp.shader = null
        hp.style = Paint.Style.STROKE; hp.strokeWidth = .25f; hp.color = Ui.alpha(0xFFFFFFFF.toInt(), .5f)
        cv.drawLine(0f, -89f, 0f, 14f, hp); hp.style = Paint.Style.FILL
        cv.restore()
        // The cap: domed and polished, a highlight toward the light.
        hp.shader = RadialGradient((lx + LX) * 1.3f, (ly + LY) * 1.3f, 5f, intArrayOf(col.handLit, col.handShade), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 4.6f, hp); hp.shader = null
        hp.color = Ui.blend(col.handShade, 0xFF000000.toInt(), .3f); cv.drawCircle(0f, 0f, 1.3f, hp)
    }

    /** A counter's hand: a fine baton over the cup's floor, its shadow falling further the deeper the floor is. */
    fun subHand(cv: Canvas, cx: Float, cy: Float, a: Double, len: Float, w: Float, col: Colors) {
        hp.style = Paint.Style.STROKE; hp.strokeCap = Paint.Cap.ROUND; hp.strokeWidth = w * 1.4f
        hp.color = Ui.alpha(0xFF000000.toInt(), if (col.dark) .45f else .22f)
        val ox = -LX * 1.6f; val oy = -LY * 1.6f
        cv.drawLine(cx + ox, cy + oy, cx + ox + x(a, len), cy + oy + y(a, len), hp)
        hp.strokeWidth = w; hp.color = col.handShade
        cv.drawLine(cx, cy, cx + x(a, len), cy + y(a, len), hp)
        hp.style = Paint.Style.FILL
        hp.shader = RadialGradient(cx + LX * .6f, cy + LY * .6f, w * 2f, intArrayOf(col.handLit, col.handShade), null, Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, w * 1.5f, hp); hp.shader = null
    }

    @Suppress("unused") private val keep = sqrt(exp(0f))
}
