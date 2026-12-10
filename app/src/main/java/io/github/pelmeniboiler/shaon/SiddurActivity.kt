package io.github.pelmeniboiler.shaon

import android.app.Activity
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

/**
 * The weekday tefila (the Metsudah siddur, via Sefaria), interlinear: each Hebrew line with the
 * English of the Metsudah linear siddur under it. The Names were hyphenated when it was fetched.
 */
class SiddurActivity : Activity() {
    private sealed class Item {
        class Heading(val he: String, val en: String) : Item()
        class Line(val he: CharSequence, val en: CharSequence?) : Item()
    }

    private val items = mutableListOf<Item>()
    private val headings = mutableListOf<Int>()
    private var interlinear = true
    private var index = false
    private lateinit var list: ListView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        val service = intent.getStringExtra("service") ?: "shacharit"
        interlinear = Prefs.Settings(this).interlinear
        load(service)

        val c = this
        val col = Ui.column(c)
        val top = Ui.row(c).apply { val p = Ui.dpi(c, 12); setPadding(p, p, p, p) }
        top.addView(Ui.button(c, "‹", 18f) { finish(); Ui.noTransition(this) })
        val title = Tefila.entries.firstOrNull { it.asset == service }?.title ?: R.string.app_name
        top.addView(Ui.text(c, "  " + getString(title), 20f, bold = true), Ui.weight())
        top.addView(Ui.button(c, getString(R.string.sections), 15f) {
            index = !index; it.isSelected = index; adapter.notifyDataSetChanged(); list.setSelection(0)
        })
        top.addView(View(c), LinearLayout.LayoutParams(Ui.dpi(c, 6), 1))
        top.addView(Ui.button(c, "EN", 15f) {
            interlinear = !interlinear; it.isSelected = interlinear
            Prefs.of(c).edit().putBoolean("interlinear", interlinear).apply()
            adapter.notifyDataSetChanged()
        }.apply { isSelected = interlinear })
        col.addView(top, Ui.full())
        col.addView(View(c).apply { setBackgroundColor(Ui.ink(c)) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(c, 1)))

        list = ListView(c).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(0)
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            adapter = this@SiddurActivity.adapter
            setOnItemClickListener { _, _, pos, _ ->
                if (index) { index = false; this@SiddurActivity.adapter.notifyDataSetChanged(); setSelection(headings[pos]) }
            }
        }
        col.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(col)
    }

    private fun load(service: String) {
        val json = JSONObject(assets.open("siddur/$service.json").bufferedReader().readText())
        val sections = json.getJSONArray("sections")
        for (i in 0 until sections.length()) {
            val s = sections.getJSONObject(i)
            val path = s.getJSONArray("path"); val en = s.getJSONArray("en")
            headings += items.size
            items += Item.Heading((0 until path.length()).joinToString(" · ") { path.getString(it) },
                (0 until en.length()).joinToString(" · ") { en.getString(it) })
            val text = s.getJSONArray("text"); val trans = s.optJSONArray("trans")
            for (j in 0 until text.length()) items += Item.Line(html(text.getString(j)),
                trans?.takeIf { it.length() == text.length() }?.let { html(stripFootnotes(it.getString(j))) })
        }
        items += Item.Line("", html("<small>" + json.getString("source") + "</small>"))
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
                    if (s.startsWith("<i", i) && (s[i + 2] == '>' || s[i + 2] == ' ')) depth++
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
        override fun getViewTypeCount() = 2
        override fun getItemViewType(p: Int) = if (getItem(p) is Item.Heading) 0 else 1

        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val c = this@SiddurActivity
            val pad = Ui.dpi(c, 16)
            return when (val it = getItem(p)) {
                is Item.Heading -> ((convert as? LinearLayout) ?: Ui.column(c).apply {
                    setPadding(pad, Ui.dpi(c, 14), pad, Ui.dpi(c, 6))
                    addView(Ui.text(c, "", 18f, bold = true, face = Ui.frank(c)).apply { gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL }, Ui.full())
                    addView(Ui.text(c, "", 14f, face = Ui.garamond(c)), Ui.full())
                }).apply {
                    (getChildAt(0) as TextView).text = it.he
                    (getChildAt(1) as TextView).text = it.en
                    (getChildAt(1) as TextView).visibility = if (interlinear || index) View.VISIBLE else View.GONE
                }
                is Item.Line -> ((convert as? LinearLayout) ?: Ui.column(c).apply {
                    setPadding(pad, Ui.dpi(c, 6), pad, Ui.dpi(c, 6))
                    addView(Ui.text(c, "", 22f, face = Ui.frank(c)).apply {
                        gravity = Gravity.START; textDirection = View.TEXT_DIRECTION_RTL; setLineSpacing(0f, 1.15f)
                    }, Ui.full())
                    addView(Ui.text(c, "", 16f, face = Typeface.create(Ui.garamond(c), Typeface.ITALIC)).apply {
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
