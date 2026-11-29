# CrowdRush — Godot graphics overhaul, rival factions & polish plan

> The single working script for the overhaul requested on 29 Nov 2026.
> Round 1 = build it, Round 2 = polish everything + UI fixes, Round 3 = bug fixing, UI fixing, smoother play.
> Test device: **Realme RMX5313 only** (Unisoc UMS9230E, Mali-G57 **MP1**, 720×1600, 60/90 Hz, Android 16).

## Status (29 Nov 2026)
| Item | State |
|---|---|
| Godot 4.7.2 render backend (default), Classic fallback, Settings → 3D Engine | ✅ battle 55–60 fps on the Realme (classic 53–59) |
| Graphics: bright daylight battlefields + readability guard, faction castles, directional blob shadows, MSAA on High, **Ultra** = Godot real-time shadows (powerful phones) | ✅ |
| Dark / neon level looks removed (user request) | ✅ `WorldsTest.everyWorldKeepsThePlaygroundReadable` |
| 10 rival factions with distinct citadels (`world/Citadels.kt`: own keep silhouette, towers, gate, curtain wall) + troop look, intro briefings, VS loading card, rival chip on Home, victory card names the rival | ✅ `FactionsTest`, `ModelBudgetTest` |
| Commander narrator redesign (portrait badge, typewriter speech card, onboarding + battle + results) | ✅ |
| UI fixes: daily gift no longer re-opens on every return to Home, onboarding rival page, scroll hints on chip rows | ✅ |
| Ultra (Godot real-time shadows) | ⚠️ works; ~30 fps on the Realme; shadow look not tuned |
| Release build (R8 + Godot) smoke test on the Realme | ✅ |
| Open: brand name still "Jelly Legion" (logo, app name, store art) — needs a product decision | ⏳ |

§1.1 decision update: Godot's own lights are not used by default (a shadowed light makes the Compatibility
renderer draw every lit object twice). Models are lit in-shader (single pass); Godot lights + shadows are the
opt-in **Ultra** setting. Details: [GODOT_RENDERER.md](GODOT_RENDERER.md).

---

## 0. What was asked

| # | Request | Where it is handled |
|---|---|---|
| 1 | Add the **Godot engine** for higher-quality graphics | §2, §3 |
| 2 | High-quality graphics across the whole app | §3 (battle + home diorama), §6 (UI) |
| 3 | Opponents must have **different castles and troops** (with market analysis) | §4 |
| 4 | The story soldier that tells the story with messages looks bad → fix | §5 |
| 5 | Improve and keep polishing the UI | §6 |
| 6 | Round 2: polish everything, UI fixing | §7 |
| 7 | Round 3: bug fixing, UI fixing, polish, smoother gameplay | §8 |

---

## 1. Findings that shape the plan

### 1.1 Godot on the Realme (measured, 600 animated units, Godot 4.7.2 lab in `app/src/debug/.../lab`)

| Configuration | FPS |
|---|---|
| Vulkan "Mobile" renderer, procedural sky, shadows, glow, MSAA 2× | 18–28 |
| OpenGL "Compatibility" renderer, same | 18–20 |
| Compatibility, **plain background**, no fog/tonemap/glow, real-time shadows | **60** |
| + MSAA 2× | 57–58 |
| + Godot ACES tonemap pass | 49–50 |
| + Godot environment fog | 45–46 |
| + Godot glow (bloom) | 37 |
| Vulkan Mobile renderer, same scene | ~10 fps lower than Compatibility everywhere |

**Decision:** Godot 4.7.2 **Compatibility (OpenGL ES 3) renderer**. Real-time directional shadows (PCF soft),
MSAA 2× on High, Godot's lighting pipeline with our own stylised light model. Fog, colour grading and "bloom"
are done inside our own shaders / additive glow sprites (cheap) instead of Godot's post-processing passes.
The background is a cheap gradient sky shader (never `ProceduralSkyMaterial`, never sky-based ambient).

### 1.2 Market analysis — opponents (sources at the end)
* **Repetition is the main enemy of long single-player campaigns**; after ~100 levels retention leans on
  *visual variety* — e.g. a three-faction setup (humans, mages, undead) with levels dressed to fit each faction
  (Azur Games, midcore battler PvE).
* **Boss fights move retention**: Azur reports a significant long-term effect; Spinner Merge cut churn on boss
  levels, +8 % playtime, D4 9 % → 10 %.
* Genre leaders: Mob Control (20 M+ MAU) — bases at key points, giants from a gauge, many gate types; a common
  store-review complaint is *"lack of variety in the levels which recycle endlessly"*. Count Masters — rival
  crowds, a King boss and claiming the castle.
* Varied enemies with distinct identities increase replay value (GameAnalytics, tower-defense metrics).

**Takeaway for CrowdRush:** today every level shows the same violet Grumps and the same purple citadel.
Give every opponent a **faction identity** (castle silhouette + materials + banner + troop look + name),
rotate factions so neighbouring levels never repeat, theme factions to the world they live in, and give each
faction its own boss look. Keep gameplay rules identical (balance stays calibrated by the bot tests).

---

## 2. Architecture: Godot as the render backend (hybrid)

```
Compose UI (main thread)  ── unchanged screens, HUD, popups
     │ queueEvent { }                         ▲ HudState / cues (unchanged)
     ▼                                        │
Godot (GL thread, main loop)  ── godot/render/game.gd  ──calls──►  RushBridge (Kotlin GodotPlugin)
     ▲  draws MultiMeshes, meshes, sky,                                 │ frame(): runs RushEngine.frame(dt)
     │  shadows, materials (ported shaders)                             ▼
     └──────────── frame packet (header + per-command float arrays) ── ArenaScene / DioramaScene (unchanged logic)
```

* **Game logic stays in Kotlin.** `Arena`, levels, meta, `ArenaScene` update/effects/camera are unchanged.
  Unit tests keep running on the JVM.
* **Seam = the old GL wrappers.** In Godot mode `GpuMesh` registers mesh data instead of creating VBOs,
  `InstanceBatch.draw()` / `StaticDraw.draw()` / `RenderKit.draw*()` *record* a command (mesh id, material
  state, instance data converted to Godot's MultiMesh layout). No GL call is ever made from Kotlin in Godot mode.
* **One thread.** GDScript `_process` calls `RushBridge.frame()`, which runs queued UI events, ticks the scene
  and records the frame on Godot's main loop thread — the same single-thread rule the GL thread had.
* **Data path.** Meshes are sent once as `byte[]` streams (`PackedByteArray.to_vector3_array()` etc.);
  instances every frame as `float[]` in MultiMesh layout (transform 12 + colour 4 + custom 4). Vertex colour goes
  in `CUSTOM0` so the instance colour (tint) is not multiplied into it.
* **Shaders ported to Godot shading language:** lit (toon ramp + shadows via `light()`, run/march limb
  animation, sway, pulse, wobble, rim, ink edge, flash, emissive, fog), ground patterns (11), flat decals,
  particles, text glyphs, sky.
* **Fallback.** The legacy GLES renderer stays as *Classic* (Settings → Graphics). If Godot fails to start,
  the app switches to Classic automatically. Debug lab activity stays for benchmarks.
* **Packaging.** `godot/` is an extra assets source dir (Godot reads `res://` from APK assets); arm64-v8a only;
  release APK grows by ~25 MB (Godot native library).

## 3. Graphics upgrade (Round 1)

| Area | Upgrade |
|---|---|
| Lighting | Godot directional sun with soft PCF shadows (units, castles, gates, vehicle, scenery); stylised 3-band toon ramp with shadow-aware terminator; hemisphere ambient; spec + fresnel rim; ink edge |
| Anti-aliasing | MSAA 2× (High), off (Low) |
| Materials | per-batch gloss / sss / edge / alpha as instance uniforms; glassy gate panels, glossy bumpers, painted metal vehicles |
| Atmosphere | distance fog in-shader, gradient sky with sun glow + stars, ambient particles (unchanged) |
| Models | higher-segment lathes/tori on hero assets, bevelled castle blocks, new faction castles (§4) |
| Ground | the 11 procedural patterns ported (sand ripples, water foam & glints, lava, neon…) and receiving shadows |
| FX | particles / decals / text ported 1:1 (additive + alpha), glow sprites as cheap bloom |
| Quality levels | Low: no shadows from crowds, no MSAA, compact dressing; High: everything. Auto drops to Low under 50 fps |
| Home | the diorama uses the same renderer (shadows, sky) |

## 4. Rival factions (Round 1)

Pure-Kotlin `levels/Factions.kt` (deterministic, not persisted → no save impact):
`Factions.forLevel(L)` picks a faction from the level's world theme + level number; neighbours never repeat.

| Faction (player-facing) | Castle architecture | Troops | Palette |
|---|---|---|---|
| Grump Legion (original) | violet keep, round towers, pink glow | violet Grumps, horned helmets | violet / pink |
| Iron Crowns | grey stone keep, square crenellated towers, red banners | knights with plumed helms | steel / crimson |
| Frost Clan | ice-blue fortress, spires with snow caps, crystal gate | hooded raiders with fur | ice / navy |
| Sand Sultans | sandstone citadel, onion domes, gold trims | turbaned guards | sand / teal / gold |
| Ember Horde | black basalt fort, spiked towers, lava cracks | horned brutes with glowing eyes | basalt / orange |
| Jade Dynasty | tiered pagoda keep, curved roofs | lacquer-armoured soldiers with kasa hats | jade / red / gold |
| Bone Raiders | skull-faced gate, bone spikes, crooked towers | skeletal raiders | bone / green |
| Neon Syndicate | sci-fi bunker, antenna towers, neon strips | visored troopers | graphite / cyan / magenta |
| Pirate Brethren | timber stockade fort, crow's nest towers | bandana pirates | wood / red / white |
| Candy Kingdom | frosted-cake castle, lollipop towers | gingerbread soldiers | pink / mint / cream |

Each faction defines: castle keep/tower/gate/flag meshes, wall colours for the static curtain wall and debris,
troop body colour + head gear, brute & armored tint, glow colour, banner emblem, and a display name.
The HUD target bar shows the faction name/emblem, the loading screen says "VS <faction>", and the first time
a faction appears a "New rival!" card is shown. Bosses use the faction palette.

## 5. Story / narrator redesign (Round 1)

Current: a flat vector "Commander" doodle beside a plain bubble, auto-closing after 5.2 s.
New **Commander briefing card**: framed portrait (redrawn, higher-detail Commander with helmet shine, medals,
rim light), name plate "COMMANDER", speech panel with a pointer, **typewriter text**, keyword highlights
(×3, Gold gates…), tap to finish / tap to close, progress pips, soft slide-in from the side, never covers the
cannon (sits above the power rack). Same style reused on onboarding and level-start rival intros.

## 6. UI polish (Round 1 → continuous)

* Rename visible "Jelly Legion" branding → keep package; title "CROWD RUSH" with soldier styling.
* Loading screen: VS card (your squad vs rival faction), world name, tips.
* HUD: faction emblem on the citadel bar, clearer stage dots, consistent outlines, 48 dp touch targets.
* Popups: consistent ribbons, button press feedback, no clipped text at 320 dpi.
* Settings: Graphics engine (Godot HQ / Classic), quality (Auto/Low/High) explained.

## 7. Round 2 — polish everything
Visual pass on every screen (Home, Armory, Workshop, Missions, Levels, Map, Settings, dialogs, HUD, victory,
defeat), animation timing, text sizes, colour consistency, empty/edge states, 3D tuning per world (shadow
strength, fog, colours), sound/haptic coverage of new UI.

## 8. Round 3 — bug fixing & smooth play
Soak test on the Realme (frame time, memory, crashes), stutter hunt (shader warm-up on level start, GC),
input latency, stage transitions, pause/resume/background, popups during play, low-quality path, Classic
fallback, release build (R8 keep rules for Godot plugin methods), log every fix in `docs/BUG_LIST.md`.

## 9. Test protocol
* Only the Realme RMX5313 (wireless adb). A background loop wakes it every 14 min (`KEYCODE_WAKEUP` + a harmless key).
* Save backed up before installs: `build/profile_backup_realme_2026-11-29.json`.
* Every round: `./gradlew :app:testDebugUnitTest`, install, play levels 1, 3, 6, 10, 26, a boss and a bonus level,
  read `adb logcat -s RushEngine RushPerf godot AndroidRuntime`, screenshots in `docs/screens/`.
* Performance gates: ≥ 55 fps median in battle on High with ≤ 300 troops, no frame > 50 ms after warm-up.

## 10. Risks
| Risk | Mitigation |
|---|---|
| Weak GPU (Mali-G57 MP1) | Compatibility renderer, no Godot post passes, LOD kept, quality Auto |
| APK +25 MB, Godot boot ~1–2 s | splash covers boot; arm64 only |
| Shader compile hitches | warm-up pass at boot (draw every material once off-screen) |
| Godot init failure on some phones | automatic fallback to the Classic renderer |
| Precision of instance data | Compatibility stores MultiMesh colour/custom as 16-bit: keep packed values small |

### Sources (market analysis)
- [Azur Games — Increasing long-term retention in a midcore battler with PvE](https://azurgames.com/blog/increasing-long-term-retention-in-a-midcore-battler-with-pve)
- [Pocketgamer.biz — Spinner Merge live ops](https://www.pocketgamer.biz/spinner-merge-live-ops-how-sunday-is-driving-the-game-straight-to-ten-million-downloads)
- [Pocketgamer.biz — Building Kingdom Clash](https://www.pocketgamer.biz/building-kingdom-clash-a-game-designers-perspective-on-a-five-year-project/)
- [MAF — Mob Control analysis](https://maf.ad/en/blog/mob-control-analysis-hybrid-casual/)
- [Adrian Crook — Economies in Crowd City and Mob Control](https://adriancrook.com/?p=3633)
- [GameAnalytics — Metrics behind successful tower defense games](https://gameanalytics.com/blog/metrics-behind-successful-tower-defense-games/)
- [Gamezebo — Mob Control strategy guide](https://www.gamezebo.com/2021/07/03/mob-control-strategy-guide-take-control-with-these-hints-tips-and-cheats/)
- [Mob Control on the App Store](https://apps.apple.com/us/app/id1562817072)
- [Count Masters on the App Store](https://apps.apple.com/app/id1568245971)
