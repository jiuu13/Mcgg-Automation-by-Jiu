# Mcgg Automation by Jiu v0.8.0 — Test Build 2

## Build target
- Android 14+ (minSdk 34), target/compile SDK 35.
- Version code 8, version name 0.8.0.
- Added POST_NOTIFICATIONS runtime permission explanation/request.

## Automation and recognition
- Combined shop-card template image matching with OCR matching of hero names.
- Added manual conflict review: Confirm Hero, Skip, Retry and Recalibrate; automation pauses until review is resolved.
- Added visible game/season/shop verification and pause/recovery for unexpected screens, game-background state and connection-loss text.
- Added Slow/Balanced/Fast adaptive scan and action delays.
- Added gold wait/rescan handling, unaffordable-target wait behaviour and a default 50-reroll safety cap.
- Added immediate state/queue stop and invalidation of pending gesture callbacks. Android cannot retract a touch already dispatched to the system; an in-flight short tap may complete.
- Added foreground-display resizing on orientation/resolution change and separate landscape/portrait shop-region calibration.

## Overlay and app workflow
- Added draggable minimized status bubble, expanded controls, manual show/hide, transparency/size settings, Back/minimize and outside-touch collapse.
- Added dashboard start flow that verifies Accessibility, requests capture when needed, opens the game and begins when the foreground game is detected.
- Added guided setup status for Accessibility, screen capture and notifications.

## User configuration and session tools
- Added hero portrait/name grid with search, cost filter, favorites, custom order, Select All and Clear All.
- Added local profiles with create/save/load/rename/duplicate/delete and JSON import/export.
- Added live session event log, per-hero gesture counts, reroll counts, estimated gold spent, duration, skipped slots, errors, pauses and recoveries. A new session replaces the previous session log.

## Hero database
- Added versioned GitHub Releases updater for a validated `hero-database.json` asset, queued installation at a scan boundary, automatic backup and rollback.
- Database updates require publishing a compatible release asset; see `README.md`.

## Verification
- Kotlin parser pass found no syntax/unterminated-string/conflicting-declaration diagnostics.
- APK compilation and real-device testing have not been completed in this environment. See `BUILD_STATUS.md` for required tests and known limitations.

## Season 8 visual database — Batch 1

- Added 62 bundled portrait templates covering 50 of 52 regular Season 8 shop heroes.
- Added first-run import of bundled templates into the app-private recognition store while preserving user-enrolled samples.
- Calibrated default landscape shop portrait rectangles against the supplied 1852×1032 recording and added a separate OCR crop for the displayed hero-name strip.
- Added database provenance, coverage, checksum and missing-hero information. Erza and Popol still require new recordings.
- Kept portrait-mode slot rectangles provisional until a portrait recording is available.

## Branding update — Mcgg Automation by Jiu

- Replaced the app-facing TurboRoll branding with **Mcgg Automation by Jiu**.
- Added the generated chess-knight/circuit launcher icon and home-screen brand artwork.
- Updated Android launcher label, accessibility-service label, dashboard header, overlay title, and user-facing setup/notification text.
- Kept `com.turboroll.assist` unchanged to preserve the existing Android application identity and local data compatibility.
- This is a source update only; no APK has been compiled or device-tested in this workspace.
