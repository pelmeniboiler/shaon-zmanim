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

**Sunk counters.** Recesses coined into the plate, their floors in azurage, a small polished step at the rim.
A dial is about half a millimetre thick and the calendar's discs turn close under it, so a counter can be
sunk no deeper than about a third of a millimetre. *Drawn:* a step of 0.15 mm and a floor dished 0.18 mm more;
the step mirrors the counter.

**Openings and what turns under them.** The windows and the sky's wedge are milled after lacquering, their
edges bevelled at about 30° and polished, their inside corners as round as the cutter (a 0.3 mm end mill
leaves 0.16 mm). A bevel at 45° under a lens straight above mirrors the horizon, which is the case's flank: an
even grey all round that looks drawn. At 30° it mirrors the room above, bright on the side toward the light.
What shows through is a printed disc a fraction of a millimetre under the plate, turning on its own arbor: in
the plate's shade, darker than the plate, the opening's upper edge throwing a thin shadow across it. A label
slides into a window along its disc's arc. (They were drums on horizontal axles; see Scale for why that can't
be.) *Drawn:* `Face.drum` (now a disc), `Face.dayWheel`.

**The big date.** The date is read as a Hebrew date is, the date then the month, so from the right: the tens,
the units, then the month. The tens and units stand in two windows side by side, as in Lange's outsize date,
because one disc carrying thirty dates would be 21 mm across (see Scale). The letters are bare, with no
geresh or gershayim, as the hours' numerals on the same dial are (יא, יב) and as a luach prints the days in its
squares. That makes the date two letters, like the two digits of a big date: 15 and 16 are טו and טז, never
written with the Name's letters.
- *The units* are printed on a ring ten letters round: blank, then א to ט. (A big date's units are also ten:
  0 to 9.)
- *The tens* are on a star of six arms: blank, י, ט, י, כ, ל. The ט for 15 and 16 sits between two arms of י,
  so the star only ever steps forward, as a calendar's wheels must.
- *The program.* A program wheel gives the units a double step from ד to ו on the 15th (no ה after a ט) and
  holds them on ז from the 16th to the 17th. At the end of a 29-day month it steps both discs on past their
  last places.
- *The mounting.* Both turn on one arbor 2.7 mm to the right of the tens window: the star on the arbor, the
  ring riding round it, in the same plane, so the two letters stand at one depth. The star's arms have
  parallel sides as wide as the window is tall, so at rest one fills the window. While it jumps, the
  movement's plate shows dark in the gap between two arms.

The frame round the pair is applied like the numerals: white gold, 0.17 mm proud, polished on its edges
inside and out, with a bar 0.44 mm wide between the windows. *Drawn:* `Face.drum` with `arms`; the frame in
the height map (`Face.geo`).

**What lies at what depth.** Under the dial, the order is set by what passes under what. A disc that passes
under another's window has to lie below that disc, and two rings about one centre can't share radii:
whichever lay on top would show through the other's window.
- *The year's little discs* are at the bottom, just under the dial, 0.5 mm down. They are the only thing
  there above the sky ring.
- *The sky ring* comes next, 0.65 mm down. It is a ring, not a disc: 23 mm across, its hole 15 mm, leaving
  the middle for the calendar.
- *The month disc and the big date's discs* come next, 1.2 mm down. Both pass under the wedge, so they lie
  below the sky ring.
- *The weekday ring* is lowest, 1.4 mm down. It turns about the dial's centre inside the sky ring's hole
  (radius 6.1 to 7.4 mm), and its band passes under the month's and date's windows, where their discs
  cover it.

The weekday ring used to sit over the same radii as the sky ring (9.1 to 10.9 mm), which no watch could do,
so it moved inward and its window became the arc under the centre. The year moved down to where the weekday
was. A weekday disc on its own arbor below the centre won't fit: seven weekday names need a circle some 12 mm
across, and every centre for it near the bottom puts the ring through the hour hand's arbor or the
counters'.

Tip the phone and each layer slides against its opening by its depth along the line of sight: the weekday
furthest, the year least (`Face.parallax`).

**Gems.** Sapphires on the silver dial, diamonds on the dark, round brilliant-cut, 0.64 mm across (chatzot's
0.73 mm), set in polished gold bezels (chatons) with walls 0.08 mm thick, at the day's zmanim, clear of the
raised ring's step and of the batons. *Drawn:* a facet model with Fresnel at the stone's index, light scattered inside
it, dispersion for the diamond, absorption for the sapphire.

**Hands.** Steel, cut, their facets polished like chrome, then heat-blued: held at about 290 °C until the
oxide on them is some 50 nm thick and the light reflected from its top and its bottom interferes to a blue. So a blued hand is
not painted blue: it is a mirror with a blue tint, reflecting at most about 16% (and almost none of the red).
Against the room it looks navy; facing anything dark it is near black; where it catches a light it flashes
electric blue. The colour shifts with the angle. Painted-blue hands do exist on cheap watches and look flat.
On the dark dial the hands are rhodium-plated. They are dauphines (two facets meeting at a ridge), bent a little
down toward the tip, with a domed cap. *Drawn:* `Plate.HAND`, each facet lit as polished steel with the film's
reflectance from `Film` (Airy's formula, two polarisations); the cap a low dome.

**Lunisolar wheel.** A disc of grand feu enamel (powdered glass coloured with metal oxides, laid on a gold
disc and fired at about 800 °C, coat after coat, with a counter-enamel on its back so it stays flat), turning
once a day under a wedge-shaped window over the top of the dial. It is painted all round as the sky goes round
the sun: day's blue about the sun, paler toward the window's inner edge (the horizon); the golden hour and
twilight either side; night across from it, deep blue, with stars of gold foil (paillons) fired in under a
last clear coat. Enamel is glass: glossy, its colour deep, not a light; it is lit by the room through the window
and shaded by the window's edge like everything under the plate. The sun is applied: 18k gold, stamped, its
twelve rays wedges with a ridge down each, polished. The moon is a sphere on its own arbor through the disc,
across from the sun, half gold and half blued, turned by a lunar train so that as much of its gold faces up as
the moon shows. *Drawn:* `Enamel` (the painting baked once, turned each frame) and `Plate.ENAMEL` (glass over
pigment; the gold as metal; the foil seen through the glass). The festival scenes (Scene) stand before it in
the window: those are the one thing here no watch could do, as a disc can't change its picture by the date.

## Scale

Everything is drawn in units of 0.18 mm: the case is 40 mm across (220 units), the dial 37.8 mm. Whether
each part could be made at that size:

| Part | Size | Could it be made? |
|---|---|---|
| Case and bezel | 40 mm; bezel 1.05 mm wide, 1.27 mm over the dial | Yes: turned 316L, polished |
| Dial | 37.8 mm, about 0.5 mm brass | Yes |
| Raised chapter ring | 3.0 mm wide, its step 0.08 mm | Yes: stamped |
| Applied numerals | about 2 mm tall, strokes 0.45 to 0.55 mm, 0.17 mm thick; gold rim 0.08 mm round a lacquer cell about 0.3 mm wide | Yes, hard: as fine as Rolex's lume-filled numerals; each held by one or two feet about 0.2 mm through |
| Batons | 1.8 × 0.64 mm; the pair at the top 0.24 mm apart | Yes |
| Gems | 0.64 mm (chatzot 0.73 mm), settings with 0.08 mm walls | Yes: diamonds this small are ordinary melee; sapphires calibrated this small are rarer |
| Counters | 7.3 mm across; step 0.15 mm, floor dished 0.18 mm more | Yes: coined. They were dished 1.27 mm, deeper than the dial is thick: no longer |
| Counters' batons | 1.4 × 0.27 mm, 0.17 mm thick | Yes |
| Printed tracks | lines 0.09 mm wide | Yes: pad printing holds lines of about 0.03 mm |
| Hour hand | 16.4 mm long, 1.13 mm wide; cap 1.67 mm | Yes |
| Counters' hands | 3.0 and 1.8 mm long, 0.16 to 0.36 mm wide; caps at least 0.5 mm | Yes: as small seconds' hands are |
| Windows | big date 2.0 × 2.4 mm each, month 4.5 × 1.9, year 4.2 × 1.7, weekday an arc 1.3 mm tall and 4.7 mm long at its middle; bevel 0.16 mm wide at 30° | Yes: milled, the bevel cut with a chamfer tool |
| Big date frame | 5.1 × 3.0 mm outside, 0.31 mm wide, 0.17 mm proud; bar 0.44 mm | Yes: stamped and polished like the numerals |
| Weekday ring | about the dial's centre, inside the sky ring's hole: 11.6 to 15.1 mm across; seven names on a circle 13.4 mm across | Yes |
| Month disc | thirteen names on a circle 9 mm across; the disc, as long as the names are, 13.6 mm | Yes |
| Date disc (before) | thirty labels 2.2 mm apart: 21 mm across, on an arbor 10 mm to the window's right, so its far side would be outside the case | **No**, as one disc. Now a big date |
| Big date's units ring | ten letters on a circle 10.3 mm across; the ring 12.7 mm outside, 8.1 mm inside | Yes |
| Big date's tens star | six arms, 8.1 mm across their tips, each 2.7 mm wide, inside the ring's hole | Yes: stamped, as Lange's tens cross is |
| Program wheel | steps the units twice on the 15th, holds them on the 17th, jumps both at a 29-day month's end | Yes: as an annual calendar's program, simpler |
| Year | three letters that change once a year, in a window under the weekday | Yes: a little disc for each letter, as IWC shows the year, just under the dial |
| Calendar drums (before) | cylinders 2.8 mm round on horizontal axles, holding thirty labels where four fit | **No**: thirty labels would need a cylinder about 18 mm round. Now discs |
| Sky window | a wedge 120° wide, 8.0 to 11.3 mm from the centre | Yes: milled |
| Enamel sky ring | 23 mm across, its hole 15 mm; about 0.5 mm thick, a thin gold ring enamelled both sides so it stays flat | Yes, hard: a miniature painted in fired enamel, and thin for enamel |
| Paillons | stars 0.13 to 0.4 mm | Yes: punched from gold foil |
| Applied sun | 2.3 mm across, its boss 0.87 mm, rays 0.23 mm at the root, faceted | Yes, hard: facets that small want a faceted die, not a hand |
| Moon sphere | 1.45 mm, half gold, half blued, on its own train through a disc that turns daily | Yes, the hardest part here: spheres like it are made at 2 to 3 mm; driving one through a turning disc wants a differential |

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
