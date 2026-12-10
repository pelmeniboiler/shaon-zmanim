package io.github.pelmeniboiler.shaon

import java.time.LocalDate

/**
 * The Hebrew calendar, worked out here (the arithmetic of the fixed calendar, as Reingold and
 * Dershowitz set it out), so the luach needs nothing from the system and its tests run anywhere.
 * Months are numbered from Nisan: Nisan 1 … Elul 6, Tishrei 7 … Adar 12, Adar II 13.
 */
object Heb {
    const val NISAN = 1; const val IYAR = 2; const val SIVAN = 3; const val TAMUZ = 4; const val AV = 5
    const val ELUL = 6; const val TISHREI = 7; const val CHESHVAN = 8; const val KISLEV = 9; const val TEVET = 10
    const val SHEVAT = 11; const val ADAR = 12; const val ADAR_II = 13

    data class Date(val year: Int, val month: Int, val day: Int)

    /** The fixed day number (days from 1 January of year 1, proleptic Gregorian) of 1 Tishrei of year 1. */
    private const val EPOCH = -1373427L
    private const val RD_1970 = 719163L

    fun leap(y: Int) = Math.floorMod(7 * y + 1, 19) < 7
    fun lastMonth(y: Int) = if (leap(y)) ADAR_II else ADAR

    private fun elapsed(y: Int): Long {
        val months = Math.floorDiv(235L * y - 234, 19L)
        val parts = 12084 + 13753 * months
        val day = 29 * months + Math.floorDiv(parts, 25920L)
        return if (Math.floorMod(3 * (day + 1), 7L) < 3) day + 1 else day
    }

    private fun correction(y: Int): Int {
        val ny0 = elapsed(y - 1); val ny1 = elapsed(y); val ny2 = elapsed(y + 1)
        return when { ny2 - ny1 == 356L -> 2; ny1 - ny0 == 382L -> 1; else -> 0 }
    }

    fun newYear(y: Int): Long = EPOCH + elapsed(y) + correction(y)
    fun yearLength(y: Int) = (newYear(y + 1) - newYear(y)).toInt()

    fun monthLength(y: Int, m: Int): Int = when {
        m == IYAR || m == TAMUZ || m == ELUL || m == TEVET || m == ADAR_II -> 29
        m == ADAR && !leap(y) -> 29
        m == CHESHVAN && yearLength(y) % 10 != 5 -> 29
        m == KISLEV && yearLength(y) % 10 == 3 -> 29
        else -> 30
    }

    fun fixed(y: Int, m: Int, d: Int): Long {
        var f = newYear(y) + d - 1
        if (m < TISHREI) {
            for (mm in TISHREI..lastMonth(y)) f += monthLength(y, mm)
            for (mm in NISAN until m) f += monthLength(y, mm)
        } else for (mm in TISHREI until m) f += monthLength(y, mm)
        return f
    }

    fun fixed(d: LocalDate): Long = d.toEpochDay() + RD_1970
    fun civil(fixed: Long): LocalDate = LocalDate.ofEpochDay(fixed - RD_1970)

    fun of(fixed: Long): Date {
        var y = ((fixed - EPOCH) * 98496 / 35975351).toInt() + 1
        while (newYear(y) > fixed) y--
        while (newYear(y + 1) <= fixed) y++
        var m = if (fixed < fixed(y, NISAN, 1)) TISHREI else NISAN
        while (fixed > fixed(y, m, monthLength(y, m))) m++
        return Date(y, m, (fixed - fixed(y, m, 1) + 1).toInt())
    }

    fun of(d: LocalDate): Date = of(fixed(d))
}

/**
 * What a weekday asks of the siddur (Nusach Sefard): the Torah day whose daytime is [date], in or
 * out of Israel, in Jerusalem (Shushan Purim) or not. Maariv belongs to the next Torah day: give
 * it that day. Customs where they differ are those the Metsudah Siddur Sefard prints.
 */
class Day(val date: LocalDate, val israel: Boolean, val jerusalem: Boolean = false) {
    enum class Fast { GEDALIAH, TEVET, ESTHER, TAMUZ, AV }
    enum class Hallel { NONE, HALF, FULL }

    val fixed = Heb.fixed(date)
    val heb = Heb.of(fixed)
    val y = heb.year; val m = heb.month; val d = heb.day
    /** 0 = Yom Rishon … 6 = Shabbat. */
    val dow = date.dayOfWeek.value % 7
    val leap = Heb.leap(y)
    /** The Adar of Purim: Adar II in a leap year. */
    private val adar = if (leap) Heb.ADAR_II else Heb.ADAR

    val shabbat = dow == 6
    val roshChodesh = d == 30 || (d == 1 && m != Heb.TISHREI)
    val roshHashana = m == Heb.TISHREI && d <= 2
    val yomKippur = m == Heb.TISHREI && d == 10
    val yomTov = when (m) {
        Heb.TISHREI -> d == 1 || d == 2 || d == 10 || d == 15 || d == 22 || (!israel && (d == 16 || d == 23))
        Heb.NISAN -> d == 15 || d == 21 || (!israel && (d == 16 || d == 22))
        Heb.SIVAN -> d == 6 || (!israel && d == 7)
        else -> false
    }
    val pesachCholHamoed = m == Heb.NISAN && d in (if (israel) 16 else 17)..20
    val sukkotCholHamoed = m == Heb.TISHREI && d in (if (israel) 16 else 17)..21
    val cholHamoed = pesachCholHamoed || sukkotCholHamoed
    val hoshanaRabba = m == Heb.TISHREI && d == 21
    /** The day of Chanukah, 1 to 8, or 0. */
    val chanukah = (fixed - Heb.fixed(y, Heb.KISLEV, 25) + 1).let { if (it in 1..8) it.toInt() else 0 }
    /** Purim here: the 15th in Jerusalem, the 14th elsewhere. */
    val purim = m == adar && d == (if (jerusalem) 15 else 14)
    private val purimDays = m == adar && (d == 14 || d == 15)
    val purimKatan = leap && m == Heb.ADAR && (d == 14 || d == 15)
    val fast: Fast? = when {
        m == Heb.TISHREI && ((d == 3 && dow != 6) || (d == 4 && dow == 0)) -> Fast.GEDALIAH
        m == Heb.TEVET && d == 10 -> Fast.TEVET
        m == adar && ((d == 13 && dow != 6) || (d == 11 && dow == 4)) -> Fast.ESTHER
        m == Heb.TAMUZ && ((d == 17 && dow != 6) || (d == 18 && dow == 0)) -> Fast.TAMUZ
        m == Heb.AV && ((d == 9 && dow != 6) || (d == 10 && dow == 0)) -> Fast.AV
        else -> null
    }
    val tishaBav = fast == Fast.AV
    /** Aseret Yemei Teshuva. */
    val ayt = m == Heb.TISHREI && d <= 10
    /** Morid hatal (summer) rather than mashiv haruach: from Pesach to Shemini Atzeret. */
    val summer = (m == Heb.NISAN && d >= 15) || m in Heb.IYAR..Heb.ELUL || (m == Heb.TISHREI && d <= 22)
    /** Tal umatar: in Israel from 7 Cheshvan, elsewhere from Maariv of 4 December (5 December before a civil leap year), until Pesach. */
    val talUmatar: Boolean = when {
        !(m in Heb.CHESHVAN..Heb.ADAR_II || (m == Heb.NISAN && d <= 14)) -> false
        israel -> !(m == Heb.CHESHVAN && d < 7)
        date.monthValue in 9..12 -> date >= LocalDate.of(date.year, 12, if (java.time.Year.isLeap(date.year + 1L)) 6 else 5)
        else -> true
    }
    /** The day of the Omer counted at this day's Maariv (its eve), 1 to 49, or 0. */
    val omer = (fixed - Heb.fixed(y, Heb.NISAN, 16) + 1).let { if (it in 1..49) it.toInt() else 0 }

    /** Tachanun at Shacharit (and Mincha, unless tomorrow drops it: [tachanunMincha]). */
    val tachanun = !shabbat && !yomTov && !roshChodesh && !cholHamoed && m != Heb.NISAN &&
        !(m == Heb.IYAR && (d == 14 || d == 18)) && !(m == Heb.SIVAN && d <= 12) && !tishaBav &&
        !(m == Heb.AV && d == 15) && !(m == Heb.ELUL && d == 29) && !(m == Heb.TISHREI && (d == 9 || d >= 11)) &&
        chanukah == 0 && !(m == Heb.SHEVAT && d == 15) && !purimDays && !purimKatan

    fun next() = Day(date.plusDays(1), israel, jerusalem)

    /** No Tachanun at Mincha on Friday, or before a day without it (except Erev Rosh Hashana and Erev Yom Kippur). */
    fun tachanunMincha(): Boolean {
        if (!tachanun || dow == 5) return false
        val n = next()
        return n.tachanun || (n.m == Heb.ELUL && n.d == 29) || (n.m == Heb.TISHREI && n.d == 9)
    }

    private val publicFast = fast != null && fast != Fast.AV
    val avinuMalkeinu = tachanun && (ayt || publicFast)
    fun avinuMalkeinuMincha() = tachanunMincha() && (ayt || publicFast)

    /** Lamnatzeach and Kel erech apayim are left out on these (the siddur's list, and Chol HaMoed). */
    val lamnatzeach = !roshChodesh && chanukah == 0 && !purimDays && !(m == Heb.NISAN && d == 14) &&
        !(m == Heb.TISHREI && d == 9) && !tishaBav && !cholHamoed
    val mondayThursday = dow == 1 || dow == 4
    val torahReading = !shabbat && !yomTov &&
        (mondayThursday || roshChodesh || cholHamoed || chanukah > 0 || purim || fast != null)
    val hallel = when {
        chanukah > 0 || sukkotCholHamoed -> Hallel.FULL
        roshChodesh || pesachCholHamoed -> Hallel.HALF
        else -> Hallel.NONE
    }
    val musaf = roshChodesh || cholHamoed
    val yaalehVeyavo = roshChodesh || cholHamoed
    val alHanissim = chanukah > 0 || purim
    /** Ledavid Hashem ori: from Rosh Chodesh Elul to Hoshana Rabba. */
    val leDavid = m == Heb.ELUL || (m == Heb.TISHREI && d <= 21)
    /** Maariv on this Torah day is Motzaei Shabbat (Atah chonantanu, Havdalah). */
    val motzaeiShabbat = dow == 0
    val erevShabbat = dow == 5
    /** Megillah tonight and this morning. */
    val megillah = purim
}

/**
 * The weekly parsha, in or out of Israel (Irv Bromberg's rules, as pyluach sets them out): each
 * Shabbat of a year in order, skipping those that are Yom Tov or Chol HaMoed, doubling where the
 * year is short. CI checks it against pyluach, Shabbat by Shabbat, 5760–5860.
 */
object Parsha {
    val HE = listOf(
        "בראשית", "נח", "לך לך", "וירא", "חיי שרה", "תולדות", "ויצא", "וישלח", "וישב", "מקץ", "ויגש", "ויחי",
        "שמות", "וארא", "בא", "בשלח", "יתרו", "משפטים", "תרומה", "תצוה", "כי תשא", "ויקהל", "פקודי",
        "ויקרא", "צו", "שמיני", "תזריע", "מצורע", "אחרי מות", "קדושים", "אמור", "בהר", "בחוקותי",
        "במדבר", "נשא", "בהעלותך", "שלח", "קרח", "חקת", "בלק", "פינחס", "מטות", "מסעי",
        "דברים", "ואתחנן", "עקב", "ראה", "שופטים", "כי תצא", "כי תבוא", "נצבים", "וילך", "האזינו", "וזאת הברכה")
    val EN = listOf(
        "Bereshit", "Noach", "Lech Lecha", "Vayera", "Chayei Sarah", "Toldot", "Vayetze", "Vayishlach", "Vayeshev",
        "Miketz", "Vayigash", "Vayechi", "Shemot", "Va'era", "Bo", "Beshalach", "Yitro", "Mishpatim", "Terumah",
        "Tetzaveh", "Ki Tisa", "Vayakhel", "Pekudei", "Vayikra", "Tzav", "Shemini", "Tazria", "Metzora",
        "Acharei Mot", "Kedoshim", "Emor", "Behar", "Bechukotai", "Bamidbar", "Nasso", "Beha'alotcha", "Shelach",
        "Korach", "Chukat", "Balak", "Pinchas", "Matot", "Masei", "Devarim", "Va'etchanan", "Eikev", "Re'eh",
        "Shoftim", "Ki Tetze", "Ki Tavo", "Nitzavim", "Vayelech", "Ha'azinu", "Vezot Haberachah")
    private const val VAYAKHEL = 21; private const val TAZRIA = 26; private const val ACHAREI = 28
    private const val BEHAR = 31; private const val CHUKAT = 38; private const val MATOT = 41; private const val NITZAVIM = 50

    private fun dow(fixed: Long) = Math.floorMod(fixed, 7L).toInt() // 0 Sunday … 6 Shabbat

    private fun noParsha(h: Heb.Date, israel: Boolean): Boolean {
        val md = h.month to h.day
        if (israel && md in setOf(Heb.TISHREI to 23, Heb.NISAN to 22, Heb.SIVAN to 7)) return false
        return (h.month == Heb.TISHREI && (h.day in listOf(1, 2, 10) || h.day in 15..23)) ||
            (h.month == Heb.NISAN && h.day in 15..22) || (h.month == Heb.SIVAN && h.day in 6..7)
    }

    private val tables = HashMap<Pair<Int, Boolean>, Map<Long, List<Int>?>>()

    /** Each Shabbat of year [y] (by its fixed day) and its parsha: one, two, or none. */
    fun table(y: Int, israel: Boolean): Map<Long, List<Int>?> = synchronized(tables) { tables.getOrPut(y to israel) {
        val list = ArrayDeque(listOf(51, 52) + (0 until 52))
        val out = LinkedHashMap<Long, List<Int>?>()
        val leap = Heb.leap(y)
        val pesach = dow(Heb.fixed(y, Heb.NISAN, 15))
        val rh = Heb.newYear(y)
        if (dow(rh) > 3) list.removeFirst()
        var sh = rh + Math.floorMod(6 - dow(rh), 7)
        val end = Heb.newYear(y + 1)
        while (sh < end) {
            if (noParsha(Heb.of(sh), israel)) out[sh] = null
            else {
                val p = list.removeFirst()
                val double = (p == VAYAKHEL && Math.floorDiv(Heb.fixed(y, Heb.NISAN, 14) - sh, 7L) < 3) ||
                    ((p == TAZRIA || p == ACHAREI) && !leap) ||
                    (p == BEHAR && !leap && (!israel || pesach != 6)) ||
                    (p == CHUKAT && !israel && pesach == 4) ||
                    (p == MATOT && Math.floorDiv(Heb.fixed(y, Heb.AV, 9) - sh, 7L) < 2) ||
                    (p == NITZAVIM && dow(Heb.newYear(y + 1)) > 3)
                out[sh] = if (double) listOf(p, list.removeFirst()) else listOf(p)
            }
            sh += 7
        }
        out
    } }

    /** The parsha of the Shabbat on or after [date] (null: that Shabbat is a Yom Tov's). */
    fun of(date: LocalDate, israel: Boolean): List<Int>? {
        val f = Heb.fixed(date); val sh = f + Math.floorMod(6 - dow(f), 7)
        return table(Heb.of(sh).year, israel)[sh]
    }

    /** What Monday, Thursday and Shabbat Mincha read from: the next Shabbat's parsha that has one. */
    fun reading(date: LocalDate, israel: Boolean): Int {
        var d = date
        while (true) { of(d, israel)?.let { return it[0] }; d = d.plusDays(7) }
    }

    fun name(ps: List<Int>, he: Boolean) = ps.joinToString(if (he) "-" else "-") { (if (he) HE else EN)[it] }
}
