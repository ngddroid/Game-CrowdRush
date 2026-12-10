# CrowdRush — developer handbook

> Read this first. It is the map for anyone continuing work on the game.
> Deeper internals (render pipeline, simulation, formats): [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

**CrowdRush** (Play package `com.ngstudio.legionrush`; Kotlin namespace `com.ngstudio.crowdrush`; shown to players as *Legion Rush: Crowd Army War*; launcher label "Legion Rush") is a
portrait crowd-battler: hold to fire troops from an attack vehicle on a rail, steer them through
multiplier gates, hold back the violet Grump army and smash their citadel. 5,000 generated levels, 520 worlds,
50 vehicles, 8 heroes, 4 power-ups, offline, no servers.

Everything is **original and generated in code**: 3D models are built procedurally at runtime, sound and music come
from our own Swift synthesizer, levels from our own generator. Nothing is copied from any other game — keep it
that way (see [Ground rules](#ground-rules)).

---

## Contents
1. [Quick start](#quick-start)
2. [Project map](#project-map)
3. [How the game runs (5-minute tour)](#how-the-game-runs-5-minute-tour)
4. [Glossary: code names vs player-facing names](#glossary-code-names-vs-player-facing-names)
5. [Ground rules](#ground-rules)
6. [How-to recipes](#how-to-recipes)
7. [Difficulty & balance tuning](#difficulty--balance-tuning)
8. [Testing](#testing)
9. [Debugging & device workflow](#debugging--device-workflow)
10. [Performance budget](#performance-budget)
11. [Release checklist](#release-checklist)
12. [Known issues & next steps](#known-issues--next-steps)
13. [Docs index](#docs-index)

---

## Quick start

| Need | Version |
|---|---|
| JDK | 17+ (developed with OpenJDK 21) |
| Android Gradle Plugin | 9.4.1 · Kotlin 2.2.10 · Compose BOM 2026.02.01 |
| Godot (render backend) | 4.7.2 Android library from Maven Central (`org.godotengine:godot`) · project in `godot/` |
| compileSdk / targetSdk / minSdk | 37 / 37 / 26 |
| Device | any GLES 3.0 phone (reference: Realme RMX5313, 720×1600, Mali-G57 MP1) |

```bash
./gradlew :app:assembleDebug
```

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

```bash
./gradlew :app:testDebugUnitTest
```

Open the folder in Android Studio as a normal Gradle project; there is a single module, `:app`.
The project is under git (branch `main`); older zip backups are in `/Volumes/Work/Raj/backup`.

### Test APK
Testers get the **debug** APK (Godot renderer, debug tools and the simulated-ad FREE buttons enabled).
Build it and copy it to the shared test folder with the commit in the name:

```bash
./gradlew :app:assembleDebug && cp app/build/outputs/apk/debug/app-debug.apk "/Volumes/Work/Raj/test apk/CrowdRush-1.0.0-debug-$(git rev-parse --short HEAD).apk"
```

| Date | File | Built from | Size | Notes |
|---|---|---|---|---|
| 29 Nov 2026 | `/Volumes/Work/Raj/test apk/CrowdRush-1.0.0-debug-fe0bb1a.apk` | commit `fe0bb1a` | 53.3 MB | Godot renderer, bright worlds, 10 rival citadels, Commander briefings. Tested on Realme RMX5313 and Samsung SM-A076B. |

Release APKs are not shared with testers (`assembleRelease` is still signed with the debug key — see
[Release checklist](#release-checklist)).

---

## Project map

```
app/src/main/java/com/ngstudio/crowdrush/
├─ MainActivity.kt          Activity: creates RushEngine + AppState, back handling, debug "--ei level N" intent
├─ app/                     CrowdRushApp, Services (service locator), AppState (routes, tabs, popups, cues)
├─ ads/AdGateway.kt         Ad seam: SimulatedAdGateway (debug) · NoAdGateway (release) — plug real SDK here
├─ audio/Audio.kt           SoundBank (SoundPool SFX), MusicDirector (crossfading music), Haptics
├─ data/Profile.kt          Profile (whole save, immutable) + ProfileStore (JSON, atomic write + backup)
├─ engine/                  Render layer: Godot backend (default) + our own OpenGL ES 3.0 engine (Classic)
│  ├─ RushEngine.kt         Scene host (Diorama ↔ Arena, UI event queue, level building on a worker); host-agnostic
│  ├─ GodotRenderHost.kt    Embeds Godot 4.7 + the RushBridge plugin GDScript calls every frame
│  ├─ GodotFrame.kt         Frame recorder for Godot (header + draw commands + MultiMesh instance data)
│  ├─ GlHost.kt             Classic GLSurfaceView host
│  ├─ RenderKit.kt          Shared programs, Lighting, draw helpers (sky, ground, lit, flat decals, particles, text)
│  ├─ Gpu.kt                GlProgram, GpuMesh, InstanceBatch, LitInstance (20-float instance), textures
│  ├─ Shaders.kt            All GLSL (toon lit + run cycle, ground patterns, decals, particles, text, sky)
│  ├─ MeshForge.kt          Procedural mesh builder (lathe, rounded box, torus, tube, rock…), Xf transforms, Rgb
│  ├─ Fx.kt                 ParticleField, DecalField, Camera
│  └─ TextAtlas.kt          Font atlas for 3D labels (gate numbers, HP, damage)
├─ sim/                     Pure-Kotlin game simulation (no Android deps → runs headless in tests)
│  ├─ Arena.kt              Fixed-step world: firing, crowds, gates, combat, forts, bosses, heroes, powers, outcome
│  ├─ UnitPool.kt           Struct-of-arrays crowd storage (no per-unit objects)
│  ├─ ArenaEvents.kt        Event queue sim → effects/audio/HUD
│  ├─ Loadout.kt            HeroType, CannonType (firing patterns), PowerUp, Loadout
│  ├─ Vehicles.kt           The 50-vehicle fleet (class, body style, firing pattern, price)
│  └─ ArenaBot.kt           Bots used by tests and calibration (NAIVE / LANE / CASUAL / SKILLED)
├─ levels/                  Level generation & difficulty
│  ├─ LevelForge.kt         Deterministic generator for levels 11–5,000 + ThemeSchedule
│  ├─ StarterLevels.kt      Hand-made levels 1–10 (+ toughening for 6–10)
│  ├─ ChunkCatalog.kt       ~50 stage layout patterns
│  ├─ DifficultyScript.kt   Difficulty curve D(level) and every derived knob
│  ├─ Balance.kt            Upgrades, economy formulas, PowerCurve (expected player strength per level)
│  ├─ LaneGraph.kt          Analytic best/average lane gain for a stage
│  ├─ Blueprint.kt          Data classes (LevelBlueprint, StageBlueprint, HoopSpec, PropSpec, Geo constants)
│  └─ Rng.kt                Fixed-algorithm RNG (same levels on every device)
├─ meta/Economy.kt          Rewards, purchases, daily gift, spin, chests, quests, achievements (pure functions)
├─ world/                   Everything that turns the sim into pictures
│  ├─ ArenaScene.kt         Renders a running Arena; events → particles/sound/haptics/cues; camera; HUD snapshot
│  ├─ ArenaDressing.kt      Static level geometry (track, banks, water, rails, citadel walls, scenery) in z-chunks
│  ├─ DioramaScene.kt       Home-screen 3D showcase
│  ├─ Figures.kt            Humanoid troops / Grumps / brutes / heroes (+ far-crowd mini LOD)
│  ├─ Cannons.kt            All 50 vehicle models, weapon clusters, muzzles, helicopter rotor
│  ├─ Models.kt             Palette (Pal), store Catalog (paints/squads/trails), citadel, gates, props, bosses
│  ├─ Themes.kt             10 bright battlefields, daylight variants, Readability guard, Worlds (520 named worlds)
│  ├─ Factions.kt           10 rival armies (citadel style + troop look), assigned per level
│  ├─ Scenery.kt            Theme prop sets (palms, pines, ruins, neon signs…)
│  └─ MeshBank.kt           Cache of GPU meshes + instance batches
└─ ui/                      Jetpack Compose UI (no stock Material look)
   ├─ theme/GameTheme.kt    GC palette (dark "night ops"), fonts
   ├─ kit/Kit.kt, Icons.kt  GameButton, Panel, DarkCard, CandyBar, Ribbon, BrandLogo, backdrop, vector icons
   └─ screens/              Root (router), Intro (splash/onboarding), SplashColonel (the Colonel alone on the splash,
                            art in drawable-nodpi/art_colonel.webp), Home (dock), Tabs (Armory/Workshop/Missions),
                            Game (HUD + overlays), LevelSelect, WorldMap, Settings (+legal WebView), Dialogs, Previews (2D art)

app/src/test/…              Unit tests (see Testing)
app/src/main/res/raw/       51 synthesized SFX/music files (generated by tools/soundforge)
app/src/main/assets/legal/  website + in-app legal: index.html, privacy_policy.html, terms_conditions.html, legal.css
godot/                      Godot render project (project.godot, render/game.gd, render/shaders/) → APK assets
tools/soundforge/           Swift synthesizer → res/raw  (tools/soundforge/build_and_run.sh)
tools/artforge/             Swift/SceneKit renderer for in-game + store art (tools/artforge/run.sh; the old icon only via `icon_legacy`)
tools/qa/soak_test.sh       Device soak test (memory / fps / crash log)
docs/                       Plans, specs, bug log, screenshots (see Docs index)
```

---

## How the game runs (5-minute tour)

**Threads.** Compose UI runs on the main thread. All GL work runs on the `GLSurfaceView` render thread inside
`RushEngine`. Level generation (`LevelForge.build` + `ArenaDressing.build`) runs on a worker executor, then the
scene is created on the GL thread. The UI talks to the simulation only through a few thread-safe hooks:
`Arena.firing` (volatile), `Arena.addDrag()` / `tryQueuePower()` (synchronized), `Arena.requestHero()`, and
reads `ArenaScene.hud` (`HudState`, all `@Volatile`). Never touch GL objects from Compose; use `engine.queueEvent { }`.

**A level, start to finish.**
1. `AppState.play(level)` pushes `Route.Game` → `GameScreen` calls `engine.startLevel(...)` with the profile's
   `Loadout` (upgrades + vehicle firing pattern + hero), `Cosmetics` (paint, squad, trail, vehicle) and quality.
2. Worker: `LevelForge.build(level)` → `LevelBlueprint` (stages, gates, props, fort/boss, waves, world).
   `ArenaDressing.build` bakes the static geometry; `Arena(bp, loadout)` creates the simulation.
3. GL thread, every frame: `ArenaScene.update(dt)` ticks `Arena` at a fixed 60 Hz (max 4 steps/frame), consumes
   `ArenaEvents` into particles/sounds/haptics and UI **cues**, moves the camera, fills `HudState`. `draw()` renders.
4. Cues (`ArenaFeedback.CUE_*`) reach Compose via `AppState.postCue` → banners, vignette, victory/defeat overlays.
5. `Phase` flow per stage: `INTRO → PLAY → CLEAR → ADVANCE → (next stage INTRO)` … `VICTORY` / `DEFEAT`.
6. On the result, `Economy.reward` + `Economy.apply` produce the next immutable `Profile`; `ProfileStore.update`
   saves it (atomic write + `.bak`).

**Rendering.** By default Godot draws the frames: its main loop calls `RushBridge.frame()`, which runs the
Kotlin scene and records draw commands (see [docs/GODOT_RENDERER.md](docs/GODOT_RENDERER.md)). The classic GLES
renderer draws the same scenes directly (Settings → 3D Engine → Classic, or automatically if Godot cannot start).

**Home.** `RushEngine` shows a `DioramaScene` (equipped vehicle, marching squad, hero) in the world of the
player's next level. Compose draws the menus over it.

---

## Glossary: code names vs player-facing names

The game started as a jelly-themed prototype and was re-themed to soldiers. Many identifiers kept their original
names because they are persisted in saves or used everywhere. **Do not rename persisted identifiers.**

| In code | Player sees | Notes |
|---|---|---|
| `jelly`, `jellies`, `UnitPool.Kinds.JELLY/BIG` | troops, giant troop | `Arena.jellies` is the player crowd |
| `JellySkin`, `Catalog.jellies`, `Profile.jelly` | **Squad** skin | `hat` = head gear index 0–4 (`Figures.gearOn`) |
| `Upgrade.JELLY_POWER` | **Troop Power** | title string already changed; enum name persisted |
| `grump`, `grumpling`, `Arena.grumps` | **enemy troops** of the level's rival faction | `BRUTE`, `ARMORED`, `WARLORD` kinds; look from `Factions.forLevel` |
| `WARLORD`, `WarlordSpec` | **Warlord** (enemy commander) | one per warlord level, see *Difficulty & balance tuning* |
| `Faction` (`world/Factions.kt`) | **rival army** (Grump Legion, Iron Crowns, Frost Clan…) | visual only; not saved |
| `hoop`, `HoopKind`, `HoopSpec` | **gate** | MULTIPLY, BURST, DIVIDE, TOLL, SLOT, LOCKED, MEGA, GRUMP_GATE |
| `fort`, `FortSpec` | **rival citadel** | one HP pool per stage; architecture from the faction |
| `blaster`, `BlasterSkin`, `Catalog.blasters`, `Profile.blaster` | vehicle **Paint** | 64 paints |
| `Profile.cannon` / `ownedCannons` | equipped **vehicle** id / owned vehicle ids | ids index `Vehicles.all` |
| `CannonType` | **firing pattern** of a vehicle | ROOKIE, TWIN, SPREAD, GATLING, PLASMA, MORTAR, STORM |
| `vault`, `Sugar Rush`, `LevelKind.BONUS` | **Gold Rush** bonus level | every level ending in 5 |
| `Theme` / `ThemeSpec` | base battlefield (10) | |
| `World` (`Worlds`) | world (520 = theme × time-of-day × mood) | random per level |
| `Tab.THEMES`, `ThemesTab` | — | removed from the dock; code kept (unreachable) |
| Professor Wobble (old art) | the **Commander** mascot | `drawCommander()` in `ui/screens/Previews.kt` |

---

## Ground rules

1. **Original content only.** Do not import art, audio, level data or code from other games or their APKs.
   Genre mechanics are fine; files are not. New models go through `MeshForge`, new sounds through `tools/soundforge`.
2. **Append-only persisted lists.** The save stores enum ordinals and catalog ids. Only *append*; never reorder,
   remove or renumber: `Upgrade`, `HeroType`, `CannonType`, `PowerUp`, `Vehicles.all`, `Catalog.blasters`,
   `Catalog.jellies`, `Catalog.trails`, `Themes.all` ids.
3. **Saves stay backward compatible.** New `Profile` fields need a default in the data class, a `put` in
   `toJson` and an `optX(..., default)` in `fromJson`. Arrays that grow (e.g. `heroLevels`) must be read with
   `getOrElse` (old saves are shorter).
4. **Levels are deterministic.** Same level number → same level on every device. Use `Rng`/`Rng.forLevel`, never
   `Random()` or the clock, in `levels/` and `sim/` (the sim takes a seed).
5. **The simulation has no Android dependencies** (`sim/`, `levels/`, `meta/`) so tests run on the JVM.
6. **Zero allocation per frame** in `ArenaScene`/`Arena` hot paths: reuse arrays, no lambdas/collections in loops.
7. **Debug-only features** check `Services.debug` / `ads is SimulatedAdGateway`. Release must not show them.
8. Run the unit tests and a device check before handing off. Update [docs/BUG_LIST.md](docs/BUG_LIST.md).

---

## How-to recipes

### Add a vehicle
1. Append an entry in `sim/Vehicles.kt` (`Vehicles.all` builder): name, `VehicleClass`, firing `CannonType`,
   body `style`, price (coins **or** gems), `bonus` (extra troop power, keep ≤ 0.1).
2. If it is a new body style, add the mesh in `world/Cannons.kt` (`buildVehicle` → class function) and update
   `mount()`, `hover()`, `wheels()` for that class/style.
3. Add/adjust its 2D shop art in `ui/screens/Previews.kt` (`drawVehicle` → class drawer).
4. `ModelBudgetTest.fleetOf50` asserts 40–50 vehicles with ≥ 50 % cannons and unique names — update the bounds if
   the fleet grows on purpose.

### Add a firing pattern
Append to `CannonType` (`sim/Loadout.kt`: rate, shots, power, spread, giants, speed, price). Then handle the
barrel cluster in `Cannons.weapons()` + `Cannons.muzzles()`, the 2D guns in `drawGuns()` (`ui/screens/Previews.kt`), the price
multiplier in `Vehicles.fireMul`. `Arena.fire()` already reads the fields generically.
`ArmoryTest.firepowerStaysFair` keeps firepower within 1.0–1.75× of the Rookie.

### Add a paint / squad / trail skin
Append to `Catalog.blasters` / `Catalog.jellies` / `Catalog.trails` in `world/Models.kt` with the next id.
Paints recolour every vehicle (`body`, `trim`, `wheel`, `accent`, `glowTrim`). Squads tint the troop's
white parts (`color`) and pick head gear (`hat` 0–4).

### Add a hero
1. Append to `HeroType` (`sim/Loadout.kt`).
2. Model: `Figures.hero(type)` + colour in `Figures.heroColors`. 2D art: accessory branch in `drawTrooper()` (`ui/screens/Previews.kt`).
3. Unlock price/level: `Economy.heroUnlockGems` / `heroUnlockLevel`; default `Profile.heroLevels` length.
4. Behaviour: hero aura loop at the end of `Arena.moveJellies()`, gate behaviour in `Arena.multiply()`,
   contact behaviour in `Arena.combat()` / `hitFort()` / `hitBoss()`. Visuals: `ArenaScene` event handlers.
5. `ArmoryTest.newHeroesFightWithoutErrors` runs every hero through real levels.

### Add a power-up
Append to `PowerUp`; implement in `Arena.updatePowers()` (emit an `ArenaEvents` type for effects); effects in
`ArenaScene.consumeEvents()`; colour in `powerColor()` (`ui/screens/Game.kt`); icon in `drawPower()` (`ui/screens/Previews.kt`); starting stock in
`Profile.powerStock` default. Cool-down is shared (`Arena.POWER_COOLDOWN`).

### Add or change worlds
- 520 worlds = 10 base themes (`Themes.all`) × 52 variants (4 times of day × 13 colour moods in `Worlds.MOODS`).
- `Worlds.forLevel(level)` picks a stable random world; odd levels use even bases and vice versa so neighbours
  never repeat; level 1 is always Golden Isles.
- Adding a mood: append to `Worlds.MOODS` and set `Worlds.VARIANTS = 4 × MOODS.size`. Adding a base theme also
  needs `NOUNS`, `BASE_WORD`, `ThemeSchedule.THEME_COUNT` and the parity scheme in `forLevel`.
- Changing the mapping changes which world each level shows (not saved, so it is safe). `WorldsTest` checks names
  are unique, colours stay in range and all 5,000 levels map correctly.

### Add a stage layout pattern
Add a pattern in `levels/ChunkCatalog.kt` using the `StageBuilder` DSL (`mul`, `hoop`, `wall`, `bumper`,
`pillar`, `pipe`, `fan`, `sweeper`, `saw`, `goo`, `crate`, `conveyor`, `turret`). Patterns are mirrored
automatically. Fort HP and waves are calibrated by `LevelForge` from the lane analysis — you don't set them.

### Add a sound
Write the recipe in `tools/soundforge/SFX.swift` (or `Music.swift`), run `tools/soundforge/build_and_run.sh`
(macOS, needs `swiftc`), then play it with `svc.sounds.play("name")` (UI) or `fb.sound("name", vol, rate)` (scene).
`SoundBank` loads every file in `res/raw` by name.

### Add a screen
Add a `Route` in `app/AppState.kt`, a branch in `ui/screens/Root.kt` (paths under `app/src/main/java/com/ngstudio/crowdrush/`), navigate with `state.go(route)`;
back is handled by `AppState.back()`. Call `state.engine.setActive(false)` on fully opaque screens (saves battery).

### Add a Profile field
See Ground rule 3. Example: `powerStock`, `cannon`, `ownedCannons` in `data/Profile.kt`.

### Firebase, analytics and notifications
* **Setup:** `app/google-services.json` (Firebase project `games-1d48d`) plus the `google-services` and Crashlytics
  Gradle plugins. Firebase BOM is pinned to **34.19.0**: 35.x is built with Kotlin 2.4 and does not compile with this
  project's Kotlin 2.2 — bump Kotlin first before moving to 35.x.
* **Analytics + Crashlytics:** only through `telemetry/Telemetry.kt` (never call Firebase from game code; never from
  `sim/`, `levels/`, `meta/`). Events: `screen_view` (route + home tab), `level_start`, `level_end` (success, stars,
  seconds, progress), `earn_virtual_currency`, `spend_virtual_currency`, `tutorial_complete`, `notification_open`,
  `notification_permission`, `notifications_setting`, `push_received`. Crash keys: `level`, `renderer`, `version`;
  each screen/level change is a Crashlytics breadcrumb. Add events to `Telemetry`, not inline.
* **Local reminders:** `notify/Reminders.kt`. Scheduled in `MainActivity.onStop` (daily gift +24 h, comeback +72 h,
  moved out of 21:00–10:00), cancelled in `onStart`, restored after reboot by `BootReceiver`. Inexact alarms, no
  exact-alarm permission.
* **Push:** `notify/PushService.kt` (FCM). Players are subscribed to topic **`all`** while the in-game Notifications
  switch is on. Send campaigns from Firebase console → Messaging, target topic `all` (or a test token). Background
  messages use the `news` channel and `ic_stat_notify` icon from the manifest meta-data.
* **Permission (Android 13+):** asked once on Home after the first finished level (`FirstNotificationPrompt`), or from
  the Settings → Notifications switch.
* **Device checks (debug builds):**
  ```bash
  adb shell setprop debug.firebase.analytics.app com.ngstudio.legionrush   # events show in Firebase DebugView
  adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ei notify_test 20   # test reminder in 20 s
  adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ez crash_test true  # test crash for Crashlytics
  adb logcat -s RushPush RushTelemetry FA   # FCM token (for "Send test message") and event log
  ```

### In-app updates and the exit dialog
* **Updates:** `app/Updater.kt` (Google Play In-App Updates). Checked on launch and on resume. Play Console update
  priority ≥ 4, or an update ignored for 7+ days → Play's full-screen *immediate* flow. Otherwise *flexible*: in-game
  `UpdateAvailable` popup (UPDATE / LATER; LATER hides that version for 2 days) → background download →
  `UpdateReady` popup (RESTART). Update popups only show on Home when no other popup is open (`pendingUpdatePopup`).
  Only works for installs from Google Play (internal testing track is enough). Debug builds can simulate the
  flexible flow on a sideloaded APK:
  ```bash
  adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ez update_test true
  ```
* **Exit dialog:** Back on the root screen (Home) opens `Popup.Exit` (KEEP PLAYING / EXIT) instead of closing the
  game. Back in a battle still pauses; Back on any other screen still goes back.

### Plug in real ads
Implement `AdGateway` (`canShowRewarded`, `showRewarded(placement, onResult)`) for AdMob/AppLovin, choose it in
`Services.ads` for release, add the `INTERNET` permission, update the privacy policy and the Play Data Safety form.
Placements already in use: `unlock_level`, `unlock_item`, `triple_coins`, `revive`.

---

## Difficulty & balance tuning

| Knob | Where | Effect |
|---|---|---|
| Curve `D(level)` | `DifficultyScript.base`, `SAW`, `STARTER` | overall hardness; saw = harder ×3, bonus, harder ×4, boss |
| Enemy pressure | `DifficultyScript.enemyPressure` | share of the player's multiplied army the waves absorb (0.36 → 0.86) |
| Wave sizing | `LevelForge.waves` | `effGain` clamp 4.5–7, −10 % per bumper/sweeper/saw/goo |
| Fort HP | `LevelForge.calibratedHp`, `DifficultyScript.stageTargetSeconds`, `hpFactor` | how long a stage lasts |
| Levels 1–10 | `StarterLevels` (`TUTORIAL_GUARD_LAST = 4`, `TOUGH` table for 6–10) | tutorial vs first real fights |
| Shield refill | `Arena.STAGE_SHIELD_REFILL` (0.3) | breather between stages |
| Spawn rate | `Arena.spawnEnemies` (30 Grumps/s) | how fast a wave pours out |
| Player strength | `Balance` upgrade formulas, `PowerCurve` | what a typical player has at level L |
| Warlord levels | `DifficultyScript.hasWarlord` (x8 from 18, also x3 from 300) | where the enemy commander appears (last stage) |
| Warlord strength | `LevelForge.WARLORD_*`, `Arena.WARLORD_FORT_MUL` | armour (× typical troop power), HP (kill seconds), slam/pound (× typical shield), escort pressure, fort protection |

**Tuning loop.** Change a knob, then run the calibration tests with output and read the tables:

```bash
./gradlew :app:testDebugUnitTest --tests '*EarlyCurveTest' --tests '*CalibrationTest' -i | grep -E "^ +L[0-9]+|BAND"
```

Current targets (bot win rates): levels 1–4 won by everyone; from 8 a player who never aims loses; levels 11–50
≈ 85–95 % for decent players; 51–800 ≈ 55–75 %; skilled ≥ 65 % everywhere. `StarterWinTest` enforces the early
rules (tutorial wins, skilled wins 6–10, naive loses ≥ 2 of 6–10).

**Warlord.** An armoured enemy commander leads the last stage of every warlord level. Every troop hit loses
`armor` (min 12 % gets through) so **Troop Power** and **Fire Rate** decide the fight; his escort replaces the
normal waves (**Starting Squad** holds it); he slams then pounds the shield at the base (**Base Shield** buys time);
while he lives the fort takes 35 % damage. `WarlordTest` keeps it "hard, not impossible" (casual bot, 17 levels from
18 to 4008: under-upgraded 9, typical 12, upgraded +5 levels 15, same levels without him 17; skilled upgraded 17/17):

```bash
./gradlew :app:testDebugUnitTest --tests '*WarlordTest' -i | grep WARLORD
adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ei level 308 --ei stage 99   # debug: last stage, Warlord at once
```

---

## Testing

```bash
./gradlew :app:testDebugUnitTest
```

About 2 minutes. Reports: `app/build/reports/tests/testDebugUnitTest/index.html`.

| Test | Asserts? | What |
|---|---|---|
| `StarterWinTest` | yes | tutorial levels winnable; 6–10 are real fights; every firing pattern wins early levels; all 5,000 levels generate |
| `ArmoryTest` | yes | firepower fairness, each pattern's shot rate, hero charge parity, powers (freeze, airstrike lands 4 missiles, repair, frenzy), all heroes in real levels, economy, old saves load |
| `ModelBudgetTest` | yes | every troop/Grump/hero/vehicle mesh builds, triangle budgets, valid limb codes, fleet rules |
| `WorldsTest` | yes | 520 unique worlds, valid colours, stable random world per level, 64 paints |
| `EarlyCurveTest`, `CalibrationTest`, `QuickSimTest` | print only | difficulty tables for tuning (run with `-i`) |

Device checks are manual (see below). Record findings in [docs/BUG_LIST.md](docs/BUG_LIST.md).

---

## Debugging & device workflow

**Debug-build features**
- Start straight into a level (also unlocks it):
  ```bash
  adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ei level 26
  ```
- Settings → *Debug tools*: +10K coins, +500 gems, unlock next 50 levels, reset progress.
- Every locked item (levels, vehicles, paints, squads, trails, heroes, upgrade levels, power stock) has a violet
  **FREE** button → simulated 3-second rewarded ad (`Popup.AdUnlock`, `SimulatedAdOverlay`).

**Logs**
- `RushPerf` (debug only, every 2 s): `fps=… jellies=… grumps=… particles=…`.
- `RushEngine: frame failed` — exceptions inside a GL frame are **caught and logged**, not crashed. If the
  playground looks frozen or empty, check this first:
  ```bash
  adb logcat -s RushEngine RushPerf AndroidRuntime
  ```

**Save file** (`files/profile.json`, plus `profile.bak`). Back it up before `pm clear` or experiments:
```bash
adb exec-out run-as com.ngstudio.legionrush cat files/profile.json > profile_backup.json
```
```bash
adb shell "run-as com.ngstudio.legionrush sh -c 'cat > files/profile.json'" < profile_backup.json
```
Force-stop the app before writing, otherwise it overwrites the file on its next save.

**Screenshots / input**
- `adb exec-out screencap -p > shot.png`
- Hold-fire from a script: `adb shell input motionevent DOWN 360 1150`, `MOVE x 1150`, `UP 360 1150`
  (`input swipe` cannot hold long enough).
- The reference device sleeps after ~20 min; keep it awake with `adb shell input keyevent KEYCODE_WAKEUP`.

**Soak test** (15 min of auto-play, memory/fps/crash logs):
```bash
tools/qa/soak_test.sh 15 26 ./soak-out
```
Last result (25 Nov 2026, Realme): 0 crashes, memory flat at ~250 MB PSS, median 58 fps.

---

## Performance budget

| Item | Target / current |
|---|---|
| Frame rate | 60 fps typical, ≥ 50 at peak crowd (Realme: 59 fps at 300 troops, 56 min) |
| Memory | ~250–325 MB PSS during play |
| APK | debug ~26 MB, release ~13 MB |
| Crowd caps | `Arena.MAX_JELLIES` 1500, `MAX_GRUMPS` 900; above `SOFT_CAP` gate multiplies merge into giants |
| LOD | near troops: hi mesh (~730 tris); mid: lo (~300); far in huge crowds: mini (~100) |
| Scenery | static mesh split into 14 m z-chunks; only chunks near the camera are drawn |
| Quality | Settings → Graphics Auto/Low/High. Low = compact dressing, half particles, earlier LOD. Auto picks Low if the last level averaged < 50 fps |

---

## Release checklist

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
2. **Signing:** release currently uses the *debug* keystore (`signingConfig = signingConfigs.getByName("debug")`).
   Replace with the upload keystore before publishing; never commit the keystore or passwords.
3. `./gradlew :app:assembleRelease` (R8 minified). Keep the rule in `app/src/main/keepRules/rules.keep`
   (`-keeppackagenames kotlin.**,kotlinx.**`) — without it the app crashes on launch.
4. Install the release APK and smoke-test: launch, Armory (no FREE buttons), play a level, no `FATAL` in logcat.
5. **Legal pages / website:** `assets/legal/` is both the in-app Privacy Policy and Terms & Conditions and the
   website (NG Studio badge; NGENDEV TECHNOLABS LLP / NGD Technolab, Rajkot, store.ngdtechnolab@gmail.com,
   same developer details as Paper Clash). Upload the whole folder
   (`index.html`, `privacy_policy.html`, `terms_conditions.html`, `legal.css`, `fonts/`, the two logos) and put
   the `privacy_policy.html` URL in Play Console. If the package changes, update the Play link in `index.html`.
6. **Play Data Safety:** the game now collects app interactions, crash logs, diagnostics and device IDs (Firebase
   Analytics/Crashlytics/FCM). Declare them, and keep `assets/legal/privacy_policy.html` in step. The advertising
   ID is **not** collected (AD_ID permissions removed, `google_analytics_adid_collection_enabled=false`).
7. Store art lives in `docs/store/`: `icon_512.png` is the current icon; the feature graphic is still the old jelly look.

**App icon.** The launcher and Play icon come from one square image (the king leading his legion). Every size is
cut from it: `mipmap-*/ic_launcher_foreground.png` (108dp adaptive layer, art at 78dp with a blurred bleed so every
launcher mask shows the whole scene, on a `brand_night` background), `mipmap-*/ic_launcher.png` /
`ic_launcher_round.png` (rounded-square and round legacy icons) and `docs/store/icon_512.png`. There is no
monochrome layer on purpose, so Android 13 themed-icon launchers keep the colour art. The status-bar
notification icon stays the white trooper silhouette (`drawable/ic_stat_notify.xml`); Android requires a
single-colour icon there. The Android 12+ launch screen shows the VS emblem (`drawable/splash_emblem.xml`), not the icon.

---

## Known issues & next steps

- **Feature graphic** `docs/store/feature_graphic.png` still shows the old "Jelly Legion" name and jelly look —
  regenerate it for *Legion Rush: Crowd Army War* (the store icon is current). (App label, logo, Settings, share text and legal pages are renamed.)
- **Dead code:** `Tab.THEMES` / `ThemesTab` and the `Profile.theme` override (worlds are random per level now).
- **Ads:** only the debug simulation exists.
- **Performance:** 1,000+ troop moments were 38–43 fps before the mini LOD; not re-measured after it.
- Calibration tests print tables but don't fail on regressions — consider turning the band targets into assertions.
- Full open list and history: [docs/BUG_LIST.md](docs/BUG_LIST.md).

---

## Docs index

| File | What |
|---|---|
| [README.md](README.md) | this handbook |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | engine, render pipeline, data formats, simulation details |
| [docs/PLAYGROUND_SPEC.md](docs/PLAYGROUND_SPEC.md) | battle-screen design spec (camera, citadel, gates, effects, HUD) |
| [docs/BUG_LIST.md](docs/BUG_LIST.md) | bug & polish log with root causes, soak test results, open items |
| [docs/MASTER_PLAN.md](docs/MASTER_PLAN.md) | original v1 plan (historic; see its status note) |
| [docs/OVERHAUL_PLAN.md](docs/OVERHAUL_PLAN.md) | Godot graphics overhaul, rival factions, Commander briefings, polish rounds |
| [docs/GODOT_RENDERER.md](docs/GODOT_RENDERER.md) | how the Godot render backend works, conventions, debugging |
| `docs/screens/` | device screenshots of each pass |
| `docs/store/` | store icon (current) and feature graphic (outdated) |
