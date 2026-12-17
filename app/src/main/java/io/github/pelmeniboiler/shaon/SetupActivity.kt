package io.github.pelmeniboiler.shaon

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.Gravity
import android.widget.LinearLayout

/**
 * The first run, once: where the zmanim are for, and the two things the siddur needs to know; then
 * Android's own questions (notifications, and the location if "here" was chosen). All of it can be
 * changed later in Settings.
 */
class SetupActivity : Activity() {
    private var here = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ui.window(this)
        val c = this
        val p = Prefs.of(c)
        val col = Ui.column(c).apply { val pad = Ui.dpi(c, 16); setPadding(pad, Ui.dpi(c, 24), pad, Ui.dpi(c, 24)) }
        // The clock itself says what the app is.
        val t = System.currentTimeMillis()
        col.addView(DialView(c).apply { this.t = t; now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon) },
            LinearLayout.LayoutParams(Ui.dpi(c, 200), (Ui.dpi(c, 200) * DialView.aspect(c)).toInt()).apply { gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(Ui.text(c, getString(R.string.setup_title), 28f, bold = Ui.eink(c)).apply { gravity = Gravity.CENTER },
            Ui.full().apply { topMargin = Ui.dpi(c, 16) })
        col.addView(Ui.quiet(c, getString(R.string.setup_lead), 16f).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.1f) },
            Ui.full().apply { topMargin = Ui.dpi(c, 6) })

        fun section(title: Int, vararg rows: View) {
            col.addView(Ui.header(c, getString(title)).apply { setPadding(Ui.dpi(c, 20), Ui.dpi(c, 24), Ui.dpi(c, 20), Ui.dpi(c, 8)) })
            val card = Ui.card(c)
            rows.forEachIndexed { k, v -> if (k > 0) card.addView(Ui.divider(c)); card.addView(v, Ui.full()) }
            col.addView(card, Ui.full())
        }
        lateinit var jer: CheckRow
        val hereRow = CheckRow(c, getString(R.string.setup_here), false, radio = true) { here = it; jer.set(!it) }
        jer = CheckRow(c, getString(R.string.setup_jerusalem), true, radio = true) { here = !it; hereRow.set(!it) }
        section(R.string.place_settings, hereRow, jer)

        val s = Prefs.Settings(c)
        section(R.string.siddur_settings,
            CheckRow(c, getString(R.string.minyan_toggle), s.minyan) { p.edit().putBoolean("minyan", it).apply() },
            CheckRow(c, getString(R.string.woman_toggle), s.woman) { p.edit().putBoolean("woman", it).apply() })
        col.addView(Ui.quiet(c, getString(R.string.setup_later), 14f).apply { setPadding(Ui.dpi(c, 20), Ui.dpi(c, 12), Ui.dpi(c, 20), 0) })

        col.addView(Ui.button(c, getString(R.string.setup_begin), 17f) { begin() },
            Ui.full().apply { topMargin = Ui.dpi(c, 24) })

        setContentView(Ui.scroll(c, col))
    }

    private fun begin() {
        if (here) Prefs.of(this).edit().putBoolean("here", true).apply() else Place.saveJerusalem(this)
        val ask = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) ask += Manifest.permission.POST_NOTIFICATIONS
        if (here) ask += Manifest.permission.ACCESS_COARSE_LOCATION
        val missing = ask.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) done() else requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) = done()

    private fun done() {
        // "Here" without leave to look: Jerusalem, until it is given in Settings.
        if (here && !Place.canLocate(this)) Place.saveJerusalem(this)
        Prefs.of(this).edit().putBoolean("setup", true).apply()
        Place.refresh(this) { Scheduler.replan(this) }
        Scheduler.replan(this)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        Ui.noTransition(this)
        finish()
    }
}
