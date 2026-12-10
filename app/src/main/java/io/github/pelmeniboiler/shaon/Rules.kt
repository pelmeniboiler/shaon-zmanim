package io.github.pelmeniboiler.shaon

/**
 * Which tefila today, in what order, and which lines of it: the siddur's own rubrics ("on Rosh
 * Chodesh say", "during the Ten Days of Penitence") worked out for [Ctx.day], so the text shows
 * only what is said. Segment numbers are the siddur's lines as fetched (tools/fetch_siddur.py);
 * CI's test checks each rule still lands on the line it means.
 */
enum class Service { SHACHARIT, MINCHA, MAARIV }

class Ctx(val day: Day, val service: Service, val minyan: Boolean, val woman: Boolean) {
    val next by lazy { day.next() }
    val tachanun get() = if (service == Service.MINCHA) day.tachanunMincha() else day.tachanun
    val avinuMalkeinu get() = if (service == Service.MINCHA) day.avinuMalkeinuMincha() else day.avinuMalkeinu
    /** Atah chonantanu: Maariv after Shabbat or Yom Tov. */
    val motzaei by lazy { Day(day.date.minusDays(1), day.israel, day.jerusalem).let { it.shabbat || it.yomTov } && !day.shabbat && !day.yomTov }
    /** Shabbat or Yom Tov: this siddur is for the weekday (the phone is put away). */
    val restDay get() = day.shabbat || day.yomTov
}

class Rule(val from: Int, val to: Int, val show: (Ctx) -> Boolean)

class Step(val file: String, val section: String, val show: (Ctx) -> Boolean = { true })

object Rules {
    private fun r(from: Int, to: Int = from, show: (Ctx) -> Boolean) = Rule(from, to, show)

    private val Ctx.yaaleh get() = day.yaalehVeyavo
    private val Ctx.ayt get() = day.ayt

    /** The Amidah's day-dependent lines; Shacharit's, Mincha's and Maariv's numbering differ. */
    private val AMIDAH_SHACHARIT = listOf(
        r(3, 4) { it.ayt }, r(9, 10) { it.day.summer }, r(11, 12) { !it.day.summer }, r(15, 16) { it.ayt },
        r(19, 32) { it.minyan }, r(35) { !it.ayt }, r(36, 37) { it.ayt },
        r(47) { it.minyan && it.day.fast != null },
        r(55, 56) { !it.day.talUmatar }, r(57, 58) { it.day.talUmatar },
        r(65) { !it.ayt }, r(66, 67) { it.ayt },
        r(83, 84) { it.yaaleh }, r(85) { it.day.roshChodesh }, r(86) { it.day.pesachCholHamoed },
        r(87) { it.day.sukkotCholHamoed }, r(88, 89) { it.yaaleh },
        r(94, 95) { it.minyan },
        r(96, 97) { it.day.alHanissim }, r(98, 99) { it.day.chanukah > 0 }, r(100, 101) { it.day.purim },
        r(103, 105) { it.ayt },
        r(107, 114) { it.minyan }, r(117, 119) { it.ayt },
    )
    private val AMIDAH_MINCHA = listOf(
        r(3, 4) { it.ayt }, r(9, 10) { it.day.summer }, r(11, 12) { !it.day.summer }, r(15, 16) { it.ayt },
        r(19, 32) { it.minyan }, r(35) { !it.ayt }, r(36, 37) { it.ayt },
        r(47, 48) { it.minyan && it.day.fast != null },
        r(53, 54) { !it.day.talUmatar }, r(55, 56) { it.day.talUmatar },
        r(62) { !it.ayt }, r(63, 64) { it.ayt },
        r(71) { !it.day.tishaBav }, r(72, 74) { it.day.tishaBav }, r(75) { !it.day.tishaBav },
        r(80, 81) { it.day.fast != null },
        r(85, 86) { it.yaaleh }, r(87) { it.day.roshChodesh }, r(88) { it.day.pesachCholHamoed },
        r(89) { it.day.sukkotCholHamoed }, r(90, 91) { it.yaaleh },
        r(96, 97) { it.minyan },
        r(98, 99) { it.day.alHanissim }, r(100, 101) { it.day.chanukah > 0 }, r(102, 103) { it.day.purim },
        r(105, 107) { it.ayt },
        r(109, 116) { it.minyan && it.day.fast != null }, r(119, 121) { it.ayt },
    )
    private val AMIDAH_MAARIV = listOf(
        r(3, 4) { it.ayt }, r(9, 10) { it.day.summer }, r(11, 12) { !it.day.summer }, r(15, 16) { it.ayt },
        r(21) { !it.ayt }, r(22, 23) { it.ayt }, r(27) { it.motzaei },
        r(39, 40) { !it.day.talUmatar }, r(41, 42) { it.day.talUmatar },
        r(49) { !it.ayt }, r(50, 51) { it.ayt },
        r(65, 66) { it.yaaleh }, r(67) { it.day.roshChodesh }, r(68) { it.day.pesachCholHamoed },
        r(69) { it.day.sukkotCholHamoed }, r(70) { it.yaaleh },
        r(75, 76) { it.day.alHanissim }, r(77, 78) { it.day.chanukah > 0 }, r(79, 80) { it.day.purim },
        r(82, 84) { it.ayt }, r(88, 90) { it.ayt },
        r(103, 104) { it.day.israel },
    )
    private val AVINU_MALKEINU = listOf(r(4, 5) { it.ayt }, r(6, 7) { it.day.fast != null },
        r(22, 27) { it.ayt }, r(28, 33) { it.day.fast != null })

    val RULES: Map<String, List<Rule>> = mapOf(
        "weekday-shacharit/blessings-on-torah" to listOf(r(10) { !it.woman }, r(11, 12) { it.woman },
            r(19, 20) { !it.day.tishaBav && !it.day.yomKippur }),
        "weekday-shacharit/morning-prayer" to listOf(r(2, 8) { it.day.tachanun }),
        "weekday-shacharit/korbanot" to listOf(r(24, 25) { it.day.roshChodesh }),
        "weekday-shacharit/yishtabach" to listOf(r(2, 3) { it.ayt }),
        "weekday-shacharit/the-shema" to listOf(r(17, 18) { !it.minyan }),
        "weekday-shacharit/amidah" to AMIDAH_SHACHARIT,
        "weekday-shacharit/avinu-malkeinu" to AVINU_MALKEINU,
        "weekday-shacharit/for-monday-thursday" to listOf(r(0, 24) { it.tachanun },
            r(1, 19) { it.day.mondayThursday }, r(20, 24) { !it.day.mondayThursday }),
        "weekday-shacharit/torah-reading" to listOf(r(0, 1) { it.day.mondayThursday && it.day.tachanun && it.day.lamnatzeach }),
        "weekday-shacharit/ashrei" to listOf(r(1) { false }, r(2, 3) { it.day.lamnatzeach },
            r(23, 29) { it.day.torahReading && it.minyan }),
        "weekday-shacharit/song-of-the-day" to (0..5).map { dow -> r(1 + 4 * dow, 4 + 4 * dow) { it.day.dow == dow } },
        "weekday-shacharit/l-david-hashem" to listOf(r(3, 12) { false }),
        "weekday-mincha/amidah" to AMIDAH_MINCHA,
        "weekday-mincha/avinu-malkeinu" to AVINU_MALKEINU,
        "weekday-mincha/tachanun" to listOf(r(0, 16) { it.tachanun }, r(32, 34) { it.day.leDavid }, r(35, 36) { false }),
        "weekday-maariv/the-shema" to listOf(r(8, 9) { !it.minyan }),
        "weekday-maariv/amidah" to AMIDAH_MAARIV,
        "weekday-maariv/sefirat-haomer" to listOf(r(4, 52) { false }),
        "rosh-chodesh/hallel" to listOf(r(5) { false }, r(8) { false },
            r(6) { it.day.hallel == Day.Hallel.FULL }, r(9) { it.day.hallel == Day.Hallel.FULL },
            r(25, 27) { it.day.roshChodesh }, r(31, 34) { it.day.chanukah == 0 }),
        "rosh-chodesh/mussaf" to listOf(r(1) { false }, r(8, 10) { it.minyan }, r(19, 20) { it.minyan },
            r(21, 23) { it.day.chanukah > 0 }),
    )

    /** Today's count only, out of the 49. */
    fun omerLine(c: Ctx, i: Int) = i !in 4..52 || i - 3 == c.day.omer

    private fun hasReading(c: Ctx) = c.minyan && c.day.torahReading

    val PLAN: Map<Service, List<Step>> = mapOf(
        Service.SHACHARIT to listOf(
            Step("upon-arising", "modeh-ani"),
            Step("upon-arising", "tallit") { !it.woman },
            Step("upon-arising", "tefilin") { !it.woman && !it.day.tishaBav },
            Step("weekday-shacharit", "morning-blessings"),
            Step("weekday-shacharit", "blessings-on-torah"),
            Step("weekday-shacharit", "morning-prayer"),
            Step("weekday-shacharit", "korbanot"),
            Step("weekday-shacharit", "b-raita-d-rabi-yishmael"),
            Step("weekday-shacharit", "hodu"),
            Step("weekday-shacharit", "yishtabach"),
            Step("weekday-shacharit", "the-shema"),
            Step("weekday-shacharit", "amidah"),
            Step("fast-days", "selichot-for-asara-b-tevet") { it.minyan && it.day.fast == Day.Fast.TEVET },
            Step("fast-days", "selichot-for-taanit-esther") { it.minyan && it.day.fast == Day.Fast.ESTHER },
            Step("fast-days", "selichot-for-17-tamuz") { it.minyan && it.day.fast == Day.Fast.TAMUZ },
            Step("shaking-lulav", "shaking-lulav") { it.day.sukkotCholHamoed },
            Step("rosh-chodesh", "hallel") { it.day.hallel != Day.Hallel.NONE },
            Step("sukkot", "order-of-hoshanot") { it.day.sukkotCholHamoed && !it.day.hoshanaRabba },
            Step("sukkot", "first-day-chol-hamoed") { it.day.sukkotCholHamoed && !it.day.hoshanaRabba },
            Step("sukkot", "hoshana-rabba") { it.day.hoshanaRabba },
            Step("weekday-shacharit", "avinu-malkeinu") { it.avinuMalkeinu },
            Step("weekday-shacharit", "tachanun") { it.tachanun },
            Step("weekday-shacharit", "for-monday-thursday"),
            Step("rosh-chodesh", "torah-reading") { hasReading(it) && it.day.roshChodesh },
            Step("weekday-shacharit", "torah-reading") { hasReading(it) && !it.day.roshChodesh },
            Step("torah-readings", "torah-reading-for-chol-hamoed-pesach") { hasReading(it) && it.day.pesachCholHamoed },
            Step("torah-readings", "torah-reading-for-chol-hamoed-sukkot") { hasReading(it) && it.day.sukkotCholHamoed },
            Step("torah-readings", "fast-day-torah-reading") { hasReading(it) && it.day.fast != null },
            Step("chanukah", "torah-reading") { hasReading(it) && it.day.chanukah > 0 },
            Step("purim", "torah-reading") { hasReading(it) && it.day.purim },
            Step("purim", "megillah-reading") { it.day.megillah },
            Step("weekday-shacharit", "ashrei"),
            Step("weekday-shacharit", "beit-yaakov"),
            Step("weekday-shacharit", "song-of-the-day"),
            Step("weekday-shacharit", "barchi-nafshi") { it.day.roshChodesh },
            Step("weekday-shacharit", "l-david-hashem") { it.day.leDavid },
            Step("rosh-chodesh", "mussaf") { it.day.roshChodesh },
            Step("holidays", "yom-tov-musaf-amidah") { it.day.cholHamoed },
            Step("weekday-shacharit", "kaveh") { !it.day.roshChodesh },
            Step("weekday-shacharit", "aleinu") { !it.day.roshChodesh },
        ),
        Service.MINCHA to listOf(
            Step("weekday-mincha", "korbanot"),
            Step("weekday-mincha", "torah-reading-for-fast-day") { it.minyan && it.day.fast != null },
            Step("torah-readings", "fast-day-mincha-haftara") { it.minyan && it.day.fast != null },
            Step("weekday-mincha", "amidah"),
            Step("weekday-mincha", "avinu-malkeinu") { it.avinuMalkeinu },
            Step("weekday-mincha", "tachanun"),
        ),
        Service.MAARIV to listOf(
            Step("chanukah", "menorah-lighting") { it.day.chanukah > 0 && !it.motzaei },
            Step("weekday-maariv", "the-shema"),
            Step("weekday-maariv", "amidah"),
            Step("weekday-maariv", "motzaei-shabbat") { it.day.motzaeiShabbat },
            Step("weekday-maariv", "sefirat-haomer") { it.day.omer > 0 },
            Step("purim", "megillah-reading") { it.day.megillah },
            Step("motzaei-shabbat", "havdala") { it.motzaei },
            Step("chanukah", "menorah-lighting") { it.day.chanukah > 0 && it.motzaei },
        ),
    )

    fun show(c: Ctx, key: String, i: Int): Boolean {
        if (key == "weekday-maariv/sefirat-haomer" && !omerLine(c, i)) return false
        return RULES[key].orEmpty().all { i !in it.from..it.to || it.show(c) }
    }

    /** What today adds or leaves out, in a line each: what the siddur's rubrics would have you look for. */
    fun notes(c: Ctx, he: Boolean): List<String> {
        val d = c.day
        val out = mutableListOf<String>()
        fun add(e: String, h: String) { out += if (he) h else e }
        if (c.restDay) { add("Shabbat or Yom Tov: this siddur is the weekday's.", "שבת או יום טוב: סידור זה של ימות החול."); return out }
        if (d.roshChodesh) add("Rosh Chodesh", "ראש חודש")
        if (d.chanukah > 0) add("Chanukah, day ${d.chanukah}", "חנוכה, יום ${d.chanukah}")
        if (d.purim) add("Purim", "פורים")
        if (d.cholHamoed) add("Chol HaMoed", "חול המועד")
        d.fast?.let { add("A fast day", "תענית ציבור") }
        if (c.ayt) add("Aseret Yemei Teshuva: HaMelech HaKadosh, Zochrenu…", "עשרת ימי תשובה: המלך הקדוש, זכרנו…")
        add(if (d.summer) "Morid hatal" else "Mashiv haruach umorid hageshem",
            if (d.summer) "מוריד הטל" else "משיב הרוח ומוריד הגשם")
        add(if (d.talUmatar) "Tal umatar livracha" else "Veten beracha",
            if (d.talUmatar) "טל ומטר לברכה" else "ותן ברכה")
        if (d.yaalehVeyavo) add("Ya'aleh Veyavo", "יעלה ויבא")
        if (d.alHanissim) add("Al HaNissim", "על הניסים")
        if (c.service == Service.MINCHA && d.fast != null) add("Aneinu", "עננו")
        if (c.service == Service.MINCHA && d.tishaBav) add("Nachem", "נחם")
        if (c.service == Service.SHACHARIT) {
            when (d.hallel) {
                Day.Hallel.FULL -> add("Hallel (whole)", "הלל שלם")
                Day.Hallel.HALF -> add("Half Hallel", "חצי הלל")
                else -> {}
            }
            if (d.musaf) add("Musaf", "מוסף")
        }
        if (c.service != Service.MAARIV) {
            if (c.avinuMalkeinu) add("Avinu Malkeinu", "אבינו מלכנו")
            add(if (c.tachanun) "Tachanun" else "No Tachanun", if (c.tachanun) "תחנון" else "אין אומרים תחנון")
        }
        if (c.service == Service.MAARIV) {
            if (c.motzaei) add("Atah chonantanu; Havdalah", "אתה חוננתנו; הבדלה")
            if (d.omer > 0) add("Sefirat HaOmer: day ${d.omer}", "ספירת העומר: יום ${d.omer}")
            if (d.chanukah > 0) add("Light ${d.chanukah} ${if (d.chanukah == 1) "candle" else "candles"}", "מדליקים ${d.chanukah} נרות")
        }
        if (d.megillah && c.service != Service.MINCHA) add("Megillah", "קריאת המגילה")
        return out
    }
}
