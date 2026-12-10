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

    /** The moon rides the night half: opposite the sun, so never up with it. */
    @Test fun moonOppositeTheSun() {
        for (k in 0 until 96) {
            val sun = Lunisolar.sun(k < 48, (k % 48) / 4.0)
            val moon = Lunisolar.moon(sun)
            assertEquals(180.0, apart(sun, moon), 1e-9)
            assertFalse("both up at step $k", Lunisolar.up(sun) && Lunisolar.up(moon))
        }
        assertEquals(90.0, deg(Lunisolar.moon(Lunisolar.sun(false, 6.0))), 1e-9)   // chatzot halayla: the moon at the top
        assertEquals(0.0, deg(Lunisolar.moon(Lunisolar.sun(true, 12.0))), 1e-9)   // shkia: the moon rising at the right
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

    /** The real clock, in Jerusalem: by day the sun is up and the moon down; by night the other way. */
    @Test fun inJerusalem() {
        val (lat, lon) = JERUSALEM
        for (iso in listOf("2026-12-10T09:40:00Z", "2026-12-23T21:40:00Z", "2026-12-31T04:30:00Z", "2026-12-31T13:00:00Z")) {
            val t = Instant.parse(iso).toEpochMilli()
            val n = Zmanim.now(t, lat, lon)!!
            assertEquals(iso, n.period.day, Lunisolar.up(Lunisolar.sun(n)))
            assertEquals(iso, !n.period.day, Lunisolar.up(Lunisolar.moon(Lunisolar.sun(n))))
        }
    }
}
