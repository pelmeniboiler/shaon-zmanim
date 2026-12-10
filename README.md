# shaon.zmanim

The clock from [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim), as an Android app, with
notifications. Time as sha'ot zmaniyot: the daylight (netz to shkia) divided into 12 hours, and likewise the
night, with 1080 chalakim to the hour. The dial runs counterclockwise with Hebrew letters, as the site's does.

## What it does

- **The clock**: the dial, the hour and chalakim, the Hebrew date (the day begins at shkia), netz and shkia,
  the named zmanim (GRA) in sha'ot zmaniyot, and the coming molad. Jerusalem by default, or this device's
  position when asked.
- **Tefilot**: which one it is time for, and **today's** text of each, Nusach Sefard, **interlinear** where the
  English is there: each Hebrew line with its English under it (the EN button turns the English off). A luach
  works out the day (Rosh Chodesh, Chol HaMoed, Chanukah, Purim and Shushan Purim, the fasts and their
  postponements, the Ten Days, the seasons' words in and out of Israel, the Omer, Tachanun's days) and the
  siddur shows only what is said: Ya'aleh Veyavo, Al HaNissim, Aneinu, Nachem, the Ten Days' words, morid hatal
  or mashiv haruach, tal umatar or veten beracha, Hallel whole or half, Musaf, Hoshanot, Avinu Malkeinu,
  Tachanun or not, the day's psalm, Ledavid in Elul, Atah chonantanu and Havdalah, today's count of the Omer,
  the Megillah, the Chanukah lights. Settings: praying with a minyan (Kaddish, Kedusha, the Torah reading) or
  alone, and a woman's morning blessings or a man's. The whole siddur is browsable too.
- **Notifications**, each a setting:
  - before any of the named zmanim (Netz, Sof Shema, Sof Tefila, Chatzot, Mincha Gedola, Mincha Ketana,
    Plag, Shkia), 0 to 30 minutes ahead;
  - at the start of every sha'ah zmanit;
  - candle lighting before Shabbat and Yom Tov (40 minutes before shkia in Jerusalem, 18 elsewhere; either can
    be changed), with the molad on erev Shabbat Mevarchim;
  - the clock kept in the notifications, redrawn every hour;
  - the luach's announcements: a fast tomorrow, from when to when (a fast on Yom Rishon is told before
    Shabbat), and its end; tonight's count of the Omer; the Chanukah lights; what a special day adds to the
    tefila; tal umatar and mashiv haruach beginning; Erev Pesach's chametz times;
  - and **nothing at all on Shabbat and Yom Tov**, from candle lighting until a set time after shkia (what the
    week left on the screen is cleared). What belongs to Motzaei Shabbat (the Omer, the Chanukah lights) comes
    at havdalah.

## The house rules it keeps

It is the site's, so it keeps the site's rules:

- **The theme only**, the site's styles without its windows: two colours (the site's light theme, and its dark
  one at night), its body font (Frank Ruhl Libre), its symbols in monochrome Symbola, its 2px buttons that invert
  and square checkboxes, the zman window's layout (the dial beside the readouts, the ⋯ fold), no ripples, no fades, no transitions, nothing animated. The clock is redrawn every 20
  seconds, as the site's is on e-ink.
- **The Name is never written out**, in any language. The siddur text is rewritten when it is fetched, as
  siddurim print it (יי, אלקים, קל …; English G-d), and `tools/check_names.py` fails the build if any form is
  left anywhere in the repo. Code that has to find the Name spells it only as code points.
- **Dates from the Hebrew calendar**, weekdays as Yom Rishon … Shabbat, never "Sunday".

## The text

`app/src/main/assets/siddur/` holds Siddur Sefard from [Sefaria](https://www.sefaria.org), what a weekday
calls for (Shabbat and Yom Tov themselves are left out: the phone is put away): the Hebrew of the Metsudah
siddur (1981) and the English of the Metsudah linear siddur by Avrohom Davis, both CC-BY, and, for what the
Metsudah text lacks (Hallel, Musaf, the festivals, the fasts' selichot, the blessings), the Hebrew of Torat Emet,
**CC-BY-NC**: so the app is and stays non-commercial. `python3 tools/fetch_siddur.py` fetches them again. The
interlinear pairs Sefaria's segments line for line; where the two don't line up, the Hebrew stands alone.
Hallelu-yah is printed as siddurim print it.

The day's rules (`Rules.kt`) name the siddur's lines by number; `RulesTest` checks each still holds the words it
means (`app/src/test/resources/rule-anchors.txt`), so a refetch that moves a line fails the build.

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

The Android SDK's location goes in `local.properties` (`sdk.dir=…`). Tests: the clock's maths against the
site's JavaScript (to the millisecond), the luach (its calendar agrees with the browser's day for day, 2015–2040;
fasts, Purim, seasons, Tachanun), the siddur's rules, the quiet of Shabbat, and every screen drawn to
`app/build/screens/`.

A tag `v*` builds a release APK and publishes it as a GitHub release. It is signed with the key in the
repository's secrets (`SHAON_KEYSTORE_B64`, `SHAON_KEYSTORE_PASSWORD`, `SHAON_KEY_ALIAS`, `SHAON_KEY_PASSWORD`);
without them, with the debug key, which installs but can't be updated by a later properly signed APK.

## Licences

The code: see LICENSE. The fonts: Frank Ruhl Libre, SIL OFL; Symbola, free for any use (`licenses/`). The siddur text: CC-BY and CC-BY-NC, as above.
