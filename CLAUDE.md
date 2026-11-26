# Notes for AI coding assistants

Start with [README.md](README.md) (handbook) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (internals).

- **Original content only.** Never decompile, extract or copy art, audio, levels or code from other games or APKs
  (including the reference game). Build models with `MeshForge`, sounds with `tools/soundforge`.
- **Append-only persisted lists:** `Upgrade`, `HeroType`, `CannonType`, `PowerUp`, `Vehicles.all`,
  `Catalog.blasters/jellies/trails`, `Themes.all`. New `Profile` fields need a default, a `toJson` entry and an
  `optX` read in `fromJson`.
- `sim/`, `levels/`, `meta/` must stay free of Android APIs and deterministic (use `Rng`, never `Random()` or the clock).
- No per-frame allocation in `ArenaScene` / `Arena` hot loops. Touch GL objects only on the GL thread (`engine.queueEvent`).
- Legacy names: jelly = troop, grump = enemy, hoop = gate, blaster = vehicle paint, `Profile.cannon` = vehicle id.
- Before handing off: `./gradlew :app:testDebugUnitTest`, check on a device
  (`adb logcat -s RushEngine RushPerf AndroidRuntime`), and log fixes in `docs/BUG_LIST.md`.
  Back up `files/profile.json` before any `pm clear`.
