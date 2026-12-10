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
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The clock: the dial, the whole width of the screen held upright, and under it the hour's letter,
 * its chalakim and regaim, the date and the parsha. Then today, the three tefilot (each opening its
 * text), and, folded, the sun's times, the zmanim in sha'ot zmaniyot and the molad. The place, the
 * siddur and settings at the top.
 */
class MainActivity : Activity() {
    private lateinit var dial: DialView
    private lateinit var hour: TextView
    private lateinit var parts: TextView
    private lateinit var chalakimN: TextView
    private lateinit var regaimN: TextView
    private lateinit var date: TextView
    private lateinit var parshaView: TextView
    private lateinit var where: TextView
    private lateinit var sunrise: TextView
    private lateinit var sunset: TextView
    private lateinit var zmanim: LinearLayout
    private lateinit var molad: TextView
    private lateinit var todayCard: LinearLayout
    private lateinit var today: LinearLayout
    private lateinit var tefilot: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var update: LinearLayout
    private var look = ""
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
    private fun lookKey() = "${Ui.eink(this)}"

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!Prefs.of(this).getBoolean("setup", false)) {
            startActivity(Intent(this, SetupActivity::class.java)); Ui.noTransition(this); finish(); return
        }
        Ui.window(this)
        look = lookKey()
        val c = this
        val e = Ui.eink(c)
        val pal = Ui.pal(c)
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val col = Ui.column(c).apply { val p = Ui.dpi(c, 16); setPadding(p, Ui.dpi(c, 4), p, Ui.dpi(c, 24)) }

        // The top: where the zmanim are for; the siddur and settings.
        val top = Ui.row(c).apply { minimumHeight = Ui.dpi(c, 56) }
        val place = Ui.row(c).apply { setPadding(Ui.dpi(c, 8), Ui.dpi(c, 6), Ui.dpi(c, 12), Ui.dpi(c, 6)) }
        place.addView(iconView(c, Icon.Kind.PIN, 18, pal.onSurfaceVariant))
        where = Ui.text(c, "", 15f, color = pal.onSurfaceVariant).apply { setPadding(Ui.dpi(c, 6), 0, 0, 0) }
        place.addView(where)
        Ui.pressable(place, Ui.dp(c, 100f))
        place.setOnClickListener { open(Intent(c, SettingsActivity::class.java)) }
        top.addView(place, Ui.wrap())
        top.addView(android.view.View(c), Ui.weight())
        if (e) {
            top.addView(Ui.iconButton(c, Icon.Kind.BOOK, getString(R.string.siddur)) { open(Intent(c, SiddurActivity::class.java)) })
            top.addView(android.view.View(c), LinearLayout.LayoutParams(Ui.dpi(c, 8), 1))
            top.addView(Ui.iconButton(c, Icon.Kind.GEAR, getString(R.string.settings)) { open(Intent(c, SettingsActivity::class.java)) })
        }
        col.addView(top, Ui.full())

        // The dial, and the readouts: under it when the phone is upright, beside it when it lies.
        val clock = if (wide) Ui.row(c) else Ui.column(c)
        dial = DialView(c)
        clock.addView(dial, if (wide) Ui.wrap() else Ui.full().apply { topMargin = Ui.dpi(c, 4) })
        val read = Ui.column(c).apply { gravity = Gravity.CENTER_HORIZONTAL }
        fun centred(v: TextView) = v.apply { gravity = Gravity.CENTER }
        hour = centred(Ui.text(c, "", 56f, face = Ui.frank(c), bold = e))
        parts = centred(Ui.text(c, "", 16f, color = pal.onSurfaceVariant)).apply { fontFeatureSettings = "tnum"; visibility = View.GONE }
        // The chalakim and regaim, as figures: the number large, its name under it.
        val stats = Ui.row(c).apply { gravity = Gravity.CENTER }
        fun stat(label: Int): TextView {
            val box = Ui.column(c).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(Ui.dpi(c, 18), 0, Ui.dpi(c, 18), 0) }
            val num = Ui.text(c, "", if (e) 30f else 34f, bold = true).apply {
                fontFeatureSettings = "tnum"; gravity = Gravity.CENTER
                if (!e) { typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD); letterSpacing = -.02f }
            }
            box.addView(num, Ui.wrap())
            box.addView(Ui.quiet(c, getString(label), 13f), Ui.wrap())
            stats.addView(box, Ui.wrap())
            return num
        }
        chalakimN = stat(R.string.chalakim_label); regaimN = stat(R.string.regaim_label)
        date = centred(Ui.text(c, "", 20f, bold = e))
        parshaView = centred(Ui.quiet(c, "", 16f))
        read.addView(hour, Ui.full())
        read.addView(parts, Ui.full())
        read.addView(stats, Ui.full().apply { topMargin = Ui.dpi(c, 2) })
        read.addView(date, Ui.full().apply { topMargin = Ui.dpi(c, 12) })
        read.addView(parshaView, Ui.full().apply { topMargin = Ui.dpi(c, 2) })
        clock.addView(read, if (wide) Ui.weight().apply { marginStart = Ui.dpi(c, 16); gravity = Gravity.CENTER_VERTICAL }
            else Ui.full().apply { topMargin = Ui.dpi(c, 4) })
        col.addView(clock, Ui.full())

        // An update, when one waits for a tap.
        update = Ui.column(c)
        col.addView(update, Ui.full())

        // What today is and adds.
        todayCard = Ui.card(c)
        todayCard.addView(Ui.header(c, getString(R.string.today)))
        today = Ui.column(c).apply { setPadding(Ui.dpi(c, 20), 0, Ui.dpi(c, 20), Ui.dpi(c, 16)) }
        todayCard.addView(today, Ui.full())
        col.addView(todayCard, Ui.cardParams(c).apply { topMargin = Ui.dpi(c, 20) })

        // The tefilot.
        tefilot = Ui.card(c)
        col.addView(tefilot, Ui.cardParams(c))

        // Everything secondary, folded.
        val zCard = Ui.card(c)
        val head = Ui.row(c).apply { setPadding(Ui.dpi(c, 20), Ui.dpi(c, 8), Ui.dpi(c, 14), Ui.dpi(c, 8)); minimumHeight = Ui.dpi(c, 56) }
        head.addView(Ui.text(c, getString(R.string.zmanim_title), 18f, bold = true), Ui.weight())
        val chevron = iconView(c, Icon.Kind.EXPAND, 24, pal.onSurfaceVariant)
        head.addView(chevron)
        details = Ui.column(c).apply { visibility = View.GONE; setPadding(Ui.dpi(c, 20), 0, Ui.dpi(c, 20), Ui.dpi(c, 18)) }
        Ui.pressable(head)
        head.tag = "details"
        head.contentDescription = getString(R.string.zmanim_title)
        head.setOnClickListener {
            val open = details.visibility != View.VISIBLE
            details.visibility = if (open) View.VISIBLE else View.GONE
            chevron.setImageDrawable(Icon(c, if (open) Icon.Kind.COLLAPSE else Icon.Kind.EXPAND).apply { color = pal.onSurfaceVariant })
        }
        zCard.addView(head, Ui.full())
        val sunRow = Ui.row(c).apply { setPadding(0, Ui.dpi(c, 4), 0, Ui.dpi(c, 8)) }
        fun sunCell(k: Icon.Kind): TextView {
            val cell = Ui.row(c)
            cell.addView(iconView(c, k, 22, pal.primary))
            val t = Ui.text(c, "", 17f, bold = true).apply { setPadding(Ui.dpi(c, 8), 0, 0, 0); fontFeatureSettings = "tnum" }
            cell.addView(t)
            sunRow.addView(cell, Ui.weight())
            return t
        }
        sunrise = sunCell(Icon.Kind.SUNRISE); sunset = sunCell(Icon.Kind.SUNSET)
        details.addView(sunRow, Ui.full())
        details.addView(Ui.quiet(c, getString(R.string.zmaniyot), 13f), Ui.full().apply { topMargin = Ui.dpi(c, 4); bottomMargin = Ui.dpi(c, 4) })
        zmanim = Ui.column(c)
        details.addView(zmanim, Ui.full())
        molad = Ui.quiet(c, "", 14f).apply { setLineSpacing(0f, 1.1f) }
        details.addView(molad, Ui.full().apply { topMargin = Ui.dpi(c, 12) })
        zCard.addView(details, Ui.full())
        col.addView(zCard, Ui.cardParams(c))

        if (e) setContentView(Ui.scroll(c, col)) else {
            // One UI's floating tab bar: the clock, the siddur, settings.
            col.setPadding(col.paddingLeft, col.paddingTop, col.paddingRight, Ui.dpi(c, 112))
            val frame = android.widget.FrameLayout(c)
            frame.addView(Ui.scroll(c, col))
            val pill = Ui.row(c).apply {
                setPadding(Ui.dpi(c, 8), Ui.dpi(c, 8), Ui.dpi(c, 8), Ui.dpi(c, 8))
                background = Ui.box(c, pal.card, 0, Ui.dp(c, 100f))
                elevation = Ui.dp(c, 6f)
            }
            fun tab(k: Icon.Kind, label: Int, on: Boolean, go: (() -> Unit)?) {
                val t = android.widget.FrameLayout(c).apply {
                    contentDescription = getString(label)
                    if (on) background = Ui.box(c, Ui.alpha(pal.onSurface, .1f), 0, Ui.dp(c, 100f))
                    if (go != null) { Ui.pressable(this, Ui.dp(c, 100f)); setOnClickListener { go() } }
                    addView(iconView(c, k, 24, pal.onSurface), android.widget.FrameLayout.LayoutParams(Ui.dpi(c, 24), Ui.dpi(c, 24), Gravity.CENTER))
                }
                pill.addView(t, LinearLayout.LayoutParams(Ui.dpi(c, 72), Ui.dpi(c, 52)).apply { marginStart = Ui.dpi(c, 2); marginEnd = Ui.dpi(c, 2) })
            }
            tab(Icon.Kind.CLOCK, R.string.clock, true, null)
            tab(Icon.Kind.BOOK, R.string.siddur, false) { open(Intent(c, SiddurActivity::class.java)) }
            tab(Icon.Kind.GEAR, R.string.settings, false) { open(Intent(c, SettingsActivity::class.java)) }
            frame.addView(pill, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = Ui.dpi(c, 20) })
            setContentView(frame)
        }
        renderUpdate()
        Notifier.channels(c)
        Place.refresh(c) { Scheduler.replan(c); render() }
        Updater.check(c) { renderUpdate() }
    }

    /** An update, when one waits for a tap. */
    private fun renderUpdate() {
        val c = this
        update.removeAllViews()
        Updater.waiting(c)?.let { v ->
            update.addView(Ui.button(c, getString(R.string.update_fmt, v), 15f, tonal = true) { Updater.install(c, byUser = true) },
                Ui.full().apply { topMargin = Ui.dpi(c, 16) })
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::dial.isInitialized) return
        if (look != lookKey()) { recreate(); return }
        Scheduler.run(this)
        handler.post(tick)
        running = !still()
        if (running) handler.postDelayed(frame, 40)
    }

    override fun onPause() { super.onPause(); handler.removeCallbacks(tick); handler.removeCallbacks(frame); running = false }

    private fun open(i: Intent) { startActivity(i); Ui.noTransition(this) }

    private fun place() = Place.load(this)

    /** The hand and the hour, its chalakim and regaim. */
    private fun live(place: Place = place(), t: Long = System.currentTimeMillis()): Zmanim.Now? {
        val n = Zmanim.now(t, place.lat, place.lon)
        dial.now = n; dial.t = t; dial.place = place; dial.invalidate()
        if (n == null) {
            hour.text = getString(R.string.polar); parts.text = ""; chalakimN.text = "—"; regaimN.text = "—"
        } else {
            hour.text = n.letter + "׳"
            chalakimN.text = String.format(java.util.Locale.ROOT, "%04d", n.chalakim.toInt())
            regaimN.text = String.format(java.util.Locale.ROOT, "%02d", n.regaim.toInt())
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
        date.text = cal.format(t)
        parshaView.text = parsha?.let { (if (he) "פרשת " else "Parashat ") + Parsha.name(it, he) } ?: ""
        parshaView.visibility = if (parsha == null) View.GONE else View.VISIBLE
        where.text = getString(if (place.here) R.string.my_location else R.string.jerusalem)
        val fmt = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of(place.tz))
        sunrise.text = n?.let { fmt.format(Instant.ofEpochMilli(it.period.sun.sunrise)) } ?: "—"
        sunset.text = n?.let { fmt.format(Instant.ofEpochMilli(it.period.sun.sunset)) } ?: "—"
        // The named zmanim, in sha'ot zmaniyot (the dial's own unit, not civil time); the next one marked.
        zmanim.removeAllViews()
        val sunToday = Zmanim.sunTimes(t, place.lat, place.lon)
        if (sunToday != null) {
            val next = Zmanim.Zman.entries.firstOrNull { it.at(sunToday) > t }
            for (z in Zmanim.Zman.entries) zmanim.addView(line(Notifier.zmanName(z), z.isolated, z == next), Ui.full())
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
        b.setSpan(ForegroundColorSpan(Ui.ink(this)), st, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** A zman and its hour: the next one in the accent colour, bold, with a dot (modern) or ‣ (e-ink). */
    private fun line(name: String, value: String, mark: Boolean) = Ui.row(this).apply {
        val c = context; val pal = Ui.pal(c)
        setPadding(Ui.dpi(c, if (mark && !Ui.eink(c)) 10 else 0), Ui.dpi(c, 6), Ui.dpi(c, if (mark && !Ui.eink(c)) 10 else 0), Ui.dpi(c, 6))
        if (mark && !Ui.eink(c)) background = Ui.box(c, pal.primaryContainer, 0, Ui.dp(c, 12f))
        val color = if (mark && !Ui.eink(c)) pal.onPrimaryContainer else Ui.ink(c)
        addView(Ui.text(c, (if (mark && Ui.eink(c)) "‣ " else "") + name, 15f, bold = mark, color = color), Ui.weight())
        addView(Ui.text(c, value, 15f, bold = true, color = color).apply { fontFeatureSettings = "tnum" }, Ui.wrap())
    }

    /** What today is and adds (only what is out of the ordinary), and the tefilot, the one it is time for marked. */
    private fun renderToday(n: Zmanim.Now?, torah: java.time.LocalDate) {
        today.removeAllViews(); tefilot.removeAllViews()
        val c = this
        val pal = Ui.pal(c)
        val e = Ui.eink(c)
        val now = Tefila.current(n)
        val place = place()
        val day = Day(torah, place.israel, place.jerusalem)
        val s = Prefs.Settings(this)
        val he = Lang.hebrew()
        val notes = Rules.notes(Ctx(day, now?.service ?: Service.SHACHARIT, s.minyan, s.woman), he, brief = true)
        for (note in notes) today.addView(Ui.text(c, note, 16f).apply {
            setLineSpacing(0f, 1.1f); setPadding(0, Ui.dpi(c, 3), 0, Ui.dpi(c, 3))
        }, Ui.full())
        day.next().fast?.let { f ->
            today.addView(Ui.text(c, getString(R.string.tomorrow) + ": " + Announce.fastName(f, he), 16f, bold = true)
                .apply { setPadding(0, Ui.dpi(c, 3), 0, Ui.dpi(c, 3)) }, Ui.full())
        }
        todayCard.visibility = if (today.childCount == 0) View.GONE else View.VISIBLE
        for (tf in Tefila.entries) {
            val cur = tf == now
            val r = Ui.row(c).apply {
                setPadding(Ui.dpi(c, 20), Ui.dpi(c, 14), Ui.dpi(c, 14), Ui.dpi(c, 14))
                minimumHeight = Ui.dpi(c, 72)
                Ui.pressable(this)
                setOnClickListener { open(Intent(c, SiddurActivity::class.java).putExtra("service", tf.service.name)) }
            }
            val label = Ui.column(c)
            val title = Ui.row(c)
            title.addView(Ui.text(c, getString(tf.title), 20f, bold = cur || e))
            if (cur) title.addView(Ui.text(c, getString(R.string.now_mark), 12f, bold = true,
                color = if (e) Ui.paper(c) else pal.onPrimary).apply {
                background = if (e) Ui.box(c, Ui.ink(c), 0) else Ui.box(c, pal.primary, 0, Ui.dp(c, 100f))
                setPadding(Ui.dpi(c, 10), Ui.dpi(c, 2), Ui.dpi(c, 10), Ui.dpi(c, 3))
            }, Ui.wrap().apply { marginStart = Ui.dpi(c, 10) })
            label.addView(title)
            label.addView(Ui.quiet(c, getString(tf.window), 14f).apply { setPadding(0, Ui.dpi(c, 2), 0, 0) })
            r.addView(label, Ui.weight())
            r.addView(iconView(c, Icon.Kind.CHEVRON, 24, pal.onSurfaceVariant))
            if (tf != Tefila.entries.first()) tefilot.addView(Ui.divider(c))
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
