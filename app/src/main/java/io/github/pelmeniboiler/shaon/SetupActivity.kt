package io.github.pelmeniboiler.shaon

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ScrollView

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
        val col = Ui.column(c).apply { val pad = Ui.dpi(c, 22); setPadding(pad, pad, pad, pad) }
        col.addView(Ui.text(c, getString(R.string.setup_title), 26f, bold = true), Ui.full())
        // The clock itself says what the app is.
        val t = System.currentTimeMillis()
        col.addView(DialView(c).apply { this.t = t; now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon) },
            android.widget.LinearLayout.LayoutParams(Ui.dpi(c, 220), Ui.dpi(c, 220)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = Ui.dpi(c, 12) })
        col.addView(Ui.rule(c))

        col.addView(Ui.text(c, getString(R.string.setup_place), 17f, bold = true), Ui.full())
        lateinit var jer: CheckRow
        val hereRow = CheckRow(c, getString(R.string.setup_here), false) { here = it; jer.set(!it) }
        jer = CheckRow(c, getString(R.string.setup_jerusalem), true) { here = !it; hereRow.set(!it) }
        col.addView(hereRow, Ui.full()); col.addView(jer, Ui.full())

        col.addView(Ui.rule(c))
        col.addView(Ui.text(c, getString(R.string.setup_siddur), 17f, bold = true), Ui.full())
        val s = Prefs.Settings(c)
        col.addView(CheckRow(c, getString(R.string.minyan_toggle), s.minyan) { p.edit().putBoolean("minyan", it).apply() }, Ui.full())
        col.addView(CheckRow(c, getString(R.string.woman_toggle), s.woman) { p.edit().putBoolean("woman", it).apply() }, Ui.full())

        col.addView(Ui.button(c, getString(R.string.setup_begin), 19f) { begin() },
            Ui.full().apply { topMargin = Ui.dpi(c, 18) })

        setContentView(ScrollView(c).apply { overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false; addView(col) })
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
