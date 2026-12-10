package io.github.pelmeniboiler.shaon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The luach. Dates checked against the browser's Intl hebrew calendar (2015–2040 agree day for day). */
class LuachTest {
    private fun day(s: String, israel: Boolean = true) = Day(LocalDate.parse(s), israel)

    @Test fun calendar() {
        assertEquals(Heb.Date(5787, Heb.KISLEV, 30), Heb.of(LocalDate.parse("2026-12-10")))
        assertEquals(Heb.Date(5787, Heb.TEVET, 1), Heb.of(LocalDate.parse("2026-12-11")))
        assertEquals(Heb.Date(5787, Heb.ADAR_II, 14), Heb.of(LocalDate.parse("2027-03-23")))
        assertEquals(Heb.Date(5788, Heb.TISHREI, 1), Heb.of(LocalDate.parse("2027-10-02")))
        assertEquals(LocalDate.parse("2027-04-23"), Heb.civil(Heb.fixed(5787, Heb.NISAN, 16)))
        // Round trip, every day of fifty years.
        var f = Heb.fixed(LocalDate.parse("2000-01-01"))
        while (f < Heb.fixed(LocalDate.parse("2050-01-01"))) {
            val h = Heb.of(f); assertEquals(f, Heb.fixed(h.year, h.month, h.day)); f++
        }
    }

    @Test fun roshChodeshTevetInChanukah() {
        val d = day("2026-12-10")
        assertTrue(d.roshChodesh); assertEquals(6, d.chanukah)
        assertEquals(Day.Hallel.FULL, d.hallel); assertTrue(d.musaf); assertTrue(d.yaalehVeyavo); assertTrue(d.alHanissim)
        assertFalse(d.tachanun); assertFalse(d.lamnatzeach); assertTrue(d.torahReading)
        assertFalse(d.summer); assertTrue(d.talUmatar)
        assertEquals(8, day("2026-12-12").chanukah); assertEquals(0, day("2026-12-13").chanukah)
        assertEquals(1, day("2026-12-05").chanukah)
    }

    @Test fun fasts() {
        assertEquals(Day.Fast.TEVET, day("2026-12-20").fast)
        assertEquals(Day.Fast.ESTHER, day("2027-03-22").fast)
        assertEquals(Day.Fast.TAMUZ, day("2027-07-22").fast)
        assertEquals(Day.Fast.AV, day("2027-08-12").fast)
        assertEquals(Day.Fast.GEDALIAH, day("2027-10-04").fast)
        // Postponed and brought forward.
        assertNull(day("2028-03-11").fast); assertEquals(Day.Fast.ESTHER, day("2028-03-09").fast)
        assertNull(day("2028-09-23").fast); assertEquals(Day.Fast.GEDALIAH, day("2028-09-24").fast)
        assertTrue(day("2026-12-20").avinuMalkeinu)
        assertFalse(day("2027-08-12").tachanun); assertFalse(day("2027-08-12").avinuMalkeinu)
    }

    @Test fun purim() {
        assertTrue(day("2027-03-23").purim); assertFalse(day("2027-03-24").purim)
        assertTrue(Day(LocalDate.parse("2027-03-24"), true, jerusalem = true).purim)
        assertTrue(day("2027-02-21").purimKatan); assertFalse(day("2027-02-21").tachanun)
    }

    @Test fun seasons() {
        assertFalse(day("2026-12-04", false).talUmatar); assertTrue(day("2026-12-05", false).talUmatar)
        assertFalse(day("2027-12-05", false).talUmatar); assertTrue(day("2027-12-06", false).talUmatar)
        assertFalse(day("2027-11-06").talUmatar); assertTrue(day("2027-11-07").talUmatar)  // 7 Cheshvan, in Israel
        assertEquals(1, day("2027-04-23").omer); assertEquals(49, day("2027-06-10").omer); assertEquals(0, day("2027-06-11").omer)
        assertTrue(day("2027-05-01").summer)
    }

    @Test fun tachanun() {
        assertTrue(day("2026-12-15").tachanun)                 // Yom Shlishi, 5 Tevet
        assertFalse(day("2026-12-18").tachanunMincha())        // Friday
        assertTrue(day("2027-03-08").tachanun)                 // 29 Adar I: Shacharit yes,
        assertFalse(day("2027-03-08").tachanunMincha())        // Mincha before Rosh Chodesh no
        assertFalse(day("2027-04-08").tachanun)                // Nisan
        assertTrue(day("2027-10-05").tachanun)                 // 4 Tishrei
        assertFalse(day("2027-10-12").tachanun)                // after Yom Kippur
    }

    /** Every Shabbat's parsha, 5760–5860, in and out of Israel, as pyluach has it (tools: parsha.txt). */
    @Test fun parsha() {
        val lines = javaClass.getResourceAsStream("/parsha.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() }
        assertTrue(lines.size > 10_000)
        for (l in lines) {
            val (d, il, p) = l.split(" ")
            val want = if (p == "-") null else p.split(",").map { it.toInt() }
            assertEquals(l, want, Parsha.of(LocalDate.parse(d), il == "1"))
        }
        assertEquals(listOf(9), Parsha.of(LocalDate.parse("2026-12-10"), false))   // Miketz, Shabbat Chanukah
        assertEquals(9, Parsha.reading(LocalDate.parse("2026-12-10"), true))
        assertEquals("Vayakhel-Pekudei", Parsha.name(listOf(21, 22), false))
    }

    /** Each day of Chol HaMoed its own Hoshana, by the weekday Sukkot began. */
    @Test fun hoshanot() {
        // 5786: Sukkot began on Tuesday, 7 October 2025.
        assertEquals(12, Rules.hoshana(day("2025-10-08")))   // Even Shetiyah
        assertEquals(27, Rules.hoshana(day("2025-10-09")))   // E'eroch Shu'i
        assertEquals(32, Rules.hoshana(day("2025-10-10")))   // Kel Lemosha'ot
        assertNull(Rules.hoshana(day("2025-10-11")))         // Shabbat: Om Netzurah
        assertEquals(22, Rules.hoshana(day("2025-10-12")))   // Adon Hamoshi'a
        // 5788: on Shabbat, 16 October 2027; Sunday is Lema'an Amitach.
        assertEquals(7, Rules.hoshana(day("2027-10-17")))
    }

    /** The English in Israeli pronunciation; other words untouched. */
    @Test fun israeli() {
        assertEquals("Blessed are You, Hashem, Hashem's tallit", Israeli.en("Blessed are You, Adonoy, Adonoy's tallis"))
        assertEquals("Hashem, our G-d", Israeli.en("Adonai, our G-d"))
        assertEquals("on Shabbat, the mitzvot", Israeli.en("on Shabbos, the mitzvos"))
        assertEquals("this basis of His", Israeli.en("this basis of His"))
    }

    @Test fun hebNum() {
        assertEquals("ה׳", HebNum.of(5)); assertEquals("ט״ו", HebNum.of(15)); assertEquals("ט״ז", HebNum.of(16))
        assertEquals("כ״א", HebNum.of(21)); assertEquals("ל׳", HebNum.of(30)); assertEquals("תשפ״ז", HebNum.year(5787))
        assertEquals("אדר ב׳", HebNum.month(Heb.ADAR_II, true))
    }

    @Test fun versions() {
        assertTrue(Versions.newer("v0.2.0", "0.1.0"))
        assertTrue(Versions.newer("1.10", "1.9.3"))
        assertFalse(Versions.newer("v0.1.0", "0.1.0"))
        assertFalse(Versions.newer("0.9", "1.0"))
    }
}
