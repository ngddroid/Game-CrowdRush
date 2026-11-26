# Playground Graphics & Gameplay Spec (v2)

> **Status (25 Nov 2026): implemented**, with these changes after device review:
> foreground clouds (C2) were built and then **removed** at the user's request · "world 1 = Golden Isles" became
> **520 random worlds** (`world/Themes.kt → Worlds`) · natural themes use soft sand/earth banks instead of stone lips
> (tech themes keep the lips) · scenery is drawn in z-chunks for performance · the cannon is now one of
> **50 attack vehicles** (`sim/Vehicles.kt`). See [ARCHITECTURE](ARCHITECTURE.md) for the code layout.

> Scope: everything that happens on the battle screen (the "playground"): camera, track, surroundings,
> enemy base, gates, obstacles, cannon, troops, effects, HUD and the end-of-level sequence.
> Part A records what we observed in the reference game (Mob Control 3.25.4, played on the Realme RMX5313,
> ~6 minutes, ~120 frames captured). Part B is the gap analysis against our build. Part C is **our** design:
> original models, colours and names. We borrow *readability lessons and genre mechanics*, never assets.

---

## A. Reference observations

### A1. Camera & framing (portrait 720×1600)
| Item | Observation |
|---|---|
| Angle | Steep, close to top-down (~55° pitch), long lens: very little perspective; the track keeps ~90 % of the screen width at the cannon and ~75 % at the enemy towers. |
| Layout | Enemy towers at 10–22 % screen height, gates/obstacles 25–60 %, cannon rail at ~72 %, cannon at 72–80 %, sand + clouds 80–100 %. |
| Follow | Camera stays fixed per stage (only shakes). Between stages it dollies forward; at victory it pulls back and up to show the whole enemy base. |
| Framing | Big soft white **clouds** sit in the bottom corners in front of everything, so the scene feels like a floating island. |

### A2. Track & surroundings ("background theme")
* Track = warm **sand** with soft ripple shading, small colourful pebbles and shells scattered on it, no hard kerbs.
* Edges blend into rocky cliffs; **palm trees, coral, shells and crystals** overhang the track edges on both sides.
* Turquoise **sea** with white foam is visible beyond the cliffs; the whole level reads as an island path.
* Lighting: bright warm sun, soft blob shadows, saturated colours, no fog at play distance.

### A3. Enemy buildings ("opposition building")
* Stage 1: **two spawner towers** side by side at the far end. Each is a chunky red/grey block with a domed top, antenna, angry "eyes" window and a dark **HP plate** ("15.0K") on its front. Enemies pour out of a door at the bottom.
* Stage 2: a full **enemy castle**: thick red curtain walls with grey stone caps running off both track edges, a central keep with a gate, plus the two spawner towers in front.
* HP plates count down in compact form (15.0K → 11.6K → 7.7K). A destroyed tower collapses into debris.
* Victory reveals the **whole enemy base** (an octagonal walled compound with buildings) as the crowd floods in.

### A4. Gates & obstacles
* **Multiplier gates**: thick upright slabs, bright blue bevelled frame, glowing cyan glass, huge white "x2 / x3 / x10" text with dark outline. They flash white and the text pops when troops pass.
* **Lane walls**: tall thin wooden/sand planks that split the track into lanes.
* **Number crates**: big blue cubes with a face icon on top and a big HP number on the front ("25" → "9"). They show "HELP!" / "?" comic bubbles and a sad face as they take damage; when broken they leave an orange **boost pad**.
* **Rail gates (stage 2)**: a blue metal rail spans the track with several gates on it; gates **slide** left/right along the rail.
* **Small sand blocks** are scattered between rows so crowds have to flow around them.

### A5. Cannon, troops, champions
* Cannon: chunky twin-barrel turret on 4 wheels, riding a **thin light rail** that spans the track. Wheels leave grey **dust puffs** and tyre tracks when it slides.
* **Charge meter**: vertical capsule gauge beside the cannon with a lightning icon. Fills blue while firing; when full it turns **gold**, the cannon turns gold and "RELEASE!" appears. Releasing fires a champion.
* Troops: small round-headed figures, **very dense** crowds that flow like liquid; the enemy crowd is red, with bigger "giant" red units mixed in.
* Collisions produce white/pink **star bursts** where the two crowds meet.
* Champions: big characters with a **green HP bar** under them; abilities (e.g. green gas cloud with pink splats).
* Enemy champions also walk out of the towers with their own HP bars.
* When enemies get close, **white diagonal danger stripes** flash on the ground in front of the rail.

### A6. HUD & flow
* Minimal top bar: player avatar + score (left), opponent avatar + score (right), 3 small champion cards (centre).
* Gem counter appears top-left during play as tower hits drop gems.
* Tutorial: pointing hand + "Hold to Shoot" banner; mascot bubble "Don't let enemies reach your cannon!".
* End: camera pull-back, "VICTORY!" stamp, coins arc from the base up into a **Loot Score** bar, then the results screen.

---

## B. Gap analysis: our build (v1) vs. what the playground needs

| # | Area | Our v1 | Problem | Fix (Part C) |
|---|---|---|---|---|
| 1 | Camera | 60° FOV, eye 28 up / 10 back | Strong perspective: the track fills only ~55 % of the width, units look tiny, the fort hides behind the HUD | C1 long-lens framing |
| 2 | Track | Dark grey tiles, yellow/black racing kerbs | Looks like an empty car park; no life | C2 sand/stone surfaces, stone lips, pebbles |
| 3 | Surroundings | Sparse props far from the track | No framing, no "island" feel | C2 cliff rocks + palms near the edges, foreground clouds |
| 4 | Enemy base | One square keep + 2 thin towers | Reads as a grey box; HP label hidden under the HUD | C3 Grump Citadel with walls, spawner towers, HP plaque, damage states, opening gate |
| 5 | Gates | Thin wire arches | Hard to read, low impact | C4 chunky bevelled gate slabs, big labels, pass flash |
| 6 | Cannon | No rail glow, no meter near it, no dust | The cannon feels weightless | C5 glowing rail, on-world charge gauge, dust & tyre tracks |
| 7 | Combat juice | Small sparks | Crowd clashes are hard to see | C6 clash stars, HP bars, danger stripes |
| 8 | Ending | Confetti + overlay | No payoff shot | C7 victory pull-back + coin fountain |
| 9 | HUD | Title, dots, HP bar and fever take ~20 % of the screen | Covers the enemy base | C8 slim HUD |

---

## C. Our design (original)

### C1. Camera
* Portrait: vertical FOV **36°**, eye (bx·0.08, 33, camZ + 24), target (bx·0.04, 0, camZ − 10).
  The cannon sits at ~76 % height; the citadel plaque at ~20 %.
* Landscape / tablets keep the old wider framing.
* Fog starts at 70 m (it used to start at 46 m) so the citadel is never washed out.
* Victory: over 1.4 s the eye rises +10 and slides +6 toward the citadel; the target moves to the citadel.

### C2. Battlefield dressing (per theme colours)
* **Track**: the theme's pattern; world 1 becomes **Golden Isles** (sand ripples, turquoise sea, sunset sky). Later worlds keep their own look (snow, metal, neon…).
* **Edges**: the racing kerbs are replaced by a low rounded **stone lip** (theme side colour) with a thin glowing trim inlay; posts with lamps every 6 m.
* **Pebbles**: 40 small flattened stones/shells per stage, baked into the static mesh, coloured from the theme.
* **Cliff rocks**: big faceted rocks along both channel banks (every ~3 m, alternating sizes), with props (palms, ferns, crystals…) between them, so the edges of the screen are always busy.
* **Foreground clouds**: 2 clusters of 4–5 soft white puffs in the bottom corners, drifting slowly (drawn last, alpha-blended, no depth write).

### C3. Grump Citadel (enemy base, per stage)
Built procedurally in violet stone with magenta glow (the enemy faction colours):
1. **Curtain wall** across x = −8…8 behind the target: thick wall, crenellations, gold-capped corner bastions, hanging violet banners (sway).
2. **Gatehouse keep** (the hit target): bigger than v1, angry-eyed facade, **gate door** that drops open while a wave spawns.
3. **Two spawner towers** in front at x = ±2.6 with glowing slit windows, cone roofs, flags.
4. **HP plaque**: dark plate with gold rim on the keep front; the 3D HP label sits on it (not floating above the HUD).
5. **Damage states** driven by HP: 80 % smoke wisps from the towers · 55 % fire flickers + tower lean · 25 % heavy smoke, sparks, wall cracks. Collapse keeps the existing debris + rubble.

The simulation is unchanged: one target HP per stage, same hit zone, so levels and balance stay identical.

### C4. Gates
* New gate = two chunky bevelled **pylons** (rounded boxes with a glowing edge strip and a cap light) + a thick **top bar** at 1.5 m + glowing glass panel. 25 % lower than v1, so the camera sees the number clearly.
* Label: big compact number on the panel face, scaled to the gate width.
* Passing troops flash the glass white and pop the label (scale 1.25 → 1).

### C5. Cannon
* **Rail**: light glowing bar across the track with gold end caps.
* **Charge gauge** (UI overlay pinned to the cannon's screen position): vertical capsule left of the cannon, cyan fill; at full it turns gold, pulses and shows "TAP!". Tapping it launches the hero (same as the hero button).
* **Dust & tyre tracks** while the cannon slides: grey puffs at the wheels and fading dark tyre marks.

### C6. Combat juice
* **Clash stars**: white four-point stars where crowds collide (throttled).
* **HP bars**: heroes (green), brutes and enemy champions (magenta), drawn as billboard bars above their heads.
* **Danger stripes**: white diagonal stripes flash on the ground in front of the rail while any enemy is within 7 m.

### C7. Victory sequence
Slow-mo (existing) → camera pull-back (C1) → **coin fountain** from the citadel arcing up and out of the top of the screen → results overlay.

### C8. HUD (slim)
* One top row: pause · level pill (with stage dots inside) · army pill.
* Target bar under it at 16 dp height; fever bar only while it has charge.
* Power rack and shield/hero buttons stay at the bottom edges, outside the play lane.

---

## D. UI issues found and fixed in this pass
* Armory tabs: the 5th tab ("Trails") was cut off → equal-width tabs that always fit.
* Game HUD: fort HP label overlapped the level title → the label moves onto the citadel plaque (C3) and the HUD is slimmer (C8).
* Victory/defeat button labels and the "LEVELS" button are clipped at 320 dpi → sizes adjusted (done in v1 pass, re-verified).
* Any further issues found on the device are listed in the test log at the end of the pass.

## E. Acceptance checks (on the Realme)
1. Cannon at 70–80 % screen height; citadel plaque fully visible below the HUD on levels 1, 12, 26, 40.
2. Track ≥ 85 % of the screen width at the cannon.
3. ≥ 55 fps with 400+ troops and the full dressing (RushPerf log).
4. Every theme renders with the new dressing and no missing props; no GL errors in logcat.
5. All unit tests green; levels 1–10 still won by the naive bot.
