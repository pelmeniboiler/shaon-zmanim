package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Html
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The siddur (Siddur Sefard: the Metsudah siddur, and Torat Emet's text for what it lacks, via
 * Sefaria), interlinear where the Metsudah linear English is there. Three ways in:
 * "service" (shacharit, mincha, maariv): today's tefila, in order, only what is said today (Rules);
 * "part" and "section": one section whole; neither: the contents of the whole siddur.
 * The Names were hyphenated when it was fetched.
 */
class SiddurActivity : Activity() {
    private sealed class Item {
        class Heading(val he: String, val en: String) : Item()
        /** A segment: its Hebrew and English whole, and phrase by phrase where they were aligned. */
        class Line(val he: CharSequence, val en: CharSequence?, val pairs: List<Pair<CharSequence, CharSequence>>? = null) : Item()
        class Note(val text: String) : Item()
        class Link(val he: String, val en: String, val part: String, val section: String) : Item()
    }

    private val items = mutableListOf<Item>()
    private val headings = mutableListOf<Int>()
    private var interlinear = true
    private var index = false
    private lateinit var list: ListView
    private val parts = mutableMapOf<String, JSONObject>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        interlinear = Prefs.Settings(this).interlinear
        val service = intent.getStringExtra("service")?.let { s -> Service.entries.firstOrNull { it.name.equals(s, true) } }
        val part = intent.getStringExtra("part")
        val title = when {
            service != null -> getString(Tefila.entries.first { it.service == service }.title)
            part != null -> intent.getStringExtra("title") ?: getString(R.string.siddur)
            else -> getString(R.string.siddur)
        }
        when {
            service != null -> loadService(service)
            part != null -> loadSection(part, intent.getStringExtra("section") ?: "")
            else -> loadContents()
        }

        val c = this
        val col = Ui.column(c)
        val top = Ui.row(c).apply { val p = Ui.dpi(c, 12); setPadding(p, p, p, p) }
        top.addView(Ui.button(c, "‹", 18f) { finish(); Ui.noTransition(this) })
        top.addView(Ui.text(c, "  $title", 20f, bold = true), Ui.weight())
        if (headings.size > 1) {
            top.addView(Ui.button(c, getString(R.string.sections), 15f) {
                index = !index; it.isSelected = index; adapter.notifyDataSetChanged(); list.setSelection(0)
            })
            top.addView(View(c), LinearLayout.LayoutParams(Ui.dpi(c, 6), 1))
        }
        top.addView(Ui.button(c, "EN", 15f) {
            interlinear = !interlinear; it.isSelected = interlinear
            Prefs.of(c).edit().putBoolean("interlinear", interlinear).apply()
            adapter.notifyDataSetChanged()
        }.apply { isSelected = interlinear })
        col.addView(top, Ui.full())
        col.addView(View(c).apply { setBackgroundColor(Ui.ink(c)) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(c, 2)))

        list = ListView(c).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(0)
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            adapter = this@SiddurActivity.adapter
            setOnItemClickListener { _, _, pos, _ ->
                val a = this@SiddurActivity.adapter
                if (index) { index = false; a.notifyDataSetChanged(); setSelection(headings[pos]); return@setOnItemClickListener }
                (a.getItem(pos) as? Item.Link)?.let {
                    startActivity(Intent(c, SiddurActivity::class.java).putExtra("part", it.part).putExtra("section", it.section)
                        .putExtra("title", if (Lang.hebrew()) it.he else it.en))
                    Ui.noTransition(c)
                }
            }
        }
        col.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(col)
    }

    private fun part(name: String) = parts.getOrPut(name) {
        JSONObject(assets.open("siddur/$name.json").bufferedReader().readText())
    }

    private fun section(part: String, id: String): JSONObject? {
        val s = part(part).getJSONArray("sections")
        return (0 until s.length()).map { s.getJSONObject(it) }.firstOrNull { it.getString("id") == id }
    }

    /** The day a tefila said now belongs to: Maariv, said in the evening, to tomorrow's. */
    private fun ctx(service: Service): Ctx {
        val place = Place.load(this)
        val s = Prefs.Settings(this)
        val now = System.currentTimeMillis()
        val civil = Instant.ofEpochMilli(now).atZone(ZoneId.of(place.tz)).toLocalDate()
        val date: LocalDate = if (service == Service.MAARIV) {
            val sun = Zmanim.sunTimes(HebrewDate(place).noon(civil), place.lat, place.lon)
            if (sun != null && now < sun.sunrise) civil else civil.plusDays(1)
        } else civil
        return Ctx(Day(date, place.israel, place.jerusalem), service, s.minyan, s.woman)
    }

    private fun loadService(service: Service) {
        val c = ctx(service)
        val place = Place.load(this)
        val cal = HebrewDate(place)
        items += Item.Note(cal.format(cal.noon(c.day.date)) + "\n" + Rules.notes(c, Lang.hebrew()).joinToString(" · "))
        if (c.restDay) return
        for (step in Rules.PLAN.getValue(service)) {
            if (!step.show(c)) continue
            section(step.file, step.section)?.let { addSection(it, step.file, c, step.lines?.invoke(c)) }
        }
        source()
    }

    private fun loadSection(part: String, id: String) {
        section(part, id)?.let { addSection(it, part, null) }
        source()
    }

    private fun loadContents() {
        val idx = JSONObject(assets.open("siddur/index.json").bufferedReader().readText())
        val ps = idx.getJSONArray("parts")
        for (i in 0 until ps.length()) {
            val p = ps.getJSONObject(i)
            headings += items.size
            items += Item.Heading(p.getString("he"), Israeli.en(p.getString("en")))
            val ss = p.getJSONArray("sections")
            for (j in 0 until ss.length()) {
                val s = ss.getJSONObject(j)
                items += Item.Link(s.getString("he"), Israeli.en(s.getString("en")), p.getString("part"), s.getString("id"))
            }
        }
        items += Item.Line("", html("<small>" + idx.getString("source") + "</small>"))
    }

    private fun source() {
        items += Item.Line("", html("<small>" + getString(R.string.siddur_source) + "</small>"))
    }

    /** One section, with [c]'s rules (null: all of it). Without a minyan, Kaddish and Barchu go. */
    private fun addSection(s: JSONObject, part: String, c: Ctx?, only: IntRange? = null) {
        val key = part + "/" + s.getString("id")
        val text = s.getJSONArray("text"); val trans = s.optJSONArray("trans"); val il = s.optJSONArray("il")
        val aligned = trans?.takeIf { it.length() == text.length() }
        val he = (0 until text.length()).map { text.getString(it) }
        val shown = BooleanArray(he.size) { i -> (only == null || i in only) && (c == null || Rules.show(c, key, i)) }
        if (c != null && !c.minyan) Minyan.hide(he, shown)
        val lines = mutableListOf<Item>()
        for (i in he.indices) if (shown[i]) {
            var h = he[i]; var e = aligned?.getString(i)?.let { Israeli.en(stripFootnotes(it)) }
            if (c != null && !c.day.ayt) { h = Minyan.noAyt(h); e = e?.let { Minyan.noAytEn(it) } }
            if (Minyan.plain(h).isBlank() && e.isNullOrBlank()) continue
            val pairs = il?.optJSONArray(i)?.let { a ->
                (0 until a.length()).mapNotNull { k ->
                    var ph = a.getJSONArray(k).getString(0); var pe = Israeli.en(a.getJSONArray(k).getString(1))
                    if (c != null && !c.day.ayt) { ph = Minyan.noAyt(ph); pe = Minyan.noAytEn(pe) }
                    if (Minyan.plain(ph).isBlank() && pe.isBlank()) null else html(ph) to html(pe)
                }
            }
            lines += Item.Line(html(h), e?.let { html(it) }, pairs)
        }
        if (lines.isEmpty()) return
        if (only == null || only.first == 0) {  // a section taken up again after another keeps its one heading
            headings += items.size
            items += Item.Heading(s.getString("he"), Israeli.en(s.getString("en")))
        }
        items += lines
    }

    private fun html(s: String): CharSequence =
        Html.fromHtml(s.replace(Regex("</?a[^>]*>"), ""), Html.FROM_HTML_MODE_COMPACT).trim()

    /** Sefaria's English carries its footnotes inline; the interlinear keeps to the line. */
    private fun stripFootnotes(s: String): String {
        val out = StringBuilder(); var i = 0
        while (i < s.length) {
            if (s.startsWith("<sup class=\"footnote-marker\">", i)) {
                i = s.indexOf("</sup>", i).let { if (it < 0) s.length else it + 6 }; continue
            }
            if (s.startsWith("<i class=\"footnote\">", i)) {
                var depth = 0
                while (i < s.length) {
                    if (s.startsWith("<i", i) && i + 2 < s.length && (s[i + 2] == '>' || s[i + 2] == ' ')) depth++
                    else if (s.startsWith("</i>", i)) { depth--; if (depth == 0) { i += 4; break } }
                    i++
                }
                continue
            }
            out.append(s[i]); i++
        }
        return out.toString()
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = if (index) headings.size else items.size
        override fun getItem(p: Int) = if (index) items[headings[p]] else items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getViewTypeCount() = 5
        override fun getItemViewType(p: Int) = when (val it = getItem(p)) {
            is Item.Heading -> 0; is Item.Note -> 2; is Item.Link -> 3
            is Item.Line -> if (interlinear && it.pairs != null) 4 else 1
        }

        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val c = this@SiddurActivity
            val pad = Ui.dpi(c, 16)
            return when (val it = getItem(p)) {
                is Item.Heading -> ((convert as? LinearLayout) ?: Ui.column(c).apply {
                    setPadding(pad, Ui.dpi(c, 18), pad, Ui.dpi(c, 6))
                    addView(Ui.text(c, "", 19f, bold = true).apply { gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL }, Ui.full())
                    addView(Ui.text(c, "", 14f), Ui.full())
                    addView(View(c).apply { setBackgroundColor(Ui.ink(c)) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(c, 1)))
                }).apply {
                    (getChildAt(0) as TextView).text = it.he
                    (getChildAt(1) as TextView).text = it.en
                    (getChildAt(1) as TextView).visibility = if (interlinear || index) View.VISIBLE else View.GONE
                }
                is Item.Note -> ((convert as? TextView) ?: Ui.text(c, "", 15f).apply {
                    setPadding(pad, Ui.dpi(c, 12), pad, Ui.dpi(c, 12)); setLineSpacing(0f, 1.15f)
                }).apply { text = it.text }
                is Item.Link -> ((convert as? TextView) ?: Ui.text(c, "", 17f).apply {
                    setPadding(pad, Ui.dpi(c, 8), pad, Ui.dpi(c, 8))
                }).apply { text = if (Lang.hebrew()) it.he else "${it.en}  ·  ${it.he}" }
                is Item.Line -> if (interlinear && it.pairs != null) ((convert as? Interlinear) ?: Interlinear(c).apply {
                    setPadding(pad, Ui.dpi(c, 8), pad, Ui.dpi(c, 8))
                }).apply { show(it.pairs) } else ((convert as? LinearLayout) ?: Ui.column(c).apply {
                    setPadding(pad, Ui.dpi(c, 6), pad, Ui.dpi(c, 6))
                    addView(Ui.text(c, "", 22f).apply {
                        gravity = Gravity.START; textDirection = View.TEXT_DIRECTION_RTL; setLineSpacing(0f, 1.15f)
                    }, Ui.full())
                    addView(Ui.text(c, "", 16f, face = Typeface.create(Ui.frank(c), Typeface.ITALIC)).apply {
                        setPadding(0, Ui.dpi(c, 2), 0, 0)
                    }, Ui.full())
                }).apply {
                    val he = getChildAt(0) as TextView; val en = getChildAt(1) as TextView
                    he.text = it.he; he.visibility = if (it.he.isEmpty()) View.GONE else View.VISIBLE
                    en.text = it.en ?: ""
                    en.visibility = if ((interlinear || it.he.isEmpty()) && !it.en.isNullOrEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }
}

/** What only a minyan says, found by its words; and the Ten Days' words in parentheses. */
object Minyan {
    private val POINTS = Regex("[֑-ׇ]")
    private val TAGS = Regex("<[^>]+>")
    private val VOWELS = Regex("[ְ-ּ]")
    fun plain(s: String) = POINTS.replace(TAGS.replace(s, ""), "").trim()

    /** A rubric: a short instruction, unpointed. */
    private fun rubric(raw: String, p: String) = p.length < 90 && VOWELS.find(TAGS.replace(raw, "")) == null

    fun hide(he: List<String>, shown: BooleanArray) {
        val p = he.map { plain(it) }
        var i = 0
        while (i < p.size) {
            val s = p[i]
            if (s.contains("יתגדל ויתקדש")) {
                // Kaddish, to its "oseh shalom", and the rubric that calls for it.
                if (i > 0 && rubric(he[i - 1], p[i - 1]) && p[i - 1].contains("קדיש")) shown[i - 1] = false
                var j = i
                while (j < p.size && j < i + 8) {
                    shown[j] = false
                    if (p[j].contains("עושה שלום") || p[j].contains("עשה שלום")) break
                    j++
                }
                i = j + 1; continue
            }
            if (s.startsWith("ברכו את") || s.startsWith("ברוך יי המבורך") || s.startsWith("ברוך יי המברך") ||
                s.startsWith("קהל וחזן: ברוך")) shown[i] = false
            if (rubric(he[i], s) && (s.contains("קדיש") || s.contains("שליח צבור") || s.contains("שליח ציבור") ||
                    s.contains("ש\"ץ") || s.contains("ש״ץ") || s.contains("הקהל") || s.startsWith("קהל") || s.startsWith("חזן"))) shown[i] = false
            i++
        }
    }

    private val AYT = Regex("\\s*\\(\\s*בעשי[\"״]ת[^)]*\\)")
    private val AYT_EN = Regex("\\s*\\((?:During the )?Ten Days of Penitence[^)]*\\)")
    fun noAyt(s: String) = AYT.replace(s, "")
    fun noAytEn(s: String) = AYT_EN.replace(s, "")
}

/**
 * Phrase by phrase: each Hebrew phrase with its English under it, the pairs set from the right and
 * wrapping as the Hebrew does. A pair is as wide as the wider of its two (the English wraps within a
 * share of the line rather than push its Hebrew far apart).
 */
class Interlinear(c: android.content.Context) : ViewGroup(c) {
    private val gapX = Ui.dpi(c, 12)
    private val gapY = Ui.dpi(c, 10)
    private val heFace = Typeface.create(Ui.frank(c), Typeface.NORMAL)
    private val enFace = Typeface.create(Ui.frank(c), Typeface.ITALIC)

    fun show(pairs: List<Pair<CharSequence, CharSequence>>) {
        while (childCount > pairs.size) removeViewAt(childCount - 1)
        while (childCount < pairs.size) addView(Ui.column(context).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(Ui.text(context, "", 22f, face = heFace).apply {
                gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL
            }, Ui.wrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(Ui.text(context, "", 14f, face = enFace).apply {
                gravity = Gravity.CENTER; setLineSpacing(0f, 0.95f)
            }, Ui.wrap().apply { gravity = Gravity.CENTER_HORIZONTAL })
        })
        pairs.forEachIndexed { k, (he, en) ->
            val col = getChildAt(k) as LinearLayout
            (col.getChildAt(0) as TextView).text = he
            (col.getChildAt(1) as TextView).text = en
        }
        requestLayout()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val width = MeasureSpec.getSize(wSpec)
        val inner = width - paddingLeft - paddingRight
        var x = 0; var lineH = 0; var h = 0
        for (k in 0 until childCount) {
            val col = getChildAt(k) as LinearLayout
            val he = col.getChildAt(0) as TextView; val en = col.getChildAt(1) as TextView
            // The English may take the Hebrew's width, or up to half the line, before it wraps.
            val heW = minOf(inner, he.paint.measureText(he.text, 0, he.text.length).toInt() + he.totalPaddingLeft + he.totalPaddingRight + 2)
            val enW = en.paint.measureText(en.text, 0, en.text.length).toInt() + 2
            val w = minOf(inner, maxOf(heW, minOf(enW, maxOf(heW, inner / 2))))
            col.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (x > 0 && x + col.measuredWidth > inner) { h += lineH + gapY; x = 0; lineH = 0 }
            x += col.measuredWidth + gapX
            lineH = maxOf(lineH, col.measuredHeight)
        }
        h += lineH
        setMeasuredDimension(width, h + paddingTop + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val inner = r - l - paddingLeft - paddingRight
        val right = r - l - paddingRight
        var x = 0; var y = paddingTop; var lineH = 0
        for (k in 0 until childCount) {
            val col = getChildAt(k)
            if (x > 0 && x + col.measuredWidth > inner) { y += lineH + gapY; x = 0; lineH = 0 }
            col.layout(right - x - col.measuredWidth, y, right - x, y + col.measuredHeight)
            x += col.measuredWidth + gapX
            lineH = maxOf(lineH, col.measuredHeight)
        }
    }
}
