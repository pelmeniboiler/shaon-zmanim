package io.github.pelmeniboiler.shaon

import android.content.Context
import android.content.SharedPreferences

/** The settings, all in one place. Defaults: what a first install starts with. */
object Prefs {
    fun of(c: Context): SharedPreferences = c.getSharedPreferences("shaon", Context.MODE_PRIVATE)

    val ZMAN_DEFAULTS = mapOf(
        Zmanim.Zman.NETZ to false, Zmanim.Zman.SHEMA to true, Zmanim.Zman.TEFILA to true,
        Zmanim.Zman.CHATZOT to false, Zmanim.Zman.MGEDOLA to false, Zmanim.Zman.MKETANA to true,
        Zmanim.Zman.PLAG to false, Zmanim.Zman.SHKIA to true,
    )
    val LEADS = listOf(0, 5, 10, 15, 30)
    val CANDLES = listOf(18, 20, 22, 30, 40)
    val HAVDALAH = listOf(25, 42, 50, 72)

    class Settings(c: Context) {
        private val p = of(c)
        fun zman(z: Zmanim.Zman) = p.getBoolean("z_${z.name}", ZMAN_DEFAULTS.getValue(z))
        val lead get() = p.getInt("lead", 15)
        val hours get() = p.getBoolean("hours", false)
        val candles get() = p.getBoolean("candles", true)
        /** Minutes before shkia; Jerusalem's custom is 40. */
        fun candleMinutes(place: Place) = p.getInt("candle_min", if (place.here) 18 else 40)
        val molad get() = p.getBoolean("molad", true)
        val quiet get() = p.getBoolean("quiet", true)
        val havdalah get() = p.getInt("havdalah_min", 50)
        val ongoing get() = p.getBoolean("ongoing", false)
        val interlinear get() = p.getBoolean("interlinear", true)
        /** Fasts, the Omer, Chanukah, Rosh Chodesh, the seasons. */
        val announce get() = p.getBoolean("announce", true)
        /** The siddur: with a minyan (Kaddish, Kedusha, the Torah reading) or alone. */
        val minyan get() = p.getBoolean("minyan", false)
        /** The siddur: the morning blessings a woman says. */
        val woman get() = p.getBoolean("woman", true)
    }
}
