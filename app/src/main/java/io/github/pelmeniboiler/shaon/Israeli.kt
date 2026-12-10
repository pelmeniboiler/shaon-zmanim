package io.github.pelmeniboiler.shaon

/**
 * The Metsudah English transliterates as Ashkenazim say the words (Adonoy, Shabbos, tallis); this
 * shows them as Israelis say them (Adonai, Shabbat, tallit). Whole words only, the capital kept.
 * The text itself is left as fetched (the interlinear's alignment is keyed to it).
 *
 * The Name is shown as Hashem, as ArtScroll writes it. A Name in Latin letters has no sanctity to
 * be erased (Shach YD 179:11), but whoever reads it aloud says the Name itself, and saying it in vain
 * is forbidden (Temurah 4a; Rambam, Hilchot Shevuot 12:11). Metsudah's own Adonoy was already a
 * changed spelling for that reason; written Adonai, it would be read as the Name.
 */
object Israeli {
    private val WORDS = mapOf(
        "adonoy" to "hashem", "adonay" to "hashem", "adonai" to "hashem", "shabbos" to "shabbat", "shabbosos" to "shabbatot", "maseches" to "masechet",
        "masechcs" to "masechet", "berachos" to "berachot", "birkas" to "birkat", "birchas" to "birkat",
        "atzeres" to "atzeret", "atseres" to "atzeret", "avos" to "avot", "sukkos" to "sukkot",
        "shacharis" to "shacharit", "metsudas" to "metsudat", "shavuos" to "shavuot", "matzos" to "matzot",
        "taanis" to "ta'anit", "sfas" to "sfat", "emes" to "emet", "yisroel" to "yisrael", "pinchos" to "pinchas",
        "kerias" to "keriat", "chayos" to "chayot", "kreisos" to "keritot", "gevuros" to "gevurot", "bais" to "beit",
        "beis" to "beit", "mishnayos" to "mishnayot", "parshas" to "parashat", "kinos" to "kinot",
        "nesivos" to "netivot", "makos" to "makot", "menachos" to "menachot", "gittis" to "gittit",
        "kohein" to "kohen", "tallis" to "tallit", "tzitzis" to "tzitzit", "mitzvos" to "mitzvot",
        "totafos" to "totafot", "halachos" to "halachot", "halichos" to "halichot", "bris" to "brit",
        "moshiach" to "mashiach", "amos" to "amot",
    )
    private val WORD = Regex("\\b(" + WORDS.keys.joinToString("|") + ")(?=\\b|'s)", RegexOption.IGNORE_CASE)

    fun en(s: String): String = WORD.replace(s) { m ->
        val to = WORDS.getValue(m.value.lowercase())
        if (m.value[0].isUpperCase()) to.replaceFirstChar { it.uppercase() } else to
    }
}
