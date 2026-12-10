package io.github.pelmeniboiler.shaon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalendarTest {
    private val jlm = Place.JERUSALEM
    private val ny = Place(40.71, -74.01, "America/New_York", true)

    @Test fun yomTovIsOneDayInIsraelTwoOutside() {
        // 15 Nisan 5787 is 22 April 2027.
        assertTrue(HebrewDate(jlm).yomTov(LocalDate.of(2027, 4, 22)))
        assertFalse(HebrewDate(jlm).yomTov(LocalDate.of(2027, 4, 23)))
        assertTrue(HebrewDate(ny).yomTov(LocalDate.of(2027, 4, 23)))
        // Rosh Hashana is two days everywhere: 1–2 Tishrei 5788, 2–3 October 2027.
        assertTrue(HebrewDate(jlm).yomTov(LocalDate.of(2027, 10, 3)))
    }

    @Test fun shabbatMevarchimFindsTheComingMonth() {
        // Rosh Chodesh Tevet 5787: 30 Kislev and 1 Tevet, 10–11 December 2026; Mevarchim was Shabbat 5 December.
        assertEquals(LocalDate.of(2026, 12, 11), HebrewDate(jlm).mevarchim(LocalDate.of(2026, 12, 5)))
        assertNull(HebrewDate(jlm).mevarchim(LocalDate.of(2026, 12, 12)))
        // Rosh Chodesh Shevat is itself Shabbat, 9 January 2027: it was blessed the Shabbat before.
        assertEquals(LocalDate.of(2027, 1, 9), HebrewDate(jlm).mevarchim(LocalDate.of(2027, 1, 2)))
        assertNull(HebrewDate(jlm).mevarchim(LocalDate.of(2027, 1, 9)))
        // Not before Tishrei: Shabbat 4 September 2027 is in Elul.
        assertNull(HebrewDate(jlm).mevarchim(LocalDate.of(2027, 9, 4)))
    }

    @Test fun theTorahDayBeginsAtShkia() {
        val cal = HebrewDate(jlm)
        val fridayNight = Instant.parse("2026-12-11T16:00:00Z").toEpochMilli() // 18:00 in Jerusalem
        assertEquals(LocalDate.of(2026, 12, 12), cal.torahDay(fridayNight))
    }

    @Test fun eventsKeepShabbatQuiet() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Prefs.of(app).edit().clear().putBoolean("hours", true).apply()
        val ev = Events(jlm, Prefs.Settings(app))
        val from = Instant.parse("2026-12-10T00:00:00Z").toEpochMilli()
        val all = ev.between(from, from + 4 * Zmanim.DAY_MS)
        val candles = all.filterIsInstance<Event.Candles>()
        assertEquals(1, candles.size)
        // Jerusalem: 40 minutes before shkia on Friday 11 December.
        assertEquals(40 * 60_000L, candles[0].shkia - candles[0].at)
        val shabbat = ev.quietSpans(from, from + 4 * Zmanim.DAY_MS).single()
        assertTrue(all.none { it !is Event.Candles && it.at in shabbat })
        assertTrue(all.any { it is Event.Hour && it.at > shabbat.last })
        assertNotNull(all.firstOrNull { it is Event.Zman && it.zman == Zmanim.Zman.SHEMA })
    }

    @Test fun announcementsKeepShabbatToo() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Prefs.of(app).edit().clear().apply()
        val ev = Events(jlm, Prefs.Settings(app))
        val from = Instant.parse("2026-12-10T00:00:00Z").toEpochMilli()
        val all = ev.between(from, from + 12 * Zmanim.DAY_MS)
        val quiet = ev.quietSpans(from, from + 12 * Zmanim.DAY_MS)
        val ann = all.filterIsInstance<Event.Announce>()
        assertTrue(ann.none { a -> quiet.any { a.at in it } })
        // The eighth light, on Friday, before Shabbat.
        assertTrue(ann.any { it.id == 13 && it.title.contains("8") && it.at < quiet[0].first })
        // The Tenth of Tevet is on Yom Rishon, 20 December: told on Friday, and over on Sunday night.
        assertTrue(ann.any { it.id == 10 && it.at > quiet[0].last && it.at < quiet[1].first })
        assertTrue(ann.any { it.id == 11 && Instant.ofEpochMilli(it.at).toString().startsWith("2026-12-20") })
    }

    @Test fun theOmerAfterShabbatIsCountedAtHavdalah() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Prefs.of(app).edit().clear().apply()
        val ev = Events(jlm, Prefs.Settings(app))
        val from = Instant.parse("2027-05-05T00:00:00Z").toEpochMilli()
        val omer = ev.between(from, from + 5 * Zmanim.DAY_MS).filterIsInstance<Event.Announce>().filter { it.id == 12 }
        val quiet = ev.quietSpans(from, from + 5 * Zmanim.DAY_MS).single()
        // Thursday's and Motzaei Shabbat's counts; Friday night's falls in Shabbat and is not sent.
        assertEquals(listOf(true, false), listOf(omer.any { it.at < quiet.first }, omer.any { it.at in quiet }))
        assertTrue(omer.any { it.at == quiet.last + 60_000L })
        assertEquals(1, omer.count { it.at > quiet.first && it.at < quiet.last + 3_600_000L })
    }
}
