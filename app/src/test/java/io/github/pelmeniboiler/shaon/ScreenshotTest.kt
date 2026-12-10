package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws each screen to a PNG in build/screens, to look at; asserts nothing beyond that it draws. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1600dp-xxhdpi")
class ScreenshotTest {
    private fun shoot(v: View, name: String) {
        val w = v.width.coerceAtLeast(1); val h = v.height.coerceAtLeast(1)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun root(a: android.app.Activity) = a.window.decorView

    @Test fun main() = shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main")
    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun mainNight() =
        shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-night")
    @Test @Config(qualifiers = "iw-w411dp-h1600dp-xxhdpi") fun mainHebrew() =
        shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-he")
    @Test fun settings() = shoot(root(Robolectric.buildActivity(SettingsActivity::class.java).setup().get()), "settings")
    @Test fun siddur() {
        val i = android.content.Intent(org.robolectric.RuntimeEnvironment.getApplication(), SiddurActivity::class.java)
            .putExtra("service", "mincha")
        shoot(root(Robolectric.buildActivity(SiddurActivity::class.java, i).setup().get()), "siddur")
    }

    @Test fun shacharitToday() {
        val i = android.content.Intent(org.robolectric.RuntimeEnvironment.getApplication(), SiddurActivity::class.java)
            .putExtra("service", "shacharit")
        shoot(root(Robolectric.buildActivity(SiddurActivity::class.java, i).setup().get()), "siddur-shacharit")
    }
    @Test fun contents() = shoot(root(Robolectric.buildActivity(SiddurActivity::class.java).setup().get()), "siddur-contents")

    private fun find(v: View, text: String): View? = when {
        v is android.widget.TextView && v.text.toString() == text -> v
        v is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), text) }
        else -> null
    }

    @Test fun details() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        find(root(a), "⋯")!!.performClick()
        val v = root(a); v.measure(View.MeasureSpec.makeMeasureSpec(v.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(v.height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, v.width, v.height)
        shoot(v, "main-details")
    }

    /** The dial at set moments in Jerusalem: the lunisolar wheel through a day and a month. */
    @Test fun dials() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val times = listOf("2026-12-10T05:00:00Z", "2026-12-10T10:00:00Z", "2026-12-10T14:20:00Z",
            "2026-12-17T15:30:00Z", "2026-12-24T20:00:00Z", "2026-12-25T03:00:00Z", "2027-01-01T01:00:00Z")
        val size = 600
        val sheet = Bitmap.createBitmap(size * times.size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet)
        for ((k, iso) in times.withIndex()) {
            val t = java.time.Instant.parse(iso).toEpochMilli()
            val d = DialView(app)
            d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon)
            d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            d.layout(0, 0, size, size)
            cv.save(); cv.translate((k * size).toFloat(), 0f)
            cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), android.graphics.Paint().apply { color = Ui.paper(app) }); cv.scale(size / d.width.toFloat(), size / d.height.toFloat()); d.draw(cv); cv.restore()
        }
        File(File("build/screens").apply { mkdirs() }, "dials.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
