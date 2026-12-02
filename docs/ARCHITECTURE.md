# CrowdRush — architecture & internals

Companion to the [README](../README.md). This file explains *how* the systems work and the data formats
they share, so you can change them without breaking something three layers away.
Paths are relative to `app/src/main/java/com/ngstudio/crowdrush/`.

---

## 1. Layers and threads

```
 Compose UI (main thread) ── ui/, app/AppState
     │  play(level), drag, fire, hero, powers          ▲ HudState (@Volatile), cues via AppState.postCue
     ▼                                                 │
 RushEngine (GLSurfaceView, GL render thread) ── engine/RushEngine
     │  Mode.DIORAMA → DioramaScene     Mode.ARENA → ArenaScene ── world/
     │                                        │ ticks + reads
     ▼                                        ▼
 worker executor: LevelForge.build ─► Arena (sim/, pure Kotlin) ◄── Loadout (meta/Economy.loadout)
                  ArenaDressing.build
```

| Boundary | Mechanism |
|---|---|
| UI → sim | `Arena.firing` (volatile), `Arena.addDrag(dx)` (synchronized accumulator), `Arena.requestHero()`, `Arena.tryQueuePower(p)` (synchronized; applied next tick) |
| sim → render | `ArenaScene` reads `Arena` state directly on the GL thread (same thread that ticks it) |
| render → UI | `HudState` fields (`@Volatile`), `ArenaFeedback.cue(type, value)` → `runOnUiThread` → `AppState.cue` |
| UI → GL | `engine.queueEvent { … }` only; never create/delete GL objects elsewhere |
| level build | `RushEngine.startLevel` builds blueprint + dressing + Arena on a worker, then creates `ArenaScene` on the GL thread |

GL frame exceptions are caught in `RushEngine.onDrawFrame` and logged as `RushEngine: frame failed` — the game
keeps running, so always check logcat when something silently stops drawing.

---

## 2. Coordinates and units

- Right-handed, **y up**, **−z points toward the enemy**. 1 unit ≈ 1 m.
- The simulation works in **stage-local** coordinates (`levels/Blueprint.kt → Geo`):
  - track spans x ∈ [−5, 5] (`Geo.TRACK_HALF = 5`), cannon rail at z ≈ 0.3 (`Arena.RAIL = 4.3` = max cannon x)
  - stage layout zones: A starts at z = −5.5, B at z = −15 (each 8.5 deep); citadel at `Geo.FORT_Z = −30`
  - stages are rendered at `ArenaDressing.stageOrigin(i) = −46·i` (`Geo.STAGE_SPACING`)
- Models face **−z** (player units, vehicles). Enemies use the same models rotated by π.
- Humanoid skeleton (`world/Figures.kt`): feet at y = 0, hip pivot `HIP_Y = 0.25`, shoulder pivot `SHOULDER_Y = 0.445`,
  head top ≈ 0.66. Drawn scaled by `ArenaScene.JELLY_VIS / GRUNT_VIS / HERO_VIS / BRUTE_VIS`.

---

## 3. Rendering

### 3.1 Formats
| Data | Layout |
|---|---|
| Vertex (`MeshData`, 12 floats) | `pos.xyz, normal.xyz, colour.rgb + tintMask, aux.x = emissive, aux.y = sway / limb code` |
| Lit instance (`LitInstance`, 20 floats) | `pos.xyz + scale`, `quat.xyzw`, `scale.xyz + flash`, `tint.rgb + tintAmount`, `anim: phase, amp, type, emissive` |
| Flat decal (12 floats) | `pos.xyz + rotation`, `size.x, size.z, shape, seed`, `rgba` |
| Particle (12 floats) | `pos.xyz + size`, `rgba`, `shape, rotation, stretch, extra (age or bar fill)` |
| Text glyph (16 floats) | `pos.xyz + size`, `uv rect`, `rgba`, `offset + half size` |

`tintMask` on a vertex says how much the instance tint replaces its colour — white parts with mask 1 are how
squad skins recolour troops and gates get their colour.

### 3.2 Lit shader animation types (`iAnim.z`, `Shaders.LIT_VS`)
| type | use |
|---|---|
| 0 | static |
| 1 | legacy hop/squash (unused by current figures) |
| 2 | vegetation sway per instance (flags) |
| 3 | pulse |
| 4 | static merged geometry sway by world position (`StaticDraw` sets this) |
| 5 | sideways wobble (citadel when hit) |
| 6 | humanoid **run** (16 Hz) — limb code in `aux.y`: 0 body, 0.25 L-leg, 0.5 R-leg, 0.75 L-arm, 1.0 R-arm |
| 7 | humanoid **march** (10 Hz) — heroes, brutes, Grumps, diorama |

Limbs rotate about the hip/shoulder pivots; `iAnim.y` scales the swing (0 = frozen enemy).

### 3.3 Lighting (`Shaders.LIT_FS`)
3-band toon ramp + hemisphere ambient + wrap "subsurface" + specular + fresnel rim + **ink edge** (`uEdge`,
silhouette darkening used for characters/vehicles) + emissive + hit flash + distance fog. Materials are set per
batch group with `RenderKit.litMaterial(gloss, sss, alpha, edge)`.

Ground (`GROUND_FS`) draws procedural patterns: `Pattern.NOISE, TILES, SAND, SNOW, BRICKS, METAL, GRASS, WATER, LAVA,
STRIPES, NEON` (ids 0–10). The sky (`SKY_FS`) is a gradient + sun glow + optional starfield (`Lighting.stars`).

### 3.4 Shapes
- Particles (`engine/Fx.kt → Shape`): DOT 0, DROP 1, SPARK 2, CONFETTI 3, RING 4, SMOKE 5, COIN 6, GLOW 7, BAR 8 (HP bar).
- Flat decals (`FLAT_FS`): 0 soft shadow, 1 splat, 2 ring, 3 glow disc, 4 gate floor pad, 5 danger stripes.

### 3.5 Arena frame (`world/ArenaScene.draw`)
1. sky (no depth) → 2. ground layers: terrain, liquid, track → 3. static scenery **chunks within the camera window**
→ 4. `fillActors()` fills instance batches (vehicle, citadel, gates, props, troops, Grumps, debris, missiles)
→ 5. `drawLitBatches()` grouped by material (matte props, glossy, vehicle, boss, characters)
→ 6. decals (alpha) + glow decals (additive) → 7. transparent (gate glass, vault glass, shield bubble)
→ 8. particles (alpha then additive) → 9. 3D text (no depth test).

Instance batches grow on demand (`InstanceBatch.slot()`); the GPU buffer is orphaned each frame to avoid stalls.

### 3.6 Static dressing (`world/ArenaDressing.kt`)
Built once per level on the worker: track top, terrain, liquid (ground shader) and one big lit mesh (banks or stone
lips, rail, lane walls, pillars, pipes, conveyors, citadel curtain wall, pebbles, rocky islets, scenery props).
The lit mesh is split into **14 m z-chunks** (`ArenaDressing.chunks`); the scene draws chunks between
`camZ − 64` (−80 at victory) and `camZ + 14`. `compact = true` (Low quality) skips pebbles, grass tufts and half
the islet props.

### 3.7 LOD and quality
- Troops: hi (~730 tris) near the cannon, lo (~300) further, **mini (~100)** for distant units once the crowd
  exceeds 260 (160 on Low). Grumps: same idea with 90/200 thresholds. Far shadows are skipped in huge crowds.
- `ArenaScene(quality)`: 1 = Low (half particle budget, earlier LOD, no small muzzle smoke), 2 = High.
  `RushEngine.startLevel` resolves Settings → Auto (Low if the previous level's `hud.avgFps < 50`).

### 3.8 Camera (`ArenaScene.updateCamera`)
Portrait: fov 40°, eye (bx·0.08, 33, camZ+24), target (bx·0.04, 0, camZ−12.2). Intro dolly on stage 1,
smooth z follow between stages, victory pull-back (+10 up, −8 forward over 1.4 s), screen shake via `Camera.addShake`.
Slow motion + hit stop are time scales on the sim accumulator.

---

## 4. Simulation (`sim/Arena.kt`)

### 4.1 Tick (fixed `DT = 1/60`)
```
tick: drag → recoil/flash decay → phase:
  INTRO  : stepWorld(playing=false) → PLAY after 1.1 s
  PLAY   : stageTimeUpdate (fever, vault) → updatePowers → fire → stepWorld(playing=true) → checkOutcome
  CLEAR  : stepWorld; pop leftover Grumps; → ADVANCE or VICTORY after 2.2 s
  ADVANCE: clear crowds; after 1.9 s refill 30 % shield, loadStage(next)
stepWorld: updateHoops → updateProps → spawnEnemies → updateBoss → moveJellies (+hero auras)
           → moveGrumps → grid rebuild → separate(jellies) → combat → flushSpawnQueues → compact → separate(grumps)
```

### 4.2 Crowds (`UnitPool`)
Struct-of-arrays: `x, z, pz, vx, hp, maxHp, kind, sub, gates, phase, age, frozen, pipe, pipeT, flags, flash`.
Kinds: `JELLY 0, BIG 1, HERO 2, GRUMP 10, BRUTE 11, ARMORED 12`. Flags: `BUFFED 1, EXPLODED 2, RAINBOW 4,
bumper-counted 8, PLASMA 16`, Grump-only transient `ZAPPED 32`. Dead units (hp ≤ 0) are compacted each tick.
Caps: 1,500 troops, 900 Grumps; above `SOFT_CAP` (1,150) a multiplying gate merges a troop into a giant (`BIG`)
instead of cloning, so the army count stays exact.

### 4.3 Rules
- **Firing:** `CannonType` sets rate multiplier, shots per trigger, spread, troop power, giants every N shots, run
  speed. Hero charge accrues per *second* of firing regardless of pattern.
- **Gates:** each troop stores a bitmask of used gates (`gates`), so it uses each gate once. MULTIPLY clones,
  DIVIDE/TOLL remove, BURST spawns a batch, SLOT cycles values, LOCKED soaks HP then opens, MEGA fuses 10 → 1 giant,
  GRUMP_GATE multiplies *enemies* until broken.
- **Combat:** 1:1 HP subtraction on contact (frozen Grumps take ×2). Troops that reach the citadel deal their HP.
- **Shield:** Grumps reaching the rail damage the shield; 0 = defeat (levels with `tutorialGuard` clamp at 1).
- **Heroes:** Gummo (tank), Popper (explodes), Twinzy (copies itself at gates plus bonus troops; every hero but Titan now copies at ×N gates), Mags (pulls/buffs troops), Brrr (freeze aura),
  Volt (chain lightning every 0.5 s, uses `pipeT` as its timer), Blaze (flame cone), Titan (grows at gates).
- **Powers:** shared 10 s cool-down; Frenzy (×2 fire 6 s), Airstrike (4 missiles on the densest cluster, else the
  citadel), Deep Freeze (all Grumps + new spawns 4 s, boss paused), Repair (+40 % shield).
- **Fever:** gate passes and bumper hits fill a bar → 5 s rainbow troops with ×1.5 power and ×1.6 fire rate.

### 4.4 Events (`ArenaEvents`, cap 2048 per frame)
Types (int constants): FIRE, JELLY_POP, GRUMP_POP, HOOP_PASS, MULTIPLY, BUMPER, FORT_HIT, FORT_CRACK, FORT_DOWN,
HERO_READY/LAUNCH/EXPLODE, FREEZE, SHIELD_HIT/BREAK, FEVER_START/END, BOSS_STOMP/ROAR/HIT/DOWN/SHIELD, WAVE,
STAGE_CLEAR/START, VICTORY, DEFEAT, CRATE_HIT/BREAK, GATE_UNLOCK, GRUMP_GATE_BREAK, VAULT_COIN, TURRET_FIRE/BLAST,
SAW_KILL, BURST, MEGA, ADVANCE, BRUTE_SPAWN, BIG_POP, TOLL, DIVIDE, ZAP, FLAME, STRIKE_INCOMING/HIT, FREEZE_ALL,
REPAIR, FRENZY, GIANT_FIRE, TITAN_GROW. Add new effects by emitting an event in the sim and handling it in
`ArenaScene.consumeEvents()` — never call audio/particles from the sim.

---

## 5. Levels (`levels/`)

```
level ─► DifficultyScript.difficulty(L) = D        (STARTER table for 1–10, base(B) + saw for 11+)
     ─► kindOf(L): BOSS (…0), BONUS (…5), NORMAL
     ─► stageCount(L, D)
     ─► per stage: layout() — up to 16 tries:
            zone A + zone B ← ChunkCatalog.pick(D, rng, avoid recent)   (40 patterns, mirrored 50 %)
            approach section to the citadel
            LaneGraph.analyze → bestGain / avgGain / bestLaneX
         calibratedHp(): PowerCurve.throughput(L) × effective gain × (1 − absorbed share) × target seconds × hpFactor
         waves():        enemyPressure(D) × throughput × clamp(gain, 4.5…7) × 0.9^obstacles  → size, interval, hp, brutes
     ─► LevelBlueprint(number, kind, theme, themeVariant, D, stages, parSeconds, tutorialGuard, tutorial)
```
- Determinism: `Rng.forLevel(L)` (fixed algorithm). `LevelForge.build` caches the last 12 blueprints.
- Flow assist: after repeated losses on the same level, `Economy.assist` lowers D (max −0.15).
- Levels 1–10 are hand-made in `StarterLevels`; 1–4 have the tutorial guard; 6–10 get the `TOUGH` multipliers.
- `PowerCurve` simulates a typical player's upgrade purchases level by level; forts and waves scale with it.

---

## 6. Worlds & themes (`world/Themes.kt`)

- `ThemeSpec` = sky, fog, sun, ambient, rim, track/terrain/liquid patterns + colours, trim, prop set, ambient
  particles, music family.
- `ThemeSpec.variant(v)`, v ∈ 0..51: time of day (`v % 4`: day, sunset, midnight, storm) × mood (`v / 4`, 13 moods:
  hue/sky-hue/saturation/brightness shifts). Names come from `Worlds.name` ("Jade Lagoon", "Midnight Glacier"…).
- `Worlds.forLevel(L)` → world id 0..519 (`id % 10` = base theme, `id / 10` = variant). Level 1 = Golden Isles;
  odd levels use even bases, even levels odd bases.
- `ThemeSchedule.theme/variant(L)` delegate to `Worlds`; `LEVELS_PER_WORLD = 50` is now only the "chapter" size
  used by the level picker and the home progress bar.

---

## 7. Meta & save

- `meta/Economy.kt` — pure functions over `Profile`: `loadout`, `cosmetics`, rewards, purchases (vehicles, powers,
  heroes, upgrades), daily gift, lucky spin, star chests, quests (3/day, seeded by date), achievements.
- `data/Profile.kt` — one immutable `Profile`; `ProfileStore.update { }` swaps it and saves on a background
  executor: write `profile.tmp` → copy old to `profile.bak` → rename. Load falls back to `.bak` if the main file is
  corrupt.
- JSON keys (`"v": 1`): `onboarded, maxUnlocked, adUnlocked, stars` (one digit per level), `coins, gems, upgrades,
  heroLevels, hero, cannon, ownedCannons, powerStock, ownedBlasters, ownedJellies, ownedTrails, ownedThemes,
  blaster, jelly, trail, theme, dailyDay, dailyLast, spinLast, questDay, quests[{id,t,p,c}], ach, starChests,
  lossLevel, lossCount, stats{…}, settings{music, sfx, haptics, quality, sens}`.

---

## 8. UI (`ui/`, `app/`)

- `AppState`: route stack (`Splash, Onboarding, Home, Map, Levels, Game(level), Settings, Legal`), home `Tab`
  (`SHOP` = Armory, `WORKSHOP`, `BATTLE`, `QUESTS` = Missions; `THEMES` unused), `popup`
  (`Daily, Spin, Chest, UnlockLevel, Info, AdUnlock`), toast, latest cue.
- `Root.kt` routes with `AnimatedContent`; the GL view sits behind all screens.
- Design system: `ui/theme/GameTheme.kt` (`GC` colours, `GF` fonts: Lilita One display, Fredoka body),
  `ui/kit/Kit.kt` (`GameButton` + `Btn` styles, `Panel`, `DarkCard`, `CandyBar`, `Ribbon`, `BrandLogo`,
  `CurrencyPill`, `MenuBackdrop`, `PopupHost`, `Confetti`), `ui/kit/Icons.kt` (vector `GameIcon`s).
- All 2D character/vehicle/power art is vector drawing in `ui/screens/Previews.kt` (`drawTrooper`,
  `drawCommander`, `drawSquad`, `drawVehicle`, `drawPower`, `ThemePreview`).
- Game HUD (`Game.kt`): slim top row (pause, level + stage dots, army), target bar, thin fever strip, power rack,
  charge gauge pinned to the cannon's projected screen position (`HudState.cannonSx/Sy`), shield gauge, hero button,
  banners, tutorial bubble, pause/victory/defeat overlays.

---

## 9. Audio
- `SoundBank` (SoundPool) loads every `res/raw` file; play by file name with volume and rate (pitch).
  Variants are picked by suffix in code (`jelly_pop_1..3`, `grump_pop_1..2`, `star_1..3`).
- `MusicDirector`: `music_menu`, `music_game_a/b/c` (by theme music family), `music_boss`; 700 ms crossfade,
  `duck()` while paused.
- `Haptics.play(kind)`: 0 tick, 1 light, 2 medium, 3 heavy.
- Sources are generated by `tools/soundforge` (Swift). Regenerate instead of editing WAV files by hand.
