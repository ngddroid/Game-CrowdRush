# Bug & Polish Log — playground v2 pass (24–25 Nov 2026)

Found while testing on the Realme RMX5313 (720×1600, Mali-G57) and with the headless bot suite.
Severity: **S1** crash / blocker · **S2** gameplay broken · **S3** visible defect · **S4** polish.

## Fixed bugs

| # | Sev | Area | Bug | Root cause | Fix |
|---|---|---|---|---|---|
| B1 | S1 | Release build | App crashed on launch in the minified release APK (`IllegalAccessError` in `androidx.startup`). | R8 repackaged Kotlin's multi-file facade classes (`CollectionsKt__*`) into another package. | Keep rule `-keeppackagenames kotlin.**,kotlinx.**` in `keepRules/rules.keep`. |
| B2 | S2 | Game flow | The defeat screen sometimes never appeared; the game sat on an empty HUD. | The end-of-level cue ran inside the shared cue effect, and later shield-hit cues cancelled its delayed `finish()`. | Victory/defeat use their own `endCue` effect; stragglers after the end just pop. |
| B3 | S2 | Controls | Holding fire through a stage change stopped the cannon in the next stage until you lifted your finger. | `Arena` cleared `firing` on stage clear; a held finger never re-armed it. | Firing state is kept across stages (it only fires during PLAY). |
| B4 | S2 | Power-ups | Airstrike missiles never landed. | The "idle" timer value −1 collided with the in-flight countdown range. | Separate `STRIKE_IDLE` sentinel. Test asserts all 4 missiles land. |
| B5 | S2 | Power-ups | The battle kept running behind the debug "watch ad" popup for an empty power. | Pause only checked the pause menu and defeat. | The engine also pauses while any popup is open; popup is cleared on leaving the game. |
| B6 | S2 | Difficulty | Levels after 5 were trivial; holding fire in the middle won almost everything. | Enemy waves were sized against the raw cannon stream, not the multiplied army; tutorial guard stayed on to level 10. | Guard only on 1–4; levels 6–10 toughened; waves scale with the realistic multiplied stream; bot-calibrated (see `EarlyCurveTest`, `CalibrationTest`). |
| B7 | S2 | Difficulty | Some 3-stage levels were impossible (level 14). | Shield damage piled up across stages; bumper-heavy stages got oversized waves. | 30 % shield refill between stages; waves shrink 10 % per troop-wasting obstacle. |
| B8 | S3 | Performance | FPS fell to 47–51 with ~150 troops after the new scenery. | All level scenery was drawn every frame (no culling). | Static scenery split into 14 m z-chunks, only visible chunks drawn; cheaper far-crowd LOD. Now ≥56 fps at 190 troops. |
| B9 | S3 | HUD | The enemy base and its HP label were hidden under the top HUD. | Wide-angle camera + three HUD rows. | Long-lens camera reframe, slim one-row HUD, fever bar as a thin strip, HP on the citadel plaque. |
| B10 | S3 | HUD | Charge gauge overlapped the power-up buttons when the cannon was on the left. | Gauge always drawn left of the cannon. | Gauge flips to the right side when the cannon is in the left 42 % of the screen. |
| B11 | S3 | Armory | 5th tab ("Trails") cut off. | Horizontally scrolling tab row. | Equal-width tabs that always fit. |
| B12 | S3 | Armory | Prices ≥ 10,000 clipped ("54,00"). | Full number in a narrow button. | Compact prices (9,500 · 22.5K · 150K). |
| B13 | S3 | Worlds | Two consecutive levels could share a battlefield. | Neighbour check could collide with an adjusted neighbour. | Odd levels use even bases, even levels odd bases (no chain). Test covers all 5,000 levels. |
| B14 | S3 | Worlds | "Sunlit" colour mood pushed colours past 1.0 (washed-out yellow). | Brightness scale applied after saturation without clamping. | Clamp + softer mood values. |
| B15 | S3 | Victory / defeat | "LEVELS" / "UPGRADE" button labels clipped at 320 dpi. | Label size too large for the button. | Smaller label sizes. |
| B16 | S3 | Playground | Clouds and road looked poor (blurry smoke clouds, highway-style kerbs and lamps). | Sprite clouds; racing kerbs on natural maps. | Clouds removed (per feedback); natural maps use sand/earth banks with grass and shells; richer sand shader. |

## Polish done in this pass
* Playground spec (`docs/PLAYGROUND_SPEC.md`): camera, Grump Citadel with damage states and an opening gate, island dressing, gates, rail, charge gauge, dust and tyre tracks, clash stars, HP bars, danger stripes, victory pull-back and coin fountain.
* 50 attack vehicles (25 cannons + tanks, panzers, army vehicles and helicopters) with 3D models, shop art and class filters.
* 64 paint skins (52 new), 520 random worlds (one per level, stable on every device), Worlds tab removed from the dock.
* Progress-bar labels inside thin bars were too small to read → minimum label size and a stronger outline.

## Polish pass 2 (25 Nov 2026)
| # | Sev | Area | Issue | Fix |
|---|---|---|---|---|
| B17 | S3 | Settings | The "Graphics quality" setting was saved but had no switch and nothing read it. | Auto / Low / High selector. Low drops pebbles, grass tufts and half the bank props, halves the particle budget and uses a lighter crowd LOD. Auto switches to Low when the previous level averaged under 50 fps. |
| B18 | S4 | Victory | The results card covered the camera pull-back and coin fountain. | Card appears after 1.7 s (fanfare plays immediately). |
| B19 | S4 | Text | Onboarding still promised "7 cannons… 10 battlefields"; missions said "Pop grumplings", "Pass hoops". | Updated to 50 vehicles / 520 worlds, "Defeat Grumps", "Pass gates", "Grump Buster", "Gate Master". |
| B20 | S4 | Audio | Every vehicle sounded the same when firing. | Per-class pitch: tanks and panzers deeper, helicopters higher. |
| P1 | S4 | Workshop | Upgrades had no context. | Loadout card at the top: equipped vehicle, class, hero and four combat stats; tapping it opens the Armory. |
| P2 | S4 | Battle | Damage felt unrewarding until the end screen. | Coins pop out of the citadel walls on hits (visual only). |
| P3 | S4 | Loading / results | The world was not named. | Loading screen shows the level's world; the victory card names the next battlefield. |

### 15-minute soak test (Realme RMX5313, level 26–27, auto-retry, 27 rounds)
* 0 crashes, 0 ANRs, app stayed in front the whole time.
* Memory steady at 249–325 MB PSS (no growth: 249 MB at the start, 251 MB at the end).
* FPS median 58, 10th percentile 50. Low points: 38–43 fps with 700–1,140 troops on screen.

| # | Sev | Area | Issue | Fix |
|---|---|---|---|---|
| B21 | S3 | Performance | FPS dipped to 38 with 1,000+ troops (soak test). | New ~100-triangle far-crowd model for distant troops and Grumps in huge crowds; far shadows skipped when the crowd is very large. 300 troops now hold 59 fps. |
| B22 | S3 | Performance | The fps meter reported 397–490 fps while the game was paused, which would also confuse Auto graphics quality. | Paused frames are not counted. |

## Open / not verified
* Real rewarded ads (only the debug simulation exists).
* Long (15+ minute) thermal soak on the device was not repeated after this pass.
