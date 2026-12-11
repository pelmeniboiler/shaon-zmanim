package io.github.pelmeniboiler.shaon

import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The plate lit on the GPU, every pixel every frame (Android 13 on). [Face] bakes what each place is: the cut's
 * normal, and how much the grooves within a pixel scatter (the length of their mean normal, as Toksvig has it), the
 * plate's own normal under the cut, its occlusion and the key light's shadow, and its finish; this shader lights it.
 *
 * Two lights. The studio, as the bake had it: a grey room, a softbox, a fill and the dark of the camera, reflected
 * by each finish. And the hour's light, from its own side, as a small area light: anisotropic GGX on the grooves (a
 * groove is smooth along its length and rough across it, so a turned ring's highlight runs out along a radius and
 * a sunray's round the dial), Schlick's Fresnel, and on the lacquer a clear coat over the plate's own shape.
 */
@TargetApi(33)
object Plate {
    private const val SRC = """
uniform shader g1; uniform shader g2; uniform shader g3; uniform shader g4;
uniform float3 L; uniform float3 F; uniform float3 hl; uniform float3 hc;
uniform float3 base; uniform float3 metal; uniform float darkMode;

float env(float3 r, float rough, float sh, float dark) {
    float room = .2 + .22 * clamp(r.z, -1., 1.);
    float soft = 3.2 * smoothstep(cos(.36 + rough * 1.1), cos(.24), dot(r, L)) / (1. + rough * 3.);
    float fill = .9 * smoothstep(cos(.5 + rough), cos(.3), dot(r, F)) / (1. + rough * 2.);
    float cam = smoothstep(.9 - rough * .25, .997, r.z);
    return (room + soft * sh + fill) * (1. - dark * cam);
}

float3 un(half4 c) { return float3(c.rgb) / max(float(c.a), .004); }

/** GGX's distribution, anisotropic: at along the groove, ab across it. */
float ggx(float th, float bh, float nh, float at, float ab) {
    float d = th * th / (at * at) + bh * bh / (ab * ab) + nh * nh;
    return 1. / (3.14159 * at * ab * d * d);
}

half4 main(float2 p) {
    half4 A = g1.eval(p);
    float cov = float(A.a);
    if (cov < .004) return half4(0);
    float3 a = un(A); float3 b = un(g2.eval(p)); float3 c = un(g3.eval(p)); float3 d = un(g4.eval(p));
    float2 nxy = a.xy * 2. - 1.; float len = a.z;
    float3 n = normalize(float3(nxy, sqrt(max(len * len - dot(nxy, nxy), .0001))));
    float spread = clamp((1. - len) / max(len, .1), 0., 2.);
    float2 mxy = b.xy * 2. - 1.;
    float3 mn = normalize(float3(mxy, sqrt(max(1. - dot(mxy, mxy), .0001))));
    float ao = b.z; float vis = c.x; float rough = c.y * .6; float mirror = c.z;
    float aniso = d.x; float crest = d.y; float dk = d.z;
    float rr = rough + .5 * spread;

    float3 r = float3(2. * n.z * n.xy, 2. * n.z * n.z - 1.);
    float3 rm = float3(2. * mn.z * mn.xy, 2. * mn.z * mn.z - 1.);
    float ndl = max(dot(n, L), 0.); float ndf = max(dot(n, F), 0.);
    float diff = .5 * ao + 1.05 * ndl * vis + .3 * ndf;
    float cup = darkMode > .5 ? 1. - smoothstep(.16, .28, rough) : 1. - smoothstep(.2, .5, rough);

    float3 plate;
    if (darkMode > .5) {
        // Flinqué: the cut metal through translucent lacquer, deeper in colour where the lacquer lies thicker.
        float shine = env(r, rr, vis, .6) * ao;
        float depth = 1.6 + 1.8 * (1. - crest);
        float3 tint = pow(clamp(base, .002, 1.), float3(depth * .5));
        plate = (metal * shine * tint * .85 + base * diff * .25) * mix(1., .8, cup) + .05 * env(rm, .02, vis, .6) + .02;
    } else {
        // Silvered opaline under a thin lacquer; the counters' floors burnished, a shade greyer.
        float spec = env(r, rr, vis, .6) * ao;
        float tone = (.94 + .08 * crest) * mix(1., .88, cup);
        plate = base * tone * (diff * mix(.62, .42, cup) + spec * mix(.34, .6, cup)) + .045 * env(rm, .02, vis, .6);
    }
    // Polished white gold: a mirror of the studio.
    float e = env(r, rr, vis, dk) * ao;
    float3 polished = mix(.86, .82, smoothstep(.05, .09, rough)) * e * float3(.98, 1., 1.03);
    float3 col = mix(plate, polished, mirror);

    // The hour's light. The grooves' way: about a counter's centre, round the chapter ring, out along the centre's rays.
    float2 t2 = float2(1., 0.);
    float2 s0 = p - float2(-35., 30.); float2 s1 = p - float2(35., 30.);
    if (dot(s0, s0) < 400.) t2 = float2(-s0.y, s0.x);
    else if (dot(s1, s1) < 400.) t2 = float2(-s1.y, s1.x);
    else if (dot(p, p) < 66.5 * 66.5) t2 = p;
    else t2 = float2(-p.y, p.x);
    t2 = length(t2) > .001 ? normalize(t2) : float2(1., 0.);
    float3 t3 = normalize(float3(t2, 0.) - n * dot(n, float3(t2, 0.)));
    float3 b3 = cross(n, t3);
    float3 h = normalize(hl + float3(0., 0., 1.));
    float nl = max(dot(n, hl), 0.); float lh = max(dot(hl, h), .05);
    // Its size widens every lobe a little: it is a window or a lamp, not a point.
    float al = rr * rr + .06;
    float at = max(al * (1. - .8 * aniso), .004); float ab = min(al * (1. + 3. * aniso), 1.);
    float D = ggx(dot(t3, h), dot(b3, h), dot(n, h), at, ab);
    float f0 = mix(darkMode > .5 ? .55 : .5, .9, mirror);
    float Fr = f0 + (1. - f0) * pow(1. - lh, 5.);
    float spec = min(D * Fr / (4. * lh * lh), 20.) * nl * ao;
    float3 hx = hc * (spec * mix(.04, .06, mirror) + (1. - mirror) * nl * ao * .06 * base);
    // The lacquer's clear coat, over the plate's own shape, not the cut's.
    float3 hm = normalize(hl + float3(0., 0., 1.));
    float Dc = ggx(0., 0., max(dot(mn, hm), 0.), .1, .1);
    float Fc = .04 + .96 * pow(1. - lh, 5.);
    hx += hc * min(Dc * Fc / (4. * lh * lh), 20.) * max(dot(mn, hl), 0.) * (1. - mirror) * .12;
    col += hx;

    return half4(half3(sqrt(clamp(col, 0., 1.)) * cov), half(cov));
}
"""

    private var shader: RuntimeShader? = null
    private var bound: List<Bitmap>? = null
    private val paint = Paint()

    /** Draws the plate, in the dial's units (220 across, centred), from the G-buffer [g]. */
    fun draw(cv: Canvas, g: List<Bitmap>, key: FloatArray, fill: FloatArray, light: Sky.Light, base: FloatArray, metal: FloatArray, dark: Boolean) {
        val s = shader ?: RuntimeShader(SRC).also { shader = it }
        if (bound !== g) {
            for ((i, bm) in g.withIndex()) {
                val bs = BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    filterMode = BitmapShader.FILTER_MODE_LINEAR
                    setLocalMatrix(Matrix().apply { setScale(220f / bm.width, 220f / bm.height); postTranslate(-110f, -110f) })
                }
                s.setInputShader("g${i + 1}", bs)
            }
            bound = g
        }
        s.setFloatUniform("L", key[0], key[1], key[2])
        s.setFloatUniform("F", fill[0], fill[1], fill[2])
        // The hour's light: from its side of the dial (as the sheen had it), 35° up.
        val la = Math.toRadians(light.dirDeg)
        val hx = cos(la).toFloat() * .82f; val hy = -sin(la).toFloat() * .82f; val hz = .57f
        val hl = sqrt(hx * hx + hy * hy + hz * hz)
        s.setFloatUniform("hl", hx / hl, hy / hl, hz / hl)
        val k = light.strength
        fun ch(v: Int) = (v / 255f).let { it * it } * k
        s.setFloatUniform("hc", ch((light.color shr 16) and 255), ch((light.color shr 8) and 255), ch(light.color and 255))
        s.setFloatUniform("base", base[0], base[1], base[2])
        s.setFloatUniform("metal", metal[0], metal[1], metal[2])
        s.setFloatUniform("darkMode", if (dark) 1f else 0f)
        paint.shader = s
        cv.drawRect(-110f, -110f, 110f, 110f, paint)
    }
}
