package io.github.pelmeniboiler.shaon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * The clock's maths, ported from the site's scripts/zman-clock.js: time as sha'ot zmaniyot,
 * the daylight (sunrise→sunset) divided into 12 variable hours and likewise the night, with
 * 1080 chalakim to the hour and 76 regaim to the chelek. Solar position by the NOAA/SunCalc
 * equations. Times are epoch milliseconds throughout. Pure: no Android here, so it is tested on the JVM.
 */
object Zmanim {
    const val DAY_MS = 86_400_000L
    private const val RAD = PI / 180
    private const val J1970 = 2440588.0
    private const val J2000 = 2451545.0

    val HOUR_LETTERS = listOf("א", "ב", "ג", "ד", "ה", "ו", "ז", "ח", "ט", "י", "יא", "יב")

    data class Sun(val sunrise: Long, val sunset: Long)

    private fun toJulian(t: Long) = t.toDouble() / DAY_MS - 0.5 + J1970
    // Truncated, as new Date(ms) truncates, so the times agree with the site's to the millisecond.
    private fun fromJulian(j: Double) = ((j + 0.5 - J1970) * DAY_MS).toLong()

    /** Sunrise and sunset around the solar transit nearest [t]; null in polar day or night. */
    fun sunTimes(t: Long, lat: Double, lon: Double): Sun? {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toJulian(t) - J2000
        val n = Math.round(d - 0.0009 - lw / (2 * PI)).toDouble()
        val ds = 0.0009 + lw / (2 * PI) + n
        val m = RAD * (357.5291 + 0.98560028 * ds)
        val c = RAD * (1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m))
        val l = m + c + RAD * 102.9372 + PI
        val dec = asin(sin(l) * sin(RAD * 23.4397))
        val jTransit = J2000 + ds + 0.0053 * sin(m) - 0.0069 * sin(2 * l)
        val cosH = (sin(RAD * -0.833) - sin(phi) * sin(dec)) / (cos(phi) * cos(dec))
        if (cosH < -1 || cosH > 1) return null
        val w = acos(cosH) / (2 * PI)
        return Sun(fromJulian(jTransit - w), fromJulian(jTransit + w))
    }

    data class Period(val start: Long, val end: Long, val day: Boolean, val sun: Sun)

    /** The zmanit period [now] falls in: sunrise→sunset, or sunset→the next sunrise. */
    fun period(now: Long, lat: Double, lon: Double): Period? {
        val today = sunTimes(now, lat, lon) ?: return null
        if (now < today.sunrise) {
            val y = sunTimes(now - DAY_MS, lat, lon) ?: return null
            return Period(y.sunset, today.sunrise, false, today)
        }
        if (now < today.sunset) return Period(today.sunrise, today.sunset, true, today)
        val t = sunTimes(now + DAY_MS, lat, lon) ?: return null
        return Period(today.sunset, t.sunrise, false, today)
    }

    data class Now(val period: Period, val hourF: Double, val hour: Int, val chalakim: Double) {
        val regaim get() = (chalakim % 1) * 76
        val letter get() = HOUR_LETTERS[hour]
    }

    fun now(t: Long, lat: Double, lon: Double): Now? {
        val p = period(t, lat, lon) ?: return null
        val frac = (t - p.start).toDouble() / (p.end - p.start)
        val hourF = minOf(11.9999, frac * 12)
        val hour = floor(hourF).toInt()
        return Now(p, hourF, hour, (hourF - hour) * 1080)
    }

    /** The named zmanim, GRA: a fixed count of zmanit hours from netz. */
    enum class Zman(val hours: Double, val display: String, val he: String, val tl: String) {
        NETZ(0.0, "0", "הנץ", "Netz"),
        SHEMA(3.0, "3", "סוף ק״ש", "Sof Shema"),
        TEFILA(4.0, "4", "סוף תפילה", "Sof Tefila"),
        CHATZOT(6.0, "6", "חצות", "Chatzot"),
        MGEDOLA(6.5, "6½", "מנחה גדולה", "Mincha Gedola"),
        MKETANA(9.5, "9½", "מנחה קטנה", "Mincha Ketana"),
        PLAG(10.75, "10¾", "פלג המנחה", "Plag HaMincha"),
        SHKIA(12.0, "12", "שקיעה", "Shkia");

        /** The number kept left to right inside Hebrew text, so 6½ doesn't read ½6. */
        val isolated get() = "\u2066$display\u2069"

        fun at(sun: Sun) = sun.sunrise + ((sun.sunset - sun.sunrise) / 12.0 * hours).roundToLong()
    }

    // --- The molad (Rambam, Kiddush HaChodesh) -------------------------------------------
    // One month = 765433 chalakim; anchored on the molad of Tishrei 5785, Thursday 9h 391ch.
    private const val CHELEK_MS = 3_600_000.0 / 1080
    private const val MOLAD_MONTH_CH = 765_433L
    private const val MOLAD_MONTH_MS = MOLAD_MONTH_CH * CHELEK_MS
    private const val MOLAD_ANCHOR_CH = 54_758_342_911L
    private const val MOLAD_ANCHOR_MS = 1_727_914_860_000L // Date.UTC(2024, 9, 3, 0, 21, 0)

    /** Day of week (0 = Yom Rishon), hours from 6pm and chalakim: the form announced in shul. */
    data class Molad(val dow: Int, val hours: Int, val chalakim: Int, val at: Long) {
        /** In the clock of the evening the day starts on: 6pm + hours. */
        val civil get() = "%02d:%02d".format((hours + 18) % 24, chalakim / 18)
    }

    private fun moladK(k: Long): Molad {
        val total = MOLAD_ANCHOR_CH + k * MOLAD_MONTH_CH
        val within = total % 25920
        return Molad(((total / 25920) % 7).toInt(), (within / 1080).toInt(), (within % 1080).toInt(),
            (MOLAD_ANCHOR_MS + k * MOLAD_MONTH_MS).roundToLong())
    }

    fun nextMolad(t: Long) = moladK(ceil((t - MOLAD_ANCHOR_MS) / MOLAD_MONTH_MS).toLong())
    fun nearestMolad(t: Long) = moladK(Math.round((t - MOLAD_ANCHOR_MS) / MOLAD_MONTH_MS))

    // Moon phase (0 new … 0.5 full) from the 2000-01-06 18:14 UTC new moon.
    private const val SYNODIC = 29.530588853 * DAY_MS
    private const val NEW_MOON_EPOCH = 947_182_440_000L
    fun moonPhase(t: Long): Double = (((t - NEW_MOON_EPOCH) % SYNODIC) + SYNODIC) % SYNODIC / SYNODIC

    /** Every sha'ah zmanit's start in [from, to): its letter index and whether it is a day hour. */
    data class HourStart(val at: Long, val hour: Int, val day: Boolean)

    fun hourStarts(from: Long, to: Long, lat: Double, lon: Double): List<HourStart> {
        val out = mutableListOf<HourStart>()
        var t = from - DAY_MS
        while (t < to + DAY_MS) {
            val sun = sunTimes(t, lat, lon)
            val next = sunTimes(t + DAY_MS, lat, lon)
            if (sun != null) {
                val dayLen = (sun.sunset - sun.sunrise) / 12.0
                for (k in 0 until 12) out += HourStart(sun.sunrise + (dayLen * k).roundToLong(), k, true)
                if (next != null) {
                    val nightLen = (next.sunrise - sun.sunset) / 12.0
                    for (k in 0 until 12) out += HourStart(sun.sunset + (nightLen * k).roundToLong(), k, false)
                }
            }
            t += DAY_MS
        }
        return out.filter { it.at in from until to }.distinctBy { it.at / 1000 }.sortedBy { it.at }
    }

    /** Is the point within the rough bounds of the Land of Israel (for one day of Yom Tov)? */
    fun inIsrael(lat: Double, lon: Double) = lat in 29.4..33.4 && lon in 34.2..35.95

    internal fun near(a: Long, b: Long, ms: Long) = abs(a - b) <= ms
}
