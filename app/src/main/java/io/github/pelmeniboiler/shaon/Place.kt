package io.github.pelmeniboiler.shaon

import android.content.Context

/** Where the clock is set: Jerusalem by default, or this device's position when asked. */
data class Place(val lat: Double, val lon: Double, val tz: String, val here: Boolean) {
    val israel get() = Zmanim.inIsrael(lat, lon)
    /** A walled city: Purim on the 15th (Shushan Purim). */
    val jerusalem get() = lat in 31.70..31.86 && lon in 35.13..35.31

    companion object {
        val JERUSALEM = Place(31.778, 35.235, "Asia/Jerusalem", false)

        fun load(c: Context): Place {
            val p = Prefs.of(c)
            if (!p.getBoolean("here", false)) return JERUSALEM
            return Place(p.getFloat("lat", 31.778f).toDouble(), p.getFloat("lon", 35.235f).toDouble(),
                java.util.TimeZone.getDefault().id, true)
        }

        fun saveHere(c: Context, lat: Double, lon: Double) = Prefs.of(c).edit()
            .putBoolean("here", true).putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()

        fun saveJerusalem(c: Context) = Prefs.of(c).edit().putBoolean("here", false).apply()
    }
}
