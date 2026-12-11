package io.github.pelmeniboiler.shaon

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Whether AGSL runs under Robolectric's native graphics (a raster canvas, so Skia's CPU path): a lit bowl,
 * GGX-shaded, drawn into a bitmap. It records what it finds in build/screens and fails nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AgslProbeTest {
    private val bowl = """
        uniform float2 size;
        uniform float3 light;
        half4 main(float2 p) {
            float2 c = (p - size * .5) / (size.x * .45);
            float d2 = dot(c, c);
            if (d2 > 1.) return half4(half(fract(p.x / 64.)), half(size.x / 512.), half(fract(p.y / 64.)), 1);
            // A dish: h = k·d², so its normal leans out toward the centre's rim.
            float k = .35;
            float3 n = normalize(float3(2. * k * c, 1.));
            float3 l = normalize(light);
            float3 v = float3(0, 0, 1);
            float3 h = normalize(l + v);
            float a = .25 * .25;
            float nh = max(dot(n, h), 0.);
            float dd = nh * nh * (a - 1.) + 1.;
            float ggx = a / (3.14159 * dd * dd);
            float diff = max(dot(n, l), 0.);
            float3 col = float3(.8) * (.15 + .6 * diff) + float3(.9) * ggx * .25;
            return half4(half3(sqrt(clamp(col, 0., 1.))), 1);
        }
    """.trimIndent()

    @Test fun probe() {
        val dir = File("build/screens").apply { mkdirs() }
        val report = StringBuilder()
        try {
            val s = RuntimeShader(bowl)
            s.setFloatUniform("size", 256f, 256f)
            s.setFloatUniform("light", -.4f, -.9f, .8f)
            val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            Canvas(b).drawRect(0f, 0f, 256f, 256f, Paint().apply { shader = s })
            File(dir, "agsl-probe.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val top = b.getPixel(128, 40); val bottom = b.getPixel(128, 216); val out = b.getPixel(2, 2)
            report.append("ran\ntop=%08x bottom=%08x outside=%08x\n".format(top, bottom, out))
            report.append(if (top != bottom) "shaded: yes\n" else "shaded: no (flat)\n")
        } catch (t: Throwable) {
            report.append("failed: ").append(t.toString()).append('\n')
        }
        // Through the hardware renderer, as a view's canvas is on a device.
        try {
            val s = RuntimeShader("uniform shader vals; uniform float2 size; half4 main(float2 p) { half4 v = vals.eval(float2(.5, .5)); return half4(v.r, half(size.x / 512.), half(p.x / 256.), 1); }")
            val vb = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, 0xFFC08040.toInt()) }
            s.setInputShader("vals", android.graphics.BitmapShader(vb, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP))
            s.setFloatUniform("size", 256f, 128f)
            val reader = android.media.ImageReader.newInstance(256, 256, android.graphics.PixelFormat.RGBA_8888, 1,
                android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
            val node = android.graphics.RenderNode("probe").apply { setPosition(0, 0, 256, 256) }
            val rc = node.beginRecording()
            rc.drawRect(0f, 0f, 256f, 256f, Paint().apply { shader = s })
            node.endRecording()
            val hr = android.graphics.HardwareRenderer()
            hr.setSurface(reader.surface); hr.setContentRoot(node)
            hr.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val img = reader.acquireNextImage() ?: error("no image")
            report.append("image: ").append(img.format).append(' ').append(img.hardwareBuffer).append('\n')
            val pl = img.planes[0]
            val b = Bitmap.createBitmap(pl.rowStride / pl.pixelStride, 256, Bitmap.Config.ARGB_8888)
            b.copyPixelsFromBuffer(pl.buffer.rewind())
            img.close(); hr.destroy()
            File(dir, "agsl-probe-hw.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val top = b.getPixel(128, 40); val bottom = b.getPixel(128, 216)
            report.append("hardware: ran top=%08x bottom=%08x shaded=%s c00=%08x c200=%08x c250=%08x\n".format(top, bottom, top != bottom, b.getPixel(0, 0), b.getPixel(200, 100), b.getPixel(250, 250)))
        } catch (t: Throwable) {
            report.append("hardware failed: ").append(t.stackTraceToString().lines().take(8).joinToString("\n")).append('\n')
        }
        File(dir, "agsl-probe.txt").writeText(report.toString())
        println(report)
    }
}
