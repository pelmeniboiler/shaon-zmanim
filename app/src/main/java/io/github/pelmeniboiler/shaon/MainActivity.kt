package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The clock, as the site's shaon.zmanim window has it (without the window): the dial, the whole
 * width of the screen held upright, and under it the hour's letter, its chalakim and regaim, the
 * date and the parsha; behind ⋯ the sun's times, the zmanim in sha'ot zmaniyot and the molad. Then
 * today, and the three tefilot, each opening its text. Settings and the whole siddur at the foot.
 */
class MainActivity : Activity() {
    private lateinit var dial: DialView
    private lateinit var hour: TextView
    private lateinit var parts: TextView
    private lateinit var date: TextView
    private lateinit var where: TextView
    private lateinit var sun: TextView
    private lateinit var zmanim: LinearLayout
    private lateinit var molad: TextView
    private lateinit var today: LinearLayout
    private lateinit var tefilot: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var foot: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        // Everything is redrawn every 20 seconds; the hand and the readouts, as on the site: every rega
        // in colour, and only with the rest when Android's "Remove animations" is on (e-ink readers, too).
        override fun run() { render(); handler.postDelayed(this, 20_000) }
    }
    private var running = false
    private val frame = object : Runnable {
        // About a rega (1/76 of a chelek): 40 ms.
        override fun run() { if (!running) return; live(); handler.postDelayed(this, 40) }
    }
    private fun still() = android.provider.Settings.Global.getFloat(contentResolver,
        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!Prefs.of(this).getBoolean("setup", false)) {
            startActivity(Intent(this, SetupActivity::class.java)); Ui.noTransition(this); finish(); return
        }
        Ui.window(this)
        val c = this
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val col = Ui.column(c).apply { val p = Ui.dpi(c, 16); setPadding(p, Ui.dpi(c, 10), p, p) }
        col.addView(Ui.text(c, getString(R.string.app_name), 14f), Ui.full())

        // The dial, and the readouts: under it when the phone is upright, beside it when it lies.
        val clock = if (wide) Ui.row(c) else Ui.column(c)
        dial = DialView(c)
        clock.addView(dial, if (wide) Ui.wrap() else Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        val read = Ui.column(c).apply { gravity = Gravity.CENTER_HORIZONTAL }
        fun centred(v: TextView) = v.apply { gravity = Gravity.CENTER }
        hour = centred(Ui.text(c, "", 40f, bold = true))
        parts = centred(Ui.text(c, "", 16f))
        date = centred(Ui.text(c, "", 16f))
        where = centred(Ui.text(c, "", 13f))
        read.addView(hour, Ui.full())
        read.addView(parts, Ui.full())
        read.addView(date, Ui.full().apply { topMargin = Ui.dpi(c, 8) })
        read.addView(where, Ui.full().apply { topMargin = Ui.dpi(c, 2) })
        clock.addView(read, if (wide) Ui.weight().apply { marginStart = Ui.dpi(c, 16) } else Ui.full().apply { topMargin = Ui.dpi(c, 4) })
        col.addView(clock, Ui.full())

        // .zman-details: everything secondary folds behind ⋯.
        col.addView(Ui.rule(c).apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = 0 })
        details = Ui.column(c).apply { visibility = View.GONE }
        col.addView(Ui.text(c, "⋯", 20f).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dpi(c, 2), 0, Ui.dpi(c, 6))
            isClickable = true
            setOnClickListener { details.visibility = if (details.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }, Ui.full())
        sun = Ui.text(c, "", 15f).apply { gravity = Gravity.CENTER }
        details.addView(sun, Ui.full())
        details.addView(Ui.text(c, getString(R.string.zmaniyot), 13f, bold = true), Ui.full().apply { topMargin = Ui.dpi(c, 8) })
        zmanim = Ui.column(c)
        details.addView(zmanim, Ui.full())
        molad = Ui.text(c, "", 13f)
        details.addView(molad, Ui.full().apply { topMargin = Ui.dpi(c, 8) })
        col.addView(details, Ui.full())

        col.addView(Ui.rule(c).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 0 })
        today = Ui.column(c)
        col.addView(today, Ui.full())
        tefilot = Ui.column(c)
        col.addView(tefilot, Ui.full())

        // The rarely needed, quietly, at the foot.
        foot = Ui.row(c).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dpi(c, 22), 0, Ui.dpi(c, 4)) }
        renderFoot()
        col.addView(foot, Ui.full())

        setContentView(ScrollView(c).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(col)
        })
        Notifier.channels(c)
        Place.refresh(c) { Scheduler.replan(c); render() }
        Updater.check(c) { renderFoot() }
    }

    /** The siddur and settings; and an update, when one waits for a tap. */
    private fun renderFoot() {
        val c = this
        foot.removeAllViews()
        foot.addView(link(getString(R.string.siddur)) { open(Intent(c, SiddurActivity::class.java)) })
        foot.addView(Ui.text(c, "   ·   ", 15f))
        foot.addView(link(getString(R.string.settings)) { open(Intent(c, SettingsActivity::class.java)) })
        Updater.waiting(c)?.let { v ->
            foot.addView(Ui.text(c, "   ·   ", 15f))
            foot.addView(link(getString(R.string.update_fmt, v)) { Updater.install(c, byUser = true) })
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::dial.isInitialized) return
        Scheduler.run(this)
        handler.post(tick)
        running = !still()
        if (running) handler.postDelayed(frame, 40)
    }

    override fun onPause() { super.onPause(); handler.removeCallbacks(tick); handler.removeCallbacks(frame); running = false }

    private fun open(i: Intent) { startActivity(i); Ui.noTransition(this) }

    /** A link as the site draws one: underlined text, nothing more. */
    private fun link(s: String, go: () -> Unit) = Ui.text(this, SpannableStringBuilder(s).apply {
        setSpan(UnderlineSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }, 15f).apply { isClickable = true; setPadding(Ui.dpi(context, 4), Ui.dpi(context, 8), Ui.dpi(context, 4), Ui.dpi(context, 8)); setOnClickListener { go() } }

    private fun place() = Place.load(this)

    /** The hand and the hour, its chalakim and regaim. */
    private fun live(place: Place = place(), t: Long = System.currentTimeMillis()): Zmanim.Now? {
        val n = Zmanim.now(t, place.lat, place.lon)
        dial.now = n; dial.t = t; dial.invalidate()
        if (n == null) {
            hour.text = getString(R.string.polar); parts.text = ""
        } else {
            hour.text = n.letter + "׳"
            parts.text = SpannableStringBuilder().apply {
                bold(this, getString(R.string.chalakim_label), String.format(java.util.Locale.ROOT, "%04d", n.chalakim.toInt()))
                append("   ")
                bold(this, getString(R.string.regaim_label), String.format(java.util.Locale.ROOT, "%02d", n.regaim.toInt()))
            }
        }
        return n
    }

    private fun render() {
        val place = place()
        val t = System.currentTimeMillis()
        val n = live(place, t)
        val he = Lang.hebrew()
        val cal = HebrewDate(place)
        val torah = cal.torahDay(t)
        val parsha = Parsha.of(torah, place.israel)
        date.text = cal.format(t) + (parsha?.let { "\n" + (if (he) "פרשת " else "Parashat ") + Parsha.name(it, he) } ?: "")
        where.text = Ui.sym(this, "📍 " + getString(if (place.here) R.string.my_location else R.string.jerusalem))
        val fmt = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of(place.tz))
        if (n == null) {
            sun.text = ""
        } else {
            sun.text = Ui.sym(this, "🌅 " + fmt.format(Instant.ofEpochMilli(n.period.sun.sunrise)) +
                "     🌇 " + fmt.format(Instant.ofEpochMilli(n.period.sun.sunset)))
        }
        // The named zmanim, in sha'ot zmaniyot (the dial's own unit, not civil time), two columns; the next one bold, with ‣.
        zmanim.removeAllViews()
        val sunToday = Zmanim.sunTimes(t, place.lat, place.lon)
        if (sunToday != null) {
            val next = Zmanim.Zman.entries.firstOrNull { it.at(sunToday) > t }
            val zs = Zmanim.Zman.entries
            for (i in zs.indices step 2) {
                val r = Ui.row(this)
                for (z in zs.subList(i, minOf(i + 2, zs.size))) {
                    r.addView(line(Notifier.zmanName(z), z.isolated, z == next), Ui.weight().apply { marginEnd = Ui.dpi(this@MainActivity, 10) })
                }
                zmanim.addView(r, Ui.full())
            }
        }
        val m = Zmanim.nextMolad(t)
        molad.text = Notifier.moladLine(this, m, cal.monthName(cal.torahDay(m.at).plusDays(3)))
        renderToday(n, torah)
    }

    /** "chalakim 0329": the label, and the number bold. */
    private fun bold(b: SpannableStringBuilder, label: String, num: String) {
        b.append(label).append(" ")
        val st = b.length; b.append(num)
        b.setSpan(StyleSpan(Typeface.BOLD), st, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun line(name: String, value: String, mark: Boolean) = Ui.row(this).apply {
        setPadding(0, Ui.dpi(context, 1), 0, Ui.dpi(context, 1))
        addView(Ui.text(context, (if (mark) "‣ " else "") + name, 13f, bold = mark), Ui.weight())
        addView(Ui.text(context, value, 13f, bold = true), Ui.wrap())
    }

    /** What today is and adds (only what is out of the ordinary), and the tefilot, the one it is time for marked. */
    private fun renderToday(n: Zmanim.Now?, torah: java.time.LocalDate) {
        today.removeAllViews(); tefilot.removeAllViews()
        val now = Tefila.current(n)
        val place = place()
        val day = Day(torah, place.israel, place.jerusalem)
        val s = Prefs.Settings(this)
        val he = Lang.hebrew()
        val notes = Rules.notes(Ctx(day, now?.service ?: Service.SHACHARIT, s.minyan, s.woman), he, brief = true)
        if (notes.isNotEmpty()) today.addView(Ui.text(this, notes.joinToString(" · "), 16f).apply {
            setLineSpacing(0f, 1.1f); setPadding(0, 0, 0, Ui.dpi(context, 6))
        }, Ui.full())
        day.next().fast?.let { f ->
            today.addView(Ui.text(this, getString(R.string.tomorrow) + ": " + Announce.fastName(f, he), 16f, bold = true)
                .apply { setPadding(0, 0, 0, Ui.dpi(context, 6)) }, Ui.full())
        }
        for (tf in Tefila.entries) {
            val cur = tf == now
            val r = Ui.row(this).apply {
                setPadding(0, Ui.dpi(context, 10), 0, Ui.dpi(context, 10))
                isClickable = true
                setOnClickListener { open(Intent(context, SiddurActivity::class.java).putExtra("service", tf.service.name)) }
            }
            val label = Ui.column(this)
            label.addView(Ui.text(this, getString(tf.title) +
                (if (cur) "  ·  " + getString(R.string.now_mark) else ""), 20f, bold = cur))
            label.addView(Ui.text(this, getString(tf.window), 14f))
            r.addView(label, Ui.weight())
            r.addView(Ui.text(this, if (he) "‹" else "›", 26f))
            if (tf != Tefila.entries.first()) tefilot.addView(View(this).apply { setBackgroundColor(Ui.ink(context)) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
            tefilot.addView(r, Ui.full())
        }
    }
}

/** The three tefilot and their times, GRA, in sha'ot zmaniyot. */
enum class Tefila(val service: Service, val title: Int, val window: Int) {
    SHACHARIT(Service.SHACHARIT, R.string.shacharit, R.string.shacharit_window),
    MINCHA(Service.MINCHA, R.string.mincha, R.string.mincha_window),
    MAARIV(Service.MAARIV, R.string.maariv, R.string.maariv_window);

    companion object {
        fun current(n: Zmanim.Now?): Tefila? = when {
            n == null -> null
            !n.period.day -> MAARIV
            n.hourF < 6 -> SHACHARIT
            n.hourF >= 6.5 -> MINCHA
            else -> null
        }
    }
}
