package io.github.pelmeniboiler.shaon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The site's dial: counterclockwise, Hebrew letters, א at the top (Hebrew reads right to left,
 * and so does this clock, after Chaykin's Decalogue). Dots at the day's zmanim, the sun or the
 * moon at its phase, and a chalakim register. Drawn in the text colour; redrawn, never animated.
 */
class DialView(c: Context) : View(c) {
    var now: Zmanim.Now? = null
    var t: Long = 0

    private val ink = Ui.ink(c)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink; typeface = Ui.frank(c); textAlign = Paint.Align.CENTER
    }

    override fun onMeasure(w: Int, h: Int) {
        val size = MeasureSpec.getSize(w).coerceAtMost(Ui.dpi(context, 380))
        setMeasuredDimension(size, size)
    }

    private fun ang(h: Double) = Math.toRadians(-h * 30 - 90)

    override fun onDraw(cv: Canvas) {
        val s = width / 220f
        cv.save(); cv.translate(width / 2f, height / 2f); cv.scale(s, s)
        stroke.strokeWidth = 1.6f
        cv.drawCircle(0f, 0f, 104f, stroke)
        letters.textSize = 15f
        for (i in 0 until 12) {
            val a = ang(i.toDouble())
            stroke.strokeWidth = 1.6f
            cv.drawLine((cos(a) * 96).toFloat(), (sin(a) * 96).toFloat(), (cos(a) * 88).toFloat(), (sin(a) * 88).toFloat(), stroke)
            cv.drawText(Zmanim.HOUR_LETTERS[i], (cos(a) * 74).toFloat(), (sin(a) * 74 + 5).toFloat(), letters)
        }
        val n = now
        if (n != null && n.period.day) for (z in Zmanim.Zman.entries) {
            if (z.hours <= 0 || z.hours >= 12) continue
            val a = ang(z.hours)
            cv.drawCircle((cos(a) * 83).toFloat(), (sin(a) * 83).toFloat(), if (z == Zmanim.Zman.CHATZOT) 3f else 2.1f, fill)
        }
        if (n != null) {
            // The sun, or the moon at its phase, above the centre.
            cv.save(); cv.translate(0f, -36f)
            if (n.period.day) {
                cv.drawCircle(0f, 0f, 5.5f, fill)
                stroke.strokeWidth = 1.4f
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    cv.drawLine((cos(a) * 8).toFloat(), (sin(a) * 8).toFloat(), (cos(a) * 11).toFloat(), (sin(a) * 11).toFloat(), stroke)
                }
            } else moon(cv, Zmanim.moonPhase(t), 8f)
            cv.restore()
            // The chalakim register below: one turn an hour, 12 marks of 90 chalakim.
            cv.save(); cv.translate(0f, 40f)
            stroke.strokeWidth = 1f
            cv.drawCircle(0f, 0f, 19f, stroke)
            for (i in 0 until 12) {
                val a = ang(i.toDouble()); val r2 = if (i % 6 == 0) 13f else 16f
                cv.drawLine((cos(a) * 19).toFloat(), (sin(a) * 19).toFloat(), (cos(a) * r2).toFloat(), (sin(a) * r2).toFloat(), stroke)
            }
            val ca = ang(n.chalakim / 90.0)
            stroke.strokeWidth = 1.6f
            cv.drawLine(0f, 0f, (cos(ca) * 14).toFloat(), (sin(ca) * 14).toFloat(), stroke)
            cv.restore()
            // The hour hand.
            val a = ang(n.hourF)
            stroke.strokeWidth = 3.2f; stroke.strokeCap = Paint.Cap.ROUND
            cv.drawLine((-cos(a) * 10).toFloat(), (-sin(a) * 10).toFloat(), (cos(a) * 86).toFloat(), (sin(a) * 86).toFloat(), stroke)
            cv.drawCircle(0f, 0f, 4f, fill)
        }
        cv.restore()
    }

    /** The lit part of the disc: the outer limb on the lit side, closed by the terminator. */
    private fun moon(cv: Canvas, phase: Double, r: Float) {
        stroke.strokeWidth = 1f
        cv.drawCircle(0f, 0f, r, stroke)
        val waxing = phase < 0.5
        val k = cos(phase * 2 * Math.PI)
        val rx = (abs(k) * r).toFloat()
        val disc = RectF(-r, -r, r, r)
        val term = RectF(-rx, -r, rx, r)
        val p = Path().apply {
            moveTo(0f, -r)
            arcTo(disc, -90f, if (waxing) 180f else -180f)
            val crescent = k > 0
            val sweep = if (waxing == crescent) -180f else 180f
            arcTo(term, 90f, sweep)
            close()
        }
        cv.drawPath(p, fill)
    }
}
