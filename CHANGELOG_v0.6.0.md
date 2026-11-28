# Mcgg Automation by Jiu v0.7.0

- Auto Buy now ignores board-capacity tracking as an app-side stop condition.
- Added user-configurable gold stop threshold. A value of 0 means stop when the live gold counter reads 0; higher values stop at or below that amount.
- Added a user-calibrated gold-counter OCR region and bundled on-device ML Kit text recognition. An unreadable reading stops Auto Buy safely.
- Added editable reroll cost (default 2 gold); the app will not reroll if the detected balance is below that cost.
- Increased the backup reroll cap to 2,000 by default (maximum 5,000).
- Added coordinate-driven Auto Sell Board with two interaction modes: select a unit then tap the sell button, or drag a unit to the sell zone.
- Added per-position sequencing and a Stop control for Auto Sell.

## Known limitations

- Gold OCR needs the user to locate and configure the exact gold-number rectangle on their device. Validate with a manual scan before Auto Buy.
- Auto Sell is not board-occupancy recognition. It attempts the list of unit positions entered by the user. It must be calibrated and tested with one occupied position before adding more.
- Source only: this environment has no Android SDK or Gradle executable, so a compiled APK and device test are not available yet.


## v0.7.0 — board geometry from the supplied screenshot

- Updated Auto Sell configuration to the 7-column × 3-row battle board (21 cells).
- Added row-major coordinate order guidance and a 21-position maximum.
- Clarified that bench positions are separate and excluded.
- Updated in-game overlay label and Auto Sell test instructions.
- Occupied-cell recognition is still not implemented; all-position runs require validation of empty-cell behavior.
