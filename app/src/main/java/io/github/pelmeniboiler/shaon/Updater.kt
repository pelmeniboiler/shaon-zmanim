package io.github.pelmeniboiler.shaon

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates from the repository's releases. When the app opens (at most twice a day, never on
 * Shabbat or Yom Tov), the latest release is looked up; a newer one's APK is downloaded and
 * installed. Android installs it only if it is signed with the same key. Where Android must ask
 * first (the first update, usually), nothing pops up: the clock shows an "Update" link, and Android
 * asks when it is tapped.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/pelmeniboiler/shaon-zmanim/releases/latest"
    private const val APK = "shaon-zmanim.apk"
    private const val EVERY_MS = 12 * 3600_000L

    fun installed(c: Context): String =
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "0"

    /** "1.10.2" after "1.9": by numbers, part by part. */
    fun newer(a: String, b: String): Boolean {
        val x = a.trimStart('v').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.trimStart('v').split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** The version waiting for the user's tap, or null. */
    fun waiting(c: Context): String? = Prefs.of(c).getString("update_waiting", null)
        ?.takeIf { newer(it, installed(c)) && file(c).exists() }

    private fun file(c: Context) = File(c.cacheDir, "update.apk")

    /** Look, and install what is newer; [changed] (on the main thread) when an update is waiting for a tap. */
    fun check(c: Context, changed: () -> Unit) {
        val p = Prefs.of(c)
        val now = System.currentTimeMillis()
        if (now - p.getLong("update_checked", 0) < EVERY_MS) return
        val place = Place.load(c)
        val day = Day(HebrewDate(place).torahDay(now), place.israel, place.jerusalem)
        if (day.shabbat || day.yomTov) return
        val app = c.applicationContext
        Thread {
            try {
                val rel = JSONObject(get(LATEST).bufferedReader().readText())
                p.edit().putLong("update_checked", now).apply()
                val tag = rel.getString("tag_name")
                if (!newer(tag, installed(app))) return@Thread
                val assets = rel.getJSONArray("assets")
                val url = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name") == APK }?.getString("browser_download_url") ?: return@Thread
                val f = file(app)
                get(url).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                p.edit().putString("update_waiting", tag.trimStart('v')).apply()
                install(app, byUser = false)
                android.os.Handler(android.os.Looper.getMainLooper()).post(changed)
            } catch (_: Exception) { /* offline, or no release yet: next time */ }
        }.start()
    }

    private fun get(url: String) = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = 15_000; readTimeout = 60_000
        setRequestProperty("Accept", if (url == LATEST) "application/vnd.github+json" else "application/octet-stream")
        instanceFollowRedirects = true
        inputStream
    }

    /** Hand the downloaded APK to Android; [byUser]: the user tapped "Update", so Android may ask. */
    fun install(c: Context, byUser: Boolean) {
        val f = file(c); if (!f.exists()) return
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("update", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            val done = Intent(c, UpdateReceiver::class.java).putExtra("byUser", byUser)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(c, id, done, flags).intentSender)
        }
    }
}

/** Android's answer to an install: if it must ask, ask only when the user tapped "Update". */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> if (i.getBooleanExtra("byUser", false)) {
                @Suppress("DEPRECATION") val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Prefs.of(c).edit().remove("update_waiting").apply()
            else -> {}
        }
    }
}
