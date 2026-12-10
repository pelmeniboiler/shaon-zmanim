package io.github.pelmeniboiler.shaon

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * One alarm at a time: for the next event. When it rings, everything due is sent and the
 * next alarm is set. Exact where the system allows (USE_EXACT_ALARM, or SCHEDULE_EXACT_ALARM
 * on Android 12), otherwise as near as the system will wake us.
 */
object Scheduler {
    private const val STALE_MS = 15 * 60_000L
    private const val WINDOW_MS = 3 * Zmanim.DAY_MS

    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 0,
        Intent(c, AlarmReceiver::class.java).setAction("io.github.pelmeniboiler.shaon.TICK"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun canExact(c: Context): Boolean {
        val am = c.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    /** Send what is due since the last run, then set the alarm for what comes next. */
    fun run(c: Context, now: Long = System.currentTimeMillis()) {
        val p = Prefs.of(c)
        val place = Place.load(c)
        val s = Prefs.Settings(c)
        val events = Events(place, s)
        val handled = p.getLong("handled_until", now)
        // A phone that was off: what it slept through is not sent late, beyond a quarter of an hour.
        val since = maxOf(handled, now - STALE_MS)
        val due = if (since < now + 30_000) events.between(since, now + 30_000) else emptyList()
        for (e in due) Notifier.send(c, e, place)
        // Shabbat and Yom Tov: what the week left on the screen goes too (the candle lighting stays).
        if (s.quiet && events.quietAt(now)) Notifier.clearForShabbat(c)
        val until = maxOf(handled, now + 30_000)
        p.edit().putLong("handled_until", until).apply()
        Notifier.ongoing(c, place, s, now)

        val next = events.between(until, until + WINDOW_MS).firstOrNull()
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = intent(c)
        // With nothing to send, wake once a day anyway to look again.
        val at = next?.at ?: (now + Zmanim.DAY_MS)
        if (canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** After a change of settings or place: forget what was "handled" ahead and plan again. */
    fun replan(c: Context) {
        Prefs.of(c).edit().putLong("handled_until", System.currentTimeMillis()).apply()
        run(c)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val r = goAsync()
        try { Scheduler.run(c) } finally { r.finish() }
    }
}

/** Boot, a new clock time or zone, an update, the exact-alarm grant: plan again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val r = goAsync()
        try { Scheduler.replan(c) } finally { r.finish() }
    }
}
