# Mcgg Automation by Jiu — MVP scope / status

Version 0.5.0 — target-based automatic shop buyer prototype.

## Implemented in source
- Offline Season 8 roster: 52 shop heroes (1–5 gold) plus the special Alpha summon reference entry, sourced from the user's workbook.
- Multi-select target hero activity with cost filters and per-target shop-template readiness status.
- Local image-template enrollment from user-consented screen capture.
- Five-slot shop crop and perceptual-hash matching.
- Auto Buy controller: checks selected hero names only, taps one matching slot at a time, avoids repeat tapping the same slot in an unchanged lineup, and rerolls once for each distinct lineup with no remaining selected matches.
- Explicit Stop Auto Buy; automation stops when the game loses foreground or capture stops.
- User-calibrated reroll button and shop-card tap row.

## Not yet verified / incomplete
- No installable APK built in this container; Android SDK and Gradle are unavailable.
- No on-device validation of shop slot crops, image matching thresholds, buy tap coordinates, or reroll coordinate.
- Shop-open guard currently checks the gold reroll-button anchor from the supplied screenshot; this heuristic is not yet device-tested and could need recalibration.
- No pretrained hero artwork model. Each target hero must be enrolled from an actual shop-card screenshot at least once.
- Recognition may need additional template samples or crop calibration if the game UI differs from the supplied reference.


## v0.6.0 additions

- Auto Buy does not apply a board-capacity stop condition. It attempts selected affordable hero cards until the live gold threshold is reached.
- The app reads current gold from a user-calibrated rectangle using bundled on-device ML Kit OCR. Unreadable OCR stops Auto Buy; threshold 0 means stop at zero.
- Reroll cost is configurable (default 2 gold); Auto Buy will not reroll below that balance. A backup reroll cap defaults to 2,000.
- Added coordinate-driven Auto Sell Board with configurable tile coordinates and two modes: select then tap sell, or drag to sell zone. This feature is not yet occupancy-aware and must be calibrated/tested on device.


## v0.7.0 board geometry update

- Battle board geometry: 7 columns × 3 rows = 21 tile centers.
- Auto Sell accepts up to 21 board coordinates, entered row-major from top-left to bottom-right.
- Bench locations are excluded from this board-only sell pass.
- Occupancy detection remains unimplemented; users must validate empty-cell behavior before running a full 21-cell pass.
