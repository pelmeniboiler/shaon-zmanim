# shaon.zmanim

The sha'ot zmaniyot clock of [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim), for Android,
with today's tefilot in an interlinear Siddur Sefard.

<p>
<img src="docs/main.png" width="32%" alt="The clock">
<img src="docs/siddur.png" width="32%" alt="Shacharit, interlinear">
<img src="docs/night.png" width="32%" alt="The clock at night">
</p>

## Build

```bash
./gradlew testGithubDebugUnitTest assembleGithubDebug
```

A `v*` release gets two signed APKs: `shaon-zmanim.apk`, which updates itself from these releases, and
`shaon-zmanim-store.apk`, the same without that, for app stores.

## Credits

- The clock and its look: [pelmeniboiler.github.io](https://pelmeniboiler.github.io/#zmanim).
- Sunrise and sunset: the NOAA solar equations as [SunCalc](https://github.com/mourner/suncalc) by Vladimir Agafonkin
  has them (BSD-2, licenses/SunCalc-BSD.txt).
- The Hebrew calendar: the arithmetic of Reingold and Dershowitz, *Calendrical Calculations*.
- The parsha: Irv Bromberg's rules, ported from [pyluach](https://github.com/simlist/pyluach) by MS List (MIT,
  licenses/pyluach-MIT.txt), which the tests check it against.
- The siddur: Siddur Sefard from [Sefaria](https://www.sefaria.org): the Metsudah siddur with its linear English,
  by Avrohom Davis (CC-BY), and Torat Emet (CC-BY-NC), which has no English: Claude translated it. The
  Metsudah English cut into phrases under the Hebrew by Gemini and Claude.
- Fonts: Frank Ruhl Libre (OFL), Symbola (free).

Code: LICENSE.
