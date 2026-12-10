# shaon.zmanim

The clock from [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim), as an Android app, with
notifications. Time as sha'ot zmaniyot: the daylight (netz to shkia) divided into 12 hours, and likewise the
night, with 1080 chalakim to the hour. The dial runs counterclockwise with Hebrew letters, as the site's does.

## What it does

- **The clock**: the dial, the hour and chalakim, the Hebrew date (the day begins at shkia), netz and shkia,
  the named zmanim (GRA) in sha'ot zmaniyot, and the coming molad. Jerusalem by default, or this device's
  position when asked.
- **Tefilot**: which one it is time for, and the weekday text of each, **interlinear**: each Hebrew line with
  its English under it (the EN button turns the English off).
- **Notifications**, each a setting:
  - before any of the named zmanim (Netz, Sof Shema, Sof Tefila, Chatzot, Mincha Gedola, Mincha Ketana,
    Plag, Shkia), 0 to 30 minutes ahead;
  - at the start of every sha'ah zmanit;
  - candle lighting before Shabbat and Yom Tov (40 minutes before shkia in Jerusalem, 18 elsewhere; either can
    be changed), with the molad on erev Shabbat Mevarchim;
  - the clock kept in the notifications, redrawn every hour;
  - and nothing else on Shabbat and Yom Tov, from candle lighting until a set time after shkia.

## The house rules it keeps

It is the site's, so it keeps the site's rules:

- **The theme only**: two colours (the site's light theme, and its dark one at night), its fonts (EB Garamond,
  Frank Ruhl Libre), no ripples, no fades, no transitions, nothing animated. The clock is redrawn every 20
  seconds, as the site's is on e-ink.
- **The Name is never written out**, in any language. The siddur text is rewritten when it is fetched, as
  siddurim print it (יי, אלקים, קל …; English G-d), and `tools/check_names.py` fails the build if any form is
  left anywhere in the repo. Code that has to find the Name spells it only as code points.
- **Dates from the Hebrew calendar**, weekdays as Yom Rishon … Shabbat, never "Sunday".

## The text

`app/src/main/assets/siddur/` holds Siddur Ashkenaz, weekday, from [Sefaria](https://www.sefaria.org):
the Hebrew of the Metsudah siddur (1981) and the English of the Metsudah linear siddur by Avrohom Davis,
both CC-BY. `python3 tools/fetch_siddur.py` fetches them again. The interlinear pairs Sefaria's segments
line for line; where the two don't line up (Tallit, Tefillin, Sefirat HaOmer, Birkat HaLevana), the
Hebrew stands alone. Not yet in it: the additions for particular days (Ya'aleh Veyavo, Al HaNissim …), and
two passages Sefaria doesn't serve in this edition (Mincha's Vidui, Shacharit's prayer for the welfare
of the people).

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

The Android SDK's location goes in `local.properties` (`sdk.dir=…`). Tests: the clock's maths against the
site's JavaScript (to the millisecond), the calendar (Yom Tov in Israel and outside, Mevarchim, the quiet of
Shabbat) and every screen drawn to `app/build/screens/`.

A tag `v*` builds a release APK and publishes it as a GitHub release. It is signed with the key in the
repository's secrets (`SHAON_KEYSTORE_B64`, `SHAON_KEYSTORE_PASSWORD`, `SHAON_KEY_ALIAS`, `SHAON_KEY_PASSWORD`);
without them, with the debug key, which installs but can't be updated by a later properly signed APK.

## Licences

The code: see LICENSE. The fonts: SIL OFL (`licenses/`). The siddur text: CC-BY, as above.
