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
 * plate's own normal under the cut, its occlusion, the key light's shadow, its heights, and its finish; this shader
 * lights it, after Filament's model (google.github.io/filament).
 *
 * Every finish on a dial is a metal, so there is no diffuse: silvered plate, white gold, rhodium, blued steel, each
 * reflecting by its own colour (f0; blued steel's from its oxide film, Film). The room is a photographer's: a white
 * tent with the lens looking down through it, a softbox, a window; it is reflected by the split sum (the studio
 * prefiltered by roughness, times Lazarov's analytic DFG), along Filament's bent normal where the grooves stretch
 * the lobe, with Lagarde's specular occlusion and a horizon term. Lacquer is a clear coat over the plate's own shape.
 * The hour's light is direct: Burley's anisotropic GGX, the height-correlated visibility, Schlick's Fresnel, and
 * soft shadows marched over the heights. The camera is a little way off, so a flat surface sees a spread of room.
 */
@TargetApi(33)
object Plate {
    private const val COMMON = """
uniform float3 L; uniform float3 F; uniform float3 hl; uniform float3 hc;
uniform float3 Lu; uniform float3 Lv; uniform float3 Fu; uniform float3 Fv; uniform float3 up;
uniform float3 blue0; uniform float3 blue60; uniform float3 floorC; uniform float3 caseC;

const float PI = 3.14159265;

/** A rectangular light seen in direction r: its frame (d toward it, u and v across), half-sizes, how soft its edge. */
float panel(float3 r, float3 d, float3 u, float3 v, float2 hs, float w) {
    float cl = dot(r, d);
    if (cl <= .02) return 0.;
    float2 q = float2(dot(r, u), dot(r, v)) / cl;
    float2 e = 1. - smoothstep(hs - w * .5, hs + w, abs(q));
    return e.x * e.y;
}

/**
 * The studio a watch is photographed in, as radiance from direction r (linear; white card about 1), prefiltered for
 * a finish of perceptual roughness pr (its edges widen, its peaks fall, its energy kept), sh the key's shadow there.
 * As a watch photographer sets it: a white diffuser overhead, brighter on the key's side, the lens looking down
 * through a small hole in it; round the set below it, black flags, hung to draw dark lines in polished steel; the
 * key, a large softbox up on the left, hard-edged; across from it, low, a long strip light. Seen from the dial, the
 * horizon is the case's inner wall; below it, what a wall or a bevel facing sideways sees is the dial itself
 * (floorC): a counter's step mirrors the counter, a window's chamfer the plate across it.
 */
float3 studio(float3 r, float pr, float sh) {
    float w = .015 + pr * .9;
    float blur = 1. / (1. + pr * 2.5);
    float z = dot(r, up);
    float3 kh = L - up * dot(L, up);
    float3 rh = r - up * z;
    float ka = dot(rh, kh) / max(length(rh) * length(kh), .001);
    float3 below = mix(floorC, caseC, smoothstep(-.3 - pr * .4, 0., z));
    float3 flags = mix(below, float3(.03), smoothstep(-.02 - pr * .2, .05 + pr * .2, z));
    // The diffuser is a panel over the set, not a dome: it fills only the sky above some 35° from the lens's axis
    // (z over .55), and below it the flags are black, so a polished face turned more than about 25° from flat sees
    // black, or the softbox, or the strip: steel reads as a mirror of the set, white against black, not as grey.
    float hem = smoothstep(.55 - pr * .3, .84 + pr * .15, z);
    // Low in the hem (what a chamfer, a bevel or a facet sees) the diffuser is lit from the key's side and falls
    // away round the other: a polished cut is bright on one side, dark on the other, as in any studio photograph.
    // Overhead (what the flat plate sees) the falloff is gentler.
    float kl = ka * (.28 + .3 * (1. - smoothstep(.8, .97, z)));
    float3 tent = mix(flags, float3(.8) * (1. + kl), hem) + .16 * smoothstep(.78, 1., z);
    // Blurred by the finish the hole spreads and grows shallower: what it takes away stays the same.
    float hole = .045 / (.045 + pr * .7);
    float lens = 1. - .93 * hole * hole * smoothstep(cos(.06 + pr * .7), cos(.03), z);
    float cl = max(dot(r, L), .02);
    float2 q = float2(dot(r, Lu), dot(r, Lv)) / cl;
    float soft = 6. * panel(r, L, Lu, Lv, float2(.46, .32), w) * (1. - .35 * dot(q, q)) * blur * sh;
    float strip = 3.2 * panel(r, F, Fu, Fv, float2(.06, .62), w) * blur;
    return tent * lens * float3(1., .99, .97) + soft * float3(1., .98, .95) + strip * float3(.95, .97, 1.02);
}

/**
 * Across the dial the light falls off from the key's side, as it does from a softbox a hand's breadth away: a
 * little brighter toward it, a little darker away (by position p, in the dial's units).
 */
float keyFall(float2 p) {
    float2 k = normalize(L.xy + float2(.0001, 0.));
    return 1. + .17 * clamp(dot(p / 104., k), -1.2, 1.2);
}

/** The split sum's DFG term, Lazarov's analytic fit (as Narkowicz gives it): how much of the prefiltered light a finish returns. */
float3 dfg(float3 f0, float gloss, float nv) {
    float4 p0 = float4(.5745, 1.548, -.02397, 1.301);
    float4 p1 = float4(.5753, -.2511, -.02066, .4755);
    float4 t = gloss * p0 + p1;
    float bias = clamp(t.x * min(t.y, exp2(-7.672 * nv)) + t.z, 0., 1.);
    float delta = clamp(t.w, 0., 1.);
    float scale = delta - bias;
    bias *= clamp(50. * f0.y, 0., 1.);
    return f0 * scale + bias;
}

/** Highlights roll off, as film and eyes take them, instead of clipping flat. */
float3 shoulder(float3 x) {
    float3 k = .8 + .2 * (1. - exp(-(x - .8) / .2));
    return mix(x, k, step(.8, x));
}

"""

    internal const val SRC = """
uniform shader g1; uniform shader g2; uniform shader g3; uniform shader g4; uniform shader g5;
uniform float3 base; uniform float3 metal; uniform float3 lacq; uniform float darkMode;
uniform float4 gem[8]; uniform float diamond; uniform float texel;
""" + COMMON + """
float3 un(half4 c) { return float3(c.rgb) / max(float(c.a), .004); }
/**
 * How far the plate's normal turns across one pixel, as roughness to add (Tokuyoshi and Kaplanyan's specular
 * antialiasing, as Filament has it): a pixel sees the whole of the cut its footprint covers, so a highlight
 * narrower than the cut's turn across it is drawn as wide as that turn, not broken into stairs. The two
 * neighbours count only where they are plate too.
 */
float kernel(float2 p, float3 n) {
    float k = 0.;
    for (int i = 0; i < 2; i++) {
        half4 q = g1.eval(p + (i == 0 ? float2(texel, 0.) : float2(0., texel)));
        float w = smoothstep(.6, .95, float(q.a));
        float2 xy = un(q).xy * 2. - 1.;
        float3 m = normalize(float3(xy, sqrt(max(1. - dot(xy, xy), .0001))));
        float3 dn = (m - n) * w;
        k += dot(dn, dn);
    }
    return min(.3 * k, .2);
}
float hgt(float2 q) { return float(g5.eval(q).r) * 16. - 8.; }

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


float hash1(float x) { return fract(sin(x * 91.3458) * 47453.5453); }
float hash2(float2 c) { return fract(sin(dot(c, float2(127.1, 311.7))) * 43758.5453); }

/**
 * The grain's glints: the silvering (and the flinqué's cut under its lacquer) is a crust of tiny crystals, each a
 * mirror turned its own way, and the few that turn the light to the eye flash as the watch moves. Cells about a
 * thirtieth of a millimetre, one in eleven a crystal big enough to tell; each a sharp lobe about its own normal.
 */
float3 glints(float2 p, float3 n, float3 v, float3 f0, float sh, float3 vh) {
    float2 c = floor(p * 4.);
    float a = hash2(c); float b = hash2(c + 17.3); float k = hash2(c + 41.7);
    if (k < .91) return float3(0.);
    float3 gn = normalize(n + float3(a - .5, b - .5, 0.) * .7);
    float3 r = reflect(-v, gn);
    float3 h = normalize(hl + v);
    float sun = pow(max(dot(gn, h), 0.), 900.) * 6.;
    float box = panel(r, L, Lu, Lv, float2(.36, .26), .03) * sh;
    return f0 * (hc * sun * max(dot(gn, hl), 0.) * vh + box * .6) * (k - .91) * 3.;
}

/**
 * A round brilliant seen from above, at u (its own radius 1) and its index gi: the table flat in the middle, then
 * the star facets, the kites, the upper girdle facets, each ring steeper (crown about 35°). Light comes from it two
 * ways: reflected off the facet it meets (Fresnel, by the stone's index: sapphire 1.77, diamond 2.42), and from
 * inside, having gone in, met the pavilion past its critical angle and been sent back up by total internal
 * reflection, out in a direction each facet scrambles (so the room comes back as a mosaic, the lens's dark among
 * it, and moves as the phone is tipped: scintillation). Diamond spreads that light by colour (fire); sapphire
 * swallows red and green on its way through (Beer and Lambert's law), so what comes back is blue.
 */
float3 stone(float2 u, float3 v, float gi) {
    float rho = length(u); float th = atan(u.y, u.x);
    float s8 = th / (2. * PI) * 8.;
    float tilt = 0.; float az = 0.; float fid = 0.;
    // Through the table the pavilion shows: its sixteen halves, each sending back its own part of the room.
    if (rho < .5) { tilt = 0.; fid = 70. + floor(s8 * 2.); }
    else if (rho < .7) { float k = floor(s8) + .5; tilt = .3; az = k * PI / 4.; fid = 10. + k; }
    else if (rho < .88) { float k = floor(s8 + .5); tilt = .6; az = k * PI / 4.; fid = 30. + k; }
    else { float k = floor(s8 * 2. + .5); tilt = .76; az = k * PI / 8.; fid = 50. + k; }
    float3 n = float3(sin(tilt) * cos(az), sin(tilt) * sin(az), cos(tilt));
    float ior = mix(1.77, 2.42, diamond);
    float f0 = (ior - 1.) / (ior + 1.); f0 *= f0;
    float nv = max(dot(n, v), .02);
    float Fs = f0 + (1. - f0) * pow(1. - nv, 5.);
    float3 col = studio(reflect(-v, n), .02, 1.) * Fs;
    // From inside: where this facet's light left the room, scrambled by the pavilion.
    float e1 = hash1(fid + gi * 7.13); float e2 = hash1(fid * 3.7 + gi * 1.9 + 4.);
    // Spread evenly from overhead to below the horizon: a third of the facets show the flags, the floor or the lens,
    // dark, among the bright: the black and white mosaic a stone is, not a gradient.
    float azi = th + e1 * 6.2832; float el = mix(.02, 1.95, e2);
    float spread = diamond * .07;
    float3 dR = float3(sin(el + spread) * cos(azi - spread), sin(el + spread) * sin(azi - spread), cos(el + spread));
    float3 dG = float3(sin(el) * cos(azi), sin(el) * sin(azi), cos(el));
    float3 dB = float3(sin(el - spread) * cos(azi + spread), sin(el - spread) * sin(azi + spread), cos(el - spread));
    float3 inside = float3(studio(dR, .03, 1.).r, studio(dG, .03, 1.).g, studio(dB, .03, 1.).b);
    float path = 1.4 + .8 * e2;
    float3 T = mix(exp(-float3(2.6, 1.6, .22) * path), float3(1.), diamond);
    col += inside * (1. - Fs) * (1. - Fs) * T * 1.15;
    // The hour's light off a facet: a glint, sharp.
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.);
    float a2 = .0016;
    float D = a2 / (PI * pow(nh * nh * (a2 - 1.) + 1., 2.));
    col += hc * min(D * .25, 30.) * Fs * max(dot(n, hl), 0.) * 1.4;
    return col;
}

/**
 * One finish lit: f0 its colour, pr its perceptual roughness, an how far its grooves (along t2) stretch its lobe,
 * coat whether lacquer covers it; ao and vis the occlusion and key shadow, vh the hour's shadow.
 */
float3 finish(float2 p, float3 n, float3 mn, float3 v, float2 t2, float3 f0, float pr, float an, float coat, float ao, float vis, float3 vh) {
    // Grooves have no way at a centre they turn about: there the lobe is round.
    float2 s0 = p - float2(-35., 30.); float2 s1 = p - float2(35., 30.);
    an *= smoothstep(.5, 4., min(min(length(s0), length(s1)), length(p)));
    an = min(an, .85);
    float3 t3 = normalize(float3(t2, 0.) - n * dot(n, float3(t2, 0.)));
    float3 b3 = cross(n, t3);
    float nv = max(dot(n, v), .02);
    // The room, mirrored: along the bent normal where the grooves stretch the lobe (Filament's anisotropic lookup).
    float3 aT = cross(t3, v); float3 aN = normalize(cross(aT, t3));
    float3 bent = normalize(mix(n, aN, clamp(an * .8, 0., 1.)));
    float3 r = reflect(-v, bent);
    float al = pr * pr;
    float so = clamp(pow(nv + ao, exp2(-16. * al - 1.)) - 1. + ao, 0., 1.);
    float hor = min(1. + dot(r, mn), 1.); hor *= hor;
    float3 spec = studio(r, pr, vis) * dfg(f0, 1. - pr, nv) * so * hor;
    // The lacquer: a clear coat over the plate's own shape, not the cut's; what it reflects it takes from beneath.
    float nvc = max(dot(mn, v), .02);
    float Fc = (.04 + .96 * pow(1. - nvc, 5.)) * coat;
    float3 col = spec * (1. - Fc) * (1. - Fc) + studio(reflect(-v, mn), .05, vis) * Fc;
    // The hour's light, direct: Burley's anisotropic GGX, the height-correlated visibility, Schlick's Fresnel.
    float3 h = normalize(hl + v);
    float nl = max(dot(n, hl), 0.); float lh = max(dot(hl, h), .05);
    float aa = al + .03;
    float at = max(aa * (1. - an), .002); float ab = max(aa * (1. + an), .002);
    float a2 = at * ab;
    float3 vv = float3(ab * dot(t3, h), at * dot(b3, h), a2 * dot(n, h));
    float w2 = a2 / dot(vv, vv);
    float D = a2 * w2 * w2 / PI;
    float lv = nl * length(float3(at * dot(t3, v), ab * dot(b3, v), nv));
    float ll = nv * length(float3(at * dot(t3, hl), ab * dot(b3, hl), nl));
    float V = clamp(.5 / max(lv + ll, .0001), 0., 8.);
    float3 Fr = f0 + (1. - f0) * pow(1. - lh, 5.);
    float3 direct = min(D * V, 60.) * Fr * (1. - Fc);
    float ch = max(dot(mn, h), 0.);
    float Dc = .0144 / (PI * pow(ch * ch * (.0144 - 1.) + 1., 2.));
    direct += Dc * .25 / (lh * lh) * (.04 + .96 * pow(1. - lh, 5.)) * coat;
    return col + direct * hc * nl * vh * 1.4;
}

/**
 * Lacquer, as fills a numeral's face: a pigment under a clear gloss. The pigment is lit by all the room it sees (the
 * studio blurred as far as it goes stands for the irradiance; a white card reads 1) and the hour's light; the gloss
 * reflects the room sharply, as glass does, by Schlick's Fresnel at f0 .04, and takes that much from the pigment.
 */
float3 lacquer(float3 n, float3 v, float3 alb, float ao, float vis, float3 vh) {
    float nv = max(dot(n, v), .02);
    float3 E = studio(n, 1., vis) * ao + hc * max(dot(n, hl), 0.) * vh * 1.4;
    float Fc = .04 + .96 * pow(1. - nv, 5.);
    float3 col = alb * E * (1. - Fc) + studio(reflect(-v, n), .03, vis) * Fc;
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.); float lh = max(dot(hl, h), .05);
    float a2 = .0009;
    float D = a2 / (PI * pow(nh * nh * (a2 - 1.) + 1., 2.));
    return col + hc * min(D * .25 / (lh * lh), 40.) * (.04 + .96 * pow(1. - lh, 5.)) * max(dot(n, hl), 0.) * vh * 1.4;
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
    float aniso = d.x; float crest = d.y;

    // The camera, a little way above the dial (so a flat surface still sees a spread of the room), tipped with it.
    float3 v = normalize(up * 900. - float3(p, 0.));

    // The grooves' way: about a counter's centre, round the chapter ring, out along the centre's rays.
    float2 t2 = float2(1., 0.);
    float2 s0 = p - float2(-35., 30.); float2 s1 = p - float2(35., 30.);
    if (dot(s0, s0) < 400.) t2 = float2(-s0.y, s0.x);
    else if (dot(s1, s1) < 400.) t2 = float2(-s1.y, s1.x);
    else if (dot(p, p) < 66.5 * 66.5) t2 = p;
    else t2 = float2(-p.y, p.x);
    t2 = length(t2) > .001 ? normalize(t2) : float2(1., 0.);

    // What each place is made of; where a pixel holds two finishes, both are lit and mixed as the bake mixed them.
    float3 vh3 = float3(hourShadow(p, hgt(p)) * mix(1., ao, .5));
    float pieceShare = clamp(d.z / max(mirror, .01), 0., 1.);
    float3 col = float3(0.);
    if (mirror < .99) {
        // The plate: silvered and grained under lacquer, or on the dark dial the cut metal under a tinted lacquer
        // (flinqué), deeper in colour in the grooves where the lacquer lies thicker.
        float3 f0;
        if (darkMode > .5) {
            float3 hue = clamp(base / max(max(base.r, base.g), max(base.b, .001)), .002, 1.);
            f0 = metal * .26 * pow(hue, float3(1.1 + 1.4 * (1. - crest)));
        } else f0 = clamp(base * 1.14, 0., .96);
        float pr = clamp(rough + .3 * spread, .03, 1.);
        float al = pr * pr;
        pr = sqrt(sqrt(clamp(al * al + kernel(p, n), 0., 1.)));
        // The plate's grain scatters the key broadly (silvering is half matte), so where a piece stands between the
        // plate and the softbox its shadow tells, whichever way the plate reflects: some two fifths of its light.
        col += (1. - mirror) * (finish(p, n, mn, v, t2, f0, pr, aniso, 1., ao, vis, vh3) + glints(p, n, v, f0, vis, vh3) * ao * darkMode * .35)
            * (.6 + .4 * vis);
    }
    // The rehaut: brass lacquered in the dial's colour, its face a cone turned in toward the centre, so it is lit by
    // what that side of the room gives: bright where it faces the key (at the bottom), darker where it turns away
    // (at the top, in the bezel's shadow too); its gloss a faint mirror of what it faces. Turned toward the dial, it
    // also takes the light the dial and the crystal's underside throw back at it, so its dark side is never black.
    float rh = float(g5.eval(p).b);
    if (rh > .01) {
        float3 alb = darkMode > .5 ? base : clamp(base * 1.04, 0., .95);
        float3 rc = lacquer(n, v, alb, ao, vis, vh3) * (.6 + .4 * vis) + alb * .25 * mix(1., ao, .5);
        col = mix(col, rc, rh * (1. - mirror));
    }
    if (mirror > .01) {
        // The applied pieces, stamped from 18k white gold, rhodium-plated, their edges polished (a diamond-cut chamfer)
        // and riveted to the plate by their feet. On the lacquered dial their faces are brushed across, as a watchmaker
        // finishes them; on the silver each face is a shallow cell filled with blue lacquer inside a thin rim of the
        // gold. The rims, chamfers and bezels about the openings: polished rhodium.
        float slope = length(mn.xy) / mn.z;
        float3 rhodium = float3(.69, .69, .67);
        float3 m = float3(0.);
        if (pieceShare > .01) {
            float top = 1. - smoothstep(.12, .45, slope);
            float3 pc;
            if (darkMode > .5) pc = finish(p, n, mn, v, float2(-t2.y, t2.x), rhodium, mix(.07, .32, top), .75 * top, 0., ao, vis, vh3);
            else {
                float fillShare = clamp(float(g5.eval(p).g) / max(d.z, .01), 0., 1.);
                float3 gold = finish(p, n, mn, v, t2, float3(.74, .73, .70), .05, 0., 0., ao, vis, vh3);
                pc = mix(gold, lacquer(n, v, lacq, ao, vis, vh3), fillShare);
            }
            m += pieceShare * pc;
        }
        if (pieceShare < .99) m += (1. - pieceShare) * finish(p, n, mn, v, t2, rhodium, .045, 0., 0., ao, vis, vh3);
        col += mirror * m;
    }

    // The gems, set in their bezels: drawn over the seat the bake left for each.
    for (int i = 0; i < 8; i++) {
        float4 g = gem[i];
        float2 u = (p - g.xy) / max(g.z, .001);
        float rr = length(u);
        if (g.z > 0. && rr < 1.04) col = mix(stone(u, v, float(i)), col, smoothstep(.96, 1.04, rr));
    }

    return half4(half3(sqrt(shoulder(max(col * keyFall(p), 0.))) * cov), half(cov));
}
"""

    internal const val HAND = COMMON + """
uniform float ang; uniform float2 at; uniform float tilt; uniform float blued; uniform float rise; uniform float dome;

/**
 * A hand's facet, lit: p in the hand's own frame (x across it, y along it, the tip toward -y), drawn rotated by ang
 * about the point at. A dauphine is two flat facets either side of its ridge, each tilted down toward its edge, and
 * a little up toward the tip; blued steel or rhodium, polished.
 */
half4 main(float2 p) {
    float side = p.x >= 0. ? 1. : -1.;
    // A hand is not quite flat along its length: bent down a little toward its tip to clear the dial, so its facets
    // turn through a spread of the room from hub to tip, and a light lies along it as a streak.
    float3 nl = normalize(float3(side * sin(tilt), rise + p.y * .0045, cos(tilt)));
    // The centre, seen from above: the hand's boss (the collar it is pressed on its pipe by), flat, its outer edge
    // rounded over; on it, set down a fine dark gap, the cap that holds it, nearly flat, its edge a polished bevel
    // (no hole: the cap covers the pipe). A counter's hand, too small for both, has only the cap.
    float pin = 1.;
    if (dome > 0.) {
        float2 q = p / dome; float rq = min(length(q), .999);
        float2 u = q / max(rq, .001);
        float cap = dome > 3. ? .55 : 1.;
        float lean;
        if (rq > cap + .03) lean = rq < .86 ? .03 : (rq - .86) / .14 * 1.1;
        else { float c0 = cap * .8; lean = rq < c0 ? .16 * rq / c0 : .16 + (rq - c0) / (cap - c0) * .75; }
        nl = normalize(float3(u * sin(lean), cos(lean)));
        if (cap < 1.) pin = 1. - .85 * (1. - smoothstep(.012, .03, abs(rq - cap - .015)));
    }
    float c = cos(ang); float s = sin(ang);
    float3 n = float3(c * nl.x - s * nl.y, s * nl.x + c * nl.y, nl.z);
    float2 pd = at + float2(c * p.x - s * p.y, s * p.x + c * p.y);
    float3 v = normalize(up * 900. - float3(pd, 6.));
    float nv = max(dot(n, v), .02);
    float3 f0 = blued > .5 ? mix(blue0, blue60, smoothstep(.95, .5, nv)) : float3(.72, .72, .70);
    float pr = .07;
    float3 col = studio(reflect(-v, n), pr, 1.) * dfg(f0, 1. - pr, nv);
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.); float lh = max(dot(hl, h), .05);
    float a2 = pr * pr * pr * pr + .002;
    float D = a2 / (PI * pow(nh * nh * (a2 - 1.) + 1., 2.));
    float3 Fr = f0 + (1. - f0) * pow(1. - lh, 5.);
    col += hc * min(D * .25 / (lh * lh), 40.) * Fr * max(dot(n, hl), 0.) * 1.4;
    return half4(half3(sqrt(shoulder(max(col * mix(.08, 1., pin) * keyFall(pd), 0.)))), 1.);
}
"""

    /**
     * The case about the dial, as seen from above: the bezel's inner chamfer, polished, falling to the crystal; its
     * top rounded over and falling away outside, polished too; stainless steel. Inside its edge, the shadow its wall
     * casts on the dial: it stands [H] over the plate, so the hour's low light and the softbox each throw a crescent
     * from the side they come from, and at the wall's foot the dial sees less of the room.
     */
    internal const val CASE = COMMON + """
uniform float rIn; uniform float rOut; uniform float H; uniform float3 page; uniform float lugIn; uniform float lugOut;
uniform float reh; uniform float rehH;

// The bezel's wall stands [hw] over this place: is the light from [d] cut off by it?
float wallShadow(float2 p, float r, float3 d, float soft, float hw) {
    float2 u = d.xy / max(length(d.xy), .001);
    float pd = dot(p, u);
    float t = -pd + sqrt(max(pd * pd - (r * r - rIn * rIn), 0.));
    float rise = t * d.z / max(length(d.xy), .001);
    return 1. - smoothstep(hw * (1. - soft), hw * (1. + soft), rise);
}

half4 main(float2 p) {
    float r = length(p);
    if (r < rIn) {
        // On the rehaut the place stands nearer the bezel's top, so less of it is in the bezel's shadow; and the
        // shadow takes only the light a lamp would have given it, which on the rehaut's slope turned away from that
        // lamp is little (already dark, it is not darkened again). Where the rehaut meets the bezel, the crevice
        // under the crystal's edge.
        float hp = rehH * clamp((r - reh) / (rIn - reh), 0., 1.);
        float3 nr = normalize(float3(-p / max(r, .001) * (r > reh ? rehH / (rIn - reh) : 0.), 1.));
        float kh = clamp(dot(nr, hl) / max(hl.z, .05), 0., 1.), kl = clamp(dot(nr, L) / max(L.z, .05), 0., 1.);
        float lum = clamp(dot(hc, float3(.3, .55, .15)), 0., 1.);
        float a = wallShadow(p, r, hl, .3, H - hp) * lum * .42 * kh + wallShadow(p, r, L, .55, H - hp) * .32 * kl;
        a = max(a, .3 * (1. - smoothstep(0., .7, rIn - r)));
        return half4(0., 0., 0., half(clamp(a, 0., .7)));
    }
    float2 u = p / r;
    float s = (r - rIn) / (rOut - rIn);
    // The profile across: the chamfer, a fifth of the way, tilted 42° in; then the top, rounding over from 8° in to
    // 78° out at the outer edge.
    float th = s < .2 ? -.73 : mix(-.14, 1.36, pow((s - .2) / .8, 1.4));
    // Over a lug's root the case doesn't fall away: its top runs on into the lug's, one forging.
    float2 ap = abs(p);
    // (as far out to either side as the lug's fillet reaches, the case's rounding-over fading out into it)
    float lg = (1. - smoothstep(1., 13., max(lugIn - ap.x, ap.x - lugOut))) * smoothstep(40., 60., ap.y);
    th = mix(th, min(th, .1), lg * smoothstep(.4, .7, s));
    float3 n = normalize(float3(u * sin(th), cos(th)));
    float3 v = normalize(up * 900. - float3(p, 30.));
    float nv = max(dot(n, v), .02);
    float3 f0 = float3(.56, .57, .58);
    float pr = s < .2 ? .05 : .08;
    float3 col = studio(reflect(-v, n), pr, 1.) * dfg(f0, 1. - pr, nv);
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.); float lh = max(dot(hl, h), .05);
    float a2 = pr * pr * pr * pr + .0015;
    float D = a2 / (PI * pow(nh * nh * (a2 - 1.) + 1., 2.));
    col += hc * min(D * .25 / (lh * lh), 40.) * (f0 + (1. - f0) * pow(1. - lh, 5.)) * max(dot(n, hl), 0.) * 1.4;
    // A fine dark line where the chamfer turns over into the top, as two polished faces meet.
    col *= mix(1., .55, 1. - smoothstep(0., .06, abs(s - .2)));
    float cov = smoothstep(rIn - .35, rIn + .35, r) * mix(smoothstep(rOut + .4, rOut - .4, r), 1., lg);
    return half4(half3(sqrt(shoulder(max(col * keyFall(p), 0.))) * cov), half(cov));
}
"""

    /**
     * The enamel sky disc, lit: a picture of the fired colour (paint) and of the gold on it (goldm: alpha its
     * coverage, red and green its facets' normal in the disc's frame, blue 1 where it is applied and 0 where it is
     * foil under the enamel), both in the disc's frame, turned by rot. Enamel is glass over pigment: the pigment lit
     * by the room it sees, the glass's gloss mirroring the room by Fresnel at f0 .04; its fired face a little domed
     * across the band. The applied gold a polished metal; the foil seen through the glass.
     */
    internal const val ENAMEL = COMMON + """
uniform shader paint; uniform shader goldm;
uniform float rot; uniform float r0; uniform float r1; uniform float texel;

float3 goldN(half4 G) {
    float ga = max(float(G.a), .004);
    float2 gxy = float2(G.r, G.g) / ga * 2. - 1.;
    return normalize(float3(gxy, sqrt(max(1. - dot(gxy, gxy), .05))));
}

half4 main(float2 p) {
    float c = cos(rot); float s = sin(rot);
    float2 q = float2(c * p.x + s * p.y, -s * p.x + c * p.y);
    half4 P = paint.eval(q); half4 G = goldm.eval(q);
    // The applied sun stands a tenth of a millimetre proud: its shadow falls away from the key, short and soft.
    float2 so = -normalize(L.xy) * .7;
    float2 sq = float2(c * so.x + s * so.y, -s * so.x + c * so.y);
    float sun = 0.;
    for (int i = 0; i < 3; i++) {
        half4 S = goldm.eval(q - sq * (.6 + .4 * float(i)));
        sun += float(S.a) * step(.4, float(S.b) / max(float(S.a), .004)) / 3.;
    }
    float r = max(length(p), .001);
    float u = clamp((r - .5 * (r0 + r1)) / (.5 * (r1 - r0)), -1.2, 1.2);
    float3 n = normalize(float3(p / r * u * .1, 1.));
    float3 v = normalize(up * 900. - float3(p, -3.));
    float nv = max(dot(n, v), .02);
    float3 alb = float3(P.rgb) / max(float(P.a), .004); alb *= alb;
    float3 E = studio(n, 1., 1.) + hc * max(dot(n, hl), 0.) * 1.4;
    float Fc = .04 + .96 * pow(1. - nv, 5.);
    float3 gloss = studio(reflect(-v, n), .02, 1.) * Fc;
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.); float lh = max(dot(hl, h), .05);
    float D = .0009 / (PI * pow(nh * nh * (.0009 - 1.) + 1., 2.));
    gloss += hc * min(D * .25 / (lh * lh), 40.) * (.04 + .96 * pow(1. - lh, 5.)) * max(dot(n, hl), 0.) * 1.4;
    // Under the plate, the disc sees less of the room than the plate does.
    float3 col = (alb * E * .8 * (1. - Fc) + gloss) * (1. - .45 * sun);
    float ga = float(G.a);
    if (ga > .01) {
        float2 gxy = float2(G.r, G.g) / ga * 2. - 1.;
        float applied = float(G.b) / ga;
        float2 gc = float2(c * gxy.x - s * gxy.y, s * gxy.x + c * gxy.y);
        float3 gn = normalize(float3(gc, sqrt(max(1. - dot(gc, gc), .05))));
        // Where the facets turn faster than a pixel (the boss's rim, a ray's ridge), the highlight spreads to match
        // (specular antialiasing, as on the plate); both neighbours in the gold's own frame, where it was baked.
        float kr = 0.;
        for (int i = 0; i < 2; i++) {
            half4 Q = goldm.eval(q + (i == 0 ? float2(texel, 0.) : float2(0., texel)));
            float3 dn = (goldN(Q) - goldN(G)) * smoothstep(.3, .8, float(Q.a));
            kr += dot(dn, dn);
        }
        // Frosted gold (blue between foil and polished) scatters: a broad, soft sheen, no mirror.
        float frost = step(.4, applied) * (1. - smoothstep(.7, .9, applied));
        float a2g = .002 + min(.3 * kr, .2) + .03 * (1. - clamp(ga, 0., 1.)) + frost * .14;
        float3 au = float3(1., .78, .36);
        float gnv = max(dot(gn, v), .02);
        float gpr = sqrt(sqrt(a2g));
        float3 g = studio(reflect(-v, gn), gpr, 1.) * dfg(au, 1. - gpr, gnv) * .9;
        float3 h2 = normalize(hl + v);
        float nh2 = max(dot(gn, h2), 0.); float lh2 = max(dot(hl, h2), .05);
        float D2 = a2g / (PI * pow(nh2 * nh2 * (a2g - 1.) + 1., 2.));
        g += hc * min(D2 * .25 / (lh2 * lh2), 40.) * (au + (1. - au) * pow(1. - lh2, 5.)) * max(dot(gn, hl), 0.) * 1.4;
        // Foil lies under the glass: what reaches it, and comes back, is what the gloss let through.
        float3 foil = g * (1. - Fc) * (1. - Fc) * .9 + gloss;
        col = mix(col, mix(foil, g, step(.5, applied)), clamp(ga, 0., 1.));
    }
    return half4(half3(sqrt(shoulder(max(col * keyFall(p), 0.)))), 1.);
}
"""

    /**
     * The case's lugs and its crown, seen from above, stainless steel. Each lug a straight horn out of the case's
     * flank, its top brushed along its length, a polished bevel down its outer side and its inner edge rounded; it
     * bends down toward the wrist, more toward its end, which is rounded off. The crown a fluted cylinder on its
     * tube, its axis along crownDir, its two ends' edges rounded and polished. Lit as the case is.
     */
    internal const val LUGS = COMMON + """
uniform float lugIn; uniform float lugOut; uniform float lugEnd; uniform float caseR;
uniform float2 crownDir; uniform float crownA0; uniform float crownA1; uniform float crownHalf; uniform float tubeHalf;

float hashL(float x) { return fract(sin(x * 91.3458) * 47453.5453); }

float sdBox2(float2 p, float2 c, float2 h, float r) {
    float2 q = abs(p - c) - h + r;
    return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r;
}

/** A smooth union: a fillet of radius about k where two shapes meet. */
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.) / k; return min(a, b) - h * h * k * .25; }

/** A lug's outer edge at y (from the centre, the upper right one): it tapers 2.5 units toward its end. */
float lugOuter(float y) { return lugOut - 2.5 * clamp((y - 85.) / (lugEnd - 85.), 0., 1.); }

/** The distance from a lug (upper right; q the point folded into that corner), its end's corners rounded. */
float lugField(float2 q) {
    float2 d = float2(max(lugIn - q.x, q.x - lugOuter(q.y)), q.y - lugEnd) + 2.6;
    return length(max(d, 0.)) + min(max(d.x, d.y), 0.) - 2.6;
}

float3 steel(float2 p, float3 n, float pr) {
    float3 v = normalize(up * 900. - float3(p, 30.));
    float nv = max(dot(n, v), .02);
    float3 f0 = float3(.56, .57, .58);
    float3 col = studio(reflect(-v, n), pr, 1.) * dfg(f0, 1. - pr, nv);
    float3 h = normalize(hl + v);
    float nh = max(dot(n, h), 0.); float lh = max(dot(hl, h), .05);
    float a2 = pr * pr * pr * pr + .0015;
    float D = a2 / (PI * pow(nh * nh * (a2 - 1.) + 1., 2.));
    col += hc * min(D * .25 / (lh * lh), 40.) * (f0 + (1. - f0) * pow(1. - lh, 5.)) * max(dot(n, hl), 0.) * 1.4;
    return col;
}

half4 main(float2 p) {
    // The crown.
    float2 cp = float2(-crownDir.y, crownDir.x);
    float a = dot(p, crownDir); float b = dot(p, cp);
    float aMid = .5 * (crownA0 + crownA1); float aHalf = .5 * (crownA1 - crownA0);
    float sc = sdBox2(float2(a, b), float2(aMid, 0.), float2(aHalf, crownHalf), 1.2);
    float tubeEnd = crownA0 + .5;
    float st = sdBox2(float2(a, b), float2(caseR - 2. + .5 * (tubeEnd - caseR + 2.), 0.), float2(.5 * (tubeEnd - caseR + 2.), tubeHalf), .4);
    if (min(sc, st) < .6) {
        bool isCrown = sc < st;
        float R = isCrown ? crownHalf : tubeHalf;
        float th = asin(clamp(b / R, -.999, .999));
        // Fluted for the fingers between its ends: some fifty flutes round, half of them in sight.
        float grip = isCrown ? smoothstep(crownA0 + 1.2, crownA0 + 2., a) * smoothstep(crownA1 - 1.2, crownA1 - 2., a) : 0.;
        float thf = th + .22 * sin(th * 26.) * grip;
        float al = 0.;
        if (isCrown) al = a > crownA1 - 1.6 ? (a - crownA1 + 1.6) / 1.6 * 1.25 : (a < crownA0 + 1.4 ? -(crownA0 + 1.4 - a) / 1.4 * 1.1 : 0.);
        float3 n = normalize(float3(crownDir, 0.) * sin(al) + (float3(cp, 0.) * sin(thf) + float3(0., 0., 1.) * cos(thf)) * cos(al));
        float pr = grip > .5 ? .12 : .05;
        float3 col = steel(p, n, pr);
        // Down between the flutes, and where the crown meets its tube, the dark of a crevice.
        col *= mix(1., .55 + .45 * smoothstep(-1., -.3, cos(th * 52.)), grip * .8);
        float cov = clamp(.5 - min(sc, st) / .35, 0., 1.);
        return half4(half3(sqrt(shoulder(max(col * keyFall(p), 0.))) * cov), half(cov));
    }
    // The lugs: one shape, mirrored into the four corners, grown out of the case's flank through a fillet.
    float2 q = abs(p);
    float yc = sqrt(max(caseR * caseR - q.x * q.x, 0.));
    float sb = lugField(q);
    float sl = smin(sb, length(q) - caseR, 14.);
    if (sl > .6 || sb > 14. || length(p) < caseR - 3.) return half4(0.);
    float cov = clamp(.5 - sl / .35, 0., 1.);
    if (sb > 0.) {
        // The fillet: the case's flank turning out into the lug, polished, falling away from both.
        float2 e = float2(.25, 0.);
        float2 g = float2(smin(lugField(q + e.xy), length(q + e.xy) - caseR, 14.) - smin(lugField(q - e.xy), length(q - e.xy) - caseR, 14.),
                          smin(lugField(q + e.yx), length(q + e.yx) - caseR, 14.) - smin(lugField(q - e.yx), length(q - e.yx) - caseR, 14.));
        g = normalize(g + float2(.0001, 0.)) * sign(p);
        float tl = .1 + 1.2 * smoothstep(-3.5, 0., sl);
        float3 fn = normalize(float3(g * sin(tl), cos(tl)));
        float3 fc = steel(p, fn, .05);
        return half4(half3(sqrt(shoulder(max(fc * keyFall(p), 0.))) * cov), half(cov));
    }
    float xo = lugOuter(q.y);
    float u = (q.x - lugIn) / (xo - lugIn);
    float t = clamp((q.y - yc) / (lugEnd - yc), 0., 1.);
    // Across: the inner edge rounded, the top flat, the outer bevel at 40°.
    float ax = u < .07 ? -(1. - u / .07) * .95 : (u > .72 ? .7 : 0.);
    // Along: bending down toward its end, the end rounded off.
    float ay = .06 + .42 * t * t + (q.y > lugEnd - 2.6 ? (q.y - lugEnd + 2.6) / 2.6 * .9 : 0.);
    float3 nq = normalize(float3(sin(ax) * cos(ay), sin(ay), cos(ax) * cos(ay)));
    float3 n = float3(nq.x * sign(p.x), nq.y * sign(p.y), nq.z);
    bool brushed = u >= .07 && u <= .72 && q.y < lugEnd - 2.6;
    float pr = brushed ? .3 : .05;
    float3 col = steel(p, n, pr);
    // The brushing: fine lines along the lug, each a little brighter or darker than the next.
    if (brushed) col *= 1. + .09 * (hashL(floor(q.x * 7.) + 11.) - .5) + .05 * (hashL(floor(q.x * 23.) + 5.) - .5);
    // The bevel's edge with the top: two finishes meeting, a fine line.
    col *= mix(1., .7, (1. - smoothstep(0., .015, abs(u - .72))) * step(q.y, lugEnd - 2.6));
    return half4(half3(sqrt(shoulder(max(col * keyFall(p), 0.))) * cov), half(cov));
}
"""

    private var lugShader: RuntimeShader? = null
    private val lugPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The lugs and the crown (Face's measures), lit, drawn about the dial's centre (0, 0); [shape] the region they cover. */
    fun lugs(cv: Canvas, shape: android.graphics.Path, page: FloatArray, lugIn: Float, lugOut: Float, lugEnd: Float, caseR: Float,
             crownDeg: Float, crownA0: Float, crownA1: Float, crownHalf: Float, tubeHalf: Float) {
        val s = lugShader ?: RuntimeShader(LUGS).also { lugShader = it }
        lightsOn(s)
        // Below the horizon a lug's sides and the crown's see the page (or the wrist), not the dial.
        s.setFloatUniform("floorC", page[0] * .8f, page[1] * .8f, page[2] * .8f)
        s.setFloatUniform("lugIn", lugIn); s.setFloatUniform("lugOut", lugOut); s.setFloatUniform("lugEnd", lugEnd)
        s.setFloatUniform("caseR", caseR)
        val r = Math.toRadians(crownDeg.toDouble())
        s.setFloatUniform("crownDir", cos(r).toFloat(), sin(r).toFloat())
        s.setFloatUniform("crownA0", crownA0); s.setFloatUniform("crownA1", crownA1)
        s.setFloatUniform("crownHalf", crownHalf); s.setFloatUniform("tubeHalf", tubeHalf)
        lugPaint.shader = s
        cv.drawPath(shape, lugPaint)
        lugPaint.shader = null
    }

    /** Sets the room and the hour's light (as Plate.draw last worked them out) on another of the dial's shaders. */
    fun light(s: RuntimeShader) = lightsOn(s)

    private var caseShader: RuntimeShader? = null

    /**
     * The case, drawn about the dial (centred at 0, 0): from radius [rIn] to [rOut], [h] above the plate; [page] what
     * lies about it; the rehaut rising from [reh] to [rehH] under the bezel.
     */
    fun case(cv: Canvas, rIn: Float, rOut: Float, h: Float, page: FloatArray, lugIn: Float, lugOut: Float, reh: Float, rehH: Float) {
        val s = caseShader ?: RuntimeShader(CASE).also { caseShader = it }
        lightsOn(s)
        // Below the horizon the case's outer flank sees the page it lies on, not a dial.
        s.setFloatUniform("floorC", page[0] * .8f, page[1] * .8f, page[2] * .8f)
        s.setFloatUniform("rIn", rIn); s.setFloatUniform("rOut", rOut); s.setFloatUniform("H", h)
        s.setFloatUniform("lugIn", lugIn); s.setFloatUniform("lugOut", lugOut)
        s.setFloatUniform("reh", reh); s.setFloatUniform("rehH", rehH)
        s.setFloatUniform("page", page[0], page[1], page[2])
        casePaint.shader = s
        val ring = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
            addCircle(0f, 0f, rOut + 1f, android.graphics.Path.Direction.CW); addCircle(0f, 0f, rIn - 18f, android.graphics.Path.Direction.CW)
        }
        cv.drawPath(ring, casePaint)
        casePaint.shader = null
    }
    private val casePaint = Paint(Paint.ANTI_ALIAS_FLAG)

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

    /** The room and the hour's light as the last plate drawn had them, for the hands. */
    private val lights = HashMap<String, FloatArray>()

    private fun lightsOn(s: RuntimeShader) { for ((k, v) in lights) s.setFloatUniform(k, v) }

    /** Draws the plate, in the dial's units (220 across, centred), from the G-buffer [g]; [tilt] the phone's, in radians. */
    fun draw(cv: Canvas, g: List<Bitmap>, key: FloatArray, fill: FloatArray, light: Sky.Light, base: FloatArray, metal: FloatArray,
             lacquer: FloatArray, dark: Boolean, tilt: FloatArray = floatArrayOf(0f, 0f)) {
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
        setLights(key, fill, light, base, dark, tilt)
        lightsOn(s)
        s.setFloatUniform("base", base[0], base[1], base[2])
        s.setFloatUniform("metal", metal[0], metal[1], metal[2])
        s.setFloatUniform("lacq", lacquer[0], lacquer[1], lacquer[2])
        s.setFloatUniform("darkMode", if (dark) 1f else 0f)
        s.setFloatUniform("texel", 220f / g[0].width)
        s.setFloatUniform("gem", Face.gemUniform())
        s.setFloatUniform("diamond", if (dark) 1f else 0f)
        paint.shader = s
        cv.drawRect(-110f, -110f, 110f, 110f, paint)
    }

    /**
     * Works out the room and the hour's light for this frame, tipped with the phone: the softbox [key] and the
     * window [fill], the hour's [light], blued steel's colour, and what a sideways wall sees ([base] the dial's).
     * The plate's draw does this itself; the sky disc, drawn before the plate, asks for it first.
     */
    fun setLights(key: FloatArray, fill: FloatArray, light: Sky.Light, base: FloatArray, dark: Boolean, tilt: FloatArray) {
        fun put(name: String, v: FloatArray) { lights[name] = v }
        fun frame(d: FloatArray, du: String, dv: String) {
            val u = nrm(cross(d, floatArrayOf(0f, 0f, 1f))); val v = cross(u, d); put(du, u); put(dv, v)
        }
        val k = tilted(key, tilt); val f = tilted(fill, tilt)
        put("L", k); frame(k, "Lu", "Lv"); put("F", f); frame(f, "Fu", "Fv")
        // The hour's light: from its side of the dial (as the sheen had it), low, 28° up, so the relief shows.
        val la = Math.toRadians(light.dirDeg)
        put("hl", tilted(floatArrayOf(cos(la).toFloat() * .883f, -sin(la).toFloat() * .883f, .47f), tilt))
        val st = light.strength
        fun ch(v: Int) = (v / 255f).let { it * it } * st
        put("hc", floatArrayOf(ch((light.color shr 16) and 255), ch((light.color shr 8) and 255), ch(light.color and 255)))
        put("up", tilted(floatArrayOf(0f, 0f, 1f), tilt))
        // Blued steel's reflectance, worked out from its oxide film (Film), face on and 60° off.
        put("blue0", Film.rgb(0f)); put("blue60", Film.rgb(60f))
        // What a sideways wall sees below the horizon: the dial, silver or its lacquer's blue, as lit overhead; at the
        // horizon the case's wall, polished steel mirroring the tent's hem.
        put("floorC", if (dark) floatArrayOf(base[0] * .5f + .01f, base[1] * .5f + .01f, base[2] * .5f + .015f)
            else floatArrayOf(base[0] * .85f, base[1] * .85f, base[2] * .85f))
        put("caseC", floatArrayOf(.42f, .42f, .43f))
    }

    private val hands = HashMap<Int, RuntimeShader>()

    /**
     * The shader for a hand's facets, in slot [slot] (one per hand, so each keeps its own uniforms in a frame): the
     * hand drawn turned by [deg] about ([cx], [cy]); [tiltDeg] how steeply its facets fall to its edges, [rise] how
     * they lift toward its tip; [blued] steel or rhodium; [dome], if not 0, a cap of that radius instead, drawn about (0, 0).
     */
    fun steel(slot: Int, deg: Float, cx: Float, cy: Float, blued: Boolean, tiltDeg: Float = 24f, rise: Float = -.12f, dome: Float = 0f): RuntimeShader {
        val s = hands.getOrPut(slot) { RuntimeShader(HAND) }
        lightsOn(s)
        s.setFloatUniform("ang", Math.toRadians(deg.toDouble()).toFloat())
        s.setFloatUniform("at", cx, cy)
        s.setFloatUniform("tilt", Math.toRadians(tiltDeg.toDouble()).toFloat())
        s.setFloatUniform("rise", rise)
        s.setFloatUniform("blued", if (blued) 1f else 0f)
        s.setFloatUniform("dome", dome)
        return s
    }
}
