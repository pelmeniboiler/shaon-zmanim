package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View

class SettingsActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        render()
    }

    override fun onResume() { super.onResume(); render() }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        if (Place.canLocate(this)) {
            Prefs.of(this).edit().putBoolean("here", true).apply()
            Place.refresh(this) { Scheduler.replan(this) }
            Scheduler.replan(this)
        }
        render()
    }

    private fun render() {
        val c = this
        val p = Prefs.of(c)
        val s = Prefs.Settings(c)
        val place = Place.load(c)
        fun flag(key: String, label: Int, v: Boolean, summary: CharSequence? = null) =
            CheckRow(c, getString(label), v, summary) { p.edit().putBoolean(key, it).apply(); Scheduler.replan(c) }
        fun choice(key: String, label: (Int) -> String, values: List<Int>, v: Int) =
            ChoiceRow(c, label, values, v) { p.edit().putInt(key, it).apply(); Scheduler.replan(c) }

        val page = Ui.column(c)
        page.addView(Ui.topBar(this, getString(R.string.settings)), Ui.full())
        val col = Ui.column(c).apply { val pad = Ui.dpi(c, 16); setPadding(pad, 0, pad, Ui.dpi(c, 24)) }
        page.addView(col, Ui.full())
        /** A titled card of rows, dividers between them. */
        fun section(title: Int?, vararg rows: View) {
            if (title != null) col.addView(Ui.header(c, getString(title)).apply { setPadding(Ui.dpi(c, 20), Ui.dpi(c, 20), Ui.dpi(c, 20), Ui.dpi(c, 8)) })
            val card = Ui.card(c)
            rows.forEachIndexed { k, v -> if (k > 0) card.addView(Ui.divider(c)); card.addView(v, Ui.full()) }
            col.addView(card, Ui.full().apply { if (title == null) topMargin = Ui.dpi(c, 12) })
        }
        fun notice(text: Int, action: Int, go: () -> Unit) = Ui.column(c).apply {
            setPadding(Ui.dpi(c, 20), Ui.dpi(c, 16), Ui.dpi(c, 20), Ui.dpi(c, 16))
            addView(Ui.text(c, getString(text), 16f), Ui.full())
            addView(Ui.button(c, getString(action), 15f, tonal = true) { go() }, Ui.wrap().apply { topMargin = Ui.dpi(c, 12) })
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            section(null, notice(R.string.notifications_off, R.string.notifications_allow) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            })
        if (!Scheduler.canExact(c) && Build.VERSION.SDK_INT >= 31)
            section(null, notice(R.string.exact_off, R.string.exact_allow) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            })

        section(R.string.place_settings, CheckRow(c, getString(R.string.place_toggle), place.here,
            getString(R.string.place_off_summary)) { on ->
            if (!on) { Place.saveJerusalem(c); Scheduler.replan(c) }
            else if (Place.canLocate(c)) { p.edit().putBoolean("here", true).apply(); Place.refresh(c) { Scheduler.replan(c) }; Scheduler.replan(c) }
            else requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        })

        val zs = Zmanim.Zman.entries.map { z ->
            CheckRow(c, Notifier.zmanName(z), s.zman(z), getString(R.string.zman_hour_fmt, z.isolated)) {
                p.edit().putBoolean("z_${z.name}", it).apply(); Scheduler.replan(c)
            } as View
        }
        section(R.string.named_zmanim, *(zs + choice("lead",
            { if (it == 0) getString(R.string.lead_zero) else getString(R.string.lead_fmt, it) }, Prefs.LEADS, s.lead)).toTypedArray())
        section(R.string.notifications, flag("hours", R.string.hours_toggle, s.hours), flag("ongoing", R.string.ongoing_toggle, s.ongoing))

        section(R.string.shabbat_yomtov,
            flag("candles", R.string.candles_toggle, s.candles),
            choice("candle_min", { getString(R.string.candle_min_fmt, it) }, Prefs.CANDLES, s.candleMinutes(place)),
            flag("quiet", R.string.quiet_toggle, s.quiet),
            choice("havdalah_min", { getString(R.string.havdalah_fmt, it) }, Prefs.HAVDALAH, s.havdalah),
            flag("molad", R.string.molad_toggle, s.molad),
            flag("announce", R.string.announce_toggle, s.announce))

        section(R.string.siddur_settings, flag("minyan", R.string.minyan_toggle, s.minyan), flag("woman", R.string.woman_toggle, s.woman))

        section(R.string.appearance, CheckRow(c, getString(R.string.eink_toggle), Ui.eink(c), getString(R.string.eink_summary)) {
            p.edit().putBoolean("eink", it).apply(); recreate()
        })

        section(R.string.about_title, Ui.quiet(c, getString(R.string.about), 14f).apply {
            setLineSpacing(0f, 1.15f); setPadding(Ui.dpi(c, 20), Ui.dpi(c, 16), Ui.dpi(c, 20), Ui.dpi(c, 16))
        })

        setContentView(Ui.scroll(c, page))
    }
}
