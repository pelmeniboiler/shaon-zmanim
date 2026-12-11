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
    internal const val SRC = """
uniform shader g1; uniform shader g2; uniform shader g3; uniform shader g4; uniform shader g5;
uniform float3 L; uniform float3 F; uniform float3 hl; uniform float3 hc;
uniform float3 Lu; uniform float3 Lv; uniform float3 Fu; uniform float3 Fv;
uniform float3 base; uniform float3 metal; uniform float darkMode;

/** A rectangular light seen in direction r: its frame (d toward it, u and v across), half-sizes, how soft its edge. */
float panel(float3 r, float3 d, float3 u, float3 v, float2 hs, float w) {
    float cl = dot(r, d);
    if (cl <= .02) return 0.;
    float2 q = float2(dot(r, u), dot(r, v)) / cl;
    float2 e = 1. - smoothstep(hs - w * .5, hs + w, abs(q));
    return e.x * e.y;
}

/**
 * The studio, as a finish of roughness [rough] reflects it in direction r: a grey room, lighter overhead; the
 * softbox toward the key, a rectangle brightest at its middle; a window opposite, its glazing bars across it;
 * and straight back, the dark of the camera.
 */
float env(float3 r, float rough, float sh, float dark) {
    float room = .15 + .2 * clamp(r.z, -1., 1.);
    float w = .04 + rough * .9;
    float cl = max(dot(r, L), .02);
    float2 q = float2(dot(r, Lu), dot(r, Lv)) / cl;
    float soft = 3.4 * panel(r, L, Lu, Lv, float2(.36, .26), w) * (1. - .5 * dot(q, q)) / (1. + rough * 3.);
    float clf = max(dot(r, F), .02);
    float2 qf = float2(dot(r, Fu), dot(r, Fv)) / clf;
    float bars = 1. - .85 * (1. - smoothstep(.012, .03 + rough, abs(qf.x))) - .85 * (1. - smoothstep(.012, .03 + rough, abs(qf.y)));
    float fill = 1.1 * panel(r, F, Fu, Fv, float2(.3, .22), w) * clamp(bars, 0., 1.) / (1. + rough * 2.);
    float cam = smoothstep(.9 - rough * .25, .997, r.z);
    return (room + soft * sh + fill) * (1. - dark * cam);
}

float3 un(half4 c) { return float3(c.rgb) / max(float(c.a), .004); }

/** GGX's distribution, anisotropic: at along the groove, ab across it. */
float ggx(float th, float bh, float nh, float at, float ab) {
    float d = th * th / (at * at) + bh * bh / (ab * ab) + nh * nh;
    return 1. / (3.14159 * at * ab * d * d);
}

float hgt(float2 q) { return float(g5.eval(q).r) * 10. - 8.; }

/** The hour's light at p, over the heights toward it: soft, wider the further what casts it. */
float hourShadow(float2 p, float h0) {
    float2 d2 = normalize(hl.xy); float te = hl.z / length(hl.xy);
    float v = 1.;
    for (int i = 1; i <= 14; i++) {
        float t = .25 * float(i) + .04 * float(i * i);
        float over = h0 + t * te - hgt(p + d2 * t);
        v = min(v, clamp(over / (.22 * t + .06), 0., 1.));
    }
    return v;
}

/** Highlights roll off, as film and eyes take them, instead of clipping flat. */
float3 shoulder(float3 x) {
    float3 k = .78 + .22 * (1. - exp(-(x - .78) / .22));
    return mix(x, k, step(.78, x));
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

    float3 plate; float3 albedo;
    if (darkMode > .5) {
        // Flinqué: the cut metal through translucent lacquer, deeper in colour where the lacquer lies thicker.
        float shine = env(r, rr, vis, .6) * ao;
        float depth = 1.6 + 1.8 * (1. - crest);
        float3 tint = pow(clamp(base, .002, 1.), float3(depth * .5));
        plate = (metal * shine * tint * .85 + base * diff * .25) * mix(1., .8, cup) + .05 * env(rm, .02, vis, .6) + .02;
        albedo = base * .3 + metal * tint * .4;
    } else {
        // Silvered opaline under a thin lacquer; the counters' floors burnished, a shade greyer.
        float spec = env(r, rr, vis, .6) * ao;
        float tone = (.94 + .08 * crest) * mix(1., .88, cup);
        plate = base * tone * (diff * mix(.62, .42, cup) + spec * mix(.34, .6, cup)) + .045 * env(rm, .02, vis, .6);
        albedo = base * tone * .62;
    }
    // Polished white gold: a mirror of the studio.
    float e = env(r, rr, vis, dk) * ao;
    float3 polished = mix(.86, .82, smoothstep(.05, .09, rough)) * e * float3(.98, 1., 1.03);
    float3 col = mix(plate, polished, mirror);

    // The hour's light, low across the dial: the grooves' way about a counter's centre, round the chapter ring,
    // out along the centre's rays (so a sunray's highlight is a bar across the dial, square to the light, and a
    // turned ring's runs along it); and what stands up casts its shadow from it.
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
    float vh = hourShadow(p, hgt(p)) * ao;
    // Its size widens every lobe a little: it is a window or a lamp, not a point.
    float al = rr * rr + .05;
    float at = max(al * (1. - .85 * aniso), .004); float ab = min(al * (1. + 4. * aniso), 1.);
    float D = ggx(dot(t3, h), dot(b3, h), dot(n, h), at, ab);
    float f0 = mix(darkMode > .5 ? .55 : .5, .9, mirror);
    float Fr = f0 + (1. - f0) * pow(1. - lh, 5.);
    float spec = min(D * Fr / (4. * lh * lh), 24.) * nl;
    float3 hx = hc * vh * (spec * mix(1.1, .35, mirror) + (1. - mirror) * nl * .55 * albedo);
    // The lacquer's clear coat, over the plate's own shape, not the cut's.
    float Dc = ggx(0., 0., max(dot(mn, h), 0.), .12, .12);
    float Fc = .04 + .96 * pow(1. - lh, 5.);
    hx += hc * vh * min(Dc * Fc / (4. * lh * lh), 24.) * max(dot(mn, hl), 0.) * (1. - mirror) * .2;
    // Where the hour's light does not reach, the studio is dimmed a little too: the room is darker on that side.
    // The lamps are near: the dial is brighter on their side, falling off across it.
    float fall = 1. + .14 * dot(p / 104., normalize(L.xy)) + .1 * dot(p / 104., normalize(hl.xy));
    // Exposed as a photograph of a watch is, for the highlights: the silver a light grey, so the light on it shows.
    float expo = darkMode > .5 ? 1. : mix(.76, 1., mirror);
    col = col * expo * fall * (.88 + .12 * vh) + hx;

    return half4(half3(sqrt(shoulder(max(col, 0.))) * cov), half(cov));
}
"""

    private var shader: RuntimeShader? = null
    private var bound: List<Bitmap>? = null
    private val paint = Paint()

    private fun nrm(v: FloatArray): FloatArray { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); return floatArrayOf(v[0] / l, v[1] / l, v[2] / l) }
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    /** The light's direction as the dial is tilted by [tilt] (radians about its x and y axes): the room stays, the dial turns. */
    private fun tilted(v: FloatArray, tilt: FloatArray): FloatArray {
        val (tx, ty) = tilt[0] to tilt[1]
        // About y (left-right), then x (toward and away).
        val x1 = v[0] * cos(ty) - v[2] * sin(ty); val z1 = v[0] * sin(ty) + v[2] * cos(ty)
        val y2 = v[1] * cos(tx) - z1 * sin(tx); val z2 = v[1] * sin(tx) + z1 * cos(tx)
        return nrm(floatArrayOf(x1, y2, z2))
    }
    private fun frame(s: RuntimeShader, d: FloatArray, du: String, dv: String) {
        val u = nrm(cross(d, floatArrayOf(0f, 0f, 1f))); val v = cross(u, d)
        s.setFloatUniform(du, u[0], u[1], u[2]); s.setFloatUniform(dv, v[0], v[1], v[2])
    }

    /** Draws the plate, in the dial's units (220 across, centred), from the G-buffer [g]; [tilt] the phone's, in radians. */
    fun draw(cv: Canvas, g: List<Bitmap>, key: FloatArray, fill: FloatArray, light: Sky.Light, base: FloatArray, metal: FloatArray,
             dark: Boolean, tilt: FloatArray = floatArrayOf(0f, 0f)) {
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
        val k = tilted(key, tilt); val f = tilted(fill, tilt)
        s.setFloatUniform("L", k[0], k[1], k[2]); frame(s, k, "Lu", "Lv")
        s.setFloatUniform("F", f[0], f[1], f[2]); frame(s, f, "Fu", "Fv")
        // The hour's light: from its side of the dial (as the sheen had it), low, 28° up, so the relief shows.
        val la = Math.toRadians(light.dirDeg)
        val h = tilted(floatArrayOf(cos(la).toFloat() * .883f, -sin(la).toFloat() * .883f, .47f), tilt)
        s.setFloatUniform("hl", h[0], h[1], h[2])
        val st = light.strength
        fun ch(v: Int) = (v / 255f).let { it * it } * st
        s.setFloatUniform("hc", ch((light.color shr 16) and 255), ch((light.color shr 8) and 255), ch(light.color and 255))
        s.setFloatUniform("base", base[0], base[1], base[2])
        s.setFloatUniform("metal", metal[0], metal[1], metal[2])
        s.setFloatUniform("darkMode", if (dark) 1f else 0f)
        paint.shader = s
        cv.drawRect(-110f, -110f, 110f, 110f, paint)
    }
}
