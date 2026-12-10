package io.github.pelmeniboiler.shaon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

/** The lunisolar wheel: where it puts the sun and the moon, against the sky. */
class LunisolarTest {
    private val JERUSALEM = 31.7781 to 35.2353

    private fun deg(a: Double) = Math.floorMod(Math.round(a * 1000), 360_000L) / 1000.0
    /** The distance between two angles on the wheel. */
    private fun apart(a: Double, b: Double) = abs(((a - b) % 360 + 540) % 360 - 180)

    @Test fun sun() {
        assertEquals(0.0, Lunisolar.sun(true, 0.0), 1e-9)     // netz: rising, at the right
        assertEquals(90.0, Lunisolar.sun(true, 6.0), 1e-9)    // chatzot: at the top
        assertEquals(180.0, Lunisolar.sun(true, 12.0), 1e-9)  // shkia: setting, at the left
        assertEquals(270.0, Lunisolar.sun(false, 6.0), 1e-9)  // chatzot halayla: below
        for (h in 0 until 12) { assertTrue(Lunisolar.up(Lunisolar.sun(true, h + 0.5))); assertFalse(Lunisolar.up(Lunisolar.sun(false, h + 0.5))) }
    }

    /** Through a month, a moment each day: the moon is where the sky has it. */
    @Test fun aMonth() {
        for (k in 1..29) {
            val p = k / 29.53
            // At shkia the waxing moon is up, the waning one not yet risen.
            assertEquals("shkia, phase $p", p < 0.5, Lunisolar.up(Lunisolar.moon(180.0, p)))
            // At midnight: up from the first quarter to the last.
            assertEquals("midnight, phase $p", p > 0.25 && p < 0.75, Lunisolar.up(Lunisolar.moon(270.0, p)))
            // At netz: the waning moon is still up, the waxing one not yet risen.
            assertEquals("netz, phase $p", p > 0.5, Lunisolar.up(Lunisolar.moon(0.0, p)))
        }
        assertEquals(90.0, deg(Lunisolar.moon(180.0, 0.25)), 1e-9)   // the first quarter, high at shkia
        assertEquals(90.0, deg(Lunisolar.moon(270.0, 0.5)), 1e-9)    // the full moon, high at midnight
        assertEquals(90.0, deg(Lunisolar.moon(0.0, 0.75)), 1e-9)     // the last quarter, high at netz
        assertEquals(0.0, deg(Lunisolar.moon(0.0, 0.0)), 1e-9)       // the new moon rises with the sun
    }

    /** The phase against eclipses (the moon is exactly new at a solar one, full at a lunar one); the mean moon may stray half a day. */
    @Test fun phaseAgainstEclipses() {
        fun phase(s: String) = Zmanim.moonPhase(Instant.parse(s).toEpochMilli())
        fun near(want: Double, got: Double) = assertTrue("$got, not $want", apart(want * 360, got * 360) < 0.03 * 360)
        near(0.0, phase("2017-08-21T18:30:00Z"))
        near(0.0, phase("2024-04-08T18:21:00Z"))
        near(0.5, phase("2022-11-08T11:02:00Z"))
        near(0.5, phase("2025-03-14T06:55:00Z"))
    }

    /** The real clock, in Jerusalem: the full moon of 24 December 2026 near the top at chatzot halayla, below at noon. */
    @Test fun inJerusalem() {
        val (lat, lon) = JERUSALEM
        fun moonAt(s: String): Double {
            val t = Instant.parse(s).toEpochMilli()
            val n = Zmanim.now(t, lat, lon)!!
            return Lunisolar.moon(Lunisolar.sun(n), Zmanim.moonPhase(t))
        }
        assertTrue(apart(90.0, moonAt("2026-12-23T21:40:00Z")) < 20)   // about midnight (UTC+2)
        assertFalse(Lunisolar.up(moonAt("2026-12-24T09:40:00Z")))      // noon
        // A week on, the last quarter: risen by about midnight, high at netz.
        assertTrue(Lunisolar.up(moonAt("2026-12-31T04:30:00Z")))
        assertFalse(Lunisolar.up(moonAt("2026-12-31T15:00:00Z")))    // afternoon: not yet risen
    }
}
