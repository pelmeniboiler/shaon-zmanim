# The dial, part by part

What each part of the modern dial is, what it is made of on a real watch, how it gets its colour, how it
looks in the hand, and how the renderer draws it. The renderer is in `Face.kt` (geometry and the bake),
`Plate.kt` (the AGSL shaders: plate, hands, case) and `Film.kt` (blued steel's colour). The e-ink look draws
none of this.

Every finish on a dial is a metal or a lacquer. Metals are mirrors: they have no colour of their own beyond
their reflectance (f0), so what they look like is mostly *what they reflect*. That is why the room they are
in, the studio, matters as much as the finish.

## Outlines: which are real

An outline drawn round a part is almost never what a watch has. Where a real dial shows a line, it is one of:

| A line you see on a real dial | What it is made of |
|---|---|
| A bright or dark rim round an applied numeral | The polished chamfer (diamond-cut) along the gold's edge, mirroring either a light or something dark |
| A thin bright ring at a step | The step's polished chamfer, catching the light |
| A grey ring round a sunk counter | The counter's step: its wall mirrors the counter's floor and the plate across it |
| A frame round a window | The opening's polished bevel, or an applied metal frame |
| A dark crescent at the dial's edge | The case's shadow: its bezel stands over the dial |
| The crease down a dauphine hand | Two flat polished facets meeting, one lit and one not: no line at all |

What the renderer used to draw, and doesn't now: black rings round the counters and at the window edges (the
studio had a black void below the horizon, so every sideways wall mirrored black; now a wall sees the dial, and
the horizon is the case's steel), a dark painted ring at the dial's edge (now the case covers it), and a white
line down the hour hand's ridge (now the two facets meet as they are lit).

## The parts

**Case and bezel.** Stainless steel (316L), turned and polished. A mirror: on a photograph it shows bands of
the tent and dark lines where it turns away. The bezel stands about 1.3 mm over the dial, so it shades the
dial's edge from the side the light comes from. *Drawn:* `Plate.CASE`, a polished chamfer falling in to the
crystal and a rounded top, f0 (.56, .57, .58); its shadow on the dial from the hour's light and the softbox,
traced to its wall; its shadow on the page.

**Crystal.** Sapphire, anti-reflective coated, usually on the inside. What it still reflects is faint and
tinted violet or blue by the coating, and doubled (its two faces). *Drawn:* `Face.crystal`, the window
reflected twice, tinted, moving as the phone tips.

**Dial plate (light).** A brass blank, stamped, then silvered: galvanic silver, or silver powder brushed on
(grené), finished with a thin clear lacquer. Matte-satin, cool white, with a fine frost of tiny crystals that
sparkle as it moves. *Drawn:* a metal of the base colour (no diffuse), its roughness by zone, under a clear
coat; the sparkle as glints.

**Dial plate (dark).** The guilloché cut in the metal, then coated with translucent tinted lacquer (as
flinqué): the cut shines up through the colour, deeper where the lacquer pools in the grooves. *Drawn:* the
metal's reflection tinted by the lacquer's hue, deeper in the grooves, under a clear coat.

**Guilloché and its zones.** Engine-turned: the centre in rays, the counters in concentric circles (azurage),
the chapter ring in circles. The grooves stretch each reflection across them (anisotropy), so the dial shows
bands of light that swing as it turns. *Drawn:* Burley's anisotropic GGX along each zone's grooves, and the
bent normal for the room.

**Steps and chamfers.** The raised chapter ring is a step, its edges diamond-cut: a thin polished face that
flashes bright. *Drawn:* polished rhodium on the slopes.

**Applied numerals and batons.** Cut or stamped from 18k white gold, the edges diamond-cut, rhodium-plated,
held by feet through holes in the plate and riveted behind. Their colour is the metal's. They are *not*
blued: heat-bluing is for hands and screws, and bluing a flat applied part evenly is very hard (none are made
that we could find). On the silver dial the numerals' faces are a shallow cell filled with blue lacquer, inside a thin rim of
the gold; on the dark dial their faces are brushed across. *Drawn:* the gold polished, f0 (.74, .73, .70);
the fill a lacquer (a pigment lit by the room under a gloss with Fresnel at f0 .04).

**Printed tracks.** The minute track and the counters' scales: pad-printed (a silicone pad lifts ink from an
etched plate and sets it down), a few microns of lacquer ink, crisp and satin. *Drawn:* over the lit plate.

**Sunk counters.** Recesses stamped or milled into the plate, their floors in azurage, a small step at the rim.
*Drawn:* bowls with a steep polished step; the step mirrors the counter.

**Openings and what turns under them.** The windows and the lunisolar slot are cut after lacquering, their
edges bevelled and polished. What shows through (the date and month drums, the day ring) is a printed disc a
fraction of a millimetre under the plate: in its shade, darker than the plate, the opening's upper edge
throwing a thin shadow across it. *Drawn:* `Face.drum`, `Face.dayWheel`.

**Gems.** Sapphires on the silver dial, diamonds on the dark, round brilliant-cut, set in polished bezels
(chatons) at the day's zmanim. *Drawn:* a facet model with Fresnel at the stone's index, light scattered inside
it, dispersion for the diamond, absorption for the sapphire.

**Hands.** Steel, cut, their facets polished like chrome, then heat-blued: held at about 290 °C until the
oxide on them is some 50 nm thick and the light reflected from its top and its bottom interferes to a blue. So a blued hand is
not painted blue: it is a mirror with a blue tint, reflecting at most about 16% (and almost none of the red).
Against the room it looks navy; facing anything dark it is near black; where it catches a light it flashes
electric blue. The colour shifts with the angle. Painted-blue hands do exist on cheap watches and look flat.
On the dark dial the hands are rhodium-plated. They are dauphines (two facets meeting at a ridge), bent a little
down toward the tip, with a domed cap. *Drawn:* `Plate.HAND`, each facet lit as polished steel with the film's
reflectance from `Film` (Airy's formula, two polarisations); the cap a low dome.

**Lunisolar wheel.** Drawn as a lit sky, a light source by day (a decision about how it should read). A real
watch's day and night disc is painted or printed lacquer, enamel or aventurine glass, with an applied or printed
gold sun.

## Sources

- Filament's physically based rendering notes (the lighting model): https://google.github.io/filament/Filament.html
- Thermal bluing: https://watchesbysjx.com/2015/02/explained-how-to-blue-steel-screws-the-traditional-way-with-a-flame-and-lots-of-patience.html,
  https://www.the1916company.com/blog/what-is-heat-bluing.html, https://www.phase-trans.msm.cam.ac.uk/2008/Oxide/Oxide.html
- Dial making, applied indices and their feet: https://watchesbysjx.com/2024/12/rolex-dial-making-explained.html,
  https://www.rolex.com/watchmaking/features/dials/appliques, https://www.mrporter.com/en-ru/journal/watches/watch-dial-decoration-craftsmanship-1441678
- Silvering and grené: https://www.rolex.com/en-au/watchmaking/features/dials/electroplating,
  https://en.worldtempus.com/article/watches/innovation-and-technology/urban-jrgensen-the-art-of-grenage-21593.html
- Lacquered dials, pad printing: https://horopedia.org/lacquered-dials/
- Apertures and their frames: https://horopedia.org/the-aperture
- Why polished parts photograph black: https://acquireconvert.com/ecommerce-photography/watch-product-photography/
