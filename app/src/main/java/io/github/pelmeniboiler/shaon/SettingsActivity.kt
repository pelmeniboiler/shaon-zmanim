package io.github.pelmeniboiler.shaon

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ScrollView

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
        fun flag(key: String, label: Int, v: Boolean) =
            CheckRow(c, getString(label), v) { p.edit().putBoolean(key, it).apply(); Scheduler.replan(c) }
        fun cycle(key: String, label: Int, values: List<Int>, v: Int) =
            CycleRow(c, { getString(label, it) }, values, v) { p.edit().putInt(key, it).apply(); Scheduler.replan(c) }

        val col = Ui.column(c).apply { val pad = Ui.dpi(c, 18); setPadding(pad, pad, pad, pad) }
        val top = Ui.row(c)
        top.addView(Ui.button(c, "‹", 18f) { finish(); Ui.noTransition(this) })
        top.addView(Ui.text(c, "  " + getString(R.string.settings), 22f, bold = true), Ui.weight())
        col.addView(top, Ui.full())

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            col.addView(Ui.rule(c))
            col.addView(Ui.text(c, getString(R.string.notifications_off), 15f))
            col.addView(Ui.button(c, getString(R.string.notifications_allow), 15f) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }, Ui.full().apply { topMargin = Ui.dpi(c, 6) })
        }

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.place_settings), 15f, bold = true))
        col.addView(CheckRow(c, getString(R.string.place_toggle), place.here) { on ->
            if (!on) { Place.saveJerusalem(c); Scheduler.replan(c) }
            else if (Place.canLocate(c)) { p.edit().putBoolean("here", true).apply(); Place.refresh(c) { Scheduler.replan(c) }; Scheduler.replan(c) }
            else requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }, Ui.full())

        if (!Scheduler.canExact(c)) {
            col.addView(Ui.rule(c))
            col.addView(Ui.text(c, getString(R.string.exact_off), 15f))
            if (Build.VERSION.SDK_INT >= 31) col.addView(Ui.button(c, getString(R.string.exact_allow), 15f) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }, Ui.full())
        }

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.named_zmanim), 15f, bold = true))
        for (z in Zmanim.Zman.entries) col.addView(CheckRow(c, Notifier.zmanName(z) + "  (" + z.isolated + ")", s.zman(z)) {
            p.edit().putBoolean("z_${z.name}", it).apply(); Scheduler.replan(c)
        }, Ui.full())
        col.addView(cycle("lead", R.string.lead_fmt, Prefs.LEADS, s.lead), Ui.full())

        col.addView(Ui.rule(c))
        col.addView(flag("hours", R.string.hours_toggle, s.hours), Ui.full())
        col.addView(flag("ongoing", R.string.ongoing_toggle, s.ongoing), Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.shabbat_yomtov), 15f, bold = true))
        col.addView(flag("candles", R.string.candles_toggle, s.candles), Ui.full())
        col.addView(cycle("candle_min", R.string.candle_min_fmt, Prefs.CANDLES, s.candleMinutes(place)), Ui.full())
        col.addView(flag("molad", R.string.molad_toggle, s.molad), Ui.full())
        col.addView(flag("quiet", R.string.quiet_toggle, s.quiet), Ui.full())
        col.addView(cycle("havdalah_min", R.string.havdalah_fmt, Prefs.HAVDALAH, s.havdalah), Ui.full())
        if (s.quiet) col.addView(Ui.text(c, getString(R.string.quiet_note), 14f))
        col.addView(flag("announce", R.string.announce_toggle, s.announce), Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.siddur_settings), 15f, bold = true))
        col.addView(flag("minyan", R.string.minyan_toggle, s.minyan), Ui.full())
        col.addView(flag("woman", R.string.woman_toggle, s.woman), Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.about), 14f).apply { setLineSpacing(0f, 1.1f) })

        setContentView(ScrollView(c).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(col)
        })
    }
}
