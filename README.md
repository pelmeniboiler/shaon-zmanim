# shaon.zmanim

The sha'ot zmaniyot clock of [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim), for Android,
with today's tefilot in an interlinear Siddur Sefard.

<p>
<img src="docs/main.png" width="32%" alt="The clock">
<img src="docs/siddur.png" width="32%" alt="Shacharit, interlinear">
<img src="docs/night.png" width="32%" alt="The clock at night">
</p>

<img src="docs/month.png" width="100%" alt="The lunisolar wheel at 9 pm, every night of a month">

## Build

```bash
./gradlew testDebugUnitTest assembleDebug
```

The tests check the clock against the site, the calendar day for day, the parsha against pyluach for a
century, the siddur's rules, the wheel against the sky, and draw every screen to `app/build/screens/`.
A `v*` tag publishes a signed release APK.

## Licences

Code: LICENSE. Fonts: Frank Ruhl Libre (OFL), Symbola (free). Text: Siddur Sefard from [Sefaria](https://www.sefaria.org): the Metsudah siddur with linear English (CC-BY), and Torat Emet (CC-BY-NC)
