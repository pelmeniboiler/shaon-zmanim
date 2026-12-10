package io.github.pelmeniboiler.shaon

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build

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

        fun canLocate(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        /**
         * Where the phone is, when the user chose "here" and allowed it: never asks, only looks
         * (the last fix any provider has, or a fresh network one). [changed] runs if it moved.
         */
        fun refresh(c: Context, changed: () -> Unit) {
            if (!load(c).here || !canLocate(c)) return
            val lm = c.getSystemService(LocationManager::class.java) ?: return
            fun save(l: Location) {
                val old = load(c)
                saveHere(c, l.latitude, l.longitude)
                if (Math.abs(old.lat - l.latitude) > 0.005 || Math.abs(old.lon - l.longitude) > 0.005) changed()
            }
            val known: Location? = try {
                listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                    .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
            } catch (_: SecurityException) { null }
            if (known != null && System.currentTimeMillis() - known.time < 6 * 3600_000L) { save(known); return }
            if (Build.VERSION.SDK_INT >= 30) try {
                lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, c.mainExecutor) { l -> if (l != null) save(l) }
                return
            } catch (_: Exception) { /* no network provider */ }
            if (known != null) save(known)
        }
    }
}
