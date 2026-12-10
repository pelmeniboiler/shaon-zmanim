package io.github.pelmeniboiler.shaon

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The clock, as the site's shaon.zmanim window lays it out (without the window): the dial beside
 * the readouts (the hour's letter, chalakim and regaim, the date, the place), and behind ⋯ the
 * sun's times, the zmanim in sha'ot zmaniyot and the molad. The tefilot and the luach under it.
 */
class MainActivity : Activity() {
    private lateinit var dial: DialView
    private lateinit var hour: TextView
    private lateinit var chalakim: TextView
    private lateinit var regaim: TextView
    private lateinit var date: TextView
    private lateinit var sun: TextView
    private lateinit var zmanTitle: TextView
    private lateinit var zmanim: LinearLayout
    private lateinit var molad: TextView
    private lateinit var tefilot: LinearLayout
    private lateinit var notice: LinearLayout
    private lateinit var loc: TextView
    private lateinit var details: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        // E-ink first: no animation. The readouts are redrawn every 20 seconds, as the site's are in e-ink.
        override fun run() { render(); handler.postDelayed(this, 20_000) }
    }

    private fun px(v: Float) = v * Ui.K

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        val c = this
        val col = Ui.column(c).apply {
            val p = Ui.dpi(c, 14); setPadding(p, p, p, p)
        }
        val top = Ui.row(c)
        top.addView(Ui.text(c, "🕰 " + getString(R.string.app_name), px(16f), bold = true), Ui.weight())
        top.addView(Ui.button(c, getString(R.string.settings), px(13f)) {
            startActivity(Intent(c, SettingsActivity::class.java)); Ui.noTransition(this)
        })
        col.addView(top, Ui.full())

        notice = Ui.column(c)
        col.addView(notice, Ui.full())

        // .zman-top: the dial, and beside it the readouts, right-aligned.
        val zTop = Ui.row(c).apply { setPadding(0, Ui.dpi(c, 12), 0, Ui.dpi(c, 6)) }
        dial = DialView(c)
        zTop.addView(dial, Ui.wrap())
        zTop.addView(View(c), LinearLayout.LayoutParams(Ui.dpi(c, 14), 1))
        val read = Ui.column(c).apply { gravity = Gravity.END }
        fun right(v: TextView) = v.apply { gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL }
        hour = right(Ui.text(c, "", px(26f), bold = true))
        chalakim = right(Ui.text(c, "", px(14f)))
        regaim = right(Ui.text(c, "", px(14f)))
        date = right(Ui.text(c, "", px(13f)))
        read.addView(hour, Ui.full())
        read.addView(chalakim, Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        read.addView(regaim, Ui.full().apply { topMargin = Ui.dpi(c, 2) })
        read.addView(View(c).apply { setBackgroundColor(Ui.ink(c)) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dpi(c, 1)).apply { topMargin = Ui.dpi(c, 6) })
        read.addView(date, Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        loc = Ui.button(c, "", px(12f)) {
            if (place().here) { Place.saveJerusalem(c); placeChanged() } else askLocation()
        }
        read.addView(loc, Ui.wrap().apply { topMargin = Ui.dpi(c, 6); gravity = Gravity.END })
        zTop.addView(read, Ui.weight())
        col.addView(zTop, Ui.full())

        // .zman-details: everything secondary folds behind ⋯.
        col.addView(View(c).apply { setBackgroundColor(Ui.ink(c)) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dpi(c, 1)))
        details = Ui.column(c).apply { visibility = View.GONE }
        col.addView(Ui.text(c, "⋯", px(15f)).apply {
            gravity = Gravity.CENTER; letterSpacing = 0.2f; setPadding(0, Ui.dpi(c, 2), 0, Ui.dpi(c, 2))
            isClickable = true
            setOnClickListener { details.visibility = if (details.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        }, Ui.full())
        sun = Ui.text(c, "", px(13f))
        details.addView(sun, Ui.full())
        zmanTitle = Ui.text(c, getString(R.string.zmaniyot), px(11f), bold = true)
        details.addView(zmanTitle, Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        zmanim = Ui.column(c)
        details.addView(zmanim, Ui.full())
        molad = Ui.text(c, "", px(11f))
        details.addView(molad, Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        col.addView(details, Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.tefilot), 15f, bold = true))
        tefilot = Ui.column(c)
        col.addView(tefilot, Ui.full())

        setContentView(ScrollView(c).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isScrollbarFadingEnabled = false
            isVerticalScrollBarEnabled = false
            addView(col)
        })
        Notifier.channels(c)
    }

    override fun onResume() {
        super.onResume()
        Scheduler.run(this)
        showNotice()
        handler.post(tick)
    }

    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun place() = Place.load(this)

    private fun render() {
        val place = place()
        val t = System.currentTimeMillis()
        val n = Zmanim.now(t, place.lat, place.lon)
        dial.now = n; dial.t = t; dial.invalidate()
        loc.text = Ui.sym(this, "📍 " + getString(if (place.here) R.string.my_location else R.string.jerusalem))
        val cal = HebrewDate(place)
        date.text = cal.format(t)
        val fmt = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of(place.tz))
        if (n == null) {
            hour.text = getString(R.string.polar); chalakim.text = ""; regaim.text = ""; sun.text = ""
        } else {
            hour.text = n.letter + "׳"
            chalakim.text = bold(getString(R.string.chalakim_label), String.format(java.util.Locale.ROOT, "%04d", n.chalakim.toInt()))
            regaim.text = bold(getString(R.string.regaim_label), String.format(java.util.Locale.ROOT, "%02d", n.regaim.toInt()))
            sun.text = Ui.sym(this, "🌅 " + fmt.format(Instant.ofEpochMilli(n.period.sun.sunrise)) +
                "    🌇 " + fmt.format(Instant.ofEpochMilli(n.period.sun.sunset)))
        }
        // The named zmanim, in sha'ot zmaniyot (the dial's own unit, not civil time), two columns; the next one bold, with ‣.
        zmanim.removeAllViews()
        val today = Zmanim.sunTimes(t, place.lat, place.lon)
        if (today != null) {
            val next = Zmanim.Zman.entries.firstOrNull { it.at(today) > t }
            val zs = Zmanim.Zman.entries
            for (i in zs.indices step 2) {
                val r = Ui.row(this)
                for (z in zs.subList(i, minOf(i + 2, zs.size))) {
                    r.addView(line(Notifier.zmanName(z), z.isolated, z == next), Ui.weight().apply { marginEnd = Ui.dpi(this@MainActivity, 8) })
                }
                zmanim.addView(r, Ui.full())
            }
        }
        val m = Zmanim.nextMolad(t)
        molad.text = Notifier.moladLine(this, m, cal.monthName(cal.torahDay(m.at).plusDays(3)))
        renderTefilot(n)
    }

    /** "chalakim 0329": the label, and the number bold. */
    private fun bold(label: String, num: String): CharSequence = android.text.SpannableStringBuilder(label + " ").apply {
        val st = length; append(num)
        setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), st, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun line(name: String, value: String, mark: Boolean) = Ui.row(this).apply {
        val a = Ui.text(context, (if (mark) "‣ " else "") + name, px(11f), bold = mark)
        val b = Ui.text(context, value, px(11f), bold = true)
        addView(a, Ui.weight()); addView(b, Ui.wrap())
    }

    /** Which tefila it is time for, by the GRA's hours; each opens its text. */
    private fun renderTefilot(n: Zmanim.Now?) {
        tefilot.removeAllViews()
        val now = Tefila.current(n)
        // What today is, and what it adds: the luach in a line (and tomorrow's fast, if there is one).
        val place = place()
        val t = System.currentTimeMillis()
        val torah = HebrewDate(place).torahDay(t)
        val today = Day(torah, place.israel, place.jerusalem)
        val s = Prefs.Settings(this)
        val he = Lang.hebrew()
        val notes = Rules.notes(Ctx(today, now?.service ?: Service.SHACHARIT, s.minyan, s.woman), he)
        tefilot.addView(Ui.text(this, notes.joinToString(" · "), 15f).apply { setPadding(0, Ui.dpi(context, 4), 0, Ui.dpi(context, 6)) }, Ui.full())
        today.next().fast?.let { f ->
            tefilot.addView(Ui.text(this, (if (he) "מחר: " else "Tomorrow: ") + Announce.fastName(f, he), 15f, bold = true), Ui.full())
        }
        for (tf in Tefila.entries) {
            val r = Ui.row(this).apply { setPadding(0, Ui.dpi(context, 4), 0, Ui.dpi(context, 4)) }
            val label = Ui.column(this)
            label.addView(Ui.text(this, getString(tf.title), 18f, bold = tf == now))
            label.addView(Ui.text(this, getString(tf.window), 14f))
            r.addView(label, Ui.weight())
            r.addView(Ui.button(this, getString(R.string.open_text), 15f) {
                startActivity(Intent(this, SiddurActivity::class.java).putExtra("service", tf.service.name)); Ui.noTransition(this)
            }.apply { isSelected = tf == now })
            tefilot.addView(r, Ui.full())
        }
        tefilot.addView(Ui.button(this, getString(R.string.siddur), 15f) {
            startActivity(Intent(this, SiddurActivity::class.java)); Ui.noTransition(this)
        }, Ui.wrap())
    }

    private fun showNotice() {
        notice.removeAllViews()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notice.addView(Ui.button(this, getString(R.string.allow_notifications), 15f) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            }, Ui.full())
        }
    }

    private fun askLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 1); return
        }
        val lm = getSystemService(LocationManager::class.java)
        val known: Location? = try {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        } catch (_: SecurityException) { null }
        if (known != null) { Place.saveHere(this, known.latitude, known.longitude); placeChanged(); return }
        if (Build.VERSION.SDK_INT >= 30) try {
            lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, mainExecutor) { loc ->
                if (loc != null) { Place.saveHere(this, loc.latitude, loc.longitude); placeChanged() }
            }
        } catch (_: Exception) { /* no provider: stay where we are */ }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        if (code == 1 && res.firstOrNull() == PackageManager.PERMISSION_GRANTED) askLocation()
        if (code == 2) { showNotice(); Scheduler.replan(this) }
    }

    private fun placeChanged() { Scheduler.replan(this); render() }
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
