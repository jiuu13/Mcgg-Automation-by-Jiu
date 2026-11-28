# Mcgg Automation by Jiu — Test Build 2 source

**Version:** 0.8.0 (versionCode 8)  
**Package:** `com.turboroll.assist`  
**Minimum Android:** Android 14 / API 34  
**Target and compile SDK:** 35  
**Language:** Kotlin

Mcgg Automation by Jiu is a local Android helper for Magic Chess Go Go. It has no login, registration, subscription, billing or analytics SDK. It uses user-consented screen capture, on-device recognition and Android Accessibility gestures. The only network feature is the optional hero-database updater, which checks the configured public GitHub Releases endpoint.

## Included in v0.8.0

### Automation and recognition

- One Start command starts the automatic scan/buy/reroll loop. Stop disables the automation state, clears queued scan/action work and invalidates pending gesture callbacks. Android does not provide an API to retract a touch gesture after it has already been dispatched, so an in-flight short tap may finish.
- Scans the five shop slots; keeps scanning while the overlay is minimized or manually hidden.
- Recognition combines bundled Season 8 shop-card portrait templates with OCR of the separate hero-name strip directly below each portrait in landscape. Batch 1 contains 62 portrait samples covering 50 of the 52 regular shop heroes; Erza and Popol still need captured examples. User-enrolled samples can be added. Conflicting high-confidence image/OCR names pause automation and open a review panel with Confirm Hero, Skip, Retry and Recalibrate actions.
- Uncertain matches are not purchased. A selected target is purchased only when recognized with sufficient confidence and affordable at the latest gold reading.
- After each buy tap, the app waits and scans the current shop again. Duplicate selected heroes may be tapped in different slots; there is no board-capacity or hero-copy stop rule.
- If a selected hero is visible but unaffordable, the app waits and rescans rather than rerolling that shop.
- Rerolling occurs only when no unattempted, affordable selected target remains in the current shop. Default reroll cap is 50 per session.
- A configurable minimum-gold threshold defaults to 0. Auto Buy stops at or below the threshold, when gold is insufficient for a reroll, or when the reroll cap is reached. Unreadable gold causes a wait-and-rescan, never a guessed balance.
- The active database season is checked against season text detected on screen. An unverified/mismatched season, non-shop screen, connection-loss text or game-background state pauses actions. Automatic recovery requires the configured season and shop guard to be detected again.
- Slow / Balanced / Fast scan/action pacing is configurable. All modes wait after actions to allow game UI changes.
- The screen-capture virtual display is resized when display resolution or orientation changes. Shop regions use separate landscape and portrait defaults and can be calibrated independently.

### Floating overlay and screens

- Draggable expanded overlay and a draggable status bubble; tap the bubble to expand.
- Start, Stop, manual Auto Sell and Scan Shop controls are available in the expanded overlay.
- The overlay can be manually hidden/shown without stopping the automation. Android Back, the minimize control and an outside tap collapse the expanded view.
- Transparency and size are configurable.
- Overlay states are presented as text and color: Running, Scanning, Buying, Rerolling, Waiting, Paused, Review, Error and Stopped.
- Separate app pages provide Hero Selection, Shop Scanner/Calibration, Activity Log, Profiles, Settings and Guided Permission Setup.

### Hero selection and profiles

- Hero selector has a portrait/name grid, search, cost filters, Select All, Clear All, Favorites filter, favorite toggles and manual up/down ordering.
- Unavailable/non-shop entries are excluded from the target selector. The supplied Season 8 roster includes 52 shop heroes and a special Alpha summon entry; Alpha is not a shop target.
- Selections persist locally across app restarts and sessions.
- Profiles support create, save, load, rename, duplicate, delete, JSON import and JSON export. A profile includes app settings, targets, favorites, ordering, shop calibration and overlay settings. Learned image templates and session logs remain separate.
- Loading a profile while automation is active asks for confirmation; confirming stops the current run before loading. Automation must be started manually again.

### Activity log and statistics

- The current session log includes timestamps, each slot's recognized image/OCR names and confidence, gold readings, skips, rerolls, purchase/reroll gesture actions, pauses, recovery, errors and database-update events.
- Live counters show completed purchase taps by hero, reroll taps, estimated gold spent, duration, skipped/uncertain slots, recognition errors, interruptions and recoveries.
- A new automation session replaces the previous session's log/statistics. Profiles are not affected.

### Hero database updates

- The app checks the latest release of `jiuu13/Mcgg-Automation-test` automatically at launch (at most once per 24 hours) and also offers a manual Check Now action.
- A GitHub Release must include an asset named exactly `hero-database.json`. Its JSON must use schema version 1 and include a season number and a `heroes` array. Each hero must have a unique `name`, `cost`, and optional faction/role/skill/description fields. Shop heroes must have costs 1–5; non-shop special entries can have costs up to 7 with `shopAvailable: false`.
- If GitHub provides a SHA-256 digest for the asset, the updater verifies it before parsing the database. It validates names/costs/season before installation.
- The previous database is backed up before installation. A rollback action restores the backup; when Auto Buy is active, an update or rollback is queued and applied at a scan boundary. Profiles, target selections and learned image templates are stored separately and are not erased by database changes.
- This project does not currently publish the release asset. Automatic database installation will report that no update asset is available until a compatible GitHub Release is published.

## First-time setup

1. Install the app on Android 14 or later.
2. Open Guided Permission Setup. Enable the MCGG Automation Accessibility service in Android Settings. It dispatches gestures only while Magic Chess Go Go is detected in the foreground.
3. Open Shop Scanner and approve Android's MediaProjection screen-sharing request. Android 14 requires fresh consent for every new capture session; the app cannot reuse that authorization indefinitely.
4. The app ships with Season 8 Batch 1 templates (62 images for 50/52 regular shop heroes). Open Magic Chess Go Go in landscape and verify or calibrate the five portrait rectangles before Auto Buy. Erza and Popol do not yet have image templates; capture and label them when they appear. The app reads each hero name from the separate label strip below the portrait.
5. Set the reroll-button coordinates and the gold-counter OCR rectangle on the main screen. Scan once and compare the OCR amount with the live gold value before enabling Auto Buy.
6. In Automation Settings, test/calibrate the five shop-card rectangles for the current orientation. The defaults adapt to aspect ratio and resolution, but custom layouts may be needed for different game UI scaling.
7. Select target heroes and choose the gold threshold, reroll cost and per-session reroll cap.
8. Tap Start Automation from the dashboard (it opens the game and starts when the game is detected), or use Start in the in-game overlay. Supervise the first runs and verify the gold/shop change after each purchase.

## Auto Sell All — manual only

- The battle board is 7 columns × 3 rows = 21 cells. Bench slots are excluded.
- Auto Sell All is a separate manual action; it is never invoked by Auto Buy.
- It uses user-entered board-cell centers and either Select unit → tap sell button or Drag unit → sell zone. It is coordinate-driven and does not detect occupied cells. Start with one known occupied cell and verify the actual game's sell interaction before using more positions. Empty-cell behavior and the configured coordinates must be tested on the device.

## Important limitations and test notes

- **No APK build or device test is claimed for this source handoff.** This workspace has no Android SDK or Gradle installation, and outbound package downloads are unavailable. The Kotlin parser pass did not report syntax errors, but that is not an Android build.
- Hero image recognition requires real samples captured from the game's shop. Hash-based matching and OCR are heuristic and must be calibrated/tested on the target device, resolution, orientation and game UI version.
- Shop-region defaults are aspect-ratio/resolution adaptive and can be manually calibrated, but they are not a trained object detector. The visual shop-open anchor also needs on-device verification.
- Season detection relies on visible OCR text. When the game does not show a readable season label, Auto Buy intentionally pauses rather than assuming the loaded roster is correct.
- Purchase/reroll counts are based on completed Android touch gestures. The app does not read hidden game memory or independently verify whether the game accepted every purchase transaction. Check the visible gold and shop state when validating results.
- Auto Sell is not occupancy-aware and its sell gesture is not verified against every game version/layout.
- The overlay's outside-touch collapse and Back-key behavior depend on Android Accessibility overlay dispatch and should be checked on the target device.

## Build

### Android Studio

1. Install Android Studio with Android SDK Platform 35, Build Tools 35.0.0 and JDK 17.
2. Open this folder as an existing Gradle project and sync.
3. Build `:app:assembleDebug` or use **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. The APK output is `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions

The included `.github/workflows/android.yml` installs JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Gradle 8.10.2, then runs `:app:assembleDebug` and uploads `McggAutomationByJiu-debug-apk`. Push this source to the repository's `main` branch or start the workflow manually. The resulting artifact should be installed and tested on a real Android 14+ device before use.

## Permissions and data

- `INTERNET`: only for public GitHub Release database checks/downloads.
- `POST_NOTIFICATIONS`: status and alert notifications on Android 13+; prompted on first launch.
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PROJECTION`: visible screen-capture foreground service.
- Accessibility Service: visible taps/drags while the target game is foreground; it does not request permission to retrieve game window content.
- Screen captures, OCR, hero templates, favorites, profiles, settings and current session logs are stored locally. The database updater downloads only the explicitly configured roster file.
