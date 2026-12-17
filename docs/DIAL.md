# The dial, part by part

What each part of the modern dial is, what it is made of on a real watch, how it gets its colour, how it
looks in the hand, and how the renderer draws it. The renderer is in `Face.kt` (geometry and the bake),
`Plate.kt` (the AGSL shaders: plate, hands, case) and `Film.kt` (blued steel's colour). The e-ink look draws
none of this.

Every finish on a dial is a metal or a lacquer. Metals are mirrors: they have no colour of their own beyond
their reflectance (f0), so what they look like is mostly *what they reflect*. That is why the room they are
in, the studio, matters as much as the finish.

## The studio

The dial is lit as a watch is photographed for a catalogue, by one key light, and everything (plate, pieces,
hands, case, enamel) is lit by the same light from the same side (`Plate.studio`):
- *Overhead*, a white diffuser, brighter on the key's side: a panel over the set, filling the sky only within
  some 35° of the lens's axis. The lens looks down through a small hole in it, so a flat mirror seen straight
  on shows a dark spot.
- *The key*, a large softbox up on the left, hard-edged.
- *Across from it*, low, a long strip light.
- *Round the set*, below the diffuser, black flags, hung to draw dark lines in polished steel. A polished face
  turned more than about 25° from flat sees them, or the softbox, or the strip: so steel reads as a mirror of the
  set, white against black. (With the diffuser a dome down to 20° over the horizon, every bevel saw grey.)

Low in the diffuser's hem, which is what a chamfer, a bevel or a facet sees, the light is strongest on the
key's side and falls away round the other. So a polished cut is bright on one side and dark on the other,
which is what makes metal read as metal and not as grey paint. Across the dial the light falls off a little
from the key (`keyFall`), as it does from a softbox a hand's breadth away.

Everything raised casts its shadow away from the key, as far as its height under a key some 40° up: the
pieces a fraction of a millimetre, the hand a millimetre, the case on the page much further and soft. The
silvered plate is half matte, so a piece's shadow on it tells whichever way the plate reflects.

What the camera adds is drawn too: the crystal's reflection *added* to what is under it, faint at the centre
and rising toward the rim (where the lens itself shows, dark), a few motes of dust and a fibre on the glass,
and the sensor's grain, one grain to a pixel of the screen, over the whole watch (`Face.crystal`, `Face.film`).
The glass's flat top also mirrors the softbox: a big, pale, soft-edged panel, a few percent bright. Where the
glass's edge meets the bezel on the key's side, its bevel catches the softbox as a hairline.

## Outlines: which are real

An outline drawn round a part is almost never what a watch has. Where a real dial shows a line, it is one of:

| A line you see on a real dial | What it is made of |
|---|---|
| A bright or dark rim round an applied numeral | The polished chamfer (diamond-cut) along the gold's edge, mirroring either a light or something dark |
| A thin bright ring at a step | The step's polished chamfer, catching the light |
| A grey ring round a sunk counter | The counter's step: its wall mirrors the counter's floor and the plate across it |
| A frame round a window | The opening's polished bevel, or an applied metal frame |
| A dark crescent at the dial's edge | The case's shadow: its bezel stands over the dial; or the rehaut's slope, turned from the light |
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
traced to its wall; its shadow on the page, and a fine line of contact where it meets it.

**Lugs and crown.** The head of the watch, as catalogues photograph it, without a strap. Four lugs, 20 mm
apart (the strap's width), 46 mm lug to lug, each 2.9 mm wide at its root, tapering to 2.5 mm. They grow out
of the case's flank through a polished fillet. Their tops are brushed along their length, with a polished
bevel down each outer side and the inner edge rounded, and they bend down toward the wrist. The crown is at 4
o'clock, tucked toward the wrist as on many tool watches; at 3 o'clock it would stand past the edge of the
screen. It is 4.4 mm across, fluted between polished, rounded ends, on its tube. *Drawn:* `Plate.LUGS`, the
same steel and studio as the case; their shadows on the page. The view is as tall as the head; the e-ink look
keeps its circle.

**Crystal.** Sapphire, anti-reflective coated, usually on the inside. What it still reflects is faint and
tinted violet or blue by the coating. A reflection only ever adds light: it can't darken what is under it.
*Drawn:* `Face.crystal`, the room added faintly over the dial, rising toward the rim, the lens dark in it, the
softbox a soft arc near the edge on its side, moving as the phone tips; dust; grain.

**Dial plate (light).** A brass blank, stamped, then silvered: galvanic silver, or silver powder brushed on
(grené), finished with a thin clear lacquer. Matte-satin, cool white, with a fine frost of tiny crystals that
sparkle as it moves. *Drawn:* a metal of the base colour (no diffuse), its roughness by zone, under a clear
coat; the sparkle as glints.

**Dial plate (dark).** The guilloché cut in the metal, then coated with translucent tinted lacquer (as
flinqué): the cut shines up through the colour, deeper where the lacquer pools in the grooves. *Drawn:* the
metal's reflection tinted by the lacquer's hue, deeper in the grooves, under a clear coat.

**Guilloché and its zones.** The centre is sunburst-brushed: fine straight lines out from the middle. The
counters are in concentric circles (azurage), the chapter ring in circles. The grooves stretch each reflection
across them (anisotropy): the sunburst shows a bow-tie of light across the centre, square to the light, and
the circles show bands that swing as the dial turns. Near the middle the sunburst's lines crowd finer than the
eye can part, and fade into a sheen. *Drawn:* Burley's anisotropic GGX along each zone's grooves, and the
bent normal for the room; the sunburst's lines each a hair differently tipped.

**Steps and chamfers.** The raised chapter ring is a step, its edges diamond-cut: a thin polished face that
flashes bright on the side toward the light. *Drawn:* polished rhodium on slopes of 30°, which take the room
on their own side; at 42° they mirrored the horizon's grey all round, an even line.

**Applied numerals and batons.** Cut or stamped from 18k white gold, the edges diamond-cut, rhodium-plated,
held by feet through holes in the plate and riveted behind. Their colour is the metal's. They are *not*
blued: heat-bluing is for hands and screws, and bluing a flat applied part evenly is very hard (none are made
that we could find). On the silver dial the numerals' faces are a shallow cell filled with blue lacquer, inside a thin rim of
the gold; on the dark dial their faces are brushed across. Each piece is a wall nearly upright from the
plate, then a diamond-cut chamfer to its face. The lacquer climbs the cell's walls as it dries, so it lies a
little lower in the middle. Each piece casts its shadow on the side away from the key, with a thin dark line
of contact at its foot. *Drawn:* the gold polished, f0 (.74, .73, .70), its chamfer at 27°, so it mirrors the
diffuser's hem, bright toward the key and dark away from it. At 33° every side mirrored the black flags alike
and read as a drawn outline. The fill is a lacquer (a pigment lit by the room under a gloss with Fresnel at f0
.04), and its meniscus catches the softbox along one side of each stroke. The counters' batons are roofs: a
ridge down each, two facets falling about 25°, one lit and one dark, so they read as solid metal, not as a
frame round a hole.

**Rehaut.** The ring between the dial's edge and the crystal, standing on the dial: brass, turned to a cone that
rises at about 47° from just past the batons' ends to the crystal's edge under the bezel, 0.9 mm, and lacquered
in the dial's colour (silver on the light dial, blue on the dark). It hides the gap between dial and case and
carries the minute track, so the track sits up near the eye and is read without parallax. Its face is turned in
toward the centre, so round the dial it faces every way: bright where it faces the key (at the bottom), shaded
at the top, where it faces away and the bezel stands over it, but never black: it faces the dial too, which
lights it. *Drawn:* a cone in the height map, its foot a hair rounded where the lacquer meets the dial; its share
of each pixel rides in the height map's blue channel, and the shader lights it as glossy lacquer, plus the light
the dial throws back. (Before, the dial's edge only fell away a quarter of a millimetre, and the track lay flat.)

**Printed tracks.** The minute track and the counters' scales: pad-printed (a silicone pad lifts ink from an
etched plate and sets it down), a few microns of lacquer ink, crisp and satin. *Drawn:* over the lit plate, as
lines at the screen's own resolution (baked with the plate they went soft), their ends a hair round.

**Sunk counters.** Recesses coined into the plate, their floors in azurage, a small polished step at the rim.
A dial is about half a millimetre thick and the calendar's discs turn close under it, so a counter can be
sunk no deeper than about a third of a millimetre. *Drawn:* a step of 0.15 mm and a floor dished 0.18 mm more;
the step mirrors the counter.

**Openings and what turns under them.** The windows and the sky's wedge are milled after lacquering, their
edges bevelled at about 30° and polished, their inside corners as round as the cutter (a 0.3 mm end mill
leaves 0.16 mm). A bevel at 45° under a lens straight above mirrors the horizon, which is the case's flank: an
even grey all round that looks drawn. At 30° it mirrors the room above, bright on the side toward the light.
What shows through is a printed disc a fraction of a millimetre under the plate, turning on its own arbor: in
the plate's shade, a little darker than the plate. The opening's upper edge, a sharp edge under a big light,
throws a hard band of shadow across it, softening only over its last fraction; a narrower one falls down its
left side. The shadow lies on the disc, so it slides with it as the phone tips. A label slides into a window
along its disc's arc. The weekdays are printed round their ring, each word along its own arc, its letters
turned to the centre. (They were drums on horizontal axles; see Scale for why that can't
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

The frame round the pair is applied like the numerals: white gold, 0.17 mm proud, with a bar 0.44 mm wide
between the windows. It is cut as the pieces are, with a wall, then a 27° chamfer on each edge, and a flat
polished top between them; a rounded profile mirrored everything at once and looked puffy. *Drawn:* `Face.drum` with `arms`; the frame in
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
raised ring's step and of the batons. A stone seen from above is a mosaic: each facet, and through the table
each half of the pavilion, sends back its own patch of the room, a third of them dark (the flags, the floor,
the lens), the rest bright. *Drawn:* a facet model with Fresnel at the stone's index, light scattered inside
it, dispersion for the diamond, absorption for the sapphire.

**Hands.** Steel, cut, their facets polished like chrome, then heat-blued: held at about 290 °C until the
oxide on them is some 50 nm thick and the light reflected from its top and its bottom interferes to a blue. So a blued hand is
not painted blue: it is a mirror with a blue tint, reflecting at most about 16% (and almost none of the red).
Against the room it looks navy; facing anything dark it is near black; where it catches a light it flashes
electric blue. The colour shifts with the angle. Painted-blue hands do exist on cheap watches and look flat.
On the dark dial the hands are rhodium-plated. They are dauphines (two facets meeting at a ridge), bent a little
down toward the tip. At the centre, seen from above: the hand's boss (the collar it is pressed onto its pipe
by), flat with its outer edge rounded, and on it, past a fine dark gap, the cap, nearly flat with a polished
bevel, covering the pipe. *Drawn:* `Plate.HAND`, each facet lit as polished steel with the film's reflectance
from `Film` (Airy's formula, two polarisations); the boss and cap as rings of their own.

**Lunisolar wheel.** A disc of grand feu enamel (powdered glass coloured with metal oxides, laid on a gold
disc and fired at about 800 °C, coat after coat, with a counter-enamel on its back so it stays flat), turning
once a day under a wedge-shaped window over the top of the dial. It is painted all round as the sky goes round
the sun: day's blue about the sun, paler toward the window's inner edge (the horizon); the golden hour and
twilight either side; night across from it, deep blue, with stars of gold foil (paillons) fired in under a
last clear coat. Enamel is glass: glossy, its colour deep, not a light; it is lit by the room through the window
and shaded by the window's edge like everything under the plate. Its colours are mineral, a fifth of the way
to grey from a screen's, a little mottled where it was laid and fired. The sun is applied: 18k gold, stamped.
Its boss is flat and frosted (sablé: blasted with fine sand, so it glows and never glints), its edge a narrow
polished bevel, and its twelve rays are wedges with a ridge down each, polished. It stands a tenth of a millimetre
proud, and its short, soft shadow falls on the enamel away from the key. The moon is a sphere on its own arbor through the disc,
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
| Lugs | 20 mm apart, 2.9 mm wide tapering to 2.5, 46 mm lug to lug | Yes: forged with the case, brushed and polished |
| Crown | 4.4 mm across, 2.2 mm out of the case at 4 o'clock | Yes |
| Dial | 37.8 mm, about 0.5 mm brass | Yes |
| Rehaut | 0.84 mm wide seen from above, 0.9 mm tall, at about 47°; the track's lines 0.08 mm, the hours' 0.15 mm | Yes: turned brass, lacquered, printed on a pad that takes the cone's shape |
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
