# אמרי פי — Android 4.4 edition

A one-off build of the siddur for Android 4.4 (KitKat, API 19) phones. The main app needs
API 24 (Compose, Glance), so this edition is a separate module with its own package
(`com.siduri.lite`) and can be installed next to the main app.

- **Native** (`src/main/java`): one Activity with one WebView. Keeps the settings, computes
  the day with KosherJava (java.util.Calendar only: no java.time on 4.4), and forwards the
  volume, menu and back keys.
- **Web** (`web/`): home, settings, zmanim, sections and the reader are one page.
  `web/build.js` takes the siduron engine (`tools/fetch-engine.sh`) and the main app's
  `reader.js` and transpiles them with Babel to ES5 for Chrome 30, adds core-js and
  `web/src/shim.js` (CSS variables, `closest`, `scrollingElement`, `Intl` stand-in), and
  parses every output file as ES5.
- Same rules as the main app: no Shabbat / Yom Tov prayers.

```
cd lite/web && npm ci && node build.js
NODE_PATH=<dir with jsdom> node lite/web/test.js   # engine with modern built-ins removed
./gradlew :lite:testDebugUnitTest :lite:assembleRelease
```
