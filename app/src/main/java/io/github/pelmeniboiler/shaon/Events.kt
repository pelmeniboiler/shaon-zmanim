package io.github.pelmeniboiler.shaon

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the app may notify about, and when. */
sealed class Event(val at: Long) {
    /** A named zman, [lead] minutes before it. */
    class Zman(at: Long, val zman: Zmanim.Zman, val zmanAt: Long, val lead: Int) : Event(at)
    /** A sha'ah zmanit begins. [chime]: notify; otherwise only the ongoing clock is redrawn. */
    class Hour(at: Long, val hour: Int, val day: Boolean, val chime: Boolean) : Event(at)
    /** Candle lighting before Shabbat or Yom Tov; with the molad if Shabbat is Mevarchim. */
    class Candles(at: Long, val shkia: Long, val shabbat: Boolean, val molad: Zmanim.Molad?, val month: String?) : Event(at)
}

class Events(private val place: Place, private val s: Prefs.Settings) {
    private val cal = HebrewDate(place)
    private val zone = ZoneId.of(place.tz)

    private fun shkia(d: LocalDate) = Zmanim.sunTimes(cal.noon(d), place.lat, place.lon)?.sunset

    /** Shabbat and Yom Tov, from candle lighting to [havdalah] minutes after the last day's shkia. */
    fun quietSpans(from: Long, to: Long): List<LongRange> {
        val out = mutableListOf<LongRange>()
        var d = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(3)
        val last = Instant.ofEpochMilli(to).atZone(zone).toLocalDate().plusDays(1)
        while (!d.isAfter(last)) {
            if (!cal.restDay(d) && cal.restDay(d.plusDays(1))) {
                val start = shkia(d)?.minus(s.candleMinutes(place) * 60_000L)
                var e = d.plusDays(1)
                while (cal.restDay(e.plusDays(1))) e = e.plusDays(1)
                val end = shkia(e)?.plus(s.havdalah * 60_000L)
                if (start != null && end != null) out += start..end
                d = e
            }
            d = d.plusDays(1)
        }
        return out
    }

    fun quietAt(t: Long) = s.quiet && quietSpans(t, t).any { t in it }

    /** Every event in [from, to), in order, with the quiet of Shabbat and Yom Tov kept. */
    fun between(from: Long, to: Long): List<Event> {
        val out = mutableListOf<Event>()
        var d = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1)
        val last = Instant.ofEpochMilli(to).atZone(zone).toLocalDate().plusDays(1)
        while (!d.isAfter(last)) {
            val sun = Zmanim.sunTimes(cal.noon(d), place.lat, place.lon)
            if (sun != null) {
                for (z in Zmanim.Zman.entries) if (s.zman(z)) {
                    val zt = z.at(sun)
                    out += Event.Zman(zt - s.lead * 60_000L, z, zt, s.lead)
                }
                if (s.candles && !cal.restDay(d) && cal.restDay(d.plusDays(1))) {
                    val sat = d.plusDays(1)
                    val first = if (s.molad) cal.mevarchim(sat) else null
                    val molad = first?.let { Zmanim.nearestMolad(cal.noon(it)) }
                    out += Event.Candles(sun.sunset - s.candleMinutes(place) * 60_000L, sun.sunset,
                        cal.shabbat(sat), molad, first?.let { cal.monthName(it) })
                }
            }
            d = d.plusDays(1)
        }
        if (s.hours || s.ongoing) for (h in Zmanim.hourStarts(from, to, place.lat, place.lon))
            out += Event.Hour(h.at, h.hour, h.day, s.hours)
        val quiet = if (s.quiet) quietSpans(from, to) else emptyList()
        return out.filter { it.at in from until to }.mapNotNull { e ->
            when {
                e is Event.Candles || quiet.none { e.at in it } -> e
                // On Shabbat and Yom Tov the ongoing clock still turns, silently; nothing else is sent.
                e is Event.Hour && s.ongoing -> Event.Hour(e.at, e.hour, e.day, false)
                else -> null
            }
        }.sortedBy { it.at }
    }
}
