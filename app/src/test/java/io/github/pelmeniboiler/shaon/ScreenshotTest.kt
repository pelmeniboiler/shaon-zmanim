package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Before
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
@Config(sdk = [35], qualifiers = "w411dp-h1600dp-xxhdpi")
class ScreenshotTest {
    /**
     * Draws through the hardware renderer, as a window is drawn on a device (so the dial's shader runs: Robolectric's
     * own from Android V on), into a bitmap; or, [software], into a bitmap's canvas, as an old phone's fallback is.
     */
    private fun gpu(w: Int, h: Int, software: Boolean = false, draw: (Canvas) -> Unit): Bitmap {
        if (software) return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1,
            android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        val node = android.graphics.RenderNode("shot").apply { setPosition(0, 0, w, h) }
        draw(node.beginRecording())
        node.endRecording()
        val hr = android.graphics.HardwareRenderer()
        hr.setSurface(reader.surface); hr.setContentRoot(node)
        hr.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val img = reader.acquireNextImage()
        val pl = img.planes[0]
        val b = Bitmap.createBitmap(pl.rowStride / pl.pixelStride, h, Bitmap.Config.ARGB_8888)
        b.copyPixelsFromBuffer(pl.buffer.rewind())
        img.close(); hr.destroy(); reader.close()
        return Bitmap.createBitmap(b, 0, 0, w, h)
    }

    private fun shoot(v: View, name: String) {
        val w = v.width.coerceAtLeast(1); val h = v.height.coerceAtLeast(1)
        val b = gpu(w, h) { v.draw(it) }
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun root(a: android.app.Activity) = a.window.decorView

    /** Past the first run, as a returning user is. */
    @Before fun setUp() {
        Prefs.of(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean("setup", true).commit()
    }

    @Test fun setup() = shoot(root(Robolectric.buildActivity(SetupActivity::class.java).setup().get()), "setup")
    @Test @Config(qualifiers = "w800dp-h411dp-land-xxhdpi") fun mainLandscape() =
        shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-land")

    /** The wheel at about 9 pm in Jerusalem, every night of a month (Tevet 5787), in rows of six. */
    @Test fun month() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val size = 360; val cols = 6; val n = 30
        val sheet = gpu(size * cols, size * ((n + cols - 1) / cols)) { cv ->
        cv.drawColor(Ui.paper(app))
        val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Ui.ink(app); textSize = 26f }
        for (k in 0 until n) {
            val t = java.time.Instant.parse("2026-12-10T19:00:00Z").toEpochMilli() + k * 86_400_000L
            val d = DialView(app)
            d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon)
            d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            d.layout(0, 0, d.measuredWidth, d.measuredHeight)
            cv.save(); cv.translate((k % cols * size).toFloat(), (k / cols * size).toFloat())
            cv.scale(size / d.width.toFloat(), size / d.height.toFloat()); d.draw(cv); cv.restore()
            cv.drawText(java.time.LocalDate.parse("2026-12-10").plusDays(k.toLong()).toString().substring(5) +
                String.format(" %.2f", Zmanim.moonPhase(t)), (k % cols * size + 8).toFloat(), (k / cols * size + 26).toFloat(), label)
        }
        }
        File(File("build/screens").apply { mkdirs() }, "month.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun main() = shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main")
    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun mainNight() =
        shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-night")
    @Test @Config(qualifiers = "iw-w411dp-h1600dp-xxhdpi") fun mainHebrew() =
        shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-he")
    private fun eink() = Prefs.of(org.robolectric.RuntimeEnvironment.getApplication()).edit().putBoolean("eink", true).commit()
    @Test fun mainEink() { eink(); shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-eink") }
    @Test fun settingsEink() { eink(); shoot(root(Robolectric.buildActivity(SettingsActivity::class.java).setup().get()), "settings-eink") }
    @Test fun setupEink() { eink(); shoot(root(Robolectric.buildActivity(SetupActivity::class.java).setup().get()), "setup-eink") }
    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun mainNightEink() {
        eink(); shoot(root(Robolectric.buildActivity(MainActivity::class.java).setup().get()), "main-night-eink")
    }
    @Test fun siddurEink() {
        eink()
        val i = android.content.Intent(org.robolectric.RuntimeEnvironment.getApplication(), SiddurActivity::class.java).putExtra("service", "mincha")
        shoot(root(Robolectric.buildActivity(SiddurActivity::class.java, i).setup().get()), "siddur-eink")
    }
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

    private fun findTag(v: View, tag: String): View? = when {
        v.tag == tag -> v
        v is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { findTag(v.getChildAt(it), tag) }
        else -> null
    }

    @Test fun details() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        findTag(root(a), "details")!!.performClick()
        val v = root(a); v.measure(View.MeasureSpec.makeMeasureSpec(v.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(v.height, View.MeasureSpec.EXACTLY)); v.layout(0, 0, v.width, v.height)
        shoot(v, "main-details")
    }

    /** The dial through Jerusalem's sunset and dawn, every 12 minutes: the crepuscule, in two rows. */
    @Test fun twilight() = sheet("twilight", listOf("2026-12-10T13:40:00Z", "2026-12-10T03:40:00Z").map { start ->
        (0 until 10).map { java.time.Instant.parse(start).toEpochMilli() + it * 12 * 60_000L } })

    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun twilightNight() = sheet("twilight-night",
        listOf(listOf("2026-12-10T10:00:00Z", "2026-12-10T14:30:00Z", "2026-12-10T15:00:00Z", "2026-12-24T20:00:00Z").map { java.time.Instant.parse(it).toEpochMilli() }))

    /** The day's scenes in Jerusalem's window: Shabbat, Chanukah's nights, the year's festivals. */
    private fun scenes(): List<List<Long>> {
        val zone = java.time.ZoneId.of("Asia/Jerusalem")
        fun first(p: (Day) -> Boolean): java.time.LocalDate {
            var d = java.time.LocalDate.of(2026, 12, 1)
            while (!p(Day(d, true, true))) d = d.plusDays(1)
            return d
        }
        fun at(d: java.time.LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        val ch1 = first { it.chanukah == 1 }
        return listOf(
            listOf(at(java.time.LocalDate.of(2026, 12, 11), 16, 20), at(java.time.LocalDate.of(2026, 12, 11), 19, 30),
                at(ch1.minusDays(1), 17, 30), at(ch1.plusDays(2), 18, 0), at(ch1.plusDays(6), 19, 0)),
            listOf(at(ch1.plusDays(3), 12, 0), at(first { it.m == Heb.SHEVAT && it.d == 15 }, 11, 0),
                at(first { it.m == Heb.NISAN && it.d == 15 }.minusDays(1), 21, 0), at(first { it.omer == 33 }.minusDays(1), 22, 0),
                at(first { it.m == Heb.SIVAN && it.d == 6 }, 10, 0)),
            listOf(at(first { it.roshHashana }, 10, 0), at(first { it.m == Heb.TISHREI && it.d == 16 }, 12, 0),
                at(first { it.m == Heb.TISHREI && it.d == 16 }, 21, 0), at(first { it.m == Heb.NISAN && it.d == 18 }, 13, 0)))
    }
    @Test fun scenesSheet() = sheet("scenes", scenes())
    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun scenesNight() = sheet("scenes-night", scenes())
    /** As a phone before Android 13 draws them: the studio's light baked, without the shader. */
    @Test fun scenesSoftware() = sheet("scenes-software", scenes().take(1), software = true)

    private fun sheet(name: String, rows: List<List<Long>>, software: Boolean = false) {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val size = 420
        val sheet = gpu(size * rows.maxOf { it.size }, size * rows.size, software) { cv ->
        cv.drawColor(Ui.pal(app).pageTop)
        for ((j, row) in rows.withIndex()) for ((k, t) in row.withIndex()) {
            val d = DialView(app)
            d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon); d.place = Place.JERUSALEM
            d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            d.layout(0, 0, size, size)
            cv.save(); cv.translate((k * size).toFloat(), (j * size).toFloat()); d.draw(cv); cv.restore()
        }
        }
        File(File("build/screens").apply { mkdirs() }, "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** One moment, the phone tipped five ways: level, away, toward, left, right. The light should swing across the dial. */
    @Test fun tilts() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val t = java.time.Instant.parse("2026-12-11T09:00:00Z").toEpochMilli()
        val ways = listOf(0f to 0f, .4f to 0f, -.4f to 0f, 0f to -.4f, 0f to .4f)
        val size = 420
        val sheet = gpu(size * ways.size, size) { cv ->
            cv.drawColor(Ui.pal(app).pageTop)
            for ((k, w) in ways.withIndex()) {
                val d = DialView(app)
                d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon); d.place = Place.JERUSALEM
                d.tilt[0] = w.first; d.tilt[1] = w.second
                d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
                d.layout(0, 0, size, size)
                cv.save(); cv.translate((k * size).toFloat(), 0f); d.draw(cv); cv.restore()
            }
        }
        File(File("build/screens").apply { mkdirs() }, "tilts.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * One dial, large, to judge its materials by: at a phone's own size (1080 pixels across, as a 6.1" phone at
     * xxhdpi draws it) and at twice that, as through a loupe. A morning in Jerusalem, the hand clear of the windows.
     */
    private fun closeup(name: String) {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val t = java.time.Instant.parse("2026-12-17T08:10:00Z").toEpochMilli()
        for (size in listOf(1080, 2160)) {
            val b = gpu(size, size) { cv ->
                cv.drawColor(Ui.pal(app).pageTop)
                val d = DialView(app)
                d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon); d.place = Place.JERUSALEM
                d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
                d.layout(0, 0, size, size)
                d.draw(cv)
            }
            File(File("build/screens").apply { mkdirs() }, "$name-$size.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    @Test fun closeupLight() = closeup("dial-light")
    @Test @Config(qualifiers = "w411dp-h1600dp-night-xxhdpi") fun closeupDark() = closeup("dial-dark")

    /** The dial at set moments in Jerusalem: the lunisolar wheel through a day and a month. */
    @Test fun dials() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val times = listOf("2026-12-10T05:00:00Z", "2026-12-10T10:00:00Z", "2026-12-10T14:20:00Z",
            "2026-12-17T15:30:00Z", "2026-12-24T20:00:00Z", "2026-12-25T03:00:00Z", "2027-01-01T01:00:00Z")
        val size = 600
        val sheet = gpu(size * times.size, size) { cv ->
        for ((k, iso) in times.withIndex()) {
            val t = java.time.Instant.parse(iso).toEpochMilli()
            val d = DialView(app)
            d.t = t; d.now = Zmanim.now(t, Place.JERUSALEM.lat, Place.JERUSALEM.lon); d.place = Place.JERUSALEM
            d.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            d.layout(0, 0, size, size)
            cv.save(); cv.translate((k * size).toFloat(), 0f)
            cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), android.graphics.Paint().apply { color = Ui.paper(app) }); cv.scale(size / d.width.toFloat(), size / d.height.toFloat()); d.draw(cv); cv.restore()
        }
        }
        File(File("build/screens").apply { mkdirs() }, "dials.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
