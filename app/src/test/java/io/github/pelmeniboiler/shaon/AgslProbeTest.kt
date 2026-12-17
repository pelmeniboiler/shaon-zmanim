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
 * Whether AGSL runs under Robolectric's native graphics: it does from Android V on, through the hardware renderer
 * (a bitmap's canvas is software, which refuses a RuntimeShader, as on a device; Robolectric's runtime before V is
 * Android 12's, whose shading language is older and whose uniforms arrive as zero): a lit bowl,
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
            if (d2 > 1.) return half4(.2, .2, .22, 1);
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

    /** Draws [shader] through the hardware renderer (Robolectric's native one from Android V on), as a view's canvas is on a device. */
    private fun render(shader: RuntimeShader, w: Int, h: Int): Bitmap {
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1,
            android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        val node = android.graphics.RenderNode("probe").apply { setPosition(0, 0, w, h) }
        node.beginRecording().drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader })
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

    @Test fun probe() {
        val dir = File("build/screens").apply { mkdirs() }
        val report = StringBuilder()
        try {
            val s = RuntimeShader(bowl)
            s.setFloatUniform("size", 256f, 256f)
            s.setFloatUniform("light", -.4f, -.9f, .8f)
            val b = render(s, 256, 256)
            File(dir, "agsl-probe.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val top = b.getPixel(128, 40); val bottom = b.getPixel(128, 216)
            report.append("bowl: top=%08x bottom=%08x shaded=%s\n".format(top, bottom, top != bottom))
        } catch (t: Throwable) {
            report.append("failed: ").append(t.stackTraceToString().lines().take(6).joinToString("\n")).append('\n')
        }
        // The dial's own shader: that it compiles, and if not, why.
        try { RuntimeShader(Plate.SRC); report.append("plate: compiles\n") }
        catch (t: Throwable) { report.append("plate: ").append(t.message).append('\n') }
        try { RuntimeShader(Plate.HAND); report.append("hand: compiles\n") }
        catch (t: Throwable) { report.append("hand: ").append(t.message).append('\n') }
        try { RuntimeShader(Plate.ENAMEL); report.append("enamel: compiles\n") }
        catch (t: Throwable) { report.append("enamel: ").append(t.message).append('\n') }
        try { RuntimeShader(Plate.CASE); report.append("case: compiles\n") }
        catch (t: Throwable) { report.append("case: ").append(t.message).append('\n') }
        try { RuntimeShader(Plate.LUGS); report.append("lugs: compiles\n") }
        catch (t: Throwable) { report.append("lugs: ").append(t.message).append('\n') }
        File(dir, "agsl-probe.txt").writeText(report.toString())
        println(report)
    }
}
