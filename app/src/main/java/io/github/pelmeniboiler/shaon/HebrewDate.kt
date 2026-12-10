package io.github.pelmeniboiler.shaon

import android.icu.text.SimpleDateFormat
import android.icu.util.HebrewCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Hebrew calendar (ICU, as the site's Intl hebrew calendar), weekdays as the site names
 * them, Yom Tov and Shabbat Mevarchim. The Torah day begins at sunset.
 */
class HebrewDate(private val place: Place) {
    private val zone: ZoneId = ZoneId.of(place.tz)

    private fun lang(): String = Lang.current()

    /** The civil date whose daytime the Hebrew day [t] falls in (after shkia: tomorrow). */
    fun torahDay(t: Long): LocalDate {
        val civil = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val sun = Zmanim.sunTimes(noon(civil), place.lat, place.lon)
        return if (sun != null && t >= sun.sunset) civil.plusDays(1) else civil
    }

    fun noon(d: LocalDate): Long = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    fun calendar(d: LocalDate): HebrewCalendar =
        HebrewCalendar(TimeZone.getTimeZone(place.tz)).apply { timeInMillis = noon(d) }

    /** "Yom Sheni, 19 Kislev 5787": the weekday and the date, in the interface language. */
    fun format(t: Long): String {
        val d = torahDay(t)
        val l = lang()
        val fmt = SimpleDateFormat("d MMMM y", ULocale("$l@calendar=hebrew"))
        fmt.timeZone = TimeZone.getTimeZone(place.tz)
        return "${weekday(d.dayOfWeek.value % 7, l)}, ${fmt.format(java.util.Date(noon(d)))}"
    }

    fun monthName(d: LocalDate): String {
        val fmt = SimpleDateFormat("MMMM", ULocale("${lang()}@calendar=hebrew"))
        fmt.timeZone = TimeZone.getTimeZone(place.tz)
        return fmt.format(java.util.Date(noon(d)))
    }

    /** Is [d] a day of Yom Tov (one day in Israel, two outside, as the place decides)? */
    fun yomTov(d: LocalDate): Boolean {
        val c = calendar(d)
        val m = c.get(HebrewCalendar.MONTH)
        val day = c.get(HebrewCalendar.DAY_OF_MONTH)
        val israel = place.israel
        return when (m) {
            HebrewCalendar.TISHRI -> day == 1 || day == 2 || day == 10 || day == 15 || day == 22 ||
                (!israel && (day == 16 || day == 23))
            HebrewCalendar.NISAN -> day == 15 || day == 21 || (!israel && (day == 16 || day == 22))
            HebrewCalendar.SIVAN -> day == 6 || (!israel && day == 7)
            else -> false
        }
    }

    fun shabbat(d: LocalDate) = d.dayOfWeek.value == 6
    fun restDay(d: LocalDate) = shabbat(d) || yomTov(d)

    /**
     * If Shabbat [d] is Mevarchim (a Rosh Chodesh in the week after it; not before Tishrei),
     * the first day of the coming month.
     */
    fun mevarchim(d: LocalDate): LocalDate? {
        if (!shabbat(d)) return null
        val c = calendar(d)
        if (c.get(HebrewCalendar.MONTH) == HebrewCalendar.ELUL) return null
        val day = c.get(HebrewCalendar.DAY_OF_MONTH)
        val len = c.getActualMaximum(HebrewCalendar.DAY_OF_MONTH)
        val toFirst = len - day + 1
        val toRoshChodesh = if (len == 30) 30 - day else toFirst
        return if (toRoshChodesh in 1..7) d.plusDays(toFirst.toLong()) else null
    }

    companion object {
        private val YOM = mapOf(
            "en" to listOf("Yom Rishon", "Yom Sheni", "Yom Shlishi", "Yom Revii", "Yom Chamishi", "Yom Shishi", "Shabbat"),
            "he" to listOf("יום ראשון", "יום שני", "יום שלישי", "יום רביעי", "יום חמישי", "יום שישי", "שבת"),
            "ru" to listOf("Йом Ришон", "Йом Шени", "Йом Шлиши", "Йом Ревии", "Йом Хамиши", "Йом Шиши", "Шаббат"),
            "de" to listOf("Jom Rischon", "Jom Scheni", "Jom Schlischi", "Jom Rewi’i", "Jom Chamischi", "Jom Schischi", "Schabbat"),
            "ja" to listOf("ヨム・リショーン", "ヨム・シェニー", "ヨム・シュリシー", "ヨム・レヴィイー", "ヨム・ハミシー", "ヨム・シシー", "シャバット"),
        )
        /** [dow]: 0 = Yom Rishon. Never "Sunday". */
        fun weekday(dow: Int, lang: String = Lang.current()) = (YOM[lang] ?: YOM.getValue("en"))[dow]
    }
}

object Lang {
    fun current(): String {
        val l = java.util.Locale.getDefault().language
        val norm = if (l == "iw") "he" else l
        return if (norm in setOf("en", "he", "ru", "de", "ja")) norm else "en"
    }
    fun hebrew() = current() == "he"
}
