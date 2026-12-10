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
}
