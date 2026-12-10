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

/** The clock, as the site's shaon.zmanim window shows it, with the tefilot under it. */
class MainActivity : Activity() {
    private lateinit var dial: DialView
    private lateinit var hour: TextView
    private lateinit var chalakim: TextView
    private lateinit var date: TextView
    private lateinit var sun: TextView
    private lateinit var zmanim: LinearLayout
    private lateinit var molad: TextView
    private lateinit var tefilot: LinearLayout
    private lateinit var notice: LinearLayout
    private lateinit var jlmBtn: TextView
    private lateinit var hereBtn: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        // E-ink first: no animation. The readouts are redrawn every 20 seconds, as the site's are in e-ink.
        override fun run() { render(); handler.postDelayed(this, 20_000) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        val c = this
        val col = Ui.column(c).apply {
            val p = Ui.dpi(c, 18); setPadding(p, p, p, p)
        }
        val top = Ui.row(c)
        top.addView(Ui.text(c, getString(R.string.app_name), 22f, bold = true), Ui.weight())
        top.addView(Ui.button(c, getString(R.string.settings), 15f) {
            startActivity(Intent(c, SettingsActivity::class.java)); Ui.noTransition(this)
        })
        col.addView(top, Ui.full())

        notice = Ui.column(c)
        col.addView(notice, Ui.full())

        dial = DialView(c)
        col.addView(dial, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = Ui.dpi(c, 8)
        })

        val big = Ui.row(c).apply { gravity = Gravity.CENTER }
        hour = Ui.text(c, "", 30f, bold = true, face = Ui.frank(c))
        chalakim = Ui.text(c, "", 17f)
        big.addView(hour, Ui.wrap())
        big.addView(View(c), LinearLayout.LayoutParams(Ui.dpi(c, 16), 1))
        big.addView(chalakim, Ui.wrap())
        col.addView(big, Ui.full())

        date = Ui.text(c, "", 17f).apply { gravity = Gravity.CENTER }
        col.addView(date, Ui.full())
        sun = Ui.text(c, "", 15f).apply { gravity = Gravity.CENTER }
        col.addView(sun, Ui.full())

        val locRow = Ui.row(c).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dpi(c, 8), 0, 0) }
        jlmBtn = Ui.button(c, getString(R.string.jerusalem), 15f) { Place.saveJerusalem(c); placeChanged() }
        hereBtn = Ui.button(c, getString(R.string.my_location), 15f) { askLocation() }
        locRow.addView(jlmBtn, Ui.wrap())
        locRow.addView(View(c), LinearLayout.LayoutParams(Ui.dpi(c, 8), 1))
        locRow.addView(hereBtn, Ui.wrap())
        col.addView(locRow, Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.zmaniyot), 15f, bold = true))
        zmanim = Ui.column(c)
        col.addView(zmanim, Ui.full())
        molad = Ui.text(c, "", 15f).apply { setPadding(0, Ui.dpi(c, 8), 0, 0) }
        col.addView(molad, Ui.full())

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
        jlmBtn.isSelected = !place.here; hereBtn.isSelected = place.here
        val cal = HebrewDate(place)
        date.text = cal.format(t)
        val fmt = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of(place.tz))
        if (n == null) {
            hour.text = getString(R.string.polar); chalakim.text = ""; sun.text = ""
        } else {
            hour.text = n.letter + "׳"
            chalakim.text = getString(R.string.chalakim_fmt, n.chalakim.toInt())
            sun.text = getString(R.string.sun_fmt, fmt.format(Instant.ofEpochMilli(n.period.sun.sunrise)),
                fmt.format(Instant.ofEpochMilli(n.period.sun.sunset)))
        }
        // The named zmanim, in sha'ot zmaniyot (the dial's own unit, not civil time); the next one inverted.
        zmanim.removeAllViews()
        val today = Zmanim.sunTimes(t, place.lat, place.lon)
        if (today != null) {
            val next = Zmanim.Zman.entries.firstOrNull { it.at(today) > t }
            for (z in Zmanim.Zman.entries) zmanim.addView(line(Notifier.zmanName(z), z.isolated, z == next), Ui.full())
        }
        val m = Zmanim.nextMolad(t)
        molad.text = Notifier.moladLine(this, m, cal.monthName(cal.torahDay(m.at).plusDays(3)))
        renderTefilot(n)
    }

    private fun line(name: String, value: String, mark: Boolean) = Ui.row(this).apply {
        setPadding(Ui.dpi(context, 6), Ui.dpi(context, 2), Ui.dpi(context, 6), Ui.dpi(context, 2))
        val a = Ui.text(context, name, 16f); val b = Ui.text(context, value, 16f, bold = true)
        if (mark) {
            setBackgroundColor(Ui.ink(context)); a.setTextColor(Ui.paper(context)); b.setTextColor(Ui.paper(context))
        }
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
