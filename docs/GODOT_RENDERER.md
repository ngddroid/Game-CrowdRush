# Godot renderer

CrowdRush draws its 3D with **Godot 4.7.2** (Compatibility / OpenGL ES 3 renderer) embedded in the Android app.
The game itself — simulation, levels, economy, scenes, effects, camera — stays in Kotlin. Godot is the render
backend. The classic GLES 3 renderer is still in the app as a fallback (Settings → 3D Engine → Classic) and is
used automatically if Godot cannot start.

## Why this shape
Measured on the reference phone (Realme RMX5313, Mali-G57 **MP1**), 600 animated units:

| Godot setup | FPS |
|---|---|
| Vulkan "Mobile" renderer, procedural sky, glow, shadows | 18–28 |
| Compatibility renderer, plain background, no post FX | 60 |
| + MSAA 2× | 57–58 |
| + Godot fog / ACES tonemap / glow | 45 / 49 / 37 |
| Godot lights with a shadowed sun (every lit object is drawn twice by the Compatibility renderer) | ~30 in battle |
| **Final: single-pass unshaded shaders with our toon lighting** | **55–60 in battle** |

**Ultra** (Settings → Graphics → Ultra, Godot only) switches to the shaded shader set (`lit_ultra`,
`lit_static_ultra`, `ground_ultra`): the sun goes through Godot's `light()`, opaque models cast and receive
real-time shadows. It is for powerful phones; on the Mali-G57 MP1 it roughly halves the frame rate.

So by default: no Godot lights, no Godot post-processing, no procedural sky. Lighting, fog, rim, ink edges, flash and the
sky gradient are computed in our own shaders, exactly like the classic renderer. MSAA 2× is used only when the
player picks Graphics → High.

## Data flow
```
GDScript game.gd _process()
  ├─ RushBridge.takeNewMeshes / meshInfo / meshStream / meshDone   → ArrayMesh per Kotlin GpuMesh
  ├─ RushBridge.atlasVersion / atlasInfo / atlasBytes              → glyph atlas texture (once)
  ├─ RushBridge.frame()          → RushEngine.godotFrame(): runs queued UI events, ticks + "draws" the scene
  │                                 into GodotFrame (header + commands), returns the header float[]
  └─ for each command: RushBridge.cmdData(slot) → MultiMesh.buffer (20 floats / instance)
```
* `engine/GodotFrame.kt` — recorder + the header/command layout + instance converters (`convertLit`, `convertFlat`,
  `convertPart`, `convertText`). Keep it in sync with `godot/render/game.gd`.
* `engine/GodotRenderHost.kt` — starts Godot inside a FrameLayout (no Godot activity/fragment), forwards lifecycle,
  and the `RushBridge` plugin (`@UsedByGodot` methods; kept by R8 rules in `keepRules/rules.keep`).
* `engine/Gpu.kt`, `engine/RenderKit.kt` — `Gfx.godot` switches every GPU wrapper between real GL calls and
  recording. No GL call is ever made from Kotlin in Godot mode.
* `engine/GlHost.kt` — the classic `GLSurfaceView` host.

## Conventions that bite
* **Winding:** MeshForge builds counter-clockwise front faces (GL); Godot's front faces are clockwise, so
  `GodotMeshes.stream(id, 4)` swaps two corners of every triangle.
* **Colour space:** the Compatibility renderer converts `ALBEDO` from sRGB to linear itself and back on output,
  so shaders output plain sRGB colours (same numbers as the classic shaders). Don't linearise in the shader.
* **Instance data:** the Compatibility renderer stores MultiMesh colour/custom data as 16-bit floats and
  multiplies the instance colour into the vertex `COLOR`; vertex colours therefore travel in `CUSTOM0` and the
  mesh gets a white `COLOR` array. Anim type and hit flash share `INSTANCE_CUSTOM.z` (`type + flash`).
* **Sky:** a quad placed in view space just inside the far plane (works with any depth convention).
* **Godot can start once per process.** Leaving the app (activity finishing) ends the process after saving;
  switching the 3D engine restarts the app (`app/Restart.kt`).
* **Back key:** the Godot render view is made non-focusable so BACK reaches the Compose UI.

## Files
| Path | What |
|---|---|
| `godot/project.godot` | project settings, shader globals (`cr_*`) |
| `godot/render/main.gd` | entry: renderer, or the performance lab with `++ lab` |
| `godot/render/game.gd` | the renderer (nodes, MultiMeshes, materials, globals) |
| `godot/render/lab.gd` | performance lab (`app/src/debug/.../lab/GodotLabActivity.kt`) |
| `godot/render/shaders/*.gdshader(inc)` | lit (+static/alpha variants), ground, flat decals, particles, text, sky |

## Debugging (debug builds)
* Classic renderer: `adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.MainActivity --ez classic true`
* Render overrides: `--es gargs "msaa=0 shadows=0 nosky=1 scale=0.8"`
* Logs: `adb logcat -s godot RushEngine RushPerf AndroidRuntime` (`RENDER fps=…` every 5 s from game.gd)
* Lab: `adb shell am start -n com.ngstudio.legionrush/com.ngstudio.crowdrush.lab.GodotLabActivity --es method compat --es args "count=600 shadows=1"`
* Validate shaders on a Mac: run the Godot editor with `--rendering-driver opengl3` against `godot/` and a script
  that draws one mesh per shader (compile errors are printed).

## Packaging
`godot/` is an extra assets source dir (`app/build.gradle.kts`), so `project.godot` lands at the APK assets root
(Godot's `res://`). The editor cache `godot/.godot/` is ignored. Only `arm64-v8a` is packaged. The release APK is
~37 MB (Godot's native library is ~70 MB uncompressed).
