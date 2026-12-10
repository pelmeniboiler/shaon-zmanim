package io.github.pelmeniboiler.shaon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ZmanimTest {
    private val jlm = 31.778 to 35.235
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test fun sunTimesMatchTheSite() {
        // The same equations as scripts/zman-clock.js (values from node, 2026-12-10, Jerusalem).
        val sun = Zmanim.sunTimes(at("2026-12-10T10:00:00Z"), jlm.first, jlm.second)!!
        assertEquals(EXPECTED_SUNRISE, sun.sunrise)
        assertEquals(EXPECTED_SUNSET, sun.sunset)
    }

    @Test fun polarNightHasNoPeriod() {
        assertNull(Zmanim.sunTimes(at("2026-12-21T12:00:00Z"), 78.2, 15.6))
    }

    @Test fun hoursRunFromSunriseAndSunset() {
        val sun = Zmanim.sunTimes(at("2026-12-10T10:00:00Z"), jlm.first, jlm.second)!!
        val atRise = Zmanim.now(sun.sunrise + 1000, jlm.first, jlm.second)!!
        assertEquals(0, atRise.hour); assertTrue(atRise.period.day)
        val chatzot = Zmanim.now(Zmanim.Zman.CHATZOT.at(sun) + 1000, jlm.first, jlm.second)!!
        assertEquals(6, chatzot.hour)
        val night = Zmanim.now(sun.sunset + 60_000, jlm.first, jlm.second)!!
        assertEquals(0, night.hour); assertTrue(!night.period.day)
    }

    @Test fun twentyFourHourStartsADay() {
        val from = at("2026-12-10T00:00:00Z")
        val hs = Zmanim.hourStarts(from, from + Zmanim.DAY_MS, jlm.first, jlm.second)
        assertEquals(24, hs.size)
    }

    @Test fun moladOfTevet5787() {
        // The molad nearest 9 December 2026, as the site computes it: Yom Revii, 17h 202ch from 6pm.
        val m = Zmanim.nearestMolad(at("2026-12-09T12:00:00Z"))
        assertNotNull(m)
        assertEquals(EXPECTED_MOLAD, Triple(m.dow, m.hours, m.chalakim))
    }

    companion object {
        // From the site's own functions (scripts/zman-clock.js) run in node for these inputs.
        const val EXPECTED_SUNRISE = 1796876962976L // 2026-12-10T04:29:22.976Z
        const val EXPECTED_SUNSET = 1796913413757L  // 2026-12-10T14:36:53.757Z
        val EXPECTED_MOLAD = Triple(3, 17, 202)
    }
}
