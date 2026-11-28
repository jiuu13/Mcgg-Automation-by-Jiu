# Auto Buy and Auto Sell test plan · v0.8.0 (Test Build 2)

## One-time Auto Buy setup

1. Select a small set of target heroes (one or two for the first run).
2. Capture and label a real shop-card image sample for each target where possible. OCR can also recognize clearly printed hero names, but image samples improve matching and cross-checking.
3. Configure the reroll-button X/Y coordinates.
4. Configure the gold-counter OCR rectangle as X%, Y%, Width%, Height% on the main screen. Keep the rectangle tight around only the current gold digits.
5. Set a high test threshold (for example, 20), reroll cost (normally 2), and the backup reroll cap (default 50).
6. Enable screen capture and run **Scan Shop**. Reopen the scanner page and verify **Last detected gold** exactly matches the in-game gold number. Do not start Auto Buy until this matches.
7. Return the threshold to the desired value; 0 means stop when gold reaches zero.
8. Enable the Accessibility Service and keep the game/shop visible. Verify that the active database season is readable on the captured screen; automation intentionally pauses if it cannot verify the season.

## Supervised Auto Buy test

1. Start with a small target list and a gold threshold high enough to stop after a short test.
2. Tap **Start Automation** on the dashboard or **Start** in the expanded in-game panel.
3. Confirm only a selected target is tapped and that non-targets are ignored. A hero is only bought when recognition confidence and the latest gold reading are sufficient.
4. Confirm the app re-scans after each purchase and buys other selected copies that remain in the current shop.
5. Confirm an unaffordable selected hero remains in the shop while the app waits and rescans; it must not immediately reroll.
6. Confirm the app rerolls only when no eligible selected hero remains in the current shop.
7. Confirm the app stops at or below the gold threshold, when the detected gold cannot afford a reroll, or when the reroll cap is reached. Unreadable gold must cause a wait/rescan, not a guessed zero balance.
8. Confirm the app does not stop merely because its own board-capacity estimate is full; it does not maintain such a capacity stop.
9. Tap **Stop** and verify no subsequent scan/buy/reroll action is initiated. Android may finish a short touch that was already dispatched before Stop was received.
10. Verify gold and shop changes after each purchase manually. The app records completed Accessibility gestures, not server-confirmed transactions.

## Shop recognition and recovery test

1. Test five slot rectangles in both portrait and landscape on the actual device.
2. Confirm image-template and OCR recognition results for known heroes. Adjust templates/regions when necessary.
3. Force an image/OCR conflict and confirm that the app pauses and offers Confirm Hero, Skip, Retry and Recalibrate.
4. Leave the shop for a menu/loading/result screen and confirm automation pauses without tapping. Return to the shop and confirm resume occurs only after game, season and shop checks succeed.
5. Test network loss/disconnection and ensure the app waits; it must not attempt to relaunch the game.

## Auto Sell Board setup and test — manual only

1. Set the sell button or sell drop-zone X/Y coordinates.
2. The battle board is **7 columns × 3 rows = 21 cells**. Bench slots are separate and are not part of this action.
3. Enter only the board-tile centers you intend to process, row-major: top row left-to-right, then middle row, then bottom row. A maximum of 21 coordinates is accepted.
4. Choose the interaction mode: **Select unit → tap sell button** or **Drag unit → sell zone**.
5. First configure only one known occupied position and test it in a low-risk round.
6. Confirm that the hero is sold. If not, stop and adjust the tile or sell-target coordinates/mode.
7. The routine is not occupancy-aware. Before adding more positions, verify that empty-cell taps do not cause a previously selected hero to be sold.
8. Start **Sell** from the floating panel only when you intend to run the manual sell routine. Auto Buy never invokes it.

## Important limits

- Gold OCR depends on the correct user-defined screen rectangle and legible digits. Any incorrect reading can cause an early stop or unsafe overspend; the app cannot independently verify a wrong number.
- A backup reroll cap remains active even when the gold threshold is zero.
- Auto Sell is coordinate-driven and does not detect which of the 21 board cells are occupied. The bench is excluded.
- Hero image matching, OCR and shop-open detection are heuristic and need device-specific testing. No real-device test has been completed for this source handoff.
