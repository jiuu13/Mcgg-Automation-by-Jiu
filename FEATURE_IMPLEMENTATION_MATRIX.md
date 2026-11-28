# Mcgg Automation by Jiu v0.8.0 — agreed-feature implementation matrix

This matrix records source-code coverage for the decisions discussed before Test Build 2. “Implemented in source” does not mean it has passed an Android build or real-game test; this handoff has not been compiled into an APK or run on a device.

| Area | Source status | Notes / dependency |
|---|---|---|
| Android app identity and compatibility | Implemented in source | Kotlin; `com.turboroll.assist`; minSdk 34, target/compile SDK 35; version 0.8.0 / code 8. |
| No login or subscription | Implemented in source | No account/billing entitlement flow. |
| Automatic target-game detection | Implemented in source | Accessibility window events track package `com.mobilechess.gp`; gestures are gated on foreground detection. |
| Orientation following | Implemented in source | MediaProjection virtual display resizes on display changes; separate portrait/landscape default shop regions. Needs device test. |
| Start / Stop automation | Implemented in source | Start begins scan/buy/reroll; stop disables state and clears queued work. A touch already dispatched to Android may still complete. |
| Five-slot Auto Scan | Implemented in source | Continuous scanning is independent of overlay visibility; manual Scan Shop remains available. |
| Hero image recognition | Implemented in source | Perceptual-hash matching over bundled Season 8 Batch 1 samples (62 portrait images covering 50/52 regular shop heroes) plus user-enrolled samples. Erza and Popol still need templates. Fresh-device accuracy is unverified. |
| Hero-name OCR | Implemented in source | ML Kit OCR reads a separate label strip below each portrait in landscape, with fuzzy roster matching. Portrait label geometry is provisional; accuracy needs device validation. |
| Conflict review | Implemented in source | Pauses automation and offers Confirm Hero, Skip, Retry and Recalibrate actions. Recalibrate opens scanner/settings flow, not an automatic object-detection trainer. |
| Uncertain matches | Implemented in source | Uncertain names are not bought; slot continues to be scanned. |
| Buy selected heroes and duplicates | Implemented in source | One purchase tap per verified scan cycle; shop is rescanned before next action. It does not verify a server-side transaction. |
| Unaffordable selected target | Implemented in source | Waits and rescans without rerolling. |
| Auto Reroll and stop conditions | Implemented in source | Rerolls when no eligible selected target remains; gold threshold default 0, insufficient reroll gold and cap are stop conditions; cap default 50/session. |
| No board-capacity stop | Implemented in source | Auto Buy has no 21-unit board-capacity stop. |
| Manual Auto Sell All | Implemented in source, device-dependent | Manual overlay action only; accepts up to 21 user-provided board coordinates, bench excluded. It is not occupancy-aware and sell gesture mode must be tested in-game. |
| Automatic game/season/shop safety | Partly implemented | Foreground package checks, OCR season text and a pixel-based shop anchor pause/resume the loop. Shop anchor/season OCR are heuristics and must be validated against the live game. If season cannot be read, it pauses. |
| Adaptive scan/action pacing | Implemented in source | Slow/Balanced/Fast and longer wait while awaiting gold; still requires tuning on-device. |
| Floating overlay | Implemented in source | Draggable expanded panel, draggable minimized bubble, show/hide, Start/Stop/Sell/Scan controls, size and alpha sliders, status text/colors, Back/minimize and outside-touch collapse. Android overlay dispatch needs testing. |
| Hero selection | Implemented in source | Searchable two-column portrait/name grid, favorites, custom order, Select All/Clear All, cost filter; selections persist. Portrait falls back to placeholder until a template exists. |
| Configuration profiles | Implemented in source | Create/save/load/rename/duplicate/delete/import/export JSON; includes settings, calibration, overlay state, favorites/order and selected heroes. Loading during an active run prompts to stop and requires manual restart. |
| Session log and statistics | Implemented in source | Current-session-only timeline, live refresh, purchase taps by hero, reroll taps, estimated gold spend, duration, skipped slots, recognition errors, interruptions and recoveries. |
| Visual notifications | Implemented in source | Toast alerts and foreground status notification; no sound. Purchase/reroll counters measure completed gestures, not game-confirmed transactions. |
| Guided Android permissions | Implemented in source | Accessibility explanation/status, per-session MediaProjection consent, first-launch notification permission prompt and settings links. |
| Hero database updater | Implemented in source; release asset required | Checks GitHub Releases and validates a `hero-database.json` asset; backs up previous database, supports rollback and queues changes to a scan boundary. A compatible release asset must be published before automatic roster updates can work. |

## Known items that need further engineering or live-game verification

1. The five slot defaults adapt to aspect ratio/resolution, and manual normalized rectangles can be entered. There is not yet a trained computer-vision object detector that discovers all shop boundaries automatically; the current shop-open anchor is a color-pixel heuristic.
2. The supplied recording has been processed into Batch 1: 62 portrait templates for 50 of 52 regular Season 8 shop heroes. Erza and Popol still need samples. Alpha (Summon) is intentionally excluded from regular shop-buy templates. OCR may read a name without an image template, but confidence and matching must be tested against fresh game frames.
3. The season detector requires readable on-screen season text. When it cannot identify the season, the app pauses as requested rather than assuming the roster is correct.
4. Accessibility gesture completion is not proof that Magic Chess accepted the purchase or reroll. Verify gold/shop changes manually during testing.
5. Auto Sell is coordinate-driven, not occupancy-aware. Test one occupied cell and empty-cell behavior before configuring multiple positions.
6. Android compilation, installation, permission flow, overlay touch dispatch, orientation changes, recognition, purchasing and selling still require an Android 14+ device test.
