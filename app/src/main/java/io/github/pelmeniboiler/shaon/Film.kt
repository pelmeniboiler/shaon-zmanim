package io.github.pelmeniboiler.shaon

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Heat-blued steel's colour, worked out: not a pigment but the light reflected from the top and the bottom of a
 * thin film of oxide grown on the steel, interfering (Airy's formula for one film on an absorbing substrate, both
 * polarisations, at three wavelengths for red, green and blue). As the film thickens with the heat the steel runs
 * straw, brown, purple, then deep blue; the hands are taken off the flame at the blue, about 48 nm of oxide. The
 * colour also turns with the angle the light meets the steel at, so a facet tilted further runs lighter and greyer.
 */
object Film {
    /** The oxide (near magnetite's index, a little absorbing) and the steel under it. */
    private const val NF = 2.4; private const val KF = .05
    private const val NS = 2.9; private const val KS = 3.2
    private const val D = 48.0

    private class C(val re: Double, val im: Double) {
        operator fun plus(o: C) = C(re + o.re, im + o.im)
        operator fun minus(o: C) = C(re - o.re, im - o.im)
        operator fun times(o: C) = C(re * o.re - im * o.im, re * o.im + im * o.re)
        operator fun div(o: C): C { val d = o.re * o.re + o.im * o.im; return C((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d) }
        fun abs2() = re * re + im * im
    }
    private fun c(x: Double) = C(x, 0.0)
    private fun csqrt(z: C): C {
        val m = sqrt(sqrt(z.abs2()))
        val a = Math.atan2(z.im, z.re) / 2
        return C(m * cos(a), m * sin(a))
    }

    /** The film's reflectance at wavelength [lam] (nm) for light meeting it [th] radians off its normal. */
    fun reflectance(lam: Double, th: Double): Double {
        val nf = C(NF, KF); val ns = C(NS, KS); val n0 = c(1.0)
        val s0 = sin(th); val c0 = c(cos(th))
        val cf = csqrt(c(1.0) - (c(s0) / nf) * (c(s0) / nf)); val cs = csqrt(c(1.0) - (c(s0) / ns) * (c(s0) / ns))
        val beta = nf * cf * c(2 * Math.PI * D / lam)
        // e^(2iβ), β complex: the phase across the film and the loss in it.
        val e = C(Math.exp(-2 * beta.im) * cos(2 * beta.re), Math.exp(-2 * beta.im) * sin(2 * beta.re))
        val rs01 = (n0 * c0 - nf * cf) / (n0 * c0 + nf * cf); val rs12 = (nf * cf - ns * cs) / (nf * cf + ns * cs)
        val rp01 = (nf * c0 - n0 * cf) / (nf * c0 + n0 * cf); val rp12 = (ns * cf - nf * cs) / (ns * cf + nf * cs)
        val rs = (rs01 + rs12 * e) / (c(1.0) + rs01 * rs12 * e)
        val rp = (rp01 + rp12 * e) / (c(1.0) + rp01 * rp12 * e)
        return (rs.abs2() + rp.abs2()) / 2
    }

    private val cache = HashMap<Int, FloatArray>()

    /** Linear RGB reflectance at [deg] degrees of incidence. */
    fun rgb(deg: Float): FloatArray {
        val k = (deg * 2).toInt().coerceIn(0, 170)
        return cache.getOrPut(k) {
            val th = Math.toRadians(k / 2.0)
            floatArrayOf(reflectance(610.0, th).toFloat(), reflectance(550.0, th).toFloat(), reflectance(465.0, th).toFloat())
        }
    }

    /** A blued facet's colour: met at [deg], lit by [light] (0, facing away from the softbox, to 1, toward it). */
    fun blued(deg: Float, light: Float): Int {
        val r = rgb(deg)
        // The room's grey on every facet; the softbox mirrored, bright, in the one turned to it (polished steel is a mirror).
        val e = .3f + 4.2f * light * light * light
        fun ch(v: Float) = (sqrt((v * e).coerceIn(0f, 1f)) * 255).toInt()
        return (0xFF shl 24) or (ch(r[0]) shl 16) or (ch(r[1]) shl 8) or ch(r[2])
    }
}
