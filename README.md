# shaon.zmanim

The sha'ot zmaniyot clock of [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim), for Android,
with today's tefilot in an interlinear Siddur Sefard.

<p>
<img src="docs/main.png" width="32%" alt="The clock">
<img src="docs/siddur.png" width="32%" alt="Shacharit, interlinear">
<img src="docs/night.png" width="32%" alt="The clock at night">
</p>

- **The clock.** Day and night each twelve sha'ot zmaniyot (GRA), 1080 chalakim to the hour. In the dial, a
  lunisolar wheel: the sun by day, the moon at its phase by night.
- **Today's tefila.** Only what is said today: the luach works out Rosh Chodesh, Chol HaMoed, the fasts,
  Chanukah, Purim, the seasons, the Omer, Tachanun, the day's Hoshana, the parsha.
- **Notifications** before the zmanim, for candle lighting, fasts and special days, and **silence on Shabbat
  and Yom Tov**.

<img src="docs/month.png" width="100%" alt="The lunisolar wheel at 9 pm, every night of a month">

## The text

Siddur Sefard from [Sefaria](https://www.sefaria.org): the Metsudah siddur with its linear English (CC-BY), and
Torat Emet for what it lacks (CC-BY-NC, so the app stays non-commercial). The Names are hyphenated, and the
English's Ashkenazi transliterations are shown in Israeli pronunciation (Adonai, Shabbat).

- `tools/fetch_siddur.py` fetches it.
- `tools/align_siddur.py` makes it interlinear. Sefaria has the English a sentence at a time, so a language
  model chooses only where each phrase breaks; every phrase is cut from the siddur's own words, and the script
  checks nothing was added, dropped or changed. Answers are cached in `tools/align-cache.json`.

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

The tests check the clock against the site, the calendar day for day, the parsha against pyluach for a
century, the siddur's rules, the wheel against the sky, and draw every screen to `app/build/screens/`.
A `v*` tag publishes a signed release APK.

## Licences

Code: LICENSE. Fonts: Frank Ruhl Libre (OFL), Symbola (free). Text: CC-BY and CC-BY-NC, as above.
