package io.github.pelmeniboiler.shaon

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * The hour's light on the dial: from the sun by day, warm when it is low, the moon's a little by night. The sky
 * itself is no longer painted as a sky: the wheel under the window is an enamel disc (Enamel).
 */
object Sky {
    /** The sky's light at the dial: its colour and how strong (for the face's sheen and tint). */
    class Light(val color: Int, val strength: Float, val dirDeg: Double)

    /** What lights the dial: by day the sun, warm when low; by night, a little, the moon. */
    /** The key light's way, as a light's angle (0 from the right, 90 from the top): the studio's softbox, upper left. */
    val KEY_DEG = Math.toDegrees(kotlin.math.atan2(-Face.LY.toDouble(), Face.LX.toDouble()))

    fun light(sunDeg: Double, phase: Double): Light {
        val a = sin(Math.toRadians(sunDeg))
        val day = smooth(-.12f, .25f, a.toFloat())
        val golden = exp(-((a - .02) / .16).pow(2)).toFloat()
        val illum = ((1 - cos(phase * 2 * PI)) / 2).toFloat()
        val color = Ui.blend(Ui.blend(0xFF9DB6FF.toInt(), 0xFFFFF4DE.toInt(), day), 0xFFFF9A55.toInt(), golden * .8f)
        // From the key's side always, as a photograph has one key: the hour shows in its colour and strength, not its way.
        return Light(color, day * .9f + (1 - day) * .25f * illum + golden * .2f, KEY_DEG)
    }

    fun smooth(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 144269504
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
    }
}
