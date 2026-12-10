package io.github.pelmeniboiler.shaon

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The luach's announcements: a fast tomorrow (and when it begins and ends), the fast's end, the
 * Omer each night, Chanukah's lights, what a special day adds to the tefila, the change of the
 * seasons' words, and Erev Pesach's chametz. Shabbat and Yom Tov keep their quiet (Events): what
 * belongs to that night is sent at havdalah instead, the rest not at all.
 */
object Announce {
    /** Tzeit for a fast's end: 25 minutes after shkia, on the side of caution. */
    const val FAST_END_MIN = 25
    /** Alot hashachar: 72 minutes before netz. */
    const val ALOT_MIN = 72

    fun fastName(f: Day.Fast, he: Boolean) = when (f) {
        Day.Fast.GEDALIAH -> if (he) "צום גדליה" else "the Fast of Gedaliah"
        Day.Fast.TEVET -> if (he) "עשרה בטבת" else "the Tenth of Tevet"
        Day.Fast.ESTHER -> if (he) "תענית אסתר" else "the Fast of Esther"
        Day.Fast.TAMUZ -> if (he) "שבעה עשר בתמוז" else "the Seventeenth of Tammuz"
        Day.Fast.AV -> if (he) "תשעה באב" else "Tisha B'Av"
    }

    fun events(place: Place, candleMin: Int, from: LocalDate, to: LocalDate): List<Event.Announce> {
        val he = Lang.hebrew()
        val zone = ZoneId.of(place.tz)
        val hm = DateTimeFormatter.ofPattern("HH:mm")
        fun t(ms: Long) = "⁦" + Instant.ofEpochMilli(ms).atZone(zone).format(hm) + "⁩"
        fun noon(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        fun sun(d: LocalDate) = Zmanim.sunTimes(noon(d), place.lat, place.lon)
        fun day(d: LocalDate) = Day(d, place.israel, place.jerusalem)
        val out = mutableListOf<Event.Announce>()
        fun add(at: Long, id: Int, en: Pair<String, String>, hebrew: Pair<String, String>, defer: Boolean = false) {
            val (title, text) = if (he) hebrew else en
            out += Event.Announce(at, id, title, text, defer)
        }

        var d = from
        while (!d.isAfter(to)) {
            val s = sun(d); val s1 = sun(d.plusDays(1))
            if (s != null && s1 != null) {
                val today = day(d); val tomorrow = day(d.plusDays(1))
                val plag = Zmanim.Zman.PLAG.at(s); val chatzot = Zmanim.Zman.CHATZOT.at(s)
                val tzeit = s.sunset + FAST_END_MIN * 60_000L

                // Tomorrow's fast. A minor fast runs from alot to tzeit; Tisha B'Av from tonight's shkia.
                tomorrow.fast?.let { f ->
                    val name = fastName(f, he)
                    val end = t(s1.sunset + FAST_END_MIN * 60_000L)
                    if (f == Day.Fast.AV) {
                        // Postponed to Sunday: it begins as Shabbat ends, so it is told on Friday.
                        val at = if (today.shabbat) Zmanim.Zman.CHATZOT.at(sun(d.minusDays(1)) ?: s) else chatzot
                        val begins = if (today.shabbat) "on Motzaei Shabbat, at shkia ${t(s.sunset)} (eat before Shabbat ends)" else "at shkia tonight, ${t(s.sunset)}"
                        val beginsHe = if (today.shabbat) "במוצאי שבת, בשקיעה ${t(s.sunset)}" else "הערב בשקיעה, ${t(s.sunset)}"
                        add(at, 10, "Tisha B'Av: a fast" to "The fast begins $begins and ends at tzeit tomorrow, about $end.",
                            "תשעה באב: תענית" to "הצום מתחיל $beginsHe ומסתיים בצאת הכוכבים מחר, בערך $end.")
                    } else {
                        val alot = t(s1.sunrise - ALOT_MIN * 60_000L)
                        // The eve is Shabbat or Yom Tov (the fast on Yom Rishon): told before it, at the last weekday's chatzot.
                        var eve = d; while (day(eve).let { it.shabbat || it.yomTov }) eve = eve.minusDays(1)
                        if (eve == d) add(plag, 10, "Tomorrow is a fast day: $name" to "From alot hashachar, $alot, until tzeit, about $end. Eat and drink before alot.",
                            "מחר תענית: $name" to "מעלות השחר, $alot, עד צאת הכוכבים, בערך $end.")
                        else {
                            val wd = HebrewDate.weekday(tomorrow.dow, if (he) "he" else "en")
                            add(Zmanim.Zman.CHATZOT.at(sun(eve) ?: s), 10, "A fast on $wd: $name" to "From alot hashachar, $alot, until tzeit, about $end. Eat and drink before alot.",
                                "תענית ב$wd: $name" to "מעלות השחר, $alot, עד צאת הכוכבים, בערך $end.")
                        }
                    }
                }
                // Erev Yom Kippur: when the fast begins (the candle lighting comes too).
                if (today.m == Heb.TISHREI && today.d == 9)
                    add(chatzot, 10, "Yom Kippur begins tonight" to "Finish eating before shkia, ${t(s.sunset)}; candle lighting ${t(s.sunset - candleMin * 60_000L)}.",
                        "יום כיפור מתחיל הערב" to "סעודה מפסקת לפני השקיעה, ${t(s.sunset)}; הדלקת נרות ${t(s.sunset - candleMin * 60_000L)}.")
                // Today's fast is over.
                today.fast?.let { f ->
                    add(tzeit, 11, "The fast is over" to "${fastName(f, false).replaceFirstChar { it.uppercase() }} ends: tzeit, ${t(tzeit)}.",
                        "הצום הסתיים" to "${fastName(f, true)}: צאת הכוכבים, ${t(tzeit)}.")
                }
                // Tonight's count of the Omer (after Shabbat or Yom Tov: at havdalah).
                if (tomorrow.omer > 0) {
                    val n = tomorrow.omer
                    val w = n / 7; val r = n % 7
                    val weeks = if (w == 0) "" else " ($w ${if (w == 1) "week" else "weeks"}${if (r > 0) " and $r ${if (r == 1) "day" else "days"}" else ""})"
                    add(tzeit, 12, "Sefirat HaOmer" to "Tonight is day $n of the Omer$weeks.",
                        "ספירת העומר" to "הלילה יום $n לעומר.", defer = true)
                }
                // Chanukah's lights tonight; on Friday before Shabbat's candles, on Motzaei Shabbat after havdalah.
                if (tomorrow.chanukah > 0) {
                    val n = tomorrow.chanukah
                    val at = if (today.erevShabbat) s.sunset - (candleMin + 20) * 60_000L else s.sunset - 10 * 60_000L
                    add(at, 13, "Chanukah: night $n" to "Light $n ${if (n == 1) "candle" else "candles"} tonight${if (today.erevShabbat) ", before Shabbat's candles (by ${t(s.sunset - candleMin * 60_000L)})" else ""}.",
                        "חנוכה: לילה $n" to "מדליקים הערב $n נרות${if (today.erevShabbat) ", לפני נרות שבת" else ""}.", defer = true)
                }
                // Purim tonight.
                if (tomorrow.purim)
                    add(plag, 17, "Purim begins tonight" to "The Megillah tonight and tomorrow; mishloach manot, matanot la'evyonim and the seuda tomorrow.",
                        "פורים מתחיל הערב" to "מקרא מגילה בלילה ובבוקר; משלוח מנות, מתנות לאביונים וסעודה מחר.", defer = true)
                // What today adds to the tefila, at netz.
                if (!today.shabbat && !today.yomTov && (today.roshChodesh || today.chanukah > 0 || today.purim ||
                        today.cholHamoed || today.fast != null || today.ayt)) {
                    val c = Ctx(today, Service.SHACHARIT, minyan = false, woman = true)
                    val notes = Rules.notes(c, he)
                    val head = notes.takeWhile { !it.startsWith("Mor") && !it.startsWith("Mash") && !it.startsWith("מוריד") && !it.startsWith("משיב") }
                    val tail = notes.drop(head.size + 2).filter { it != "Tachanun" && it != "תחנון" }
                    if (head.isNotEmpty()) add(s.sunrise, 14, ("Today: " + head.joinToString(", ")) to tail.joinToString(" · "),
                        ("היום: " + head.joinToString(", ")) to tail.joinToString(" · "))
                }
                // The seasons' words.
                if (!today.talUmatar && tomorrow.talUmatar)
                    add(s.sunset, 15, "From Maariv tonight: Tal umatar" to "In the ninth blessing, say \"veten tal umatar livracha\" until Pesach.",
                        "מערבית הערב: טל ומטר" to "בברכת השנים אומרים \"ותן טל ומטר לברכה\" עד פסח.")
                if (today.hoshanaRabba)
                    add(chatzot, 15, "From Musaf of Shemini Atzeret: Mashiv haruach" to "Say \"mashiv haruach umorid hageshem\" until Pesach.",
                        "ממוסף שמיני עצרת: משיב הרוח" to "אומרים \"משיב הרוח ומוריד הגשם\" עד פסח.")
                // Erev Pesach: chametz by the end of the 4th hour, burnt by the end of the 5th.
                if (today.m == Heb.NISAN && today.d == 14 && !today.shabbat) {
                    val h = (s.sunset - s.sunrise) / 12
                    add(s.sunrise, 16, "Erev Pesach" to "Stop eating chametz by ${t(s.sunrise + 4 * h)}; burn and nullify it by ${t(s.sunrise + 5 * h)}. From Musaf tomorrow: Morid hatal.",
                        "ערב פסח" to "סוף זמן אכילת חמץ ${t(s.sunrise + 4 * h)}; שריפה וביטול עד ${t(s.sunrise + 5 * h)}. ממוסף מחר: מוריד הטל.")
                }
            }
            d = d.plusDays(1)
        }
        return out
    }
}
