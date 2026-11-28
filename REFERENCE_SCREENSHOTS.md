# Reference screenshot transcription and recognition notes

## Shop screenshot

The supplied landscape screenshot shows five shop slots. The current scanner crops five horizontal card regions using normalized screen coordinates based on this layout. It uses image similarity against shop-card samples learned by the user. The scanner does not infer names from the screenshot alone.

## Hero Library screenshots

Visible filters/categories:

- Cost tiers: All, 1, 2, 3, 4, 5.
- Roles: Bruiser, Defender, Dauntless, Weapons Master, Deadeye, Stargazer, Swiftblade, Mage, Phasewarper, Scavenger.
- Factions: Shadeweaver, Titan, Echomancer, Fairy Tail, Spectre, Frostdriver, Starbelle, Dragonslayer, Mistbender, Dawnbreaker.

The screenshots also show a role-by-faction matrix.

## Hero Details screenshot

The visible hero is **Hilda**, shop cost **3**.

Skill: **Power of Wildness**.

Visible attributes:

| Attribute | 1 star | 2 stars | 3 stars |
|---|---:|---:|---:|
| HP | 3,295 | 5,935 | 11,210 |
| Physical ATK | 135 | 205 | 275 |
| Magic ATK | 135 | 205 | 275 |
| Attack Speed | 0.65 | 0.65 | 0.65 |
| Attack Range | 1 | 1 | 1 |
| Initial Mana Cap | 30 | 30 | 30 |
| Mana Cap | 50 | 50 | 50 |
| Physical Bonus | 285% | 285% | 350% |
| Shield | 10% | 10% | 12% |

Skill description visible in the screenshot: Hilda slashes powerfully, dealing +285% Total Physical ATK Physical DMG to the target and surrounding enemies (damage decreases with the number of enemies hit), and gaining a Shield equal to 10% of Max HP for 4s.

The Hilda entry is available in Hero Library and is suggested in the shop-scanner label field with cost 3. The supplied Hilda portrait is a circular details-page icon, not a shop-card screenshot; it is not treated as a reliable shop visual template. Capture and label Hilda from an actual shop offer to train the visual matcher.

## Accuracy boundaries

Other hero names and exact hero-to-role/faction assignments cannot be confidently read from the supplied screenshots, so they are not fabricated. Populate verified hero names and shop card samples as they become available.
