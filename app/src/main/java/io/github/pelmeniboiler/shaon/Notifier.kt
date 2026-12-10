package io.github.pelmeniboiler.shaon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifier {
    private const val CH_ZMANIM = "zmanim"
    private const val CH_HOURS = "hours"
    private const val CH_SHABBAT = "shabbat"
    private const val CH_CLOCK = "clock"
    private const val CH_LUACH = "luach"
    private const val ID_CLOCK = 1
    private const val ID_CANDLES = 2
    private const val ID_HOUR = 3

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CH_ZMANIM, c.getString(R.string.ch_zmanim), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_HOURS, c.getString(R.string.ch_hours), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_SHABBAT, c.getString(R.string.ch_shabbat), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CH_LUACH, c.getString(R.string.ch_luach), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CH_CLOCK, c.getString(R.string.ch_clock), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false); setSound(null, null); enableVibration(false)
            },
        ))
    }

    private fun open(c: Context) = PendingIntent.getActivity(c, 0,
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE)

    private fun base(c: Context, channel: String) = Notification.Builder(c, channel)
        .setSmallIcon(R.drawable.ic_stat_dial)
        .setContentIntent(open(c))
        .setAutoCancel(true)

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun zmanName(z: Zmanim.Zman) = if (Lang.hebrew()) z.he else z.tl

    fun send(c: Context, e: Event, place: Place) {
        channels(c)
        when (e) {
            is Event.Zman -> {
                val text = if (e.lead == 0) c.getString(R.string.zman_now, e.zman.isolated)
                else c.getString(R.string.zman_in, e.lead, e.zman.isolated)
                nm(c).notify(100 + e.zman.ordinal, base(c, CH_ZMANIM)
                    .setContentTitle(zmanName(e.zman)).setContentText(text)
                    .setWhen(e.zmanAt).setShowWhen(true).build())
            }
            is Event.Hour -> if (e.chime) {
                val title = c.getString(if (e.day) R.string.hour_day else R.string.hour_night, Zmanim.HOUR_LETTERS[e.hour])
                nm(c).notify(ID_HOUR, base(c, CH_HOURS).setContentTitle(title)
                    .setContentText(HebrewDate(place).format(e.at + 1000)).setShowWhen(false).build())
            }
            is Event.Announce -> nm(c).notify(200 + e.id, base(c, CH_LUACH)
                .setContentTitle(e.title).setContentText(e.text).setStyle(Notification.BigTextStyle().bigText(e.text))
                .setWhen(e.at).setShowWhen(true).build())
            is Event.Candles -> {
                val mins = ((e.shkia - e.at) / 60_000).toInt()
                var text = c.getString(R.string.candles_text, mins)
                if (e.molad != null) text += "\n" + moladLine(c, e.molad, e.month)
                nm(c).notify(ID_CANDLES, base(c, CH_SHABBAT)
                    .setContentTitle(c.getString(if (e.shabbat) R.string.candles_shabbat else R.string.candles_yomtov))
                    .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                    .setWhen(e.at).setShowWhen(true).build())
            }
        }
    }

    fun clearForShabbat(c: Context) {
        val nm = nm(c)
        for (n in nm.activeNotifications) if (n.id != ID_CLOCK && n.id != ID_CANDLES) nm.cancel(n.id)
    }

    fun moladLine(c: Context, m: Zmanim.Molad, month: String?) =
        c.getString(R.string.molad_line, month ?: "", HebrewDate.weekday(m.dow), m.civil, m.hours, m.chalakim)

    /** The ongoing clock: the hour, the date, and the next zman. Redrawn at every hour. */
    fun ongoing(c: Context, place: Place, s: Prefs.Settings, now: Long) {
        if (!s.ongoing) { nm(c).cancel(ID_CLOCK); return }
        channels(c)
        val z = Zmanim.now(now + 1000, place.lat, place.lon)
        val title = if (z == null) c.getString(R.string.polar)
        else c.getString(if (z.period.day) R.string.hour_day else R.string.hour_night, z.letter)
        val next = Zmanim.sunTimes(now, place.lat, place.lon)?.let { sun ->
            Zmanim.Zman.entries.firstOrNull { it.at(sun) > now }
        }
        val text = HebrewDate(place).format(now) +
            (next?.let { " · " + c.getString(R.string.next_zman, zmanName(it), it.isolated) } ?: "")
        nm(c).notify(ID_CLOCK, base(c, CH_CLOCK).setContentTitle(title).setContentText(text)
            .setOngoing(true).setAutoCancel(false).setShowWhen(false).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS).build())
    }
}
