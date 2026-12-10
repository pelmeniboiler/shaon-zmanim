package io.github.pelmeniboiler.shaon

/** Hebrew numerals (gematria, with geresh and gershayim) and the names the dial's wheels carry. */
object HebNum {
    private val ONES = listOf("", "א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט")
    private val TENS = listOf("", "י", "כ", "ל", "מ", "נ", "ס", "ע", "פ", "צ")
    private val HUNDREDS = listOf("", "ק", "ר", "ש", "ת")

    /** The letters of [n] (1 to 999), without marks: 15 and 16 as ט״ו and ט״ז, never the Name. */
    fun letters(n: Int): String {
        var v = n; val b = StringBuilder()
        while (v >= 400) { b.append("ת"); v -= 400 }
        if (v >= 100) { b.append(HUNDREDS[v / 100]); v %= 100 }
        if (v == 15) return b.append("טו").toString()
        if (v == 16) return b.append("טז").toString()
        b.append(TENS[v / 10]).append(ONES[v % 10])
        return b.toString()
    }

    /** With its marks: a geresh after one letter, gershayim before the last of several. */
    fun of(n: Int): String {
        val s = letters(n)
        return if (s.length == 1) s + "׳" else s.dropLast(1) + "״" + s.last()
    }

    /** The year without its thousands, as it is written: תשפ״ז. */
    fun year(y: Int) = of(Math.floorMod(y, 1000))

    /** The month's name, Nisan = 1 (Heb's numbering); in a leap year Adar I and Adar II. */
    fun month(m: Int, leap: Boolean) = when (m) {
        Heb.NISAN -> "ניסן"; Heb.IYAR -> "אייר"; Heb.SIVAN -> "סיוון"; Heb.TAMUZ -> "תמוז"; Heb.AV -> "אב"
        Heb.ELUL -> "אלול"; Heb.TISHREI -> "תשרי"; Heb.CHESHVAN -> "חשוון"; Heb.KISLEV -> "כסלו"; Heb.TEVET -> "טבת"
        Heb.SHEVAT -> "שבט"; Heb.ADAR -> if (leap) "אדר א׳" else "אדר"; else -> "אדר ב׳"
    }

    /** The weekday as the day wheel prints it, 0 = Yom Rishon. */
    val WEEKDAYS = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")
}
