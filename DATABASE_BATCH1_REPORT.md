# MCGG Season 8 visual recognition database — Batch 1

## Source

- User-provided recording: `Recording 2026-11-27 201129.mp4`
- Duration: 85.77 seconds
- Resolution/frame rate: 1852×1032 at 30 FPS
- Sampling: one frame per second, five known shop slots per frame
- Hero names: read from the displayed label strip and matched against the supplied Season 8 hero workbook

## Coverage

- Regular shop roster: 52 heroes
- Heroes with visual templates: 50
- Portrait image templates: 62
- Missing examples: Erza and Popol
- Alpha (Summon): excluded from regular shop templates because the workbook identifies it as a special summon

## In-game geometry measured from this recording

- Five portrait crops: 195×300 px
- Top-left coordinates at source resolution: (270,155), (545,155), (820,155), (1095,155), (1370,155)
- Hero-name label strips begin at y=455 and end at y=520, using each corresponding slot's x span
- App defaults scale these rectangles proportionally for landscape captures; stored manual calibration overrides defaults

## Quality and limitations

These are real card crops from one user-supplied recording. Multiple samples exist for some heroes; many heroes have only one sample. They are template-matching examples, not a trained neural network. The current app uses perceptual hashing and OCR, so changes in game theme, card effects, scaling, capture compression or UI layout can reduce recognition quality. Validate against held-out recordings and never enable unattended purchasing until false-positive and false-negative rates have been measured.
