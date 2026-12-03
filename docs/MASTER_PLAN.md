# Jelly Legion: Crowd Rush — Master Build Plan (single phase)

> **Historic document (v1 plan, 24 Nov 2026).** It was built, then re-themed. Where it disagrees with the code,
> the code and the [README](../README.md) win. Main changes since this plan:
> jellies → soldier troops (gold) vs violet Grumps · dark UI · 50 attack vehicles instead of 12 blaster skins
> (+64 paints) · 8 heroes and 4 power-ups · 520 random worlds (one per level; the Worlds tab was removed) ·
> tutorial guard only on levels 1–4, real difficulty from level 5 · Grump Citadel enemy base.
> Current docs: [README](../README.md), [ARCHITECTURE](ARCHITECTURE.md), [PLAYGROUND_SPEC](PLAYGROUND_SPEC.md), [BUG_LIST](BUG_LIST.md).
> Working package: `com.ngstudio.crowdrush` (Kotlin namespace). Play package since 3 Dec 2026: `com.ngstudio.legionrush`. Level count: **5,000**.

---

## 0. Decisions you approve with this plan

| # | Decision | My recommendation |
|---|----------|-------------------|
| 1 | Store title | **"Jelly Legion: Crowd Rush"**. Plain "Crowd Rush" is already used by several store listings, so a bare name is weak for search and trademark. The package name stays the same. |
| 2 | Engine | **Kotlin + our own OpenGL ES 3.0 3D engine + Jetpack Compose UI.** Unity/Godot aren't installed here, and this keeps the APK small (~30 MB against the reference's ~285 MB) and fast on your Mali-G57. |
| 3 | Assets | **100% original.** 3D models are built in code, sound is synthesized by our own tools, levels come from our own generator. Nothing is taken from the reference APK. |
| 4 | Fonts | Download **Lilita One** + **Fredoka** (SIL Open Font License) from the official `google/fonts` GitHub repo, ~400 KB total. |
| 5 | Audience | **13+** for now. Targeting kids triggers Google's Families policy, which restricts ad SDKs later. |
| 6 | Legal pages | Terms/Privacy HTML ship with placeholders `[DEVELOPER NAME]` and `[SUPPORT EMAIL]` for you to fill in. I won't invent your contact details. |

---

## 1. Research findings

### 1.1 Live play on your Realme (reference app v3.25.4)
I played two levels on the device by driving touches over adb (30+ screenshots). What the core loop actually does:
- **Launcher on a horizontal rail** at the bottom. Dragging is **relative** (finger delta moves the cannon, and sensitivity is high). Holding fires a continuous stream of units.
- **Gates**: flat glowing panels (`x2`, `x3`, `x10`, `x12`). Each unit multiplies once per gate. Gates are stacked vertically so a lane can chain them.
- **Level geometry**: angled walls deflect the crowd. **Pipes** carry units to a far gate. **Numbered blocker crates** (50 → 39…) soak units, then open a high multiplier.
- **Enemy base** with HP shown as "15.0K". It periodically sends **red waves** down the track that annihilate 1:1 with your units.
- **Charge meter** beside the cannon fills while firing. At full it reads "RELEASE!" and launches a **champion** (big, high-HP unit).
- **Multi-stage levels**: destroying a base rolls the cannon forward to the next stage, and the cannon upgrades (single → triple barrel) between stages.
- **Gems** drop from base damage. A mascot gives tutorial hints ("Don't let enemies reach your cannon!").
- Weak points I saw: enemy waves feel random, the lose condition is unclear (enemies vanished without a fail screen), and the screen gets cluttered when both crowds overlap.

### 1.2 APK teardown (technical study only, no files reused)
- **Engine**: Unity 6 (6000.3.21f1), IL2CPP, about 285 MB installed (140 MB of game code alone).
- **Crowd tech**: Unity DOTS (Entities + Burst + Unity Physics). Thousands of units are simulated as data arrays, not objects. **We do the same in Kotlin with flat float arrays.**
- **Look**: toon-shaded (Toony Colors Pro), tweened UI animation, scripted camera rig, rich haptics (Nice Vibrations).
- **Ads/analytics**: AppLovin MAX with Pangle, Meta Audience Network and AdMob, plus Adjust, Firebase, OneSignal, and a Nakama backend for online modes.
- **Feature systems** (from class names): card-based upgrades ("Armory"), champions with ultimates, Boss Fight / Boss Clash, Castle Raid with shields and traps, Seasons and a Season Pass, win streaks, missions, piggy bank, clans, leaderboards, PvP versus AI cannons, a "flow difficulty" system that adapts to win/lose streaks, and level types (normal / bonus / boss / exotic / lucky battle) built from **chunks**.

### 1.3 Market and player pain points
- The genre has moved from pure hypercasual to **hybrid-casual**: a casual core loop plus a light meta layer (upgrades, collections, daily systems, passes). Daily streaks that escalate work better than flat login gifts.
- The reference's **#1 complaint is ads**: forced ads after every round, power-ups gated behind ads, and "no ads" purchases that don't work. Next come **crashes and lost progress**, **pay-to-win grind** later on, and difficulty that is **flat, then spiky**.
- **Our angle**: offline-first, no forced interstitials in early levels, rewarded ads only (added later), a clear and readable difficulty curve, a small APK, and smooth play on budget phones.

### 1.4 What we keep and what we change
| Genre mechanic (fair to use) | Our original version |
|---|---|
| Cannon on a rail | **Gumball Blaster**: a candy-machine launcher whose glass dome visibly drains and refills with jellies |
| Stickman units | **Jellies**: glossy gummy creatures with eyes, wobble physics and squash-and-stretch |
| Red enemy units | **Grumplings**: coral-orange grumpy blobs with eyebrows |
| Enemy base | **Grump Fort**: a cartoon fortress that cracks, wobbles and collapses in pieces |
| Flat gate panels | **Power Hoops**: floating neon arch portals with holographic numbers |
| Champion | **Heroes**: five collectible super-jellies, each with its own ability |
| — (new) | Pinball bumpers, combo/Fever mode, 3-star rating, world map, bonus "Sugar Rush" levels, Grump Gates that buff enemies unless you pop them |

---

## 2. Game identity

- **Fantasy**: "Lead a bouncing army of jellies, multiply them through Power Hoops, and pop the Grumps' forts."
- **Palette**: player jellies are **mint-cyan (#2FE6C8)** with a pearly highlight, enemies are **coral (#FF6B4A)**, UI is royal purple with gold accents. This is deliberately *not* the genre's usual blue-vs-red.
- **Tone**: bright, bouncy and cute. Units *pop* into droplets instead of dying, which keeps the content rating at Everyone/PEGI 3.
- **Mascot**: **Professor Wobble**, a jelly in round glasses who gives tips, presents rewards and reacts to wins and losses.

---

## 3. Core gameplay

### 3.1 Controls
- Hold anywhere to fire. Drag horizontally to move the Blaster (relative drag, sensitivity setting 0.6–1.6×). Release to stop.
- When the Hero meter is full, a glowing **HERO** button pops up beside the Blaster. Tap it (or double-tap the screen) to launch.

### 3.2 Units and combat
| Unit | HP | Speed | Notes |
|---|---|---|---|
| Jelly | 1 × power | 6 m/s | Base fire rate 6/s (upgradeable to 14/s) |
| Grumpling | 1 | 2.2 m/s | Comes in waves from the fort |
| Brute (enemy giant) | 20 × level power | 1.4 m/s | Knocks jellies aside |
| Hero | 40–200 | 4 m/s | See heroes below |

Contact resolves 1:1 (HP subtracts). A jelly that reaches the fort deals damage equal to its power, then pops. Visible crowds are capped at **~900 instanced jellies**. Above that, jellies merge into **"Big Jellies"** worth 10 each, so the count stays exact and frame rate stays stable.

### 3.3 Power Hoops (gates)
| Hoop | Effect | First appears |
|---|---|---|
| **×N** (cyan) | Each passing jelly becomes N | L1 |
| **+N Burst** (blue crate-hoop) | Releases N jellies once, on first touch | L4 |
| **Moving hoop** | Slides left/right | L7 |
| **÷N** (red) | Only 1 of every N passes | L8 (avoidable) |
| **−N Toll** (red) | Eats N jellies, then shuts | L13 |
| **Slot hoop** (new) | Cycles values (×2 → ×5 → ÷2) every 0.8 s | L16 |
| **Locked hoop** | Has an HP shield; break it to reveal ×10 | L18 |
| **Mega hoop** (new) | Fuses 10 jellies into one Big Jelly (stronger against brutes) | L24 |
| **Grump Gate** (enemy-coloured, new) | Multiplies *enemies* that pass through it, unless you shoot it down first | L35 |

Each jelly carries a bitmask of the hoops it has used, so it can use each hoop only once.

### 3.4 Playfield objects
Angled walls and **pinball bumpers** (bounce and combo, new), **tunnel pipes**, numbered **blocker crates**, spinning **sweepers**, **fans** (sideways wind), **conveyor strips**, **saw rails**, **sticky goo pools** (slow), **trampolines** (jump a wall), **mini Grump turrets** (shoot back, from L60).

### 3.5 Heroes (charge 40 shots base, upgrade down to 18)
1. **Gummo** (tank): HP 60, plows through crowds. Unlocked at L6.
2. **Popper** (bomber): explodes on contact for area damage of 30.
3. **Twinzy** (splitter): every hoop splits it into mini-heroes.
4. **Mags** (magnet): pulls nearby jellies in and gives them +1 power.
5. **Brrr** (freezer): freezes enemies within 3 m for 2 s.

Heroes 2–5 unlock in the Armory with coins or gems. Each hero has 10 upgrade levels.

### 3.6 Win, lose and stars
- **Win**: destroy every stage's fort (or the boss).
- **Lose**: the Blaster's **Bubble Shield** (30 HP base, upgradeable) reaches 0. Each grumpling reaching the rail deals 1, a brute deals 10. The shield shows as a bubble dome with a % bar that cracks visibly.
- **Stars**: 3★ if shield ≥ 70% and the stage is under par time, 2★ if shield ≥ 35%, otherwise 1★. Stars unlock themes and milestone chests.
- **Combo / Fever (new)**: hoop passes and bumper hits fill a Fever bar. Fever turns jellies rainbow with 2× power for 5 s.

### 3.7 Level structure
- 1–4 **stages** per level. After each fort falls, the Blaster rolls forward through a short camera fly-through, and the next stage has new hoops.
- **Every 5th level** (5, 15, 25…): **Sugar Rush** bonus level. No enemies, 20 s of firing into a coin vault.
- **Every 10th level**: **Boss level**. A boss walks toward you with a phased HP bar (stomp shockwaves, minion calls, a shielded phase). Ten original bosses rotate per world: Bubblegum Golem, Frost Yeti, Lava Crab, Robo Rex, Mushroom Ogre, Toy Titan, Cloud Kraken, Moon Mech, Jungle Totem, Neon Dragon.

---

## 4. 5,000 levels and the difficulty script

### 4.1 How the levels are made
- **Levels 1–10 are hand-designed** (table 4.4) with **Tutorial Guard**: the shield can't drop below 1 and enemy waves pause if you fall behind, so **every player wins levels 1–10**.
- **Levels 11–5,000 come from `LevelForge`**, a deterministic generator (same level on every device, every run), seeded per level number with a fixed-algorithm RNG:
  1. Compute difficulty **D(L)** (4.2).
  2. Choose a stage count, then fill each stage from a catalogue of **~50 hand-made chunk patterns** I'll design (lane splits, pipe detours, bumper fields, crate walls, slot-hoop alleys…). Patterns are mirrored and re-valued, which gives thousands of distinct layouts.
  3. Set fort HP, wave timing and size, brute chance, hoop values and obstacle count from D (4.3).
  4. Run the **solvability check**: build the lane graph, compute the best and average path multiplier, and estimate time-to-kill against enemy pressure. If the level is outside its target band, re-roll the variant (up to 16 tries), then fall back to a safe pattern.
- Consecutive levels never repeat the same pattern sequence. The world theme changes every **50 levels**: 10 themes × 10 colour variants (day / sunset / night…) gives 100 visually distinct worlds.

### 4.2 Difficulty curve D(L)
```
Levels 1–10   : hand-tuned D = 0.05 → 0.25, Tutorial Guard ON
Levels 11+    : B = floor((L-1)/10)                       // 10-level block index
                base(B) = 0.30 + 0.50·(1 − e^(−(B−1)/6))   // fast ramp right after level 10
                              + 0.20·(1 − e^(−(B−1)/120))  // slow climb all the way to 5,000
                saw[b]  = [0, .03, .06, .09, −.06(bonus), .10, .13, .16, .19, .26(boss)]
                D(L)    = base(B) + saw[(L−1) mod 10]
```
- The **jump after level 10** is deliberate: L10 is a guarded 0.25, and L11 starts at an unguarded 0.30, rising quickly to about 0.55 by L51 and 0.70 by L101.
- The **sawtooth** inside each block of 10 gives the classic "harder, harder, breather (bonus), harder, BOSS" rhythm, which keeps it fun rather than exhausting.

| Level | D | Stages | Wave every | Red hoops | Brute chance | Moving-hoop speed | Obstacles/stage | Best hoop |
|---|---|---|---|---|---|---|---|---|
| 1 | 0.05 | 1 | none | 0% | 0% | — | 0 | ×5 |
| 10 (boss) | 0.25 | 2 | 7.2 s | 0% | 0% | — | 1 | ×5 |
| 11 | 0.30 | 2 | 7.0 s | 2% | 0% | 0 | 1 | ×4 |
| 20 (boss) | 0.56 | 3 | 5.7 s | 16% | 13% | 0.47 | 2 | ×3 |
| 50 | 0.76 | 3 | 4.7 s | 26% | 23% | 0.83 | 3 | ×3 |
| 100 (boss) | 0.94 | 4 | 3.8 s | 35% | 32% | 1.15 | 4 | ×2 |
| 500 | 1.13 | 4 | 2.9 s | 40% | 35% | 1.49 | 5 | ×2 |
| 1,000 | 1.17 | 4 | 2.6 s | 40% | 35% | 1.57 | 5 | ×2 |
| 5,000 | 1.26 | 4 | 2.6 s | 40% | 35% | 1.62 | 5 | ×2 |

### 4.3 Parameter formulas (tuned by the validator)
- `fortHP(stage s) = 90 · P(L) · (1 + 6.5·D^1.35) · (1 + 0.25·s)`
- `waveSize = (3 + 22·D^1.4) · P(L)^0.85`, `waveInterval = max(2.6 s, 8.5 − 5·D)`
- `P(L)` is the **expected player power** at level L. It comes from an **economy simulation**: coin income per level versus upgrade costs, assuming a typical player buys upgrades. Forts scale with players who upgrade, so the game never becomes a wall, and players who skip upgrades feel the pressure.
- **Mastery tiers** keep late levels fresh after the numeric curve flattens. New elements are added at L150 (armoured grumplings), L250 (Grump Gates in pairs), L400 (turret nests), L600 (twin forts), L800 (boss double-phase), L1000+ (remix chunks with two mechanics combined), then every 500 levels.
- **Flow assist** (anti-frustration): after 2 losses in a row on the same level, D −0.05 per loss (maximum −0.15) until you win. A win clears it.

### 4.4 Hand-designed levels 1–10
| L | Stages | What it teaches | Fort HP | Enemies |
|---|---|---|---|---|
| 1 | 1 | Hold to fire, drag to aim. One wide ×2 hoop. | 60 | none |
| 2 | 1 | Choosing a lane: ×2 left, ×3 right | 120 | none |
| 3 | 1 | First grumplings: "Pop them before they reach you!" | 200 | 3 every 8 s |
| 4 | 2 | +20 Burst hoop, second stage roll-forward | 180 / 260 | 4 every 7 s |
| 5 | 1 | **Sugar Rush** bonus (coins) | — | none |
| 6 | 2 | **Hero** charge and launch (Gummo) | 300 / 380 | 5 every 7 s |
| 7 | 2 | Moving hoop and pinball bumpers | 320 / 420 | 5 every 6.5 s |
| 8 | 2 | First red ÷2 hoop (clearly avoidable) and a tunnel pipe | 360 / 480 | 6 every 6.5 s |
| 9 | 3 | First brute at stage 3 | 300 / 420 / 560 | 7 every 6 s |
| 10 | 2 + boss | **Bubblegum Golem** boss (Tutorial Guard on) | boss 1,500 | minions |

### 4.5 What "all levels perfect" means
I can't hand-play 5,000 levels, so quality is enforced by automated checks that run in `./gradlew test`:
- **All 5,000** levels must generate, be deterministic, have a valid lane graph, sit inside their difficulty band, and pass the solvability check.
- A **headless simulation bot** (the real game rules, no graphics, ~100× real time) fully plays levels 1–200 and every 25th level up to 5,000. Levels 1–10 must be won even by a naive bot that just holds fire in the centre. Target first-try win rates for a skilled bot: L11–50 ≈ 90%, L51–200 ≈ 75–85%, L200+ ≈ 60–75%, bosses ≈ 50–65%.
- On the Realme I hand-play levels 1–25 plus a sample of bosses and late levels.

---

## 5. Meta layer (offline, reasons to come back)

### 5.1 Currencies
- **Coins**: earned every level and spent on upgrades and most store items.
- **Gems**: from bosses, daily rewards, achievements and chests; used for premium skins and heroes.
- **Stars**: from level ratings; they unlock themes and star-milestone chests.

### 5.2 Upgrades ("Workshop")
Fire Rate, Starting Squad (free jellies at each stage start), Jelly Power, Hero Charge, Bubble Shield and Coin Bonus. Each has 30 levels with cost `base · 1.17^lvl`.

### 5.3 Store
- **Blasters**: 12 launcher skins (Gumball, Popcorn Cart, Rocket Pod, Ice-Cream Truck, Pirate Barrel, Robo Turret…).
- **Jelly skins**: 20 (colours, hats, faces).
- **Trails**: 10 (sparkle, bubbles, hearts, fire…).
- **Heroes**: the 5 from 3.5.
- **Daily Deals**: 3 rotating items at 30% off.
Purchases use coins or gems only. Real-money IAP can be added later if you want it.

### 5.4 Themes
Arena themes you can apply to every level, or leave on "Auto" to follow the world: **Candy Meadow, Frosty Peaks, Jungle Ruins, Lava Forge, Neon City, Mushroom Grove, Toy Factory, Cloud Kingdom, Moon Base, Pirate Cove.** Each one changes the track, props, sky, particles, music family and lighting. Themes unlock with stars or coins.

### 5.5 Daily systems
- **7-day escalating login calendar** (day 7 is a big chest).
- **Lucky Spin**: one free spin per day, plus a "watch ad" extra spin (simulated in debug).
- **3 daily quests**, e.g. "pop 500 grumplings" or "pass 30 ×3 hoops".
- **40 achievements**.
- **Chests** that open with a juicy reveal animation.

---

## 6. Screens and flow

```
App icon → System splash (Android 12+ API) → Animated splash (logo bounce, jelly rain, loading bar)
   → [first launch] Onboarding ×4 pages (NO skip) → Home
   → Home (bottom dock): Shop | Workshop | ▶ BATTLE (home) | Themes | Quests
       top bar: player level/avatar · coins · gems · ⚙ settings
       centre: live 3D diorama (Blaster + jellies idling in the current theme), big "PLAY · Level N" button,
               side buttons: World Map, Daily Reward, Lucky Spin, Chest
   → World Map (5,000 nodes on a winding path, grouped into 100 worlds, boss nodes bigger, stars shown)
   → Game (HUD: level, stage dots, fort HP, shield %, hero meter, fever bar, pause)
       → Pause (resume / restart / settings / home)
       → Victory (stars pop, coins count up, "×3 with ad" (debug: simulated), Next)
       → Defeat (encouragement, retry, "+shield revive with ad" (debug: simulated))
   → Settings: Music · Sound · Vibration · Graphics (Auto/Low/High) · Aim sensitivity ·
               Terms of Service · Privacy Policy · Rate us · Share · Version
       → Terms / Privacy: new screen with themed top bar, WebView loading
         assets/legal/terms.html & privacy.html (our own game-themed CSS)
```

- **Onboarding (no skip button)**: (1) "Your Jelly Legion awaits!" (2) "Pass through Power Hoops to multiply" (3) "Pop the Grumps & smash their Fort" (4) "Collect heroes, skins & worlds" → **Let's Go!** Each page has its own animated illustration. The Next button pulses, and back navigation is disabled on page 1. It is shown once, ever.
- **Level locking**
  - **Release and debug**: only Level 1 is unlocked at first install. Winning level N unlocks N+1.
  - **Debug only**: tapping any locked level opens a **"Watch Ad to Unlock"** dialog. "Watch Ad" plays a simulated 3-second test ad, then unlocks that level.
  - **Release**: tapping a locked level shakes it and shows "Beat Level N first!"
  - Everything goes through one `AdGateway` interface, so dropping in AdMob/AppLovin later is a single class.

### 6.1 UI quality bar
Everything is custom-drawn in Compose. No stock Material look anywhere in the game.
- **Chunky 3D buttons**: gradient face, darker depth edge, gloss highlight and a moving shine sweep. They squash on press and spring back.
- **Outlined, stroked title text** in Lilita One; ribbon banners; glowing badges.
- **Currency pills** with rolling counters; coins physically fly to the counter after a win.
- **Confetti, sparkle and star-pop particle layers** on reward moments.
- **Motion**: every screen transition and popup uses spring animation, with nothing static or instant. A haptic tick fires on every button.

---

## 7. Graphics: the playground gets the most effort

### 7.1 Rendering engine (`engine/`)
- OpenGL ES 3.0 on a dedicated render thread. Fixed 60 Hz simulation with interpolated rendering, and zero allocation per frame (no GC stutter).
- **4× MSAA**, which is nearly free on Mali's tile-based GPU, so edges stay crisp and smooth.
- **GPU instancing**: the whole crowd, props, particles and shadows each draw in one call. Budget: at most 60 draw calls and 250k triangles per frame.
- **Shading**: toon ramp (3 bands) + hemisphere sky/ground ambient + rim light + specular. **Jelly shader** adds a glossy candy highlight, fake subsurface glow (wrap lighting with a colour shift) and fresnel edge.
- **Animation in the vertex shader**: wobble, waddle, squash-and-stretch, blink, tree and grass sway. No CPU cost.
- **Shadows**: soft blob shadows under every unit. On High quality, a real-time shadow map for the Blaster, fort, hoops and props.
- **Glow**: additive glow sprites on hoops, lava, neon and power-ups (cheap bloom look). Fog and height gradient for depth. A colour-graded sky dome.
- **3D text**: hoop labels, HP and damage numbers drawn from a font atlas generated at start-up from Lilita One.
- **Quality tiers**: Auto picks the tier from the GPU and live FPS. Low drops shadow maps, halves particles and thins props.

### 7.2 Procedural model builder (`MeshForge`)
Every model is built from code: beveled boxes, capsules, lathe shapes, noise-displaced rocks, extruded paths, and vertex-colour ambient occlusion. That covers jellies (body, eyes, cheeks), grumplings, brutes, 10 bosses, 12 Blaster skins, the fort (with breakable pieces), hoops, pipes, bumpers, sweepers, fans, crates, and **10 theme prop sets** of about 8 props each (lollipop trees, gumdrop rocks, pines, ice crystals, ruins, lava rocks, neon signs, mushrooms, toy blocks, clouds, moon rocks, palm trees, barrels…).

### 7.3 Playground art per theme
- A beveled track with a patterned surface (shader-generated tiles, sand ripples, snow sparkle, metal grating), trimmed edges, and ambient-occlusion darkening near walls.
- Beyond the track: themed terrain, animated water or lava with foam and glow edges, swaying props, drifting clouds, and ambient particles (petals, snow, embers, fireflies, stars).
- A camera with smooth follow, stage-to-stage dolly, screen shake, hit-stop on big impacts, and slow motion on the final fort blow.

### 7.4 Effects
- **Combat**: jelly pop (droplets plus a floor splat that fades), hoop-pass sparkle with a rising "+N" pop.
- **Fort**: cracks with escalating damage, debris chunks, collapse with dust and confetti.
- **Launcher and heroes**: muzzle puff and recoil, hero launch trail and impact ring, freeze crystals.
- **Rewards and states**: fever rainbow, shield crack and shatter, coins flying out of the vault.

### 7.5 Performance targets on the RMX5313
- 60 fps in normal play, never below 45 at peak crowd.
- Cold start to Home in under 2.5 s, APK under 40 MB, about 250 MB RAM.

---

## 8. Audio and haptics
- **SFX (~40, all synthesized by our own offline tool** written in Swift on this Mac: layered oscillators, noise, envelopes, filters and reverb, exported as WAV):
  - **Gameplay**: fire plop, jelly pop ×4 variants, grumpling pop, hoop pass (pitch rises with combo), multiply burst, fort hit / crack / collapse, hero charge-full / launch / explode, freeze, shield hit / break, boss roar / stomp.
  - **Rewards and UI**: coin, gem, star ×3, chest open, unlock, spin tick / win, UI tap / back / purchase, countdown, win fanfare, lose jingle.
- **Music (original, composed by the same tool)**: menu theme, 3 gameplay loops (themes pick a family), boss theme, victory and defeat stingers. Encoded as AAC with macOS's built-in `afconvert`. If you later license pro tracks, you drop them into `res/raw` with the same names.
- **Playback**: SoundPool for low-latency SFX with pitch variation so repeated pops never sound robotic. Music crossfades between screens and ducks during big moments.
- **Haptics**: Android vibration primitives (tick / click / thud) with fallbacks, toggled in Settings.

---

## 9. Code architecture (our own structure and names)
```
com.ngstudio.crowdrush
├─ app/        CrowdRushApp, MainActivity, AppNavHost, ServiceLocator
├─ engine/     RushSurfaceView, RushRenderer, ShaderLib, GlProgram, MeshForge, MeshBuffer,
│              InstanceBatch, TextAtlas, ParticleField, DecalPool, CameraRig, ShadowPass, QualityGovernor
├─ sim/        Arena (fixed-step world), JellySwarm (struct-of-arrays), GrumpHorde, SpatialHash,
│              HoopSystem, PropSystem, FortSystem, BossBrain, HeroSystem, ClashResolver, FeverMeter,
│              WaveDirector, ArenaEvents (event bus → audio/fx/hud)
├─ levels/     LevelBlueprint, StageBlueprint, ChunkCatalog (~50 patterns), LevelForge, DifficultyScript,
│              PowerCurve, LaneGraph, SolvabilityCheck, StarterLevels (1–10), ThemeSchedule
├─ meta/       Wallet, Workshop (upgrades), Wardrobe (skins/themes), HeroRoster, DailyCalendar,
│              LuckySpin, QuestBoard, Achievements, ChestVault, EconomyTables
├─ audio/      SoundBank, MusicDirector, HapticsPlayer
├─ ads/        AdGateway, DebugAdGateway (simulated), NoAdGateway (release, until a real SDK is added)
├─ data/       SaveVault (versioned JSON, atomic write + backup copy), SettingsStore
└─ ui/         theme/ (palette, Lilita/Fredoka typography), kit/ (GameButton, CurrencyPill, RibbonTitle,
               GlowBadge, StarRow, BottomDock, ConfettiLayer, PopupFrame), screens/ (splash, onboarding,
               home, worldmap, game HUD, victory, defeat, pause, shop, workshop, themes, quests,
               settings, legal webview)
```
- Saves are written to app-private storage with an atomic write plus a backup copy, which guards against the reference's "lost progress" complaint. Stars for 5,000 levels are stored compactly (one byte per level).
- Permissions: **VIBRATE** only (INTERNET added later with ads). No data collection, so the Play Data Safety form is simple.

---

## 10. Asset production (all original)
| Asset | How |
|---|---|
| App icon (adaptive + 512 px store icon) | Offline 3D render in **SceneKit (Swift)** of our hero jelly bursting out of the Gumball Blaster, in toon materials on a radial burst background. Exported as adaptive foreground/background layers plus a monochrome layer for Android 13 themed icons. |
| In-game models | `MeshForge` at runtime (no model files) |
| Textures | Generated by code (noise, gradients, the font atlas), which keeps the APK tiny |
| Fonts | Lilita One + Fredoka (OFL), license file included |
| SFX and music | Our own Swift synth tool → WAV / AAC |
| Terms / Privacy | Hand-written HTML + CSS in `assets/legal/`, styled to match the game (purple-gold gradient, card sections, rounded fonts) |
| Store screenshots | Captured from the real game on your Realme |

---

## 11. "No violation" checklist
- Nothing is copied from the reference: no art, audio, levels, code, name, logo, mascot, colours or UI layout. Only general genre mechanics, which aren't copyrightable.
- No use of "Mob Control" or "Voodoo" anywhere: code, metadata or store keywords.
- The Play **Repetitive Content** policy requires added value. Ours brings original characters, a pinball/combo system, Grump Gates, a 5,000-level map, themes and offline-first play.
- The privacy policy exists in-app now. You'll also need it at a public URL for the Play listing.
- Content rating Everyone (cartoon "popping", no gore). Target SDK 37, no native libraries (so 16 KB page-size safe), and R8 minified for release.

---

## 12. Build order (one continuous phase; each step is verified before the next)
1. **Project setup**: dependencies (Compose navigation, kotlinx-serialization, SplashScreen API, core libraries), fonts, base theme, `ServiceLocator`, `SaveVault`.
2. **Engine core**: GL surface and thread, shaders, `MeshForge`, instancing, camera, text atlas, particles, decals, shadows, quality governor. A test scene runs on the Realme at 60 fps.
3. **Simulation core**: jelly swarm, hoops, combat, fort, waves, shield, hero, fever, stage flow; headless mode for tests.
4. **Level system**: `DifficultyScript`, `PowerCurve`, `ChunkCatalog` (~50 patterns), `LevelForge`, `SolvabilityCheck`, levels 1–10 by hand, the 5,000-level validator test plus the bot-simulation tests.
5. **Playground art**: 10 themes (track, props, sky, water/lava, ambient particles), Blaster skins, grumplings, brutes, 10 bosses, all effects.
6. **Game HUD, pause, victory and defeat screens**, tutorial bubbles with Professor Wobble.
7. **Audio**: synth tool, SFX, music, `SoundBank`/`MusicDirector`, haptics.
8. **App shell**: app icon, system and animated splash, onboarding (no skip), Home with bottom dock and 3D diorama, World Map, lock rules and debug ad-unlock dialog.
9. **Meta**: Shop, Workshop, Themes, Hero roster, daily calendar, Lucky Spin, quests, achievements, chests, economy tables.
10. **Settings and legal**: toggles, graphics, sensitivity, Terms/Privacy WebView screens with themed HTML.
11. **Realme test pass**: install debug and release builds via adb. Run every flow, hand-play levels 1–25 plus samples, capture screenshots, measure FPS / memory / jank / heat over a 15-minute session, watch logcat for crashes and ANRs. **Fix everything found and re-test.**
12. **Hand-off**: a short README (build, run, where to plug in ads, how to tune difficulty), screenshots, and a list of anything not finished.

## 13. Acceptance criteria
- [ ] Fresh install: splash → onboarding (no skip) → Home. Only Level 1 unlocked.
- [ ] Debug build: a locked level → Watch Ad dialog → simulated ad → level unlocked. The release build has no ad-unlock.
- [ ] Levels 1–10 winnable by everyone, with a noticeable difficulty step after level 10 and a growing curve to 5,000.
- [ ] `./gradlew test`: all 5,000 levels generate, are deterministic and pass solvability. The bot wins levels 1–10.
- [ ] Settings → Terms and Privacy each open a themed in-app page from assets.
- [ ] Shop, Workshop and Themes buy and equip with coins and gems, and the gameplay visuals change accordingly.
- [ ] Realme RMX5313: 60 fps typical, ≥45 fps worst case, no crashes or ANRs in a 15-minute session, and progress survives an app kill.

## 14. Honest limits
- Procedural, code-built art can look very polished in a toon style. It won't match a studio with dedicated 3D artists polygon for polygon. The shaders, lighting and effects do the heavy lifting, and the style is chosen to suit that.
- Synthesized music is pleasant and original but simpler than a professionally produced soundtrack. The file names let you swap in licensed tracks later.
- "Perfect" across 5,000 levels is guaranteed by automated validation plus a hand-played sample, not by manually playing every level.
- This is a very large single phase, many hours of building. I'll keep it playable on the device from step 3 onward so problems surface early.
