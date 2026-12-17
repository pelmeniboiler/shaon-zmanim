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
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The modern look's dial, made as a dial is made, and rendered as a model, not drawn.
 *
 * First the model: a height at every point, in units of about 0.18 mm. The plate is flat; its
 * numerals stand on a raised ring (a step dial), chamfered at both edges; the rehaut falls away
 * at the rim. The counters are pressed into it as cups with a polished step at the rim; their
 * little batons stand in them, their flat tops level, so that where the cup's floor rises past
 * them they run into it. The openings are milled through: the lunisolar slot in an arc about
 * the centre, round at its ends; the date and month side by side; the year; the day wheel's arc;
 * each with a polished chamfer down into it and the plate's thickness over what turns beneath.
 * The Hebrew numerals and the batons are applied: cut from white gold, their bevels rounded. The
 * zmanim are gems in polished bezels. Over the plate, its cuts, finer than a pixel: the rose
 * sunburst in the centre, snailing on the chapter ring, azurage in the cups.
 *
 * Then the light, as a renderer does it: a studio of a grey room, a large softbox up and to the
 * left, a fill opposite, the camera's dark straight back. Each point's normal (the model's slope
 * and the cut's) gives what it reflects, through how rough it is (Fresnel's polish on the gold;
 * a soft silver for the opaline; through the lacquer for flinqué, the colour pooling deeper in
 * the grooves); its shadow is traced over the heights toward the softbox; its occlusion is how
 * far it lies under what is around it. By day the plate is silvered opaline; at night flinqué,
 * in the phone's colour (Material You).
 *
 * Baked once for the dial's size and colours, with maps of the grooves' crests and of the
 * polished slopes by the way they face. A frame adds only what moves with the light of the hour:
 * glints in the grooves, the bevels lit toward it, the gems' sparkle, the hands, the crystal.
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

    // The geometry, in the dial's units (220 across, the centre at 0, 0, y down): a unit is 0.18 mm, the case 40 mm
    // across and the dial 37.8 mm. Every part is sized to be made: see docs/DIAL.md, "Scale".
    const val R = 104f
    /**
     * The rehaut: a ring standing on the dial's edge, its face a cone rising at about 47° from where it meets the
     * dial ([REHAUT], clear of the batons' ends) to the crystal's edge under the bezel, [REHAUT_H] over the plate
     * (0.84 mm wide seen from above, 0.9 mm tall). Lacquered in the dial's colour, the minute track printed on it.
     */
    private const val REHAUT = 99.6f; private const val REHAUT_H = 5f
    private const val GUILLOCHE = 66.5f; private const val RING = 83f
    val SUBS = listOf(-35f to 30f, 35f to 30f); const val SUB_R = 20f
    /**
     * A counter's recess: coined into a dial half a millimetre thick, so no deeper than a third of one: a step of
     * 0.15 mm at its rim, its floor dished a further 0.18 mm to the middle. (The discs turn close under the dial.)
     */
    private const val CUP = 1f; private const val CUP_STEP = .8f
    /**
     * The lunisolar window: a wedge, an annular sector about the dial's centre over the top, its sides running
     * straight toward the centre, [SLOT_W] radians either side of straight up; its corners rounded only as far as
     * the cutter that mills it (a 0.3 mm end mill leaves 0.16 mm). The enamel sky disc turns under it.
     */
    const val SLOT_R0 = 44f; const val SLOT_R1 = 62f; const val SLOT_MID = 53f; const val SLOT_HALF = 9f
    const val SLOT_W = 1.05f; private const val SLOT_CORNER = .9f
    /**
     * The windows (centre, half-width, half-height). Over the centre the date, read as a Hebrew date is, the date then
     * the month, so from the right: the date's tens and units in a pair (a big date, two discs where one would have
     * to be 21 mm across), in an applied frame, and the month to their left. The year is under the centre.
     */
    val TENS = floatArrayOf(20.7f, -23f, 5.5f, 6.5f); val UNITS = floatArrayOf(7.3f, -23f, 5.5f, 6.5f)
    val MONTH = floatArrayOf(-15.5f, -23f, 12.5f, 5.2f)
    /** The big date's frame: its outside (a box round both windows, centre, half-width, half-height), its corners, its width. */
    private val FRAME = floatArrayOf(14f, -23f, 13.9f, 8.2f); private const val FRAME_R = 2.4f; private const val FRAME_W = 1.7f
    /**
     * The big date's discs share one arbor, [DATE_ARBOR] units to the right of the tens window: the units on a ring
     * ten letters round, the tens on a star of six arms inside the ring's hole, in the same plane, so the two letters
     * stand at one depth (as Lange's outsize date has them).
     */
    const val DATE_ARBOR = 15f
    val YEAR = floatArrayOf(0f, 50.3f, 11.5f, 4.75f)
    /**
     * The weekday ring's arc window under the centre: radii and half its span. The ring turns about the dial's
     * centre inside the sky ring's hole (7.6 mm round), as two rings about one centre can't share radii: whichever
     * lay on top would show through the other's window. The year is under it, where it was.
     */
    const val DAY_R0 = 33.5f; const val DAY_R1 = 40.5f; const val DAY_SPAN = .35f
    /** The room's light: from above, a little to the left (toward the light, y down). */
    const val LX = -.38f; const val LY = -.925f
    /** The gems: set on the chapter ring at the day's zmanim (in sha'ot zmaniyot, so always at the same places). */
    private const val GEM_R = 86.2f
    private val GEMS: List<Triple<Float, Float, Float>> by lazy {
        Zmanim.Zman.entries.filter { it.hours > 0 && it.hours < 12 }.map {
            val a = ang(it.hours); Triple(x(a, GEM_R), y(a, GEM_R), if (it == Zmanim.Zman.CHATZOT) 2f else 1.75f)
        }
    }

    /** The gems for [Plate]'s shader: eight of (x, y, radius, 0), unused ones of radius 0. */
    internal fun gemUniform(): FloatArray = FloatArray(32).also { a ->
        for ((i, g) in GEMS.take(8).withIndex()) { a[i * 4] = g.first; a[i * 4 + 1] = g.second; a[i * 4 + 2] = g.third }
    }

    private class Baked(val key: String, val plate: Bitmap, val rays: Bitmap, val rings: Bitmap, val bevels: List<Bitmap>, val holes: Bitmap,
                        /** What is printed on the plate, and its shadow on the page: over the shaded plate. */
                        val over: Bitmap,
                        /** The plate's G-buffer for [Plate]'s shader (Android 13 on): what each place is, not how it looks. */
                        val gbuf: List<Bitmap>?)
    private var cache: Baked? = null

    private fun baked(c: Context, size: Int): Baked {
        val col = colors(c)
        val px = min(size, 800).coerceAtLeast(64)
        val key = "$px ${col.base} ${col.print}"
        cache?.let { if (it.key == key) return it }
        return bake(c, px, col, key).also { cache = it }
    }

    fun texture(c: Context, size: Int) = baked(c, size).plate

    /** Whether this frame's plate was lit by [Plate]'s shader: then the hands are lit by its light too. */
    private var gpu = false

    /** The room's and the hour's light for this frame, for the shaders drawn before the plate (the sky disc). */
    fun lights(light: Sky.Light, col: Colors, tilt: FloatArray) {
        if (android.os.Build.VERSION.SDK_INT >= 33) Plate.setLights(L, F, light, lin(col.base), col.dark, tilt)
    }

    /**
     * The plate, lit: by [Plate]'s shader where the canvas runs one (Android 13 on, drawn by the GPU), the studio
     * and the hour's [light] worked out at each pixel every frame; else the studio's light as baked. True if shaded.
     */
    fun plate(cv: Canvas, c: Context, size: Int, light: Sky.Light, col: Colors, paint: Paint, tilt: FloatArray = floatArrayOf(0f, 0f)): Boolean {
        val bk = baked(c, size)
        val g = bk.gbuf
        gpu = g != null && android.os.Build.VERSION.SDK_INT >= 33 && cv.isHardwareAccelerated
        if (gpu && g != null) {
            // The numerals' lacquer: a deep cobalt, darker than the theme's accent, as a pigment under a gloss reads.
            Plate.draw(cv, g, L, F, light, lin(col.base), lin(col.metal), lin(col.accent).map { it * .55f }.toFloatArray(), col.dark, tilt)
            cv.drawBitmap(bk.over, null, RectF(-110f, -110f, 110f, 110f), paint)
            printing(cv, col)
            return true
        }
        cv.drawBitmap(bk.plate, null, RectF(-110f, -110f, 110f, 110f), paint)
        return false
    }

    private fun smooth(a: Float, b: Float, x: Float) = Sky.smooth(a, b, x)

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT }
    /**
     * What is pad-printed on the plate: the minutes' track at the edge; the counters' scales on their cups. Drawn as
     * lines, at whatever resolution the canvas has (baked with the plate, a hairline of 0.06 mm went soft). Pad-printed
     * ink stands a few microns proud and its ends are not quite square: a hair of round cap.
     */
    private fun printing(cv: Canvas, col: Colors) {
        ink.color = col.print; ink.strokeCap = Paint.Cap.ROUND
        // On the rehaut's slope (printed there flat, before it is set in: seen from above its lines still run
        // straight to the centre): the sixths of each hour, and the hours themselves bolder and longer.
        for (j in 0 until 72) {
            val a = ang(j / 6.0); val hour = j % 6 == 0
            ink.strokeWidth = if (hour) .85f else .45f; ink.alpha = if (hour) 230 else 190
            val r0 = if (hour) 100.5f else 101.2f; val r1 = 103.1f
            if (j == 0) {
                // At the top, a pair, as the batons there are.
                for (o in listOf(-1.2f, 1.2f)) cv.drawLine(x(a, r0) + o, y(a, r0), x(a, r1) + o, y(a, r1), ink)
                continue
            }
            cv.drawLine(x(a, r0), y(a, r0), x(a, r1), y(a, r1), ink)
        }
        ink.alpha = 230
        for ((sx, sy) in SUBS) for (j in 0 until 36) {
            if (j % 9 == 0) continue
            val a = ang(j / 3.0); val major = j % 3 == 0
            ink.strokeWidth = if (major) .7f else .35f
            val r0 = (if (major) 15.2f else 16.6f) + ink.strokeWidth / 2; val r1 = 18.3f - ink.strokeWidth / 2
            cv.drawLine(sx + x(a, r0), sy + y(a, r0), sx + x(a, r1), sy + y(a, r1), ink)
        }
        ink.strokeCap = Paint.Cap.BUTT
    }

    // The openings, as signed distances (negative inside).
    private fun sdBox(x: Float, y: Float, b: FloatArray, r: Float = .9f): Float {
        val qx = abs(x - b[0]) - b[2] + r; val qy = abs(y - b[1]) - b[3] + r
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }
    /** The wedge: inside its two arcs and its two straight sides, the corners rounded by the cutter. */
    private fun sdSlot(x: Float, y: Float): Float {
        val rho = hypot(x, y)
        val a = abs(atan2(x, -y))
        val dr = abs(rho - SLOT_MID) - SLOT_HALF
        val ds = rho * sin((a - SLOT_W).coerceIn((-PI / 2).toFloat(), (PI / 2).toFloat()))
        val qx = dr + SLOT_CORNER; val qy = ds + SLOT_CORNER
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - SLOT_CORNER
    }
    private fun sdDay(x: Float, y: Float): Float {
        val rho = hypot(x, y); val a = abs(atan2(y, x) - (PI / 2).toFloat())
        return max(abs(rho - (DAY_R0 + DAY_R1) / 2) - (DAY_R1 - DAY_R0) / 2, (a - DAY_SPAN) * rho)
    }
    private fun sdDate(x: Float, y: Float) = min(sdBox(x, y, UNITS), sdBox(x, y, TENS))
    private fun sdOthers(x: Float, y: Float) = min(min(sdSlot(x, y), sdDay(x, y)), min(sdBox(x, y, MONTH), sdBox(x, y, YEAR)))
    fun sdHoles(x: Float, y: Float) = min(sdDate(x, y), sdOthers(x, y))

    /**
     * How far a thing [depth] units under the dial's face seems to slide against it with the phone tipped by [tilt]
     * (as Plate tips the room): along the line of sight, so what lies deeper under a window moves against its edges.
     */
    fun parallax(depth: Float, tilt: FloatArray): FloatArray {
        val x1 = -sin(tilt[1]); val z1 = cos(tilt[1])
        val y2 = -z1 * sin(tilt[0]); val z2 = z1 * cos(tilt[0])
        return floatArrayOf(depth * x1 / z2, depth * y2 / z2)
    }
    /**
     * How deep under the dial's face each layer lies, set by what passes under what (docs/DIAL.md): the year's little
     * discs just under the dial (0.5 mm); the sky ring under them (0.65 mm); the month's and the big date's discs,
     * which pass under the wedge, under the sky (1.2 mm); the weekday ring, which passes under their windows, lowest
     * (1.4 mm).
     */
    const val YEAR_DEPTH = 2.75f; const val SKY_DEPTH = 3.6f; const val DISC_DEPTH = 6.6f; const val DAY_DEPTH = 7.7f

    /** The window as a path, to clip the sky disc to, [grow] wider all round (so that the clip's hard edge lies under the plate's smooth one). */
    fun slotPath(grow: Float = 0f) = Path().apply {
        val o = SLOT_R1 + grow; val i = SLOT_R0 - grow
        val w = Math.toDegrees((SLOT_W + grow / SLOT_R0).toDouble()).toFloat()
        arcTo(RectF(-o, -o, o, o), -90f - w, 2 * w, true)
        arcTo(RectF(-i, -i, i, i), -90f + w, -2 * w)
        close()
    }

    /** The cup's floor height at [d] from a subdial's centre: [CUP_STEP] down at the rim (a polished step), [CUP] more in the middle: a shallow dish, as the Speedmaster's counters are sunk. */
    fun cupH(d: Float) = -CUP * (1 - (d / SUB_R) * (d / SUB_R)) - CUP_STEP

    // The materials.
    private const val M_CENTER = 1; private const val M_RESERVE = 2; private const val M_RING = 3; private const val M_CHAPTER = 4
    private const val M_REHAUT = 5; private const val M_POLISH = 6; private const val M_CUP = 7; private const val M_PIECE = 8
    private const val M_HOLE = 9; private const val M_SEAT = 10

    /** The light: the softbox's direction (40° up), the fill's opposite and higher. */
    private val L = norm(LX * .77f, LY * .77f, .64f)
    /** The strip light, low across from the key (20° up), long and narrow: the line a polished edge picks up on its shadow side. */
    private val F = norm(-LX * .94f, -LY * .94f, .34f)
    private fun norm(x: Float, y: Float, z: Float): FloatArray { val l = sqrt(x * x + y * y + z * z); return floatArrayOf(x / l, y / l, z / l) }

    /**
     * What a surface reflects in direction (rx, ry, rz) (z toward the viewer): the studio. A grey
     * room, a little brighter overhead; the softbox, large and bright, toward the light; a fill
     * opposite; and straight back, the dark of the camera and whoever holds it. [rough] widens
     * and dims the reflections as a rougher finish does; [sh] is how much of the softbox reaches.
     */
    private fun env(rx: Float, ry: Float, rz: Float, rough: Float, sh: Float, dark: Float = .6f): Float {
        val room = .2f + .22f * rz.coerceIn(-1f, 1f)
        val sb = rx * L[0] + ry * L[1] + rz * L[2]
        val soft = 3.2f * smooth(cos(.36f + rough * 1.1f), cos(.24f), sb) / (1 + rough * 3)
        val fl = rx * F[0] + ry * F[1] + rz * F[2]
        val fill = .9f * smooth(cos(.5f + rough), cos(.3f), fl) / (1 + rough * 2)
        val cam = smooth(.9f - rough * .25f, .997f, rz)
        return (room + soft * sh + fill) * (1 - dark * cam)
    }

    private fun bake(c: Context, px: Int, col: Colors, key: String): Baked {
        // The model is built and lit at twice the output's resolution, each output pixel the mean of four: no stair-steps.
        val q = px * 2
        val k = q / 220f
        val n = q * q
        fun ux(xx: Int) = (xx + .5f) / k - 110
        // 1. The applied pieces, drawn into a mask and softened a little: their bevels.
        val pieces = Bitmap.createBitmap(q, q, Bitmap.Config.ARGB_8888)
        Canvas(pieces).apply {
            scale(k, k); translate(110f, 110f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
            for (path in letters(c) + batons()) drawPath(path, p)
        }
        val br = max(1, (.22f * k).toInt())
        blur(pieces, br)
        // Three box blurs of radius br spread an edge as a Gaussian of deviation sqrt(br (br + 1)) pixels: so the
        // mask's value says how far a place lies from the piece's edge (pieceD), and the profile is cut to that.
        pieceSigma = sqrt(br * (br + 1f)) / k; lacquered = !col.dark
        var pm: FloatArray? = FloatArray(n).also { arr -> val t = IntArray(n); pieces.getPixels(t, 0, q, 0, 0, q, q); for (i in 0 until n) arr[i] = (t[i] ushr 24) / 255f }
        pieces.recycle()

        // 2. The heights, and what each place is made of.
        val h = FloatArray(n); val hn = FloatArray(n); val mat = ByteArray(n)
        // Where a numeral's face is filled with lacquer: inside a rim of its gold some 0.08 mm wide, as thin as a wall
        // that holds lacquer is cut (Rolex's lume-filled numerals have about that).
        val fill = ByteArray(n)
        val g = FloatArray(2)
        for (yy in 0 until q) for (xx in 0 until q) {
            val i = yy * q + xx
            fill[i] = (if (lacquered) smooth(RIM - .04f, RIM + .06f, pieceD(pm!![i])) * 127 else 0f).toInt().toByte()
            geo(ux(xx), ux(yy), pm!![i], g)
            h[i] = g[0]; mat[i] = g[1].toInt().toByte()
            // For the slopes, the openings' walls left out: their floors are not part of the plate.
            hn[i] = if (g[1].toInt() == M_HOLE) -.9f else g[0]
        }
        pm = null
        // The lacquer's meniscus: it climbs its cell's walls as it dries, so it lies a little lower in the middle, and
        // its gloss catches the softbox along one side of each stroke.
        if (lacquered) {
            val fb = FloatArray(n) { fill[it] / 127f }
            blurF(fb, q, max(1, (.3f * k).toInt()))
            for (i in 0 until n) if (fill[i] > 0 && mat[i].toInt() == M_PIECE) {
                val dip = .12f * smooth(.5f, 1f, fb[i]) * (fill[i] / 127f)
                h[i] -= dip; hn[i] -= dip
            }
        }
        // 3. Ambient occlusion: how far each place lies under what is around it.
        // Tight: the dark where a piece meets the plate is a line hugging its foot, not a halo about it.
        val around = hn.copyOf(); blurF(around, q, max(2, (1.1f * k).toInt()))
        val tanEl = L[2] / hypot(L[0], L[1])
        val dx = L[0] / hypot(L[0], L[1]); val dy = L[1] / hypot(L[0], L[1])
        /** 4. The shadow at a place: from it toward the softbox, over the heights, softly. */
        fun shadow(xx: Int, yy: Int, h0: Float): Float {
            var vis = 1f
            val maxT = (1.3f - h0) / tanEl
            var t = .4f / k
            while (t < maxT) {
                val sx = (xx + dx * t * k).toInt(); val sy = (yy + dy * t * k).toInt()
                if (sx !in 0 until q || sy !in 0 until q) break
                val j = sy * q + sx
                val over = h0 + t * tanEl - (if (mat[j].toInt() == M_HOLE) -2.4f else hn[j])
                vis = min(vis, (over / (.3f * t + .03f)).coerceIn(0f, 1f))
                if (vis <= 0f) break
                t += max(.5f / k, t * .1f)
            }
            return vis
        }

        // 5. The light at each place, gathered four to an output pixel.
        val acc = FloatArray(px * px * 4)
        val shade = FloatArray(px * px)
        val rays = IntArray(px * px); val rings = IntArray(px * px)
        val bev = Array(4) { IntArray(px * px) }
        val ra = FloatArray(px * px); val ri = FloatArray(px * px); val bv = Array(4) { FloatArray(px * px) }
        val tau = (2 * PI).toFloat()
        val base = lin(col.base); val metal = lin(col.metal)
        val sm = FloatArray(4); val o = FloatArray(3)
        // The G-buffer, summed four to a pixel as the light is: the cut's normal (its mean's length tells how much the
        // grooves within a pixel scatter), the plate's own normal under the cut, the occlusion and the key's shadow, and the finish.
        val G = 15
        val gb = if (android.os.Build.VERSION.SDK_INT >= 33) FloatArray(px * px * G) else null
        for (yy in 1 until q - 1) for (xx in 1 until q - 1) {
            val i = yy * q + xx
            val m = mat[i].toInt()
            if (m == 0) continue
            val oi = (yy / 2) * px + xx / 2
            val vis = shadow(xx, yy, h[i])
            val ao = (1 - max(0f, around[i] - hn[i]) * .75f).coerceIn(.3f, 1f)
            if (m == M_HOLE) {
                // Under an opening: the plate's shadow and its edge's darkness on what turns beneath, kept apart (by day the wheel is lit from within).
                shade[oi] += (.55f * (1 - vis) + .45f * (1 - ao)).coerceIn(0f, .85f) / 4
                continue
            }
            val x = ux(xx); val y = ux(yy)
            val rho = sqrt(x * x + y * y)
            // The macro slope, from the heights around.
            val hx = (hn[i + 1] - hn[i - 1]) * k / 2; val hy = (hn[i + q] - hn[i - q]) * k / 2
            micro(m, x, y, rho, tau, sm)
            val nx0 = -(hx + sm[0]); val ny0 = -(hy + sm[1]); val nl = sqrt(nx0 * nx0 + ny0 * ny0 + 1)
            val nx = nx0 / nl; val ny = ny0 / nl; val nz = 1 / nl
            // The reflection of the view (straight down the z axis) in the surface.
            val rx = 2 * nz * nx; val ry = 2 * nz * ny; val rz = 2 * nz * nz - 1
            val ndl = max(0f, nx * L[0] + ny * L[1] + nz * L[2]); val ndf = max(0f, nx * F[0] + ny * F[1] + nz * F[2])
            val grain = (Sky.hash(xx, yy, 77) - .5f) * .05f
            val crest = sm[2]
            when (m) {
                M_POLISH, M_PIECE -> {
                    // Polished white gold: a mirror of the studio. On the silver the pieces' tops mirror the camera's dark,
                    // which is what makes them read; on the lacquer they stay bright.
                    val e = env(rx, ry, rz, if (m == M_PIECE) .1f else .04f, vis, if (m == M_PIECE) (if (col.dark) .3f else .92f) else .75f) * ao
                    val f0 = if (m == M_PIECE) .82f else .86f
                    o[0] = f0 * e * .98f; o[1] = f0 * e; o[2] = f0 * e * 1.03f
                }
                M_SEAT -> { o[0] = .01f; o[1] = .01f; o[2] = .012f }
                else -> {
                    val diff = (.5f * ao + 1.05f * ndl * vis + .3f * ndf) * (1 + grain)
                    if (!col.dark) {
                        // Silvered opaline: a fine-grained silver under a thin clear lacquer.
                        val rough = if (m == M_CUP) .2f else .5f
                        val spec = env(rx, ry, rz, rough, vis) * ao
                        val d2 = 1 + hx * hx + hy * hy
                        val coat = .045f * env(-2 * hx / d2, -2 * hy / d2, 1f, .02f, vis)
                        // The counters' floors a shade greyer than the plate, as their azurage holds less light.
                        val tone = (.94f + .08f * crest) * (if (m == M_CUP) .88f else 1f)
                        // A counter's floor is burnished smoother than the plate: the softbox lies in it as a crescent on the side away
                        // from the light, the near side falls dark, and the bowl reads as a bowl.
                        val cup = m == M_CUP; val wd = if (cup) .42f else .62f; val ws = if (cup) .6f else .34f
                        for (ch in 0..2) o[ch] = base[ch] * tone * (diff * wd + spec * ws) + coat
                    } else {
                        // Flinqué: the cut metal shining up through translucent lacquer, the colour deeper where it lies thicker, in the grooves.
                        val shine = env(rx, ry, rz, if (m == M_CUP) .16f else .28f, vis) * ao
                        val depth = 1.6f + 1.8f * (1 - crest)
                        val coat = .05f * env(-hx, -hy, 1f, .02f, vis) + .02f
                        for (ch in 0..2) {
                            val tint = Math.pow(base[ch].toDouble().coerceIn(.002, 1.0), depth.toDouble() * .5).toFloat()
                            o[ch] = (metal[ch] * shine * tint * .85f + base[ch] * diff * .25f) * (if (m == M_CUP) .8f else 1f) + coat
                        }
                    }
                }
            }
            if (gb != null) {
                val g0 = oi * G
                val mirror = m == M_POLISH || m == M_PIECE || m == M_SEAT
                val ml = sqrt(hx * hx + hy * hy + 1)
                gb[g0] += nx; gb[g0 + 1] += ny; gb[g0 + 2] += nz
                gb[g0 + 3] += -hx / ml; gb[g0 + 4] += -hy / ml
                gb[g0 + 5] += ao; gb[g0 + 6] += vis
                gb[g0 + 7] += when {
                    m == M_PIECE -> .1f; mirror -> .04f
                    col.dark -> if (m == M_CUP) .14f else .22f
                    else -> if (m == M_CUP) .16f else .3f
                }
                gb[g0 + 8] += if (mirror) 1f else 0f
                gb[g0 + 9] += when (m) { M_CENTER -> 1f; M_CHAPTER -> .8f; M_CUP -> .6f; else -> 0f }
                gb[g0 + 10] += crest
                gb[g0 + 11] += if (m == M_PIECE) 1f else 0f
                gb[g0 + 12] += 1f
                gb[g0 + 13] += if (m == M_PIECE) fill[i] / 127f else 0f
                gb[g0 + 14] += if (m == M_REHAUT) 1f else 0f
            }
            val a4 = oi * 4
            acc[a4] += .25f; acc[a4 + 1] += o[0] * .25f; acc[a4 + 2] += o[1] * .25f; acc[a4 + 3] += o[2] * .25f
            ra[oi] += sm[3] / 4; ri[oi] += (if (m == M_CHAPTER || m == M_CUP) crest else 0f) / 4
            // The polished slopes, by the way they face: lit in a frame by the light of the hour.
            if (m == M_PIECE || m == M_POLISH) {
                val slope = (hypot(hx, hy) * .8f).coerceAtMost(1f)
                val phi = atan2(-hy, -hx)
                for (qq in 0..3) { val cq = max(0f, cos(phi - qq * PI.toFloat() / 2)); bv[qq][oi] += slope * cq * cq / 4 }
            }
        }
        val pix = IntArray(px * px); val holes = IntArray(px * px)
        for (oi in 0 until px * px) {
            val a = acc[oi * 4]
            if (a > 0f) pix[oi] = ((a.coerceAtMost(1f) * 255).toInt() shl 24) or (srgb(acc[oi * 4 + 1] / a) shl 16) or (srgb(acc[oi * 4 + 2] / a) shl 8) or srgb(acc[oi * 4 + 3] / a)
            holes[oi] = ((shade[oi] * 255).toInt().coerceIn(0, 255) shl 24)
            rays[oi] = ((ra[oi] * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            val rc = ri[oi]; rings[oi] = ((rc * rc * rc * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            for (qq in 0..3) bev[qq][oi] = ((bv[qq][oi] * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
        }

        val gbuf = gb?.let { gb ->
            // Four pictures, each channel 0..1 and its alpha the plate's coverage (premultiplied by Android, undone in the shader).
            val maps = Array(4) { IntArray(px * px) }
            fun b(v: Float) = (v.coerceIn(0f, 1f) * 255 + .5f).toInt()
            for (oi in 0 until px * px) {
                val g0 = oi * G; val cnt = gb[g0 + 12]
                if (cnt <= 0f) continue
                val a = b(cnt / 4) shl 24
                val nx = gb[g0] / cnt; val ny = gb[g0 + 1] / cnt; val nz = gb[g0 + 2] / cnt
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                fun px3(r: Float, g: Float, bb: Float) = a or (b(r) shl 16) or (b(g) shl 8) or b(bb)
                maps[0][oi] = px3(nx * .5f + .5f, ny * .5f + .5f, len)
                maps[1][oi] = px3(gb[g0 + 3] / cnt * .5f + .5f, gb[g0 + 4] / cnt * .5f + .5f, gb[g0 + 5] / cnt)
                maps[2][oi] = px3(gb[g0 + 6] / cnt, gb[g0 + 7] / cnt / .6f, gb[g0 + 8] / cnt)
                maps[3][oi] = px3(gb[g0 + 9] / cnt, gb[g0 + 10] / cnt, gb[g0 + 11] / cnt)
            }
            // And the heights (-8 to 8), opaque everywhere (the openings at their walls' foot), for the hour's shadows;
            // in green, how much of what is covered is a numeral's lacquered face; in blue, how much is the rehaut.
            val hm = IntArray(px * px)
            for (oy in 0 until px) for (ox in 0 until px) {
                var sum = 0f
                for (sy in 0..1) for (sx in 0..1) sum += hn[(oy * 2 + sy) * q + ox * 2 + sx]
                val oi = oy * px + ox; val cnt = gb[oi * G + 12]
                hm[oi] = (0xFF shl 24) or (b((sum / 4 + 8f) / 16f) shl 16) or ((if (cnt > 0f) b(gb[oi * G + 13] / cnt) else 0) shl 8) or
                    (if (cnt > 0f) b(gb[oi * G + 14] / cnt) else 0)
            }
            maps.map { Bitmap.createBitmap(it, px, px, Bitmap.Config.ARGB_8888) } + Bitmap.createBitmap(hm, px, px, Bitmap.Config.ARGB_8888)
        }

        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val over = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); val co = Canvas(over)
        val ks = px / 220f
        cv.scale(ks, ks); cv.translate(110f, 110f)
        co.scale(ks, ks); co.translate(110f, 110f)
        // The dial's shadow on the page.
        val shd = silhouette(px / 4, 5) { p, cvs, s -> cvs.drawCircle(s / 2f, s / 2f, s / 2f * R / 110f, p) }
        // (Only outside the dial: through its openings one sees the wheels, not the page.)
        for (cc in listOf(cv, co)) {
            cc.save(); cc.clipOutPath(Path().apply { addCircle(0f, 0f, R - .3f, Path.Direction.CW) })
            cc.drawBitmap(shd, null, RectF(-110f, -107f, 110f, 113f), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = if (col.dark) 160 else 70 })
            cc.restore()
        }
        cv.drawBitmap(Bitmap.createBitmap(pix, px, px, Bitmap.Config.ARGB_8888), null, RectF(-110f, -110f, 110f, 110f), Paint(Paint.FILTER_BITMAP_FLAG))

        // Printed (on the baked plate; over the shaded one it is drawn at the screen's own resolution, by printing).
        printing(cv, col)
        fun mask(a: IntArray) = Bitmap.createBitmap(a, px, px, Bitmap.Config.ARGB_8888).extractAlpha()
        return Baked(key, out, mask(rays), mask(rings), bev.map { mask(it) }, mask(holes), over, gbuf)
    }

    private fun lin(c: Int) = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f).also { for (i in 0..2) it[i] = it[i] * it[i] }
    private fun srgb(v: Float) = (sqrt(v.coerceIn(0f, 1f)) * 255).toInt()

    /** The plate at (x, y): its height into [g][0], its material into [g][1]; [pm] the applied pieces' mask there. */
    private fun geo(x: Float, y: Float, pm: Float, g: FloatArray) {
        val rho = sqrt(x * x + y * y)
        if (rho > R) { g[0] = 0f; g[1] = 0f; return }
        // The counters, pressed in as cups, a polished step at the rim, their batons standing in them.
        for ((sx, sy) in SUBS) {
            val ddx = x - sx; val ddy = y - sy; val d = sqrt(ddx * ddx + ddy * ddy)
            if (d >= SUB_R) continue
            val floor = cupH(d)
            val rim = -(SUB_R - d) * 1.4f
            var hh = max(floor, rim); var m = if (rim > floor) M_POLISH else M_CUP
            val top = cupH(SUB_IN) + SUB_TALL
            val bt = subBaton(ddx, ddy)
            if (bt > -1f) { val ph = top - bt; if (ph > hh) { hh = ph; m = M_PIECE } }
            g[0] = hh; g[1] = m.toFloat(); return
        }
        // The gems' settings: a polished bezel, the stone's seat inside.
        for ((gx, gy, gr) in GEMS) {
            val d = hypot(x - gx, y - gy)
            if (d < gr) { g[0] = .9f; g[1] = M_SEAT.toFloat(); return }
            if (d < gr + .45f) { val u = (d - gr) / .45f; g[0] = .9f * sqrt(1 - u * u) + .35f; g[1] = M_POLISH.toFloat(); return }
        }
        val sd = sdDate(x, y); val so = sdOthers(x, y)
        val s = min(sd, so)
        if (s < 0) { g[0] = -2.4f; g[1] = M_HOLE.toFloat(); return }
        // The big date's frame, applied like the numerals (white gold, 0.17 mm proud), one piece round both windows
        // with a bar between them; its edges polished, inside and out.
        val fo = sdBox(x, y, FRAME, FRAME_R)
        if (fo < 0f) {
            // As the pieces are cut: a wall, then a diamond-cut chamfer at 27° on each edge, a flat polished top
            // between (a rounded profile mirrored everything at once and looked puffy, like chrome on a button).
            val dd = min(sd, -fo)
            g[0] = .72f * smooth(0f, .22f, dd) + .23f * ((dd - .22f) / .45f).coerceIn(0f, 1f); g[1] = M_PIECE.toFloat(); return
        }
        // The openings' chamfer, polished, at 30°: steep enough to read as a cut, shallow enough to mirror the room above
        // the horizon (at 45° it mirrors only the horizon, an even grey that reads as a drawn outline).
        if (so < .9f) { g[0] = -(.9f - so) * .58f; g[1] = M_POLISH.toFloat(); return }
        // The plate: a raised ring for the numerals (a step dial), chamfered at both edges; the rehaut at the rim.
        var hh: Float; var m: Int
        when {
            rho > REHAUT -> {
                // A cone, its foot a hair rounded where the lacquer meets the dial.
                val u = (rho - REHAUT) / (CASE_IN - REHAUT)
                hh = REHAUT_H * (if (u < .06f) u * u / .12f else u - .03f); m = M_REHAUT
            }
            // The steps cut at 30°, as the openings' chamfers are: each takes the room on its own side, bright toward
            // the light and dark away from it (at 42° both mirrored the horizon's grey all round).
            rho > RING + .78f -> { hh = 0f; m = M_CHAPTER }
            rho > RING -> { hh = .45f * (RING + .78f - rho) / .78f; m = M_POLISH }
            rho > GUILLOCHE + 1.68f -> { hh = .45f; m = M_RING }
            rho > GUILLOCHE + .9f -> { hh = .45f * (rho - GUILLOCHE - .9f) / .78f; m = M_POLISH }
            min(s, fo + 1.1f) < 2.6f || rho > GUILLOCHE -> { hh = 0f; m = M_RESERVE }
            else -> { hh = 0f; m = M_CENTER }
        }
        if (pm > .04f) { val ph = hh + pieceH(pieceD(pm)); if (ph > hh) { hh = ph; m = M_PIECE } }
        g[0] = hh; g[1] = m.toFloat()
    }

    /** The pieces' mask's blur, in units, and whether their faces are lacquered (the silver dial): set by each bake. */
    private var pieceSigma = .3f; private var lacquered = true
    /** How far in from a piece's edge (negative outside) a place lies whose softened mask reads [pm]: the inverse of the edge's blur (a logistic stands for the Gaussian's). */
    private fun pieceD(pm: Float): Float { val p = pm.coerceIn(.001f, .999f); return pieceSigma * ln(p / (1 - p)) / 1.702f }
    /** Where a lacquered face begins, in from the edge: inside the chamfer, a knife edge. */
    private const val RIM = .45f
    /**
     * An applied piece's profile at [d] in from its edge: a wall up from the plate (stamped, so nearly upright), then a
     * diamond-cut chamfer at about 27° to its face, a polished facet that mirrors the diffuser's hem, which is bright
     * on the key's side and dark round the other (so the side toward the light flashes and the side away goes dark,
     * as on a real piece, not an even outline; steeper, every side mirrored the black flags alike). On the silver
     * dial the face is a cell of lacquer, which climbs its walls as it dries (lowered in the middle after, in bake, from
     * the lacquer's own softened outline: the mask's last levels are too coarse to shape it by). On the dark dial the
     * face is flat, brushed.
     */
    private fun pieceH(d: Float): Float {
        val wall = ((d + .26f) / .26f).coerceIn(0f, 1f) * .72f
        val cham = (d / RIM).coerceIn(0f, 1f) * .23f
        return wall + cham
    }

    /**
     * A counter's baton (one at each quarter) at (dx, dy) from its cup's centre: how far below its ridge this place
     * lies, or -1 off it. Each is a bar with a ridge down its length, two polished facets falling some 25° to its
     * sides (one turned to the light, one away: it reads as solid metal, not as a frame round a hole), on a short
     * upright wall.
     */
    private fun subBaton(dx: Float, dy: Float): Float {
        var best = -1f
        for (j in 0 until 4) {
            val a = ang(j * 3.0); val ax = cos(a).toFloat(); val ay = sin(a).toFloat()
            val along = dx * ax + dy * ay; val across = abs(-dx * ay + dy * ax)
            val e = min(min(along - SUB_IN, 19f - along), .75f - across)
            if (e <= 0) continue
            // The ridge falls toward the bar's ends as to its sides: a roof, hipped.
            val drop = .47f * max(across, .75f - min(along - SUB_IN, 19f - along).coerceAtMost(.75f)) + .45f * (1 - smooth(0f, .1f, e))
            best = if (best < 0f) drop else min(best, drop)
        }
        return best
    }

    /** The cut's own slopes at (x, y) for material [m]: [o][0], [o][1] the slope; [o][2] the rings' crest; [o][3] the rays' crest. */
    private fun micro(m: Int, x: Float, y: Float, rho: Float, tau: Float, o: FloatArray) {
        o[0] = 0f; o[1] = 0f; o[2] = 0f; o[3] = 0f
        val rx = if (rho > 0) x / rho else 0f; val ry = if (rho > 0) y / rho else 0f
        when (m) {
            M_CENTER -> {
                // Sunburst: brushed straight out from the centre. The brushing's sheen is the finish's (its grooves run
                // radially, so the highlight is a bow-tie across the centre, square to the light); here only the
                // finest lines, each a hair differently tipped, straight, so they show as lines and never ripple.
                val bins = 900
                val u = (atan2(y, x) / (2 * PI).toFloat() + .5f) * bins
                val i0 = kotlin.math.floor(u).toInt(); val f = u - i0
                val g0 = Sky.hash(Math.floorMod(i0, bins), 7, 11) - .5f; val g1 = Sky.hash(Math.floorMod(i0 + 1, bins), 7, 11) - .5f
                val g = g0 + (g1 - g0) * f * f * (3 - 2 * f)
                // Toward the centre the lines crowd closer than a pixel (900 round: inside some 30 units, each finer
                // than the bake's sample), and a camera sees there only their mean: the lines fade into a soft sheen,
                // gradually all the way in (a plain disc about the hub, where they stopped, showed as a halo).
                val fade = smooth(0f, 40f, rho).let { it * sqrt(it) }
                val dTh = .05f * g * fade
                o[0] = -ry * dTh; o[1] = rx * dTh
                o[2] = .5f; o[3] = ((.5f + g) * fade).coerceIn(0f, 1f)
            }
            M_CHAPTER -> {
                // Snailing: concentric grooves turned into the ring.
                val per = 1.05f; val dr = -.32f * sin(tau * rho / per)
                o[0] = rx * dr; o[1] = ry * dr; o[2] = .5f + .5f * cos(tau * rho / per)
            }
            M_CUP -> {
                // Azurage: finer circles stamped into the counter, about its own centre.
                val s = SUBS.minByOrNull { hypot(x - it.first, y - it.second) }!!
                val dx = x - s.first; val dy = y - s.second; val d = max(.01f, hypot(dx, dy))
                val dr = -.07f * sin(tau * d / .7f) * smooth(1f, 3f, d)
                o[0] = dx / d * dr; o[1] = dy / d * dr; o[2] = (.5f + .5f * cos(tau * d / .7f)) * smooth(2f, 5f, d)
            }
            M_RING -> { o[2] = .6f }
            else -> o[2] = .6f
        }
    }

    /** Box blurs, three passes, of a height field. */
    private fun blurF(a: FloatArray, w: Int, rad: Int) {
        val h = a.size / w; val t = FloatArray(a.size)
        repeat(3) {
            for (y in 0 until h) { var s = 0f; for (x in -rad..rad) s += a[y * w + x.coerceIn(0, w - 1)]
                for (x in 0 until w) { t[y * w + x] = s / (2 * rad + 1); s += a[y * w + (x + rad + 1).coerceAtMost(w - 1)] - a[y * w + (x - rad).coerceAtLeast(0)] } }
            for (x in 0 until w) { var s = 0f; for (y in -rad..rad) s += t[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = s / (2 * rad + 1); s += t[(y + rad + 1).coerceAtMost(h - 1) * w + x] - t[(y - rad).coerceAtLeast(0) * w + x] } }
        }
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
        blurF(a, w, rad)
        for (i in px.indices) px[i] = ((a[i] * 255).toInt().coerceIn(0, 255) shl 24)
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun ang(h: Double) = Math.toRadians(-h * 30 - 90)
    private fun x(a: Double, r: Float) = (cos(a) * r).toFloat()
    private fun y(a: Double, r: Float) = (sin(a) * r).toFloat()

    // The applied pieces.

    private var letterPaths: List<Path>? = null

    /**
     * The Hebrew numerals as outlines, set on the raised ring, upright: cut heavy (the face's bold,
     * thickened a little more), and each fitted wholly inside the ring's flat, clear of its
     * chamfers. An applied piece cannot hang over an edge, so a wide numeral (יא, יב across the
     * ring at the sides) is cut a little smaller rather than run off it.
     */
    private fun letters(c: Context): List<Path> = letterPaths ?: run {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.frank(c); textSize = 17.5f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        val thick = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = .8f; strokeJoin = Paint.Join.ROUND }
        val inner = GUILLOCHE + 2.3f; val outer = RING - .9f; val mid = (inner + outer) / 2
        val b = RectF()
        /** The nearest and farthest the outline reaches from the centre (its bounds, taken conservatively). */
        fun reach(path: Path): FloatArray {
            path.computeBounds(b, true)
            val nx = 0f.coerceIn(b.left, b.right); val ny = 0f.coerceIn(b.top, b.bottom)
            val far = maxOf(hypot(b.left, b.top), hypot(b.right, b.top), hypot(b.left, b.bottom), hypot(b.right, b.bottom))
            return floatArrayOf(hypot(nx, ny), far)
        }
        (0 until 12).map { i ->
            val a = ang(i.toDouble())
            val raw = Path().also { p.getTextPath(Zmanim.HOUR_LETTERS[i], 0, Zmanim.HOUR_LETTERS[i].length, 0f, 0f, it) }
            val path = Path().also { thick.getFillPath(raw, it) }
            // Centred on its place on the ring, then made to fit across it.
            path.computeBounds(b, true)
            path.offset(x(a, mid) - b.centerX(), y(a, mid) - b.centerY())
            repeat(3) {
                val r = reach(path)
                val s = min(1f, (outer - inner) / (r[1] - r[0]))
                path.computeBounds(b, true)
                path.transform(Matrix().apply { setScale(s, s, b.centerX(), b.centerY()) })
                val r2 = reach(path)
                val shift = mid - (r2[0] + r2[1]) / 2
                path.offset(x(a, shift), y(a, shift))
            }
            path
        }
    }.also { letterPaths = it }

    /** The batons: two at the top, one at each other hour, on the chapter ring. */
    private fun batons(): List<Path> = (0 until 12).flatMap { i ->
        val a = ang(i.toDouble())
        (if (i == 0) listOf(-2.4f, 2.4f) else listOf(0f)).map { o ->
            val nx = -sin(a).toFloat(); val ny = cos(a).toFloat(); val w = 1.75f
            fun p(r: Float, s: Float) = floatArrayOf(x(a, r) + nx * (s + o), y(a, r) + ny * (s + o))
            val q = listOf(p(89f, -w), p(98.8f, -w), p(98.8f, w), p(89f, w))
            Path().apply { moveTo(q[0][0], q[0][1]); for (j in 1..3) lineTo(q[j][0], q[j][1]); close() }
        }
    }

    /** Where a counter's baton, its top a little above the cup's floor where it starts, runs into the rising wall. */
    private const val SUB_IN = 11.5f; private const val SUB_TALL = .95f

    private val hp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Over the wheels, under the plate: the plate's edge shading what turns beneath, the sky disc as much as the drums. */
    fun under(cv: Canvas, c: Context, size: Int) {
        val bk = baked(c, size)
        hp.shader = null; hp.color = 0xFF000000.toInt()
        cv.drawBitmap(bk.holes, null, RectF(-110f, -110f, 110f, 110f), hp)
        hp.color = 0xFF000000.toInt()
    }

    /**
     * The light of the hour on the dial, over the studio's baked in: the grooves' glints (a crest
     * map lit through a sweep turned to the light: rays catch it across, rings along), the
     * polished slopes facing it (the pieces' bevels, the chamfers, the bezels), the lacquer's
     * broad gloss, and the sky's colour from the slot.
     */
    fun sheen(cv: Canvas, c: Context, size: Int, light: Sky.Light, col: Colors, shaded: Boolean = false) {
        val bk = baked(c, size)
        // The shader has the grooves, the bevels and the gloss.
        if (shaded) return
        val la = (-light.dirDeg).toFloat()
        val glint = Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .5f), (if (col.dark) .45f else .55f) * light.strength)
        val local = Matrix()
        fun shader(mask: Bitmap) = BitmapShader(mask, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(local.apply { setScale(220f / mask.width, 220f / mask.height); postTranslate(-110f, -110f) })
        }
        fun lit(mask: Bitmap, turn: Float) {
            val sweep = SweepGradient(0f, 0f, intArrayOf(glint, 0, 0, glint, 0, 0, glint), floatArrayOf(0f, .1f, .4f, .5f, .6f, .9f, 1f))
                .apply { setLocalMatrix(Matrix().apply { setRotate(la + turn) }) }
            hp.shader = ComposeShader(shader(mask), sweep, PorterDuff.Mode.SRC_IN)
            cv.drawCircle(0f, 0f, R, hp)
            hp.shader = null
        }
        lit(bk.rays, 90f)
        lit(bk.rings, 0f)
        // The bevels toward the light: four maps, one for each way a slope faces, weighed by the light's way.
        val psi = atan2(-sin(Math.toRadians(light.dirDeg)), cos(Math.toRadians(light.dirDeg))).toFloat()
        for (q in 0..3) {
            val w = max(0f, cos(psi - q * PI.toFloat() / 2)).let { it * it }
            if (w < .02f) continue
            hp.shader = shader(bk.bevels[q])
            hp.color = Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .4f), (.85f * w * light.strength).coerceAtMost(1f))
            cv.drawRect(-110f, -110f, 110f, 110f, hp)
        }
        hp.shader = null; hp.color = 0xFF000000.toInt()
        // The finish's broad reflection, toward the light.
        val la2 = Math.toRadians(light.dirDeg)
        val gx = (cos(la2) * 40).toFloat(); val gy = (-sin(la2) * 40).toFloat()
        hp.shader = RadialGradient(gx, gy, 95f, intArrayOf(Ui.alpha(0xFFFFFFFF.toInt(), if (col.dark) .06f else .04f), 0), null, Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        hp.shader = null
    }

    /**
     * The gems at the zmanim, each in its polished bezel: brilliant-cut, so the light comes back
     * from facets across the stone from where it enters, and moves as the light does; sapphires
     * on the silver dial (they go with the blued hands), diamonds on the lacquer, with a little
     * fire. Chatzot's is the largest.
     */
    fun gems(cv: Canvas, col: Colors, light: Sky.Light, ms: Long) {
        val psi = Math.toRadians(-light.dirDeg).toFloat()
        val deep = if (col.dark) 0xFF20242C.toInt() else 0xFF0A1A5C.toInt()
        val mid = if (col.dark) 0xFF8C95A6.toInt() else 0xFF2448B8.toInt()
        val hi = if (col.dark) 0xFFFFFFFF.toInt() else 0xFF8FB0FF.toInt()
        val tick = (ms / 140).toInt()
        val path = Path()
        for ((gi, gem) in GEMS.withIndex()) {
            val (gx, gy, gr) = gem
            hp.style = Paint.Style.FILL; hp.shader = null
            hp.color = deep; cv.drawCircle(gx, gy, gr, hp)
            // Sixteen facets from the table out to the girdle.
            for (f in 0 until 16) {
                val a0 = f * PI.toFloat() / 8; val a1 = a0 + PI.toFloat() / 8; val am = (a0 + a1) / 2
                // A facet returns the light that came in across the stone: bright when it faces away from the light, a little.
                val back = cos(am - psi - PI.toFloat())
                val pattern = .5f + .5f * cos(2 * am + gi * 1.3f)
                var b = (.25f + .5f * max(0f, back) * pattern + .25f * pattern) * (.55f + .45f * light.strength)
                if (Sky.hash(f, tick, gi) > .93f) b = 1.3f
                path.reset()
                path.moveTo(gx + cos(a0) * gr * .5f, gy + sin(a0) * gr * .5f)
                path.lineTo(gx + cos(a0) * gr, gy + sin(a0) * gr); path.lineTo(gx + cos(a1) * gr, gy + sin(a1) * gr)
                path.lineTo(gx + cos(a1) * gr * .5f, gy + sin(a1) * gr * .5f); path.close()
                hp.color = if (b > 1f) hi else Ui.blend(deep, if (b > .6f) hi else mid, (b / .9f).coerceIn(0f, 1f))
                if (col.dark && b > .85f && Sky.hash(f, gi, 5) > .6f) hp.color = Ui.blend(hp.color, if (f % 2 == 0) 0xFFFFB070.toInt() else 0xFF80B8FF.toInt(), .45f)
                cv.drawPath(path, hp)
            }
            // The table: flat, reflecting the room; a sharp glint where it meets the light.
            hp.shader = RadialGradient(gx - cos(psi) * gr * .2f, gy - sin(psi) * gr * .2f, gr * .55f,
                intArrayOf(Ui.blend(mid, hi, .35f), deep), null, Shader.TileMode.CLAMP)
            cv.drawCircle(gx, gy, gr * .5f, hp); hp.shader = null
            hp.color = Ui.alpha(0xFFFFFFFF.toInt(), .9f * light.strength + .1f)
            cv.drawCircle(gx + cos(psi) * gr * .42f, gy + sin(psi) * gr * .42f, gr * .14f, hp)
            hp.style = Paint.Style.STROKE; hp.strokeWidth = .12f; hp.color = Ui.alpha(0xFF000000.toInt(), .5f)
            cv.drawCircle(gx, gy, gr, hp); hp.style = Paint.Style.FILL
        }
    }

    /**
     * The crystal over it all, a shallow sapphire dome: it darkens toward its edge, where it bends
     * the light; it reflects the room as a soft, broad window of light on the side toward the light
     * (an anti-reflective coating keeps it faint and a little blue); and the light that enters on
     * that side leaves bright at the edge across from it.
     */
    fun crystal(cv: Canvas, light: Sky.Light, col: Colors, tilt: FloatArray = floatArrayOf(0f, 0f)) {
        val clip = Path().apply { addCircle(0f, 0f, R, Path.Direction.CW) }
        cv.save(); cv.clipPath(clip)
        hp.style = Paint.Style.FILL
        val add = android.graphics.PorterDuffXfermode(PorterDuff.Mode.ADD)
        // What the glass reflects can only add light. Sapphire under its anti-reflective coat gives back a percent
        // or so face on, the coat's violet in it, more toward the rim as the dome turns away (Fresnel); in the
        // middle, the camera's lens, dark, so there it gives back nothing. It moves as the phone is tipped.
        val ox = tilt[1] * 60f; val oy = -tilt[0] * 60f
        val veil = if (col.dark) 0xFFB4B8FF.toInt() else 0xFFC9C2FF.toInt()
        hp.xfermode = add
        hp.shader = RadialGradient(ox, oy, R * 1.05f,
            intArrayOf(0, 0, Ui.alpha(veil, .012f), Ui.alpha(veil, .025f), Ui.alpha(veil, .09f)),
            floatArrayOf(0f, .1f, .16f, .7f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, R, hp)
        // The key's softbox, where the dome turns toward it near the rim: a bright, soft-edged arc on its side.
        val deg = Math.toDegrees(atan2(-LY.toDouble(), -LX.toDouble())).toFloat()
        val box = Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .15f), if (col.dark) .16f else .1f)
        hp.style = Paint.Style.STROKE; hp.strokeWidth = 7f
        hp.shader = SweepGradient(0f, 0f, intArrayOf(0, box, box, 0), floatArrayOf(0f, .03f, .1f, .13f))
            .apply { setLocalMatrix(Matrix().apply { setRotate(deg - 180f - 23f) }) }
        cv.save(); cv.translate(ox * .3f, oy * .3f)
        hp.maskFilter = android.graphics.BlurMaskFilter(2.2f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        cv.drawCircle(0f, 0f, R - 8f, hp)
        hp.maskFilter = null
        cv.restore()
        hp.style = Paint.Style.FILL; hp.shader = null
        // The softbox itself, mirrored by the glass's flat top: a big pale panel, soft-edged (the lens is focused on
        // the dial, past it), a few percent bright, faintly violet with the coat; it slides as the phone tips.
        cv.save(); cv.translate(LX * 52f + ox * .8f, LY * 52f + oy * .8f); cv.rotate(deg - 90f)
        hp.color = Ui.alpha(veil, if (col.dark) .07f else .045f)
        hp.maskFilter = android.graphics.BlurMaskFilter(9f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(RectF(-38f, -15f, 38f, 15f), 6f, 6f, hp)
        hp.maskFilter = null
        cv.restore()
        // Dust on the glass, a millimetre and a half over the dial the lens is focused on, so a little soft: it scatters
        // the light, bright motes on the dark dial, greyish on the silver; and one fibre.
        val mote = if (col.dark) 0xFFD8DCE6.toInt() else 0xFF8A8C92.toInt()
        if (!col.dark) hp.xfermode = null
        hp.maskFilter = android.graphics.BlurMaskFilter(.55f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        for (i in 0 until 9) {
            val a = Sky.hash(i, 1, 913) * 2 * PI.toFloat(); val rr = sqrt(Sky.hash(i, 2, 913)) * (R - 6)
            val size = .18f + Sky.hash(i, 3, 913).let { it * it } * .55f
            hp.color = Ui.alpha(mote, (if (col.dark) .5f else .35f) * (.5f + Sky.hash(i, 4, 913) * .5f))
            cv.drawCircle(cos(a) * rr, sin(a) * rr, size, hp)
        }
        hp.style = Paint.Style.STROKE; hp.strokeWidth = .16f; hp.color = Ui.alpha(mote, if (col.dark) .4f else .28f)
        cv.drawPath(Path().apply { moveTo(-61f, 47f); cubicTo(-57f, 44f, -55.5f, 48.5f, -52f, 45.5f); quadTo(-50f, 44f, -49.2f, 46.4f) }, hp)
        hp.maskFilter = null; hp.style = Paint.Style.FILL; hp.xfermode = null
        // The edge: a dark line where the crystal meets the bezel, and the caustic across from the light.
        hp.style = Paint.Style.STROKE
        if (!gpu) { hp.strokeWidth = 1.2f; hp.color = Ui.alpha(0xFF000000.toInt(), if (col.dark) .5f else .25f); cv.drawCircle(0f, 0f, R - .5f, hp) }
        hp.strokeWidth = 1.6f
        hp.shader = SweepGradient(0f, 0f, intArrayOf(0, Ui.alpha(Ui.blend(0xFFFFFFFF.toInt(), light.color, .3f), .55f), 0), floatArrayOf(.0f, .06f, .12f))
            .apply { setLocalMatrix(Matrix().apply { setRotate(deg - 21.6f) }) }
        cv.drawCircle(0f, 0f, R - 2.2f, hp)
        // Where the glass's edge meets the bezel on the key's side, its polished bevel catches the softbox: a hairline.
        hp.strokeWidth = .45f
        hp.shader = SweepGradient(0f, 0f, intArrayOf(0, Ui.alpha(0xFFFFFFFF.toInt(), if (col.dark) .7f else .85f), 0), floatArrayOf(0f, .09f, .18f))
            .apply { setLocalMatrix(Matrix().apply { setRotate(deg - 180f - 32f) }) }
        cv.drawCircle(0f, 0f, R - .35f, hp)
        hp.shader = null; hp.style = Paint.Style.FILL
        cv.restore()
    }

    /**
     * The sensor's grain over the whole watch (not the page about it, which is the app's): one grain to a pixel of
     * the screen, [pxPerUnit] the canvas's scale, a few levels either way, fixed.
     */
    fun film(cv: Canvas, pxPerUnit: Float) {
        cv.save(); cv.clipPath(Path().apply { addCircle(0f, 0f, CASE_OUT + .5f, Path.Direction.CW); addPath(head(1f)) })
        hp.shader = BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(1f / pxPerUnit, 1f / pxPerUnit) })
        }
        hp.xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        cv.drawRect(-120f, -135f, 120f, 135f, hp)
        hp.xfermode = null; hp.shader = null
        cv.restore()
    }

    private var grainBmp: Bitmap? = null
    /** Film grain: a tile of fine noise about mid grey (overlaid, it lightens and darkens by a percent or two). */
    private fun grain(): Bitmap = grainBmp ?: run {
        val n = 256; val px = IntArray(n * n)
        for (i in 0 until n * n) {
            val g = ((Sky.hash(i % n, i / n, 1717) + Sky.hash(i % n, i / n, 2929) - 1f) * 9f + 128f).toInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, n, 0, 0, n, n) }
    }.also { grainBmp = it }

    /** The case's bezel, outside the dial's edge, and how far it stands over the plate. */
    const val CASE_IN = 104.2f; const val CASE_OUT = 110f; private const val CASE_H = 7f

    /**
     * The watch's head about the case: four lugs, 20 mm apart (the strap's width), each 2.9 mm wide at its root and
     * tapering to 2.5 mm, grown out of the case's flank through a fillet, 46 mm lug to lug; the crown at 4 o'clock (tucked toward the wrist, as on many tool watches: at 3 it would stand past the
     * screen's edge), 4.4 mm across, 2.2 mm out of the case on its tube. No strap: a watch's head, as watches are
     * photographed for a catalogue. [HEAD_H] how tall it all is, with its shadow.
     */
    private const val LUG_IN = 55f; private const val LUG_OUT = 71f; private const val LUG_END = 126.5f
    private const val CROWN_DEG = 30f; private const val CROWN_A0 = 111f; private const val CROWN_A1 = 122f
    private const val CROWN_HALF = 12f; private const val TUBE_HALF = 4.2f
    const val HEAD_H = 2 * (LUG_END + 4f)

    /** The lugs and the crown, as one outline, [grow] larger all round. */
    private fun head(grow: Float = 0f): Path = Path().apply {
        for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
            val xa = sx * LUG_IN; val xb = sx * LUG_OUT; val ya = sy * 80f; val yb = sy * LUG_END
            addRoundRect(RectF(min(xa, xb) - grow, min(ya, yb) - grow, max(xa, xb) + grow, max(ya, yb) + grow), 2.6f + grow, 2.6f + grow, Path.Direction.CW)
        }
        addPath(Path().apply {
            addRoundRect(RectF(CASE_OUT - 4f, -CROWN_HALF - grow, CROWN_A1 + grow, CROWN_HALF + grow), 1.2f + grow, 1.2f + grow, Path.Direction.CW)
            transform(Matrix().apply { setRotate(CROWN_DEG) })
        })
    }
    private val headShade = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * The case about the dial: stainless steel, its bezel polished, a chamfer falling inward to the crystal and its
     * top rounding over; it stands over the plate, so it shades the dial's edge from the side the light comes from;
     * and it lies on the page, its shadow under it. On the GPU lit as the plate is; else drawn in gradients.
     */
    fun case(cv: Canvas, col: Colors, page: Int) {
        // Its shadow on the page.
        hp.style = Paint.Style.FILL
        cv.save(); cv.clipOutPath(Path().apply { addCircle(0f, 0f, CASE_OUT - .3f, Path.Direction.CW) })
        // The case stands some 10 mm off the page under a key 40° up: its shadow is thrown well off to the side away
        // from the key, and softened by the softbox's size.
        hp.shader = RadialGradient(-LX * 3.2f, -LY * 4.4f, CASE_OUT + 9f, intArrayOf(Ui.alpha(0xFF000000.toInt(), if (col.dark) .7f else .32f), 0),
            floatArrayOf((CASE_OUT - 1f) / (CASE_OUT + 9f), 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(-LX * 3.2f, -LY * 4.4f, CASE_OUT + 9f, hp); hp.shader = null
        // The lugs' and the crown's: they stand lower than the bezel, so theirs falls nearer; and where each meets the
        // page, a fine dark line of contact.
        val black = 0xFF000000.toInt()
        headShade.maskFilter = android.graphics.BlurMaskFilter(2.4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        headShade.color = Ui.alpha(black, if (col.dark) .6f else .26f)
        cv.save(); cv.translate(-LX * 2.2f, -LY * 3.4f); cv.drawPath(head(.4f), headShade); cv.restore()
        headShade.maskFilter = android.graphics.BlurMaskFilter(.5f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        headShade.color = Ui.alpha(black, if (col.dark) .5f else .22f)
        cv.save(); cv.translate(-LX * .2f, -LY * .3f); cv.drawPath(head(), headShade); cv.restore()
        hp.style = Paint.Style.STROKE; hp.strokeWidth = .7f; hp.color = Ui.alpha(black, if (col.dark) .45f else .18f)
        hp.maskFilter = android.graphics.BlurMaskFilter(.4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        cv.drawCircle(-LX * .2f, -LY * .3f, CASE_OUT, hp); hp.maskFilter = null; hp.style = Paint.Style.FILL
        cv.restore()
        if (gpu && android.os.Build.VERSION.SDK_INT >= 33) {
            Plate.lugs(cv, head(15f), lin(page), LUG_IN, LUG_OUT, LUG_END, CASE_OUT, CROWN_DEG, CROWN_A0, CROWN_A1, CROWN_HALF, TUBE_HALF)
            Plate.case(cv, CASE_IN, CASE_OUT, CASE_H, lin(page), LUG_IN, LUG_OUT, REHAUT, REHAUT_H); return
        }
        // Without the shader: the lugs and crown in steel's greys, lighter on the key's side.
        cv.save(); cv.clipOutPath(Path().apply { addCircle(0f, 0f, CASE_OUT - 1f, Path.Direction.CW) })
        hp.shader = LinearGradient(LX * 130f, LY * 130f, -LX * 130f, -LY * 130f, 0xFFD7DBE0.toInt(), 0xFF6B7078.toInt(), Shader.TileMode.CLAMP)
        cv.drawPath(head(), hp); hp.shader = null
        cv.restore()
        val deg = Math.toDegrees(atan2(LY.toDouble(), LX.toDouble())).toFloat()
        hp.style = Paint.Style.STROKE
        hp.strokeWidth = CASE_OUT - CASE_IN
        hp.shader = SweepGradient(0f, 0f, intArrayOf(0xFFE9ECF0.toInt(), 0xFF8A9099.toInt(), 0xFF5D636C.toInt(), 0xFF8A9099.toInt(), 0xFFE9ECF0.toInt()), null)
            .apply { setLocalMatrix(Matrix().apply { setRotate(deg) }) }
        cv.drawCircle(0f, 0f, (CASE_IN + CASE_OUT) / 2, hp); hp.shader = null
        hp.strokeWidth = .5f; hp.color = Ui.alpha(0xFF000000.toInt(), .35f); cv.drawCircle(0f, 0f, CASE_IN + .25f, hp)
        hp.style = Paint.Style.FILL
    }

    // The wheels and drums under the windows.

    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * A calendar disc seen through a window [w]: a flat disc under the plate (its labels printed round it, upright
     * where they stand in the window), turning on an arbor off to the side ([side] -1 left, 1 right, [arm] units
     * away), so the label at [pos] (an index, fractional while it jumps) stands in the window and the next slides in
     * along the arc. [arms], if not 0, makes it a star of that many arms, as the big date's tens are, the plate of the
     * movement showing dark between them while it turns. [shift] is how far it seems to slide with the phone tipped.
     * (Drums on horizontal axles would need a cylinder some 18 mm round to carry thirty labels: no watch has the room.)
     */
    fun drum(cv: Canvas, c: Context, w: FloatArray, labels: List<String>, pos: Float, col: Colors, size: Float, side: Float = 1f,
             arm: Float = 30f, arms: Int = 0, shift: FloatArray = floatArrayOf(0f, 0f)) {
        val r = RectF(w[0] - w[2] - 1, w[1] - w[3] - 1, w[0] + w[2] + 1, w[1] + w[3] + 1)
        cv.save(); cv.clipRect(r)
        val each = 360f / labels.size
        val cx = w[0] + side * arm; val cy = w[1]
        tp.shader = null
        if (arms > 0) {
            // The movement's plate, under the star: grey steel, in deep shade.
            tp.color = if (col.dark) 0xFF0B0C0E.toInt() else 0xFF5E6064.toInt(); cv.drawRect(r, tp)
            cv.save(); cv.translate(shift[0], shift[1])
            tp.color = col.disc
            // Each arm a paddle with parallel sides, a little wider than the window is tall, its tip an arc just past
            // the window's far corners: inside the units ring's hole, which it shares a plane with. Toward the hub the
            // arms run into each other; out at the letters, gaps open between them.
            val half = w[3] + 1f
            val ro = hypot(arm + w[2], w[3]) + .7f
            val tipA = kotlin.math.asin(half / ro)
            val path = Path().apply {
                moveTo(cx, cy - half); lineTo(cx - side * ro * cos(tipA), cy - half)
                for (j in 1..8) { val f = -tipA + 2 * tipA * j / 8; lineTo(cx - side * ro * cos(f), cy + ro * sin(f)) }
                lineTo(cx, cy + half); close()
            }
            for (k in 0 until arms) {
                // Arm k points where label k stands: the window's centre turned (k - pos) steps about the arbor.
                cv.save(); cv.rotate((k - pos) * each * side, cx, cy); cv.drawPath(path, tp); cv.restore()
            }
            cv.restore()
        } else {
            tp.color = col.disc; cv.drawRect(r, tp)
        }
        cv.save(); cv.translate(shift[0], shift[1])
        tp.typeface = Ui.frank(c); tp.textAlign = Paint.Align.CENTER; tp.textSize = size; tp.color = col.discPrint
        tp.isFakeBoldText = true
        val base = kotlin.math.floor(pos).toInt()
        for (k in base - 1..base + 2) {
            val label = labels[Math.floorMod(k, labels.size)]
            if (label.isEmpty()) continue
            cv.save(); cv.rotate((k - pos) * each * side, cx, cy)
            cv.drawText(label, w[0], w[1] + size * .36f, tp); cv.restore()
        }
        tp.isFakeBoldText = false
        cv.restore()
        val black = 0xFF000000.toInt()
        // The disc lies under the plate, out of most of the room's light: a shade darker than the plate all over;
        // the plate's upper edge, standing over it, casts its shadow across its top: a hard band, as a sharp edge a
        // millimetre over a surface throws under a big light (the penumbra a fraction of the band), then a short
        // softening; and a narrower one down its left side, the key a little to the left. The shadow lies on the
        // disc, so it slides with it as the phone tips.
        tp.shader = null; tp.color = Ui.alpha(black, if (col.dark) .12f else .07f); cv.drawRect(r, tp)
        cv.save(); cv.translate(shift[0], shift[1])
        val top = r.top; val left = r.left
        tp.shader = LinearGradient(0f, top, 0f, top + 2.6f,
            intArrayOf(Ui.alpha(black, if (col.dark) .6f else .46f), Ui.alpha(black, if (col.dark) .5f else .38f), Ui.alpha(black, .1f), 0),
            floatArrayOf(0f, .42f, .58f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(r.left - 9, top - 9, r.right + 9, r.bottom + 9, tp)
        tp.shader = LinearGradient(left, 0f, left + 1.5f, 0f, intArrayOf(Ui.alpha(black, .28f), Ui.alpha(black, .2f), 0),
            floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(r.left - 9, top - 9, r.right + 9, r.bottom + 9, tp); tp.shader = null
        cv.restore()
        cv.restore()
    }

    /** The day wheel under its arc: the weekdays around a ring, [pos] the one at the window (fractional while it jumps). */
    fun dayWheel(cv: Canvas, c: Context, pos: Float, col: Colors, shift: FloatArray = floatArrayOf(0f, 0f)) {
        cv.save()
        cv.translate(shift[0], shift[1])
        // Only what shows under its own window at the bottom: the rest of the wheel lies hidden under the plate.
        cv.clipRect(-DAY_R1 - 2, DAY_R0 * .6f, DAY_R1 + 2, DAY_R1 + 2)
        val mid = (DAY_R0 + DAY_R1) / 2
        cv.clipPath(Path().apply {
            addCircle(0f, 0f, DAY_R1 + 4.5f, Path.Direction.CW); addCircle(0f, 0f, DAY_R0 - 4.5f, Path.Direction.CCW)
            fillType = Path.FillType.WINDING
        })
        tp.style = Paint.Style.STROKE; tp.strokeWidth = DAY_R1 - DAY_R0 + 11; tp.color = col.disc
        cv.drawCircle(0f, 0f, mid, tp); tp.style = Paint.Style.FILL
        tp.typeface = Ui.frank(c); tp.textAlign = Paint.Align.CENTER; tp.textSize = 7.2f; tp.color = col.discPrint; tp.isFakeBoldText = true
        val each = 360f / 7
        // Printed round the ring, as a ring is printed: each word along its own arc, its baseline a circle, its letters
        // turned to the centre (under the window at the bottom, a smile), not set straight across it.
        val base = mid + 2.5f
        val arc = Path().apply { addArc(RectF(-base, -base, base, base), 90f + 40f, -80f) }
        for (k in 0 until 7) {
            val deg = (k - pos) * each
            val dd = ((deg % 360) + 360) % 360
            if (min(dd, 360 - dd) > 60) continue
            cv.save(); cv.rotate(-deg); cv.drawTextOnPath(HebNum.WEEKDAYS[k], arc, 0f, 0f, tp); cv.restore()
        }
        tp.isFakeBoldText = false
        // The ring lies flat under the plate, in its shade: a little darker than the plate all over, and darker still
        // along its inner edge, where the plate's edge stands between it and the light overhead (the window is at
        // the bottom of the dial, so its inner edge is its upper one).
        val f0 = (DAY_R0 - 1) / (DAY_R1 + 1); val fw = 1 - f0
        val k = 0xFF000000.toInt()
        tp.shader = RadialGradient(0f, 0f, DAY_R1 + 1, intArrayOf(0, Ui.alpha(k, if (col.dark) .6f else .46f), Ui.alpha(k, if (col.dark) .5f else .38f),
            Ui.alpha(k, .1f), Ui.alpha(k, .07f), Ui.alpha(k, .16f)),
            floatArrayOf(0f, f0, f0 + fw * .11f, f0 + fw * .17f, f0 + fw * .8f, 1f), Shader.TileMode.CLAMP)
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
        // A millimetre over the plate, under a key some 40° up: its shadow lies a millimetre off, soft.
        val ox = -lx * 2.2f - LX * 3f; val oy = -ly * 2.2f - LY * 3f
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
            // Blued steel's colour from its oxide film, met more steeply toward the tip, where the facets rise.
            val stops = if (col.dark) intArrayOf(Ui.blend(c0, 0xFF000000.toInt(), .15f), c0, Ui.blend(c0, 0xFFFFFFFF.toInt(), .12f))
                else intArrayOf(Film.blued(14f, f * .85f), Film.blued(26f, f), Film.blued(40f, (f * 1.1f).coerceAtMost(1f)))
            hp.shader = if (gpu && android.os.Build.VERSION.SDK_INT >= 33) Plate.steel(0, deg, 0f, 0f, !col.dark)
                else LinearGradient(0f, 16f, 0f, -90f, stops, null, Shader.TileMode.CLAMP)
            cv.drawPath(dauphine(side), hp)
        }
        hp.shader = null
        // Without the shader, a line down the ridge stands for its crease; with it, the two facets meet as they are lit.
        if (!gpu) {
            hp.style = Paint.Style.STROKE; hp.strokeWidth = .25f; hp.color = Ui.alpha(0xFFFFFFFF.toInt(), .5f)
            cv.drawLine(0f, -89f, 0f, 14f, hp); hp.style = Paint.Style.FILL
        }
        cv.restore()
        // The cap: domed and polished, a highlight toward the light.
        hp.color = 0xFF000000.toInt()
        if (gpu && android.os.Build.VERSION.SDK_INT >= 33) {
            hp.shader = Plate.steel(10, 0f, 0f, 0f, !col.dark, dome = 4.6f); cv.drawCircle(0f, 0f, 4.6f, hp); hp.shader = null
        } else {
            hp.shader = RadialGradient((lx + LX) * 1.3f, (ly + LY) * 1.3f, 5f, intArrayOf(col.handLit, col.handShade), null, Shader.TileMode.CLAMP)
            cv.drawCircle(0f, 0f, 4.6f, hp); hp.shader = null
            hp.color = Ui.blend(col.handShade, 0xFF000000.toInt(), .3f); cv.drawCircle(0f, 0f, 1.3f, hp)
        }
    }

    /**
     * A counter's hand: a slender sword with a ridge down its middle, its two faces lit as they
     * turn to the light, a counterweight, a domed cap; above the cup's floor, so its soft shadow
     * falls well away.
     */
    fun subHand(cv: Canvas, cx: Float, cy: Float, a: Double, len: Float, w: Float, col: Colors) {
        val deg = Math.toDegrees(a).toFloat() + 90f
        fun half(side: Int) = Path().apply {
            moveTo(0f, -len); lineTo(side * w * .55f, -len * .2f); lineTo(side * w * .5f, len * .22f); lineTo(0f, len * .28f); close()
        }
        val whole = Path().apply { addPath(half(1)); addPath(half(-1)) }
        // Its shadow, soft: drawn thrice, a little apart.
        hp.style = Paint.Style.FILL; hp.shader = null
        for (j in 0..2) {
            cv.save(); cv.translate(cx - LX * (1.4f + j * .35f), cy - LY * (1.4f + j * .35f)); cv.rotate(deg)
            hp.color = Ui.alpha(0xFF000000.toInt(), (if (col.dark) .3f else .14f)); cv.drawPath(whole, hp); cv.restore()
        }
        hp.color = 0xFF000000.toInt()
        cv.save(); cv.translate(cx, cy); cv.rotate(deg)
        val r = Math.toRadians(deg.toDouble()); val l = (cos(r).toFloat() * LX + sin(r).toFloat() * LY) * .5f + .5f
        for ((side, f) in listOf(1 to l, -1 to 1 - l)) {
            val c0 = Ui.blend(col.handShade, col.handLit, f.coerceIn(0f, 1f))
            val stops = if (col.dark) intArrayOf(Ui.blend(c0, 0xFF000000.toInt(), .2f), c0, Ui.blend(c0, 0xFFFFFFFF.toInt(), .15f))
                else intArrayOf(Film.blued(14f, f * .85f), Film.blued(24f, f), Film.blued(36f, (f * 1.1f).coerceAtMost(1f)))
            hp.shader = if (gpu && android.os.Build.VERSION.SDK_INT >= 33)
                Plate.steel(1 + (if (cx > 0) 2 else 0) + (if (len > 12) 1 else 0), deg, cx, cy, !col.dark, 18f, -.08f)
                else LinearGradient(0f, len * .28f, 0f, -len, stops, null, Shader.TileMode.CLAMP)
            cv.drawPath(half(side), hp)
        }
        hp.shader = null
        cv.restore()
        // Its cap: no smaller than half a millimetre across, over the pipe it is pressed on.
        val cap = max(w * 1.25f, 1.4f)
        if (gpu && android.os.Build.VERSION.SDK_INT >= 33) {
            cv.save(); cv.translate(cx, cy)
            hp.shader = Plate.steel(11 + (if (cx > 0) 2 else 0) + (if (len > 12) 1 else 0), 0f, cx, cy, !col.dark, dome = cap)
            cv.drawCircle(0f, 0f, cap, hp); hp.shader = null; cv.restore()
        } else {
            hp.shader = RadialGradient(cx + LX * w * .6f, cy + LY * w * .6f, cap * 1.4f, intArrayOf(col.handLit, col.handShade), null, Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, cap, hp); hp.shader = null
        }
    }

    @Suppress("unused") private val keep = sqrt(exp(0f))
}
