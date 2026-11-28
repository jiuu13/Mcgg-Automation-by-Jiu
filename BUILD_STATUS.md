# Build status — v0.8.0 (Test Build 2 source)

The uploaded project has been updated to versionName `0.8.0`, versionCode `8`, minSdk `34` (Android 14), targetSdk `35`, compileSdk `35`, Kotlin/JVM target 17. The source includes the new automation support flows described in `README.md`: OCR-assisted recognition review, adaptive pacing, foreground/season/shop pause recovery, an orientation-aware capture display, separate portrait/landscape slot calibration, expanded/minimized overlay controls, profiles, current-session activity/statistics, setup guidance and a GitHub Release hero-database updater with backup/rollback.


## Season 8 visual recognition database — Batch 1

- Bundled asset folder: `app/src/main/assets/hero_templates/`.
- Coverage: 62 portrait-only template images for 50 of the 52 regular shop heroes listed in the supplied Season 8 workbook. Erza and Popol remain uncovered; Alpha (Summon) is excluded because it is a special summon rather than a regular shop offer.
- The first-run template seeder copies bundled images into the app-private `filesDir/hero_templates` store and merges stable IDs with any user-enrolled templates.
- Landscape crop defaults use the measured 1852×1032 shop geometry (five 195×300 px portraits starting at x=270,545,820,1095,1370 and y=155). OCR uses a separate 195×65 px hero-name strip below each portrait. The rectangles scale proportionally to landscape capture resolution.
- Portrait-mode slot defaults remain provisional because the supplied training recording is landscape only.
- Batch 1 is a small template set, not a trained neural recognition model. It needs validation against new, held-out game screenshots before Auto Buy can be trusted.

## Verification performed here

- ZIP source extracted successfully.
- Checked Gradle configuration and manifest entries.
- Kotlin source parser pass: no syntax/unterminated-string/conflicting-declaration diagnostics detected by `kotlinc`. This parser-only pass is not a typed Android compile because Android SDK and AndroidX/framework jars are absent.
- Android manifest and resource XML files parsed successfully with Python's XML parser.
- Project structure and source-package checks completed.

## Not verified

No APK was built. This runtime has Java 21 but no Android SDK/platform 35, no Gradle executable or wrapper in the project, and network/DNS access to fetch Gradle or SDK packages is unavailable. The parser pass cannot replace Android Gradle compilation. No Android device/runtime test has been performed.

## Required real-device tests before relying on automation

1. Accessibility and per-session MediaProjection consent on Android 14+.
2. Capture resizing after portrait/landscape rotation.
3. Five measured landscape portrait crops and separate label-strip OCR, plus gold OCR and the shop-open anchor on the actual game UI.
4. Confirm/Skip/Retry/Recalibrate review behaviour.
5. Purchase taps, duplicate purchases, reroll timing, gold thresholds and Stop/queue cancellation behaviour.
6. Foreground/background pause and season/shop recovery.
7. Manual Auto Sell gesture and empty-board-cell handling.
8. Overlay movement, outside touch, Back/minimize, size and transparency.
9. Profile export/import and switching during an active run.
10. GitHub Release database update and rollback after publishing `hero-database.json`.
