# Decision log

Format: ID · decision · why · evidence. D1–D10 were decided from evidence; D11–D15 are your answers to Q1–Q4.

## Decided (from evidence, Phase 0)

**D1 · 2026-11-05 · decided — Client-only jar path.**
`42/media/java/client/FloppyFabrics.jar`. ZombieBuddy skips `media/java/client/` jars on a dedicated server, so the
mod is a guaranteed server no-op. *Evidence:* ZombieBuddy `doc/ModdingGuide.md` "Client/server JAR paths".

**D2 · 2026-11-05 · decided — Flags are identified by sprite name.**
There is no flag class; flags are plain `IsoObject`s. Lookup key = `IsoSprite.getName()`. *Evidence:* RECON §3.

**D3 · 2026-11-05 · decided — Intercept at `Texture.render`, not `performRenderFrame`.**
`performRenderFrame` must run to completion because it writes `ObjectRenderInfo.renderX/Y/Width/Height`, which
`FBORenderObjectPicker` uses for hover/click. We set a context in its enter/exit advice and replace only the final
`Texture.render(x,y,w,h,r,g,b,a,mod)` quad. *Evidence:* `IsoSprite.java:1430-1458`, `FBORenderObjectPicker.java:180-192`.

**D4 · 2026-11-05 · decided — Own per-corner depth modifier.**
`TileDepthModifier` maps depth UVs from the whole sprite rect; sub-quads need per-vertex depth UVs from the rest
pose. *Evidence:* `tileDepth/TileDepthModifier.java`.

**D5 · 2026-11-05 · decided — Re-set `TextureDraw.nextZ` / `nextChunkDepth` before every sub-quad.**
`TextureDraw.Create` consumes and zeroes them. *Evidence:* `TextureDraw.java:914-917`.

**D6 · 2026-11-05 · decided — Wind source = `getWindIntensity()` + `getWindAngleDegrees()` + own gust noise.**
Not `getWindTickFinal()`, because WindSway (enabled in your mod list) patches it. *Evidence:* windsway.jar class
`Patch_ClimateManager$Patch_getWindTickFinal`.

**D7 · 2026-11-05 · decided — Time base = real seconds, gated by pause.**
`getRealworldSecondsSinceLastUpdate()` with `GameTime.isGamePaused()`. `getMultiplier()` includes fast-forward and a
×200 sleep multiplier that would blow up the solver regardless of substep caps. *Evidence:* `GameTime.java:195-212, 976-998`.

**D8 · 2026-11-05 · decided — Overload pinning.**
All advice methods declare the full un-annotated parameter list so ZombieBuddy matches exactly one overload.
*Evidence:* `PatchEngine.java:332-548`.

**D9 · 2026-11-05 · decided — Normalised cloth rects in `flags.json`.**
Rects are fractions of the sprite frame (`widthOrig × heightOrig`) so one entry covers Tiles1x and Tiles2x.

**D10 · 2026-11-05 · decided — "No console errors" is measured by our tag.**
console.txt already contains ~6.4k ERROR lines from other mods; the criterion becomes "0 lines tagged `[FloppyFabrics]`
at ERROR/exception level".

## Decided by you (answers to Q1–Q4, 2026-11-05)

**D11 · Q1 — Pole flag = vanilla pole tile + DGVFlags canvas.** *(Superseded by D91: the canvas is now shipped with the mod and DGVFlags is no longer required.)*
Draw only the pole of `street_decoration_01_16` (finial and shaft, with a re-sampled strip filling where vanilla painted
cloth), and simulate a cloth textured from DGVFlags (`media/dgv_flags/UnitedStates_0_0_256x143.png` for the vanilla
"American Flag" pole, UV excluding the 8 px rod strip). `require=\ZombieBuddy,\DGVFlags`.
*Consequences:* the pole flag is not pixel-identical to vanilla at zero wind (it hangs limp with the DGVFlags art). If
the DGVFlags texture can't be loaded, the vanilla sprite is drawn unchanged. Wall flags keep the "zero wind = vanilla"
guarantee. The canvas texture is referenced by path at runtime, never copied into our mod.
*Evidence:* RECON §3b.
*Rejected:* limp strip from the vanilla texture; swapping to a vanilla flat-flag texture; stretching the furled art.

**D12 · Q2 — Flags render in the per-frame `Translucent` layer while the mod is active.**
Classification change only, via `FBORenderCell.calculateObjectRenderLayer` exit advice. On disable or failure the
affected chunk levels are invalidated so the flags re-bake into the cached layer → exact vanilla.

**D13 · Q3 — Project layout.**
Gradle multi-module source at `D:\Floppy-Fabrics` (`cloth-core`, `cloth-demo`, `pz-adapter`, plus a `mod/` template). A
build task assembles a clean mod folder and copies it to `C:\Users\user\Zomboid\mods\FloppyFabrics`
(`42/mod.info`, `42/media/java/client/FloppyFabrics.jar`, `42/media/floppyfabrics/flags.json`). Mod id `FloppyFabrics`, package
`pzmod.floppyfabrics`, log tag `[FloppyFabrics]`. Decompiled game code stays outside the repo.
*Replaces* the earlier proposal of `mods/ClothFlags`; the three docs were moved here and that folder was removed.

**D14 · Q4 — MVP starter set.**
Pole `street_decoration_01_16` (with `_24` left vanilla), wall flags `walls_decoration_01_16`, `_17`, `_18`, `_19`.
Indoor wall flags (square not outside) get zero wind and stay static = vanilla. Knox 3-tile flags and the 2x-only
banner `location_restaurant_bar_smutz_23` are deferred.

**D15 · Third-party flags by data only.**
Besides our own `flags.json`, each active mod may ship `media/floppyfabrics/*.json` with the same schema (sprite name →
cloth rect, pin edge, rest size, profile, optional `staticQuads` and `canvas` texture). Entries are merged at load.

## Phase 1 — cloth-core (2026-11-05)

**D16 · Build toolchain.** Gradle **9.5.0** wrapper (generated offline from the cached distribution), JDK 25 =
IntelliJ's JBR 25.0.3 via `org.gradle.java.home` in `gradle.properties` (machine-specific, commented). `--release 25`
(the game runs Zulu 25.0.1), `-Xlint:all -Werror`, JUnit **6.0.0** (already cached). `cloth-core` has a `checkNoPzImports`
task wired into `check`, which fails on any `zombie.*`, `se.krka.*` or `me.zed_0xff.*` import. It was verified by
planting a violating file.

**D17 · Simulation space.** Metres, z up. A cloth is a `width × height` rectangle parametrised by texture axes:
particle (u, v) rests at `origin + u·axisU + v·axisV` (`AnchorFrame`). Converting PZ world/screen units to this space
belongs to the adapter (Phase 2/3), not the core.

**D18 · Reference pose = gravity-settled pose of the same solver; render rest + (position − reference).**
PBD always sags a little under gravity, so "flat rectangle at rest" cannot be an equilibrium. Each cloth settles once
at construction. That settled pose is the reference: the cloth starts asleep on it, pose memory returns it there when
calm, and sleep snaps to it exactly. For wall flags the adapter draws *vanilla rest quad + projected (pos − ref)*, so zero
wind is bit-identical to vanilla (test `restPoseStableAtZeroWind`). The settle uses extra damping (0.08) but the **same
iteration count** as live stepping. *Rejected:* settling with 3× iterations to reduce the pole's limp-fold stretch.
The result is not an equilibrium of the live solver, so the cloth sagged 2 cm away from it and never slept (measured).

**D19 · "Monotonic response" stated precisely.** Below saturation, mean displacement strictly increases with wind
speed (tested 0.5–6 m/s). Once a flag is fully extended (≈10 m/s for the default wall flag: drag ≈ 24 N vs 2.5 N weight)
its extension is bounded by geometry, and storm flutter shortens the *mean* extension slightly: −2.5% at 33 m/s,
measured with the demo sweep. Above saturation the test requires staying within 3% of the peak. Pole: lift strictly
increases 1–15 m/s. Direction: wall flags move along every wind direction in the front half-plane (0°–180° in 30° steps)
and are mirror-symmetric; pole flags stream within 30° of every compass direction.

**D20 · Additions to the spec's model, each fixing a measured failure.**
| Addition | Failure it fixes (measured before the fix) |
|---|---|
| Bend (skip-one) constraints, profile `bendStiffness` | limp cloth folds through itself freely |
| Long-range attachment tethers (`tethers`) | 2.2 cm gravity sag on the wall reference; 67% edge stretch at 33 m/s |
| Drag cap `f ≤ m·v_rel/(2h)` in `WindForce` | explicit stiff-drag overshoot → 189 emergency resets in the large-dt test |
| Particle speed cap (`maxParticleSpeed`, 40 m/s) | same; last-resort guard |
| Skin friction `½ρ·Cf·|v|·A·v_t` (`frictionCoefficient` 0.05) | wind parallel to the cloth produced exactly zero force (spec formula is normal-only) |
| Wall plane clamp (`clampToAnchorPlane`) | wall flags passed through the wall (collision is out of scope; this is an anchor-frame half-space only) |
| Pose memory fading by `restoreFadeSpeed` (2 m/s) | limp pole flag drifted 5–9 cm *against* a 0.06–0.5 m/s breeze (many near-equal folded states) |
| Settle damping, `settleSeconds` 8 for pole | pole reference not converged (swinging ±6 cm) |
| `initialWrinkle` (pole only, 1 cm) | perfectly flat in-plane sheet is a degenerate state |
| Pole `calmRestoreRate` 3/s | with the 10×6 grid the pole stayed 30 cm from home 12 s after calm |
| Alternating sweep direction in the solver | 17% local edge stretch in storms with one-direction Gauss–Seidel |

The wind formula is still exactly the spec's `0.5·ρ·|v_rel|²·A·(n·v̂)·n` (× profile `dragCoefficient`), with
`v_rel = wind − particle velocity` plus gust noise. The table lists additions, not replacements.

**D21 · Sqrt-free distance projection (Jakobsen).** `(d−r)/d ≈ (d²−r²)/(d²+r²)`: exact at rest, first-order
around it; large stretches are bounded by tethers. Per-constraint `k·w/(Σw)` precomputed; pinned–pinned constraints inert.
Measured −20% frame time. All tests unchanged.

**D22 · Default resolution and the performance budget.** Defaults: wall 6×10, pole 10×6, 5 iterations, 1/60 s step,
≤ 4 substeps/frame. `cloth-demo --mode bench`, 50 cloths **all awake** in gusty 9 m/s wind, one substep per frame:

| Config | mean | p99 |
|---|---|---|
| wall 7×12 / 6 it (initial) | 2.20 ms | 3.26 ms |
| wall 7×12 / 6 it + sqrt-free | 1.75 ms | 2.45 ms |
| **wall 6×10 / 5 it (default)** | **1.00 ms** | 1.54 ms |
| **pole 10×6 / 5 it (default)** | **1.02 ms** | 1.51 ms |
| LOD 4×6 / 4 it | 0.30 ms | 0.47 ms |

That is **core physics only, at the 1 ms budget, before rendering cost**. Phase 4 must therefore use: distance LOD
(4×6 at range), sleep (≈0 cost: calm flags do no work), indoor flags never woken, culling, and the 64-flag cap. If that
is not enough: stepping distant flags at 30 Hz with interpolation. The criterion will be measured in-game in Phase 4.
Machine: the user's PC, JBR 25.0.3. Bench numbers vary ±10% run to run.

## Phase 2 — adapter hello-jar (2026-11-05)

**D23 · Patch classes live in the exact `javaPkgName` package.** `PatchEngine.collectPatches` keeps a `@Patch` class
only if `patchClass.getPackage().getName().equals(packageName)` (`PatchEngine.java:706`). ZombieBuddy's
ModdingGuide example uses a `.patches` subpackage, which this code ignores. Our first build did exactly that, and the
offline probe (D26) reported `no patches in package pzmod.floppyfabrics`. Patch classes are now
`pzmod.floppyfabrics.Patch_*`. Global `@LuaMethod` classes have the same exact-package rule (`:720`).

**D24 · Capture-and-subdivide renderer.** Instead of re-deriving depth UVs (the original plan in D4), `SpriteMesh` runs
vanilla's own `texdModifier` once on a scratch `TextureDraw` covering the vanilla quad. It then emits sub-quads whose
positions, UVs, depth-texture UVs and second-texture UVs are bilinear interpolations of that captured quad. This is
exactly what the GPU interpolates across the single vanilla quad, and it also covers `TileSeamModifier`, which clips
positions and UVs. `TextureDraw.nextZ/nextChunkDepth` are restored before every sub-quad (D5). Falls back to vanilla
when: texture not ready, `tex.flip`, non-FBO path or weather mask, render state has cutaway textures or the wall-shader
slice (`RenderStateProbe`, via `privateLookupIn` VarHandles), or the modifier recolours corners.

**D25 · Hook shape.** `performRenderFrame` enter/exit (exit also on throwable) sets a one-shot context. Only the
**first** `Texture.render` inside it is replaced; the context is consumed, so the same draw is never replaced twice.
ZombieBuddy logs `Texture.render` as advised twice; with one-shot consumption that is harmless. The context is set
only when `FBORenderCell.instance.renderTranslucentOnly` (flags are only drawn in the per-frame pass) and the
**drawing sprite** (`@This`, not `obj.getSprite()`) is a registered flag. The hot path for non-flag draws is one static
read plus one identity-map probe for translucent-pass sprites only.

**D26 · Offline patch verification task.** `gradlew :pz-adapter:verifyPatches` starts a throwaway JVM with the
ZombieBuddy agent (`patches_jar=FloppyFabrics.jar:pzmod.floppyfabrics`, `policy=allow-all`, private `config_dir` so the user's
approvals are never touched). It loads the target classes *without initialising them* and fails on agent errors.
Confirms all three patches apply to build 42.21.0's classes with `warmUp=false`. Run it after every game update.
Quirk: `patches_jar` is split on the first `:`, so it runs from the jar's directory with a relative path.

**D27 · Lua debug API, no Lua files.** `FloppyFabrics_status()`, `FloppyFabrics_debug(bool)`, `FloppyFabrics_setEnabled(bool)`,
`FloppyFabrics_wind()` — static `@LuaMethod(global=true)` on `LuaApi`, discovered by ZombieBuddy (D23 rule).

**D28 · Debug overlay texture.** `Texture.getWhite()` without an `isReady()` gate: it is built by a constructor, not
the asset manager, and vanilla draws it through the same four-corner path ungated (`AnimalZones.java:496`).

**D29 · Mod packaging.** `gradlew :pz-adapter:deployMod` syncs `build/mod/FloppyFabrics` (template `mod/` + one jar with
cloth-core bundled) into `<modsDir>/FloppyFabrics`; `Sync` only ever touches that folder. `check_mod.py`: 0 errors. Its
warnings are the three ZombieBuddy keys (read by ZombieBuddy, ignored by vanilla by design) and the missing poster.

## Phase 2 in-game evidence (2026-11-06, first run)
Source: `console.txt` (flushed up to 00:23) and the user's video `2026-11-06 00-26-37.mp4`. The video is 3.6 s,
1920×1080; frames were extracted with Windows' WinRT `MediaComposition`, since there is no ffmpeg on the machine.
- Load: jar approved; `Main` ran; ZombieBuddy found all 3 patch classes; `LuaApi` exposed; `FBORenderCell` patched
  on its in-game load; `flags.json` read (5 definitions). No `[FloppyFabrics]` ERROR/WARN. The `-debug` launch option now
  reaches the game.
- Pole flag `street_decoration_01_16` (z+1) placed over `_24`: magenta overlay drawn exactly over the upper tile's
  trimmed sprite rectangle; sprite art inside undistorted and in place; the two pole halves line up.
- **Per-frame redraw confirmed**: the overlay's mean colour oscillates with a 2.0 s period (peaks at 0.5/2.5 s,
  troughs at 1.5/3.5 s), matching `0.25 + 0.15·sin(πt)`. The flag is in the per-frame layer and our draw replaces it every frame.
- Not yet covered: wall flags, picking, `FloppyFabrics_status()` counters, overlay-off identity, WindSway trees, wind
  direction. Dark outlines on grass/sidewalk seen in the video also appear far from any flag; they are presumably
  from another mod or a debug render option, but this is unverified.

### Second run (2026-11-06, screenshots)
- Wall flags `walls_decoration_01_19` (E, `WallOverlay`+`attachedW`) and a US wall flag rendered **stippled**
  (about half the pixels missing in a regular pattern); still present with the overlay off. The pole flag (no wall
  behind it) was clean.
- `FloppyFabrics_debug(false)` works and printed status. `FloppyFabrics_status` typed without `()` is a Lua syntax error
  (`console:1: '=' expected`) — not a mod issue.
- Wind samples (`FloppyFabrics_wind()`, rain falling): intensity 0.100 / 0.335 / 0.557, kph 12.0 / 40.2 / 66.8,
  angleDeg 341.7 ("SE") / 319.4 ("E") / 315.1 ("E"), angleIntensity −0.352 / −0.475 / −0.500. Screen slant of the rain
  not yet reported → convention still open. Note the game's own label calls 315° "E".
- WindSway tree sway was disabled by the user for this run, so coexistence was not checked.

**D30 · Wall-flag z-fighting: cause and fix.** Cause (traced, not guessed): for sprites with `WallOverlay` +
`attachedW/N`, `IsoSprite.setupTileDepth` calls `TileDepthModifier.setupWallDepth`, i.e. the **wall's own depth
preset**. In the cached chunk pass that's fine (overlay painted right after its wall). In the per-frame pass,
`startTileDepthShader` sets `glDepthFunc(GL_LEQUAL)` against the cached chunk depth, so flag and wall are at equal
depth and precision noise decides per pixel → stipple. It is caused by D12 (moving flags to the per-frame layer), not
by the sub-quad mesh. Vanilla's own remedy for the same situation in that method (object highlight, animated
attachments, fireplace fire) is to pull both depth bounds 5e-5 toward the viewer. Fix: new advice
`Patch_StartTileDepthShader` raises the `z2` argument by `5e-5 / 0.0028867084 = √3/100` for registered flag sprites
with `WallOverlay` in the per-frame pass. Vanilla's existing `farDepthZ/frontDepthZ -= (z2 − z)·0.0028867084` line then
applies exactly vanilla's bias. Idempotent (won't re-bias its own output). Verified offline to apply; in-game
confirmation pending.

**D31 · A/B toggles for in-game diagnosis.** `FloppyFabrics_mesh(false)` draws vanilla's single quad (still in the
per-frame layer), isolating the mesh from the layer change. `FloppyFabrics_depthBias(false)` reproduces the z-fighting.
`depthBiased` counter added to status.

### Third run (2026-11-06, screenshots with the D30 build)
- `depthBias=true` (5e-5): both wall flags render **solid**, except thin stippled diagonal bands at some edges (blue
  flag right edge and top-left; US flag top-left and lower right).
- `FloppyFabrics_depthBias(false)`: both wall flags **vanish entirely**. `FloppyFabrics_mesh(false)` with bias off: still
  invisible → the sub-quad mesh is **not** the cause; the per-frame layer + equal wall depth is (confirms D30).
- Picking (3.4): right-click on the flag square gives the vanilla Tile Report for `walls_decoration_01_19`. ✓
- Status: `fallbacks` all 0; `depthBiased` stops growing exactly when the bias is off; `frameContexts ≈ drawsReplaced`.
- Rain with `angleDeg=308.2 ("E")`, `angleIntensity=−0.538`, 70 kph: user's arrows show the rain slanting from upper
  right to **lower left** on screen.

**D32 · Wind direction convention (adopted).** World "blows-toward" vector = `(sin θ, cos θ)` with
`θ = getWindAngleDegrees()` in radians, world x = east, y = south, the same mapping vanilla `WorldFlares` uses for
drift (`WorldFlares.java:233`). Check against the rain sample: θ = 308.2° → (−0.79, +0.62). Screen x ∝ x − y
(`IsoUtils.XToScreen`, `IsoUtils.java:72`) = −1.40 → screen-left, matching the rain. The other candidate,
`(cos θ, sin θ)`, gives screen-right, which contradicts it. Caveat: one sample, negative `angleIntensity` branch only.
Re-check once with rain slanting right (positive `angleIntensity`, θ in 45°–225°).

**D33 · Wall-flag depth bias is tunable; default 2e-4.** Vanilla's 5e-5 left stippled edge bands because the flag's
and the wall's depth texels at the same screen pixel differ more toward the flag's edges. The cached pass never sees
this, because it draws with `GL_ALWAYS`. Default raised to 2e-4 (4× vanilla). For scale, one z-level of height is
0.0028867 depth units, so 2e-4 is about 1/14 of a level. Lua `FloppyFabrics_depthBiasAmount(x)`, clamped to [0, 0.003].
**The value to ship is the smallest one that clears the bands without drawing the flag over objects just in front of
the wall**, to be found in-game.

User check (2026-11-06): the 2e-4 default clears the edge bands and does not overdraw → **shipped value 2e-4**.

## Phase 3 — pole + wall flag animated (2026-11-06)

**D34 · Projection constants (traced).** `IsoUtils.XToScreen/YToScreen` give screen = ((x−y)·32, (x+y)·16 − z·96)·tileScale.
The 2:1 ground diamond means a 30° camera elevation, so 1 vertical metre = 16√6·tileScale px and one level = √6 ≈ 2.449 m
(PZ walls are 8 ft). The simulation uses metres, x = east, y = south, z up. `Projection.java`, unit-tested against
IsoUtils.

**D35 · Measured sprite geometry → flags.json v2.** Wall cloth parallelograms were measured from the extracted 2×
sprites: top-edge slope +0.53/+0.48 for S-facing `_16/_18` (u = +x) and −0.51/−0.52 for E-facing `_17/_19` (u = −y),
confirming the wall axes. Pole: finial rows 151–157; the upper shaft is cols 61–64 but is covered by the painted cloth
at rows 158–169 and partly below. The lower tile `_24` has a clean 6-px shaft (cols 61–66) reaching upper-frame row 221. So
the pole is rebuilt from this sprite's finial plus a clean 64-px shaft slice of `_24` (no stretch), which joins the
real lower tile. This **resolves the earlier "z-level offset" open item**: the upper frame is exactly 192 px (one
level at 2×) above the lower. Schema reference: `docs/FLAGS_JSON.md`.

**D36 · Wall rendering = vanilla image + displacement field.** The render mesh (default 6×10) covers the sprite
rectangle. Each vertex finds its (u, v) on the wall cloth by inverting the wall parallelogram mapping (clamped
outside it) and adds the bilinearly sampled projected `(pos − ref)`. Render resolution is decoupled from simulation
resolution. Per-vertex shading `1 − 0.35·(1 − |n·n_ref|)` is exactly 1 at rest. Zero wind → identical to vanilla (the
cloth sleeps exactly on its reference, D18).

**D37 · Pole rendering.** Static quads first (finial + shaft), then the DGVFlags canvas at the cloth particles'
absolute screen positions (anchor + projected `pos − origin`). Shading `0.72 + 0.28·|n·L|` with L toward the iso
camera side. Canvas depth is a single texel of the pole's depth map at `depthPoint`, so the flag sorts with its pole.
Known limitation: the flag always draws in front of its own pole, even when it swings behind it.

**D38 · Wind and time per flag.** `WindProvider` (once per frame) converts `getWindspeedKph()/3.6` at
`getWindAngleDegrees()` to a world vector (D32). Each `FlagInstance` has its own `WindForce` seeded by square
coordinates (gust and turbulence phases differ between flags) and scaled by `exposure` (walls 0.35, poles 1.0). Wall
flags on non-outside squares get 0, so they never wake. Steps once per `IsoWorld.getFrameNo()` with real seconds,
0 while paused (D7). Dev override: `FloppyFabrics_forceWind(kph, deg)` / `FloppyFabrics_forceWindOff()`.

**D39 · Instances.** `WeakHashMap<IsoObject, FlagInstance>`, created lazily on first draw (the instance holds no
reference to its object). Creation runs the cloth's settle: ≈10 ms for a pole flag, once per flag. To do in Phase 4:
share the settled pose per FlagDef, cap, culling, LOD, eviction.

**D40 · Debug overlay off by default** from Phase 3 on (`FloppyFabrics_debug(true)` to show it).

### Phase 3 in-game evidence (2026-11-06)
Source: user's screenshot plus four clips (`step-2`, `step-3`, `step-4-1`, `step-4-2`; frames extracted every 0.5 s
with WinRT; the forced-wind commands were read from the in-game console in each clip). The user reports that the
remaining steps (5 pause, 6 return to vanilla, 7 indoor, 8 climate wind, 9 picking/no flicker, 10 status) pass.
- **Direction, both halves of the compass:** `forceWind(40, 308)` → pole flag streams to screen-left (same as the
  rain); `forceWind(40, 135)` → it swings round and streams to screen-right. **D32 is confirmed for both signs of
  `angleIntensity`.**
- **Strength:** 10 km/h → partly lifted, drooping diagonally (matches the Phase 1 sweep: ≈40% extension at 3 m/s);
  40 km/h → extended and waving; 70 km/h → nearly flat, streaming.
- **Wall flags, physically consistent by direction:** the S/gable US flag lifts off its wall at 308° and stays flat
  at 135° (wind into the wall → plane clamp); the blue E-wall flag does the opposite. Exposure 0.35 gives clear
  but not extreme motion at 70 km/h → **keep 0.35**.
- **Pole quality:** canton at the hoist, shading follows folds, no visible stretch, pole continuous finial → shaft →
  lower tile. The limp-fold stretch concern from Phase 1 is not visible with the real texture → closed.
- Status line: `instances=11`, `reclassified=10`, `failed=false`, wall depth bias 2e-4 active.
- Minor visual note: under strong wind the wall flag's *painted* top edge appears to tilt a little, because the art's
  top edge is a draped curve while the pinned line is straight. Acceptable for the MVP; can be refined with a
  per-sprite `cloth` y-offset.

## Phase 4 — instance manager, overlay, failure path (2026-11-06)

**D41 · Shared settled pose.** `Cloth(Cloth prototype)` copies the prototype's reference/positions and skips the settle.
`Prototypes` keeps one settled cloth per (FlagDef, LOD), lazily. A new flag instance is an array copy: the ≈10 ms
per-pole hitch (D39) now happens once per flag *type*. Test: the copy equals a fresh settle bit for bit, before and
after stepping.

**D42 · Level of detail with continuous motion.** Each FlagDef has a far profile: wall 4×6, pole 6×4, 4 iterations;
`physics.lodGrid` overrides it. The metric is planar tile distance from the camera character + 2 tiles per level of
height difference, × max(1, zoom-out). FAR beyond `lodDistance` (12) + 1, NEAR below 12 − 1: a hysteresis band.
`Cloth.resampleFrom` bilinearly resamples positions and previous positions (so velocity too), so switching never
resets a flying flag. At FAR the wall render mesh is also halved (6×10 → 3×5 quads).

**D43 · Cap = nearest N simulate.** `Scheduler` records each drawn instance's distance; at the next frame the nearest
`maxActive` (64) may step, the rest hold their pose (frozen, still drawn). Ranking uses preallocated arrays and an
in-place sort of at most a few hundred floats. New instances are allowed until ranked.

**D44 · Culling is structural.** Instances are only stepped from their own draw call, so anything the engine doesn't
draw (off-screen, unloaded, behind cutaways) costs nothing. A distance gate (`simDistance` 45 tiles) freezes the rest.
Eviction every 128 frames: not drawn for `evictFrames` (600 ≈ 10 s) → dropped. The WeakHashMap also drops instances
of unloaded objects.

**D45 · Calm wall flags hand back to vanilla.** A sleeping wall cloth is exactly on its reference, and our mesh at
rest is identical to vanilla's single quad (Phase 2: `mesh(false)` comparison). So the real flag returns false and
vanilla draws its one quad: the cheapest possible draw. Pole flags always draw (no vanilla equivalent).

**D46 · Debug overlay** (`FloppyFabrics_overlay`): drawn on exit of `UIManager.render()` (new patch, static, no overloads,
`strictMatch`) with `TextManager.DrawString(UIFont.Small, …)`. Text is rebuilt 4×/s (no per-frame string allocation).
CPU time = `System.nanoTime` around our whole flag hook per frame (simulation + geometry + submission), with a
60-frame avg/max. Not included: the cheap advice checks on non-flag draws, and GPU time.

**D47 · Stress mode for the 50-flag measurement** (`FloppyFabrics_stress(n)`): each real flag is also drawn n−1 times as
offset ghosts, each with its own cloth and seed, through the real render pipeline. This measures the true per-flag
cost without placing objects in the user's save. Ghosts never take the calm→vanilla shortcut (they always draw).

**D48 · Failure path exercisable in-game** (`FloppyFabrics_testFailure()`): the next flag draw throws inside the hook,
exercising the real fail-once → disable → invalidate → vanilla path.

### Phase 4 in-game measurements, run 1 (2026-11-06, user's PC, overlay screenshots)
CPU = our hook's time per frame (simulation + geometry + submission), 60-frame avg / max. Forced wind 40 km/h @135°,
`FloppyFabrics_stress(10)`.
| Scenario | Drawn | Simulated | Avg | Max | Per flag |
|---|---|---|---|---|---|
| Near LOD forced (`lodDistance(100)`) | 30 | 30 | 0.906 / 0.897 ms | 2.36 / 2.19 ms | ≈30 µs → **≈1.5 ms for 50 ✗** |
| Far LOD forced (`lodDistance(0)`) | 30 | 30 | 0.279 ms | 0.449 ms | ≈9.3 µs → ≈0.47 ms for 50 ✓ |
| Zoomed out, default LOD | 120 | 60 (cap) | 1.143 ms | 1.725 ms | 100 coarse, 50 frozen |
| Calm, zoomed out | 90 | 0 | 0.339 ms | 0.642 ms | 7 handed back to vanilla |
Behaviour: cap ✓ (`setCap(10)` → frozen = drawn − 10; at 64 only 60 stepped), eviction ✓ (`evicted=45`), shared
prototypes ✓ (`prototypes=8` for 56 created), calm→vanilla ✓, failure path ✓ (`FloppyFabrics_testFailure()` → exactly
one `[FloppyFabrics] ERROR in Texture.render … disabled for this session` + full stack, then vanilla). Found:
`fallbacks canvas=21`, i.e. the pole showed its vanilla furled flag for about 20 frames on first sight while the
DGVFlags canvas was loading.

**D49 · Cheaper near LOD to meet the budget.** In-game near cost was ≈30 µs/flag, of which ≈22 µs was simulation
(offline bench). New built-in defaults: wall **5×8**, pole **8×5**, **4 iterations**, wall render mesh 5×8.
Offline bench, 50 awake: wall 22.1 → 11.0 µs, pole 23.8 → 12.0 µs per cloth. Steady-wind response is essentially
unchanged (sweep), and the limp pole fold's edge stretch dropped from 18% to 8%. Visual check in the demo render: still
reads as a flag. Expected in-game: about 19 µs per flag → ≈0.95 ms for 50 at full detail (needs re-measuring). Far LOD is
unchanged.

**D50 · Pole pose memory 3 → 5 /s.** With the 8×5 grid, `poleReturnsHomeAndSleeps` failed: a storm from 240° left
the cloth in another limp fold, 23 cm from home after 10 s. New `cloth-demo --mode calm` probe (storm from 12
directions → calm → time to sleep exactly on the reference): rate 3 → 1 of 12 stuck; **rate 5 → 0 of 48 stuck
(12 directions × 4 seeds), worst 3.5 s**; rate 8 → 2.7 s but risks a visible snap. Wall flags: worst 4.3 s.

**D51 · Preload textures.** Canvas and static-quad textures are requested as soon as flags.json loads, so the
async load has finished before the pole is first drawn (fixes the `canvas=21` flash).

### Phase 4 in-game run 2 (2026-11-06, D49–D51 build)
User report: all Phase 4 checks pass, including section D (50 flags at full detail, target avg < 1.0 ms) and no
canvas flash. **The exact overlay figures were not provided**, so the measurement table in the final report quotes run 1
plus this pass/fail statement. Expected from the offline numbers: ≈0.95 ms for 50 at full detail (D49).

## Phase 5 — documentation (2026-11-06)

**D52 · Data-only flags from any mod (implements D15).** Writing the README showed that D15 was never implemented: the
registry read only the one `media/floppyfabrics/flags.json` the game resolves. A second mod shipping that path would have
*replaced* ours, and other file names were ignored. Now `FlagRegistry` walks `ZomboidFileSystem.getModIDs()` (load
order) → `ChooseGameInfo.getModDetails(id).getCommonDir()/getVersionDir()` → `media/floppyfabrics/*.json` (sorted by name)
and merges them; for the same sprite a later file wins. Falls back to the resolved single file. Unit-tested with temp
mod folders; in-game confirmation is the log line `loaded N flag definitions (M entries) from K file(s)`.

**D53 · `tools/flagtool.py`.** `extract` (PZPK v1 reader, verified on Tiles2x.pack) and `measure` (cloth
parallelogram + facing from the top-edge slope). It reproduces the shipped entries exactly for `_16` (S) and `_19` (E).

**D54 · README.md** covers install, build (properties, Gradle tasks), the ZombieBuddy rules this mod relies on, how it
works, adding flags (wall step by step, pole), tuning (Lua, per-flag data, offline harness), measured performance and
known limitations.

## Phase 6 — interaction with the world (2026-11-09)

Request: simulating flags interact with the environment, players and vehicles; a wall flag blocked by an item taller
than 1.5 cells does not simulate. Evidence below is from build 42.21.0's `projectzomboid.jar`, decompiled with
Vineflower 1.12 into a scratch directory (not committed), and from `media/tileGeometry.txt`.

**D55 · Colliders live in cloth-core.** New `Colliders`: vertical cylinders and vertical boxes with a horizontal
orientation, each with a horizontal velocity, flagged *dynamic* (characters, vehicles) or *static* (scenery). Contact is
position-based: after the constraints a particle inside a body moves to the nearest surface (side, top or bottom), then
`friction` (0.35) of its motion relative to the body *along* that surface is removed, so a body walking through drags
the cloth along. Verlet turns the projection into velocity. Order per step: constraints → bodies → wall plane clamp
(nothing goes through the wall). A sleeping cloth wakes when a dynamic body touches its reference bounding box; static
bodies never wake it. A cloth in contact never falls asleep (sleep snaps to the reference, which would put it through
the body). `Cloth.resetToReference()` added. Allocation-free per step; 7 new tests (`ColliderTest`).

**D56 · World placement of the cloth.** The cloth's frame is axis-aligned with the world (Prototypes), so world =
origin + cloth position. Origin from flags.json pixels: the square's north floor corner is at 2× frame pixel (64, 192)
(`IsoObject.offsetX/offsetY` = 64/192, `IsoObject.java:257`), and a floor point (dx, dy) draws at
(64 + 64(dx − dy), 192 + 32(dx + dy)). Wall S: north wall line, dx = (clothX − 64)/64; wall E: west wall line,
dy = (64 − clothX)/64; height = vertical pixels from that floor point / 32√6. Pole: the shaft stands at the square centre
— `street_decoration_01_24`'s opaque pixels end at frame row 228 (offset 29 + 200 px, `flagtool.py extract`), the centre
row is 224. Test: the origin projects back exactly onto each shipped flag's measured pixel. Result: wall flags hang
from ≈2.0 m down to ≈0.87 m, so a standing character (1.8 m) brushes them.

**D57 · Object heights from Build 42 tile geometry.** B42 ships per-tile solid shapes for depth rendering
(`media/tileGeometry.txt`, 22 596 tiles; boxes, cylinders, polygons; mods add their own `tileGeometry.txt`).
Units, traced: values ×10000 (`TileGeometryFile.COORD_MULT`), then **metres with y up** — `walls_exterior_house_01_0`
is 2.4495 = √6 tall (one level), `appliances_refrigeration_01_0` 1.55. x/z are centred on the square (west wall at
x = −0.4765, north wall at z = −0.4767). Placement `translation(t).rotateXYZ(r°)` (`TileGeometryFile.java:606`);
cylinders along local z, ±h/2 (`CylinderUtils.java:20`); lookup `TileGeometryManager.getGeometry(modID, tileset,
index % 8, index / 8)`, last mod wins. `Scenery` turns each primitive into a square-local AABB, cached per sprite.
Objects raised on a surface add `renderYOffset·2 / 32√6` m. **Fallback** for sprites without geometry (modded furniture):
the top of the opaque pixels above the wall's floor line where the picture overlaps the cloth, assuming the object
stands against that wall; counted as `blockedByEstimate` in the status.

**D58 · Blocked wall flags (the 1.5 rule).** "1.5 cells" read as 1.5 tiles = **1.5 m**, in this project's convention
(1 tile = 1 m; one level = 2.45 m). A wall flag is *blocked* when an object on its own square has a solid box that
(a) tops out above 1.5 m, (b) reaches below the cloth's top edge, (c) is within 0.5 m of the flag's wall and (d)
overlaps the cloth's span along the wall. Walls, windows, doors, other wall decorations (WallOverlay/attached*),
floors and loose items (`IsoWorldInventoryObject`) never block. A blocked flag is not simulated at all: its cloth is put
back on the reference and vanilla draws its single quad. Fridges (1.55 m), wardrobes and tall shelves block; counters
and tables (≈0.9 m) don't — they become scenery the flag can drape over (D59). Re-checked every ~64 frames per flag
(staggered), so placing or picking up furniture takes effect within about a second. Tunable: `FloppyFabrics_blockHeight(m)`,
0 = never blocked. Test: `InteractionsTest.fridgeInFrontOfAWallFlagBlocksIt` with the fridge's real geometry.

**D59 · Scenery colliders.** Static AABBs from the tile geometry of objects within the cloth's reach (rectangle
diagonal from the origin), on the flag's level and the one below. Skipped: the flag itself, other registered flags,
loose items, anything behind a wall flag's own wall plane, and **any shape the reference pose already touches** — the
vanilla art already shows the flag there, so zero wind stays pixel-identical to vanilla, and the flag's own wall is
dropped this way (the plane clamp handles it). At most 14 per flag. Result: a pole flag no longer swings through the
building beside it; a wall flag billowing over a counter lands on top of it.

**D60 · Bodies and air wash.** Every simulated frame (far-LOD flags every 4th frame):
- **Players and zombies** from the moving-object lists of the squares in reach: cylinder r = 0.25 m, 1.8 m tall
  (0.6 m when crawling or sitting on the ground). Dead ones and players inside a vehicle are skipped. Velocity =
  `getMovementLastFrame()` / real frame seconds (`IsoMovingObject.update`, `IsoMovingObject.java:1123`).
- **Vehicles** from `IsoChunk.vehicles` of the chunks within reach + 5 tiles (each vehicle is listed in the chunk of its
  centre, as `IsoGridSquare.getVehicleContainer` does): oriented box from `getPoly()` (world footprint corners), from
  0.15 m above ground to `script.getExtents().y + 0.4` m (body height plus wheels; approximate). Velocity:
  `getLinearVelocity()` (physics x/z = world x/y, `BaseVehicle.java:1935`), else `getCurrentSpeedKmHour()` × forward
  vector for remote vehicles without physics.
- **Air wash** added to the flag's wind (not reduced by a wall's exposure, it is local air): moving vehicles within
  3 m of the cloth centre add 0.6·v·(1 − d/3)² plus a sideways bow wave 0.25·|v|·(1 − d/3)² away from the vehicle;
  characters running faster than 2.5 m/s within 1.2 m add 0.35·v·(1 − d/1.2)². Capped at 20 m/s. So an indoor wall flag
  (no climate wind) still stirs when someone runs past, and a car speeding past a pole flag makes it snap.
- Bodies behind a wall flag's wall (other room, outside) are ignored.
Animals are not included. `FloppyFabrics_interactions(false)` restores the 0.1.0 behaviour (wind only).

### Phase 6 status
Built, 49 unit tests pass (12 new), `verifyPatches` applies all five patches to 42.21.0, deployed
(jar SHA-256 `fb6e4380112ebaac8eed9bce291ef173ac8544cce198314e87d2e203cb31088d`). **Not yet run in-game**: no collision, blocking or wash behaviour and no CPU cost has
been observed in the game. Test sheet: `docs/PHASE6_TEST.md`.

## Phase 6b — in-game feedback on 0.2.0 (2026-11-09)

User report after playing 0.2.0: (1) the flag returns to idle too quickly after an interaction; (2) when a character
interacts with it, the flag sinks into the wall instead of staying in front; (3) the flag is invisible when the
character is inside the building — use that as the cue for a thicker wall collider.

**D61 · "Sinks into the wall" was depth, not physics; fixed per vertex. Plus a thick wall.**
*Cause, traced:* the wall plane clamp kept every particle at w ≥ 0 (tests), but wall-flag vertices kept their rest-pose
depth (D24/D36). Fragment depth = `mix(zDepthBlendZ, zDepthBlendToZ, d)` with `d` sampled from the depth texture at the
vertex's depth UV (`media/shaders/tileWithDepth.frag`); per-quad `TextureDraw.z` is not used by that shader.
`IsoDepthHelper.calculateDepth` makes a point nearer by 0.00144 per tile of x+y and 0.00118 per metre up. Wind moves cloth
*out* of the wall, which lands on screen over *farther* wall pixels — always visible. A body pushes cloth *along* the
wall (up, sideways); after ≈0.14 m toward the camera or ≈0.17 m up, the wall pixels under it are nearer than the vertex's
rest depth + the 2e-4 bias, and the wall hides it. That matches the report and why 0.1.0 wind never showed it.
*Fix:* `WallDepth` computes, from each vertex's screen offset, the depth of the wall surface it is now drawn over; if that
is nearer than its rest depth, the vertex samples its depth UV that much higher up the same wall (`SpriteMesh.drawWall`),
so it gets exactly the wall's depth there and the existing bias keeps it in front. Characters in front still hide it
correctly. Out-of-wall motion keeps the rest depth (0.1.0 behaviour). The lift stays inside the cloth's own rectangle;
any part a vertex near the pinned top could not get becomes extra bias for that flag on its next draw
(`Hooks.onStartTileDepthShader`, capped at 6e-4 per D33). `WallDepthTest` checks the math against the game's formula on
both wall orientations.
*Thick wall (the user's cue):* the flag's own wall now has a thickness — from its tile geometry (the box touching the wall
line: 0.0466 m for house walls; 0.047 m if none) + 0.03 m of cloth. (a) Bodies never push cloth *into* the wall: when the
nearest exit from a body points into the wall, the cloth leaves sideways along the wall, over the body or under it
(`Colliders`, wall-aware exits for cylinders and boxes). (b) Cloth that a body has moved along the wall stands off it by
min(thickness, 0.5 × along-wall displacement), so bunched cloth sits proud of the wall; the rest pose is untouched
(zero displacement → zero standoff), and wind-only motion is unaffected (applies only after a contact). Bodies behind the
wall plane (inside the building, for an outside flag) were already ignored (D60) and still are.

**D62 · Gradual settling after an interaction, and no more stuck folds.**
*Settling:* after a body touches a cloth, (a) pose memory starts at 50% and smoothsteps to full over 3 s instead of
pulling at once, (b) it may not fall asleep for 4 s, and (c) the final snap waits until every particle is within 4 mm
(under a pixel) instead of 2 cm. Wind-only behaviour is unchanged. `Cloth.setContactSettling(ramp, floor, settle, snap)`.
*Why a 50% floor, not 0:* measured with a probe (body walking through at 3 m/s from 12 directions, then calm): starting
pose memory at 0 left the limp pole flag in another fold in 4 of 12 directions — D50's finding that it needs strong memory
to find its own fold.
*Stuck folds (a 0.2.0 bug found by the same probe):* with 0.2.0's settings the **wall** flag stayed 20–29 cm off its
rest pose for ever in 4 of 12 directions: the push folds it against the wall, and its weak pose memory (0.5/s) cannot
beat the constraints holding the fold. Now, after 3 s (4 s after a contact) of no wind and no contact, pose memory grows
×1.5 per second up to ×20, so a fold lets go smoothly instead of never.
*Measured (probe, 12 directions):* nothing stuck for either flag; at 0.5 s after release the pole is still 0.19 m off
home (0.2.0: 0.06 m) — a visibly gentler return; worst time to rest: pole 5.9 s (0.2.0: 3.3 s), wall 9.9 s (0.2.0:
never, in 4 directions). Regression test `ColliderTest.neverStuckAfterWalkThrough`.

### Phase 6b status
0.2.1 built, 57 unit tests pass (8 new), `verifyPatches` applies all five patches, deployed (jar SHA-256
`be28a315f3aff84783bcdf2961d17fc44ae8153ca520ed3ff28abb69227dcfb4`). **Verified in-game by user report
(2026-11-09): "it works"** — the three reported issues are resolved. Per-step results of `docs/PHASE6_TEST.md` and
CPU figures were not recorded.

## Phase 7 — curtains (2026-11-09)

Request: physics for every curtain inside buildings, simulated only while its window is **open or broken**.
Evidence from build 42.21.0's decompiled source (pz-mcp-server `pz_read_java`, Vineflower) and the game's `media/`.

**D63 · What a curtain is (traced).** `IsoCurtain extends IsoObject`; its orientation is the tile type
`curtainN/S/W/E` (`IsoObject.getType()`, set from the tile property of the same name). Vanilla tiles:
`fixtures_windows_curtains_01_*` and `_02_*` (144 tiles; `newtiledefinitions.tiles.txt`), each row of 8 = closed
W/E/N/S then open (+4). `IsoWindow.HasCurtains()` (IsoWindow.java:152) defines where they hang:
`curtainN`/`curtainW` on the window's own square, `curtainS`/`curtainE` on its opposite square. So, from the curtain:
N → window on (x, y) north; W → (x, y) west; S → (x, y+1) north; E → (x+1, y) west. Curtains are plain sprites
(`IsoCurtain.render` → `super.render`); only `fixtures_windows_curtains_01_16` has a 3D sprite model
(`spriteModels.txt`, `SheetDoorClosed`), used only on doors (`curtainOffset` comes from a door sprite) — doors have no
window, so it is never simulated. Curtains have their own depth textures (`tileDepthTextureAssignments.txt`), not the
wall preset.

**D64 · A curtain is a wall cloth with two more facings; its geometry is measured at runtime.** Same renderer as wall
flags (vanilla image + displacement field, D36), so a calm curtain is pixel-identical to vanilla. New facings
`N` (curtainS, on the south edge, room to the north) and `W` (curtainE, east edge, room to the west): same screen axis
as S/E, origin on the far edge, **normal flipped** (`AnchorFrame.flipNormal`) so the plane clamp keeps the cloth on the
room side. No data file: the cloth parallelogram comes from the sprite's trimmed rectangle (`Texture` offset/size in the
2× frame): pinned top-left = trim top-left (+½·width down for W/E-axis curtains, whose top edge rises to the right),
height = trim height − ½·width. Measured vanilla trims fit: e.g. `_01_2` (curtainN) trim x 59–122 on the north wall
line 64–128. Curtains under 36 px (≈0.46 m) of cloth stay vanilla — rolled-up sheets (`_01_20..23`) and rolled
blinds (`_02_4..7`) are bundles, not hanging cloth. Mods' curtains work the same way (detected by tile type).

**D65 · Only open or broken windows (the request).** Window state, per curtain: `IsoWindow` on the square above →
destroyed (smashed or glass removed) = 1.0, open = 0.6 (a sash is a half opening), closed = 0; barricaded × 0.35;
an empty `IsoWindowFrame` (no window object) = 1.0; nothing found = 0 (e.g. sheets on doors). Player-built
`IsoThumpable` windows are not handled (limitation). A curtain whose window is closed is not reclassified: it stays
in vanilla's cached chunk layer at zero cost. If the window closes while it is moving it keeps settling (no wind, no
bodies) until asleep, then vanilla draws it again — no snap.

**D66 · Re-classification on window changes.** Windows are always in vanilla's per-frame layer, so vanilla never
invalidates the chunk when a window opens. Three new advices call `IsoObject.invalidateRenderChunkLevel(256)`
(`DIRTY_OBJECT_MODIFY`, what `IsoCurtain.ToggleDoor` itself uses) on `window.HasCurtains()`:
`IsoWindow.ToggleWindow(IsoGameCharacter)` exit, `IsoWindow.smashWindow(boolean, boolean)` exit (the 0/1-arg
overloads delegate to it), `IsoWindow.syncIsoObjectReceive(ByteBufferReader)` exit (state from the server in MP).
Opening/closing the curtain itself already invalidates (`IsoCurtain.ToggleDoor`, `invalidateRenderChunkLevel(256L)`).

**D67 · Wind through the window.** Only if the square on the other side of the window `isOutside()`. With the
climate wind w scaled by `curtainExposure` (0.5) × openness: inflow = w·n (n = the room side); the cloth is driven by
n·(max(inflow, 0) + 0.15·|w|) + 0.3·(w − (w·n)n): wind into the room billows it, a leeward window still breathes
(the 0.15 draft), wind along the wall sways it. Wind out of the room presses it to the window plane (clamp), as in
reality. Bodies and air wash act as for flags (D60), but only while the window is open/broken.

**D68 · Curtain profile.** `ClothProfiles.CURTAIN`: 5×9 grid, 0.3 kg, stiffness (1, 0.8, 0.03) — softer bend than a
flag so it folds — damping 0.03, Cd 0.8, top edge pinned (the rod), clamp to the window plane; far LOD 4×6. Never
"blocked" by furniture (the 1.5 m rule is for flags hung *on* walls; furniture under a window is normal), but furniture
is scenery it drapes over.

**D69 · Depth.** Curtains get the same toward-viewer bias as wall-overlay flags in the per-frame pass (D30/D33), as a
precaution: they are drawn with `GL_LEQUAL` against the cached wall depth at the window line. Not yet observed in-game.

**D70 · Controls.** `FloppyFabrics_curtains(bool)` (default on; off re-bakes curtains as vanilla),
`FloppyFabrics_curtainExposure(x)` (default 0.5); status shows `curtains{defined layer closedDraws rebakes windowEvents}`.

**D71 · The pz-mcp-server decompile is not build 42.21.0 (found while building).** Its source
(`D:\ZomboidDecompiler\…\source`) has `IsoGridSquare.getWindow(boolean)`, `IsoWindow.getNorth()` and a 1-argument
`syncIsoObjectReceive`; the installed jar has `getWindow(GridSquareEdge)`, `isNorth()` and
`syncIsoObjectReceive(ByteBufferReader, UdpConnection)` (javac errors, then reflection on the jar). Every curtain-related
body was therefore re-read from the **installed jar**, decompiled with Vineflower 1.12 into a scratch directory:
`IsoWindow.HasCurtains`, `ToggleWindow`, `syncIsoObjectReceive` (no render-chunk invalidation in either), `IsoCurtain.render`,
and `IsoGridSquare.getEdgeElement` — `getWindow(SOUTH/EAST)` returns the north/west window of the square to the
south/east, which is exactly a curtainS/curtainE's window. Treat that MCP source as a lead, not evidence, for this build.

## Phase 7b — player sheets, light through curtains, metal barricades (2026-11-09)

Request: (1) sheets hung by the player do not move; (2) a moving closed curtain at an open window should make the room's
light fluctuate subtly, without excessive flicker; (3) a window barricaded with metal sheets is a closed window.
Evidence: the installed 42.21.0 jar, decompiled with Vineflower 1.12 into the scratchpad (D71).

**D72 · Sheets are 3D models; while their window is open they are drawn as their 2D sprite.** `IsoWindow.addSheet` places
`fixtures_windows_curtains_01_16..23` (open = rolled 20..23, closed = hanging 16..19). All eight have a sprite model in
`media/spriteModels.txt` (`Base.SheetDoorClosed` / `SheetDoorOpen`), and window tiles carry a `CurtainOffset` in
`tileGeometry.txt` (`TileGeometryFile` → `IsoSprite.setCurtainOffset`; 286 tiles incl. `fixtures_windows_01`).
`IsoCurtain.render` draws the model when `curtainOffset != null && getSpriteModel() != null`, and `IsoObject.render` →
`renderModel` returns before the sprite path, so `Texture.render` (our hook) is never reached: that is why sheets never
moved. Deforming the model is out of reach; instead a new exit advice on `IsoObject.getSpriteModel()` returns null for a
curtain **we have moved to the per-frame layer** (window open/broken or still settling), so the vanilla sprite path draws
its 2D sheet sprite and our cloth mesh bends it. Behind a closed window it is the vanilla 3D model again. Cost of the
advice for every other object: one null check and one `instanceof`. Visible consequence: when the window opens the sheet
switches from the 3D model to the 2D sheet art (and back after it settles once the window is closed). A rolled-up sheet
(open state) is too short to hang (D64) and stays the model.

**D73 · Light through a moving closed curtain = one dim lamppost light per curtain, changed at most 4×/s.** Vanilla
gives a *closed* curtain a fixed light transmission (default 0.33, `LightFilterIntensity`) uploaded per chunk in
`LightingJNI.updateChunk`; changing that per frame would mean re-uploading chunks. The vanilla precedent for a light that
varies is `IsoTelevision`: one `IsoLightSource` added with `IsoCell.addLamppost`, recoloured later with
`IsoGridSquare.recalcLightTime = -1` and `GameTime.lightSourceUpdate = 100`; `LightingJNI.checkLights` pushes the new
colour (`setLightColor`, ×2) when `r/g/b` differ from what it sent. Lampposts are not saved (`IsoCell` only clears them).
Our light: on the curtain's own square (the room side for all four facings), radius 3, local to the building, warm
daylight tint. Strength = gain (0.12) × outside sky light (`GameTime.getSkyLightLevel`) × smoothstep(gap), gap = mean
outward lift of the cloth / 0.35 m. Only for a **closed** curtain (an open one already lets the light in) at a live,
outdoor window and with the cloth awake. Anti-flicker: exponential smoothing (τ = 0.35 s), quantised to 1/48, pushed at
most every 15 frames and only when the quantised value changes; faded out to 0 then removed when the cloth rests,
the window closes, the curtain is no longer drawn (sweep every frame from the UI hook), or the mod/curtains are turned
off. Lua: `FloppyFabrics_curtainLight(bool)`, `FloppyFabrics_curtainLightGain(x)`.

**D74 · Barricades.** `IsoBarricade` (jar): `isMetal()` = metal sheet (`getLightTransmission` 0), `isMetalBar()` = bars
(transmission 1), `getNumPlanks()` 0–4. A window's barricades on either side (`getBarricadeOnSameSquare/OppositeSquare`)
multiply its openness: metal sheet → 0 (**fully closed**, as requested), bars → 1, planks → 1 − 0.2·n. Replaces D65's
flat ×0.35. Adding/removing a barricade adds/removes an object, which re-renders its chunk; the draw-time gate (D65)
catches anything that is missed: the curtain settles and is re-baked.

**D75 · Bookkeeping.** A curtain that is classified as not animating is dropped from the reclassified set at once (so the
model suppression of D72 ends exactly when vanilla's layer is used again).

**D76 · Correction (in-game report 2026-11-09: player sheets still did not move). Curtains are already per-frame in
vanilla.** Every tile of `fixtures_windows_curtains_01` has `Translucent = true` in `tileGeometry.txt`;
`TileGeometryFile` turns that into `sprite.depthFlags |= 2` (jar, decompiled), and `calculateObjectRenderLayer` sends
such objects to `Translucent`/`TranslucentSE`, never `MinusFloor`. So our layer hook never sees a curtain:
- Ordinary curtains worked anyway, because the draw-time gate (D65) decides — that is what the user saw working.
- D72's model switch was keyed on "objects we reclassified", a set no curtain ever entered, so a sheet always drew its 3D
  model. **Fix:** `onGetSpriteModel` decides itself — curtain definition + window open/broken, or cloth still settling
  (`curtainAnimates`) — cached once per frame per sheet, only on the render thread (set from the render hooks). First
  use logs `first sheet drawn as its 2D sprite`.
- D65's "a curtain behind a closed window stays in the cached layer at zero cost" is wrong for vanilla curtains: they
  were always drawn every frame by vanilla; ours adds one window lookup per draw and returns to vanilla's quad. The
  re-bake/invalidation code stays for modded curtains without `Translucent` (harmless otherwise).

### Phase 7 status
0.3.0 built, 66 unit tests pass (9 new), `verifyPatches` applies all nine advices (three on `IsoWindow`, one on
`IsoObject.getSpriteModel`) to 42.21.0, deployed. In-game (user, 2026-11-09): curtains, light and barricades work as expected; player sheets did not move →
D76 fix, jar SHA-256 `7b1616d6db63482b26aabe5fb4090a7507bb864f99a1ef3294f9d053be093f59`. **D76 verified in-game by user report (2026-11-09): player sheets now move.** Per-step results and CPU figures of `docs/PHASE7_TEST.md` were not recorded.

## Phase 8 — fabric decorations (2026-11-10)

Request: cloth physics for the items made of fabric on `location_restaurant_pileocrepe_01`, `location_restaurant_pie_01`,
`location_restaurant_bar_smutz`, `location_military_knox_01`, `location_entertainment_theatre_01`,
`location_community_medical_01`, `location_community_church_small_01` and `walls_decoration_01`. Evidence: every sprite of
the eight atlases extracted from `Tiles2x.pack` (build 42.21.0, 1075 tiles) and inspected; tile properties from
`media/tile_definitions/newtiledefinitions.tiles.txt`; shapes from `media/tileGeometry.txt`; depth textures from
`media/tileDepthTextureAssignments.txt`.

**D77 · Free-hanging cloths: `inset`.** The hospital privacy curtains (`location_community_medical_01_41..47`, `_144..149`,
properties `cutN`/`cutW`, `Material = Fabric`) and the theatre stage curtains (`location_entertainment_theatre_01_92..94`,
`_101..103`, `cutN`/`cutW`, `MaterialType = Fabric`) hang from a ceiling rail across the **middle** of their square, not on
its edge: the S-facing cloth spans frame x 32–96 (the line y = 0.5 runs from screen x 32 to 96) and its hem meets the
floor line of y = 0.5 (frame row 208 at x 32) exactly; their tile geometry boxes sit at y ≈ 0.42 (medical, ±0.11) and
≈ 0.44 (theatre). Placing them on the edge would put the simulated cloth half a tile away from the picture (wrong
bodies, wrong scenery). New wall field `inset` (metres, [0, 1)): the cloth line is the facing's edge moved into the
square (`Projection.clothOrigin`; along the line the screen-x relation is unchanged, so the origin still draws on the
measured pixel — tested for every shipped wall entry). An inset cloth has no wall: `clampToAnchorPlane` is turned off
for its near and far profiles (as for pole flags), `behindWall` is false (bodies on both sides touch it), the thick-wall
standoff is 0, and it is never "blocked" (the 1.5 m rule is for furniture standing against a wall). They use the
`curtain` profile (folds). The rail is drawn in the same sprite above the cloth: the cloth is measured from the first
saturated pixel under the rail, and mesh vertices above the pinned top edge are never displaced, so the rail stays still.
The white curtains `_144..149` have the alpha masks of `_41, 42, 43, 45, 46, 47` (≤ 30 px differ) and share their
depth textures (`tileDepthTextureAssignments`), so they reuse the blue measurements. Rails `_40`, `_44` and theatre rods
`_95`, `_100` carry no cloth and are not entries.

**D78 · Depth bias for wall-attached cloths that are not WallOverlay.** D30/D33 bias wall-overlay flags toward the viewer
in the per-frame pass. The church banners are `attachedN`/`attachedW` wall objects (`MoveType = WallObject`), not
`WallOverlay`, and hang on the wall like one. The bias now applies to every wall cloth with `inset` 0 whose tile is a
`WallOverlay`, `attachedN` or `attachedW`, plus curtains (D69); free-hanging cloths and pole flags keep vanilla depth.
The Knox flags have neither property and their own depth texture (`location_military_knox_01_8`/`_11`); they are also
`Translucent` in `tileGeometry.txt`, so vanilla already draws them in the per-frame pass (as curtains, D76). Precaution,
not observed in-game.

**D79 · What was added, what was not.** Added (measured with the 2× frame, overlays checked by eye):
- `location_community_church_small_01_76..78` (S) and `_84..86` (E): banners (`CustomName = Banner`, `Material = Fabric`),
  single tiles (Lower/Middle/Upper are different designs, not one stacked banner). The art of `_77, 78, 84, 85` runs
  3–9 px below the floor line (geometry: the banner hangs ≈ 0.09 m off the wall); `h` stops at the floor line under the
  pinned corner so the cloth never rests below the floor (rows under it move with the hem).
- `location_military_knox_01_8..10` (S) and `_11..13` (E): one flag over a 3-tile sprite grid (`SpriteGridPos`). Each
  tile is its own cloth pinned along its top; seams can open while one part is pushed (limitation; no cloth spans
  objects yet). Top edges measured by a median fit of slope ±0.5 (their cut corners fool `flagtool.py measure`).
- `location_restaurant_bar_smutz_23`: the white banner (`WallOverlay`, Tiles2x only), measured with `flagtool.py`.
- D77's hospital and theatre curtains.
Not added in 0.4.0 (all added by 0.5.0 with simulations of their own, D80–D82), with reasons:
- Bunting (`walls_decoration_01_64..67, 72..75, 80..83`, `location_restaurant_bar_smutz_32..35`): pennants on a sagging
  string; no straight pinned top edge, and the string line is not a wall line. Needs its own kind.
- Awnings (`walls_decoration_01_68..71, 84..87, 92..95, 100..103, 108..167`, `location_restaurant_pileocrepe_01_4..5`,
  `location_restaurant_pie_01_4..5`, `location_restaurant_bar_smutz_12..15`): sloped or domed canopies stretched on
  frames; a hanging-cloth model would make them sag off their frames. Needs its own kind (e.g. a framed canopy with a
  flutter of the valance only).
- Church altar cloth (`location_community_church_small_01_40..43`): draped over an altar, i.e. resting on furniture.
- Everything else on the eight atlases is not fabric (walls, signs, furniture, posters, string lights, the
  pileocrepe/pie atlases have only the awnings as fabric) — `walls_decoration_01_16..19` were already animated.

### Phase 8 status
0.4.0: 69 unit tests pass (3 new: inset parsing, free-hanging placement, wall-hung placement; the origin round-trip test
now covers all 35 wall entries), `verifyPatches` applies all advices to 42.21.0, deployed to `mods/FloppyFabrics` (jar SHA-256
`fcb3ac5709da7fc04bea8846cd538ccb632ab7bb97ce9acf592addd6fc14ec0f`). **Not yet tested in-game.**

## Phase 9 — strings, canopies and drapes (2026-11-10)

Request: cloth physics for every fabric object D79 left out — bunting, awnings and canopies, the altar cloth — plus the
outdoor string lights, with dedicated simulations where the flag cloth does not fit, without regressions. Evidence:
`newtiledefinitions.tiles.txt` (CustomName/Facing/SpriteGridPos/lights properties), every sprite extracted from
`Tiles2x.pack`, pz-mcp-server (`pz_search_java` for `HasLightOnSprite`) and, because that decompile is an older build
(D71), the installed 42.21.0 jar decompiled with Vineflower (`IsoObject`, `IsoSprite`, `FBORenderCell`).

**D80 · Strings are not cloth sheets: `StringLine`.** Tile properties: `CustomName = Bunting` (`walls_decoration_01_64..67,
72..75, 80..83`; `location_restaurant_bar_smutz_32..35` has the same pictures, `CustomName = CustomName`) and
`CustomName = Lights` (`walls_decoration_01_76..79` Rainbow, `88..91` Small, `96..99` Large; `exterior`,
`HasLightOnSprite`, `lightswitch`). `lighting_outdoor_01_48..51` (also "Lights") are flood lights and
`lighting_indoor_01_56..58` metal lamps: not strings. Each string is two tiles (`SpriteGridPos` (0,0)+(1,0) facing S,
(0,0)+(0,1) facing E). Fitting the top of the opaque pixels of both tiles on the edge line with a parabola: every
string spans the full 2 m edge at ≈ 2.35–2.47 m (the top of a 2.449 m wall) with a sag of 0.20–0.24 m; pennants hang
≈ 0.22 m. A pennant sewn along its top cannot be a hanging rectangle pinned on a straight edge (D79), so: a 12-segment
Verlet chain pinned at both ends (inextensible PBD segments, 16 iterations: 6 let it stretch 25 % at 30 m/s), one
pendant particle per interior node at the hang length — pennants held in the plane perpendicular to the local tangent
(they swing about the string, never along it) with flat-plate drag ½ρ·Cd·A·(v·n)|v·n| on the pennant's normal, bulbs
free pendulums with sphere drag — thin-cylinder drag on the string, 1/120 s step, settle → reference, calm restore,
sleep exactly on the reference. Both tiles of a string list its whole geometry relative to themselves; the instance is
keyed by the absolute end points (cm), so they share one simulation and the seam between them cannot open. A pixel is
placed along the string by its frame x; below the string's rest line it blends toward the pendant there (a rigid swing
up to 1.5 × the hang length).

**D81 · Canopies are not hanging cloths either: `Canopy`.** 84 sprites (`CustomName = Canopy`: `walls_decoration_01_68..71,
84..87, 92..95, 100..103, 108..167`, `location_restaurant_bar_smutz_12..15`, `_pie_01_4..5`, `_pileocrepe_01_4..5`).
Alpha masks group them into 31 shapes in color variants. Fabric stretched over a frame is held on every edge, so the
eye reads two things: the panel breathing and the valance fluttering. Panel: the two lowest membrane modes
sin(πs)sin(πt), sin(2πs)sin(πt) as oscillators with damping and a cubic large-deflection stiffening κa³; driven by
½ρ(Cn(w·n)|w·n| + Cl|w∥|² + Cg|w|²η); κ set so 15 m/s straight at the panel gives 6 cm (cap 10 cm). A linear membrane
cannot be both slow (visible) and stiff (cm-scale deflection) — f₁ = 2.2 Hz needs T ≈ 4 N/m, which would sag ≈ 2 m —
the cubic term is what real fabric does. At the cap the stiffened frequency is < 300 rad/s, so ω·h < 2 at the 1/240 s
step (tested). Valance: K = 8 uncoupled hinged strips, θ'' = −(3g/2L + k)sinθ − 2ζωθ' + (3ρCd/4ρ_sL)·cosθ·v|v| with the
projected-height cosθ; k = 60 s⁻² (coated canvas) keeps a 3 m/s breeze near 24°; tapered to zero at the hem's ends
(sewn to the frame corners). Picture: per 4-px column, panel top → valance top (pivot) → hem, from the alpha mask after
a 5×5 opening (removes the frame's 2–3 px bars and legs). The valance band (14–18 px ≈ 0.2 m) runs along the hem only:
for straight canopies where the smoothed outline follows the hem's iso slope (+0.5 along x, −0.5 along y; a line fit
over ±12 px, because scallops and 4-px steps defeat a local gradient), for round ones the low part of the outline
(within 28 px of its lowest point). Its top is a smooth line above the scallop tips. Back views of plain canopies
(`92/93/108/109/124/125/136/137/140/141`, curved `95/111/127/139/143`) show no valance: panel only. Panel normal and hem
direction come from the family and the tile's `Facing` (tilt 30–35° toward it; round hems turn by 90° or 180°).
Generated by `tools/decotool.py` into `media/floppyfabrics/decorations.json`; overlays checked by eye for every shape.

**D82 · Altar cloth = a drape (a wall cloth over furniture).** `location_community_church_small_01_40..43` (Altar,
Decorated, `Surface = 34`) are one sprite each for wood and cloth. The hanging part *is* a cloth on a straight edge, so
it reuses the wall cloth, with a new `drape` flag: the altar's face is the plane the cloth may not pass (clamp kept,
unlike a free-hanging inset cloth), never blocked, standoff = the cloth's half thickness, and the wall mesh inserts
columns at the cloth's left and right edges and moves nothing outside them (the altar beside it stays still).
Faces: 40/41 east (top edge rising to the right), 42/43 south. Inset from an altar top at Surface 34 px (1x) ≈ 0.87 m:
40/43 at 0.52/0.54 m, 41/42 on the tile edge (the computation gives −0.06, clamped to 0).

**D83 · One gust field for all decorations; their bodies and air.** `GustField`: gusts advected downwind,
g(t − (r·ŵ)/U) (frozen turbulence), fixed seed, sampled at each particle/flap's world position with a shared real-time
clock — so two tiles of a string, or a row of market stalls, are hit by one gust front a moment apart (tested: same
point and clock ⇒ identical motion; g(t, x) = g(t + Δx/U, x + Δx·ŵ)). `BodyScan` reuses the flags' constants for
characters, vehicles and air wash around an arbitrary box (the flags' `Interactions` code is untouched): strings get
body colliders (in practice only tall vehicles reach 2.2 m), canopies only the air vehicles and runners move.

**D84 · Lit string lights draw an `_on_` overlay; it is bent with the same motion.** Jar: `IsoWorld` sets
`HasLightOnSprite` when a `<tileset>_on_<index>` sprite exists; `IsoObject.hasAnimatedAttachments` creates that overlay
and `renderAnimatedAttachments` draws it via `IsoSprite.render → renderCurrentAnim → performRenderFrame(…, obj, …)` in
`FBORenderCell.renderAnimatedAttachments`, which sets `renderTranslucentOnly = true`. So our existing performRenderFrame
and Texture.render advice see it, with the light object: `FlagRegistry` maps every `<tileset>_on_<n>` name to the base
sprite's definition (not counted as a definition), the same instance is found and (already stepped this frame) only
drawn again. The light source itself stays put.

**D85 · Architecture.** `FlagDef.Kind` gains LINE and CANOPY ("decorations"); `Hooks.onTextureRender` hands them to
`Decorations` before any flag/curtain code, inside the same failure isolation. They have their own instances
(`LineInstance` keyed by geometry, `CanopyInstance` by object, both evicted when unseen), their own LOD (half mesh beyond
the flags' LOD distance × zoom), sleep → vanilla quad, and `SpriteMesh.drawField` — a displacement-field mesh sharing
`SpriteMesh`'s capture/emit (refactored into `begin`/`finish`, behaviour unchanged for flags). No new advice; all
previous ones still apply (`verifyPatches`).

### Phase 9 status
0.5.0: 92 unit tests pass (23 new), `verifyPatches` applies all advices, deployed to `mods/FloppyFabrics` (jar SHA-256
`67c0c5a45c72888548b2ef210261fa6414e980bc3d9413c47e9b1b3ae87acb32`). **Not yet tested in-game.**

## Phase 10 — flutter, multi-tile cloths, banners, soft contacts, detail (2026-11-11)

Request (user, 2026-11-11): floppier canopies and small fabric with continuous high-frequency flapping in strong wind;
the three-tile flag as one object with no gaps; much weaker player collisions; fabric physics for
`lighting_outdoor_01_4` (flags on light poles) and `signs_one-off_09` (a long multi-tile banner over the road);
a simulation-detail mod setting from 0.5× to 4×.

**D86 · Flutter instead of leaning.** A damped oscillator driven by mean pressure settles into a static deflection —
what the user saw ("pushed aside into a static inclined position"). Slack fabric in a strong wind flutters because the
air feeds energy into it (negative aerodynamic damping) until large-deflection stiffening limits it. Model: each canopy
membrane mode gets a Van der Pol term 2ζω·(1 − μ(U)(1 − a²/A(U)²)): μ = 0 below 4 m/s, rising to 1.6 at 8 m/s, so a
limit cycle exists from ≈6.5 m/s (μ > 1) with amplitude ≈ 1.2·A, A = 1 mm/Pa of dynamic pressure (≈ 6 cm at 10 m/s,
25 cm cap); the cubic stiffening κ (now set for 15 cm at 15 m/s, was 6 cm) raises the flapping frequency with amplitude.
Six modes (m = 1..3 across, n = 1..2 down; Γ_mn = 16/(π²mn) for odd m, n) with independent turbulence whose frequency
rises with U/width give local ripples rather than one bulge. Valance: flaps coupled by the hem's tension
(160 s⁻², a discrete wave equation), bending stiffness 60 → 15 s⁻², cap 0.8 → 1.1 rad, the same Van der Pol term, and
vortex shedding at f = St·U/L (St = 0.14: ≈ 7 Hz at 10 m/s for a 0.2 m valance) as a wave of 0.7 m running along the
hem. Pennants: shedding force 0.45 q at St·U/c along a 0.9 m wave, damping 0.25 → 0.12 /s. Stability: the stiffest mode
at the cap stays at ω·h ≈ 0.85 (tested); strings got unilateral tethers to both ends (the flutter stretched a 16-
iteration chain by 20 %). Tests: a 16 m/s gale has ≥ 2.5× the breeze's standard deviation, > 3 mean-crossings/s and
std > ½|mean|; the valance at 12 m/s flutters at > 4 crossings/s with neighbouring flaps correlated > 0.5.

**D87 · Multi-tile cloths share one simulation.** Tiles name a `group` and their offset from the anchor tile; the cloth
fields are in the anchor's 2× frame (a tile (dx, dy) away is shifted by (64(dx − dy), 32(dx + dy)) px). Instances are
keyed by (group, anchor square); each tile's mesh samples the same cloth through the shifted frame, so the field is
continuous across seams. Knox: `_8/_9/_10` at (0..2, 0) (SpriteGridPos) → one 2.5 m cloth (12×6); `_13/_12/_11` at
(0, 0..2). Street banner (`signs_one-off_09_312..327`, no tile-definition properties; `Translucent` in tileGeometry):
every tile's art lies on its west edge (frame x 0–64, top rising right → E); the right end of tile k meets the left end
of tile k+1 exactly after the shift for (0, −1) (e.g. 312's top at x 64 = 59; 313's at x 0 = 91 − 32), so they run north
from 312 — one 16 m × 1.2 m cloth (48×5) hung from a cable that sags ≈ 0.55 m (`topCurve`, 65 points from the art),
lashed to a pole at each end (`top_sides`), free in the air (`free`: inset-0 free-hanging, no wall plane). The cable
wires `328..335` are not fabric. Placement uses the anchor square whichever tile is drawn first; group pieces are never
blocked. Residual: the vanilla art of adjacent Knox tiles is offset by ≈ 5 px, which no shared simulation can hide.

**D88 · Soft contacts.** `Colliders` gained a per-body strength: a character resolves 30 % of its penetration per step
(friction scaled the same), so fabric dents where touched and slips past (test: a body inside a wall flag moves it
< 0.6× as far as a firm one); radius 0.25 → 0.2 m; a runner's wash 0.35 → 0.08 of its speed and 1.2 → 0.6 m range,
from 3 m/s. Vehicles keep full strength and their wash.

**D89 · Simulation detail 0.5×–4×.** One factor scales cloth grids (2..64 per side, far LOD too), iterations
(× √factor above 1×, never fewer), string segments (4..64, pendant mass and area per metre kept), valance flaps
(3..64) and render meshes (1..32). Pin layouts are defined by edges, so attachment points hold at any size; groups keep
one simulation at any size. A change is requested from any thread and applied at the next frame rollover on the render
thread (drop prototypes, instances, decorations, curtain lights; all rebuilt from rest). UI: PZAPI.ModOptions slider
(vanilla `media/lua/client/PZAPI/ModOptions.lua`: `create`, `addSlider`, `options:apply()` called by
MainOptions on Accept); vanilla only reads ModOptions.ini when the options screen opens
(`MainOptions:addModOptionsPanel`), so the file also loads and applies the value on `OnGameStart`. Strings in
`Translate/EN/UI.json`.

**D90 · Banners on light poles; cloths on attached sprites.** `lighting_outdoor_01_4` is a bare pole (no lamp, no
light; no `_on_` sprite in Tiles2x). The flags seen on Riverside's light poles are the pole banners
`signs_one-off_09_336/337` (blue Riverside County banners on a top arm, grommets at the lower corners) — a wall cloth
each, `free`, `top_and_bottom_corners`. A map can place them as separate objects (then they are flags like any other)
or as attached sprites of the pole object: `IsoObject.attachedAnimSprite` is drawn by
`renderAttachedAndOverlaySpritesInternal` through `IsoSprite.render → performRenderFrame(…, obj)` (jar), which our hooks
see with the pole as the object; `onCalculateLayer` now also reclassifies an object whose attached sprites include a
cloth, and `Instances` chains one instance per definition on an object (a pole may carry two banners). Not yet
observed in-game which way Riverside's map places them.

### Phase 10 status
0.6.0: 103 unit tests pass (11 new), `verifyPatches` applies all advices, deployed to `mods/FloppyFabrics` (jar SHA-256
`58e6295c5f56e52c5fb56951629b729c756c294e24ec12fef4e57d2bb2771f18`). **Not yet tested in-game.**

## Acceptance status (MVP)
| Criterion | Status |
|---|---|
| A wall flag and a pole flag visibly wave and react to wind strength and direction (B42 42.21.0) | **Verified in-game** (Phase 3 videos; both directions, 10/40/70 km/h) |
| No wind → identical to vanilla | **Verified** for wall flags (Phase 2 A/B, Phase 3 step 6). The pole intentionally shows the DGVFlags canvas (D11) |
| 50 flags < 1 ms/frame | Far LOD measured ≈0.47 ms; full detail **passed by user report** after D49 (figures not recorded); original defaults measured ≈1.5 ms |
| No errors in console.txt | No `[FloppyFabrics]` ERROR/WARN in any run except the deliberate `FloppyFabrics_testFailure()` |
| Disabling the mod restores vanilla; save/load unaffected | **By design** (no objects, no modData, client-only render changes); `FloppyFabrics_setEnabled(false)` verified in-game; disabling in the mod manager + reloading a save **not explicitly tested** |
| cloth-core has no PZ imports, tests pass | **Verified** (`checkNoPzImports` proven to fail on a planted import; 21 core tests) |
| Dedicated server no-op | **By design** (client jar path skipped by ZombieBuddy on servers); not run on a server |

## Open items (not guessed)
- Final acceptance checks (disable in the mod manager → reload save → vanilla; re-enable → animate; D52 log line):
  **skipped by the user on 2026-11-06**, MVP accepted as done. They remain untested; the design guarantees are in
  the acceptance table above.
- Known limitations (README §8): canvas always in front of its own pole (D37); wall flags stored as attached sprites
  are not caught; depth follows the rest pose (D24); occasional single-frame max ≈2 ms (avg is the metric).
- Wall flags stored as an *attached sprite* of a wall object would not be caught (layer reclassification keys on the
  object's own sprite). None seen so far; the test placements were separate objects.
- The canvas always draws in front of its own pole (D37).

**D91 · Drop the Any Wall Flags 3D (DGVFlags) dependency.** The pole flag was the only feature using it. Its canvas is now `media/floppyfabrics/pole_flag.png` (Magnific creation `YMjQSixWeC`, 2752×1536 downscaled to 512×286), full-bleed so `canvas.uv` = `[0,0,1,1]`; `mod.info` is `require=\ZombieBuddy`. Pole physics and rendering code are untouched; the path is data in `flags.json`. If the PNG can't load the pole still falls back to vanilla (Canvases). Supersedes D11's source of the texture.

**D92 · One name everywhere: Floppy Fabrics; `common/` folder.** The mod is unreleased, so the old working name is
gone from every identifier, not only the display name: mod id and folder `FloppyFabrics`, jar `FloppyFabrics.jar`,
package `pzmod.floppyfabrics`, data folder `media/floppyfabrics/` (also where other mods put their JSON), Lua globals
`FloppyFabrics_*`, ModOptions key `FloppyFabrics`, translation keys `UI_FloppyFabrics_*`, log tag `[FloppyFabrics]`.
No compatibility shims: nothing was ever published under the old names. `mod/common/README.txt` keeps the Build 42
`common/` folder present (an empty folder is not kept by git and may be dropped by Workshop uploads; `assembleMod`
strips `.gitkeep`). Supersedes the naming in D13 and D29.

**D93 · Curtains on the far side of their wall drew over it (in-game report 2026-11-19). Supersedes D69 for N/W.**
Screenshot: curtains seen from outside a house drew over the siding and shutters beside the window (closed window:
stippled; broken window: solid). Those are curtainS/curtainE (our facings N/W, D64): they hang on the room side of the
north/west wall of the next square, so that wall is **between the camera and the cloth**. D69 gave every curtain the
toward-viewer bias (2e-4) and D61's per-vertex lift, both meant for cloths in front of their wall; together they pulled the
cloth through the wall (bias alone ties/beats it, hence the stipple). *Fix:* `WallDepth.behindWall(def)` (wall cloth,
flipped facing, not free-hanging). For those: the bias is applied **away** from the viewer (same amount, plus the deficit
below), and instead of lifting, a vertex drawn over wall that is *farther* than its rest point samples its depth that
much lower on the cloth (`WallDepth.sinkPx`, mirror of `liftPx`; clamped to the quad's bottom, the rest goes to
`depthDeficit`). Moves toward the camera or up land over nearer wall, which already hides them: rest depth kept.
curtainN/curtainW (S/E, in front of their wall) are unchanged. Not yet verified in-game.

## Compatibility — Fence Sheets (2026-11-19)

Request: compatibility with the Fence Sheets mod (Workshop 3785740658, id `FenceSheets`, v1.4.2, author ragone).
Evidence: its `42/media/lua/shared/FenceSheets/FS_Core.lua`, `fencesheets.tiles`, `common/media/tileGeometry.txt`, and
every sprite of `FenceSheets.pack` extracted with `tools/flagtool.py extract` and measured.

**D94 · Fence Sheets covers are curtains with no window: always open.** The mod hangs a vanilla `IsoCurtain`
(`IsoCurtain.new(cell, square, openSprite, north)`, `FS.placeCurtain`) on tall see-through fences and empty door
frames. Its tiles carry `curtainN/S/W/E` (`fencesheets.tiles`), `Translucent = true` (`tileGeometry.txt`) and the
vanilla 8-tile block layout (closed W/E/N/S, then open +4), so D64 already turned them into curtain definitions, but
D65 found no window on their edge → openness 0 → they never moved. Now:
- `Curtains.coverOf(name)`: `fencesheets_01` = sheets (fence and doorway blocks), `fencesheets_02` = tarp blocks only,
  `fencesheets_03..06` (tall doorway, medium/short/low fence cuts) = sheet in block 0 (tiles 0–7), tarps after it.
  Keyed on the sprite name because a window-less curtain is otherwise ambiguous (vanilla sheets on doors, a curtain
  left on a wall whose window was removed must stay still).
- `FlagDef.cover`: openness is always 1 (nothing to close); wind comes in if the far side **or** its own side is
  outdoors (a fence stands in the open), with the window model of D67 (wind through the fence bellies it out, wind
  from its own side presses it to the fence — the mesh is still a plane behind it, so the clamp is kept). Exposure is
  `curtainExposure` × 1, as for a smashed window. Indoor doorways get no wind but are live, so people walking through
  push the cloth. The daylight of D73 is only added for a cover whose own square is indoors.
- Sheets keep the curtain profile. **Tarps** get `ClothProfiles.TARP`: 0.6 kg, stiffer (bend 0.08), Cd 0.9, pinned
  `TOP_SIDES` (the art shows grommets along both sides). A tarp run is up to three separate curtains, and its art is cut
  across the posts (a 3-run's middle segment spans 34–98 px, its cap 34–64 px, each on the same wall line), so every
  segment is its own cloth; with both sides pinned, the seam between two segments never moves and the run stays one
  surface. Sharing one simulation across the run (D87 groups) was not needed for that.
- Rolled-up (open) sheets and tarps measure < 36 px of cloth and stay vanilla, as rolled window sheets do (D64).
- No dependency: nothing changes when Fence Sheets is absent. No patch added. **Verified in-game by the user
  (2026-11-19):** fence sheets, tarp runs, far-side covers, doorways.

## Door sheets (2026-11-19)

Request (after the Fence Sheets work tested fine in-game): sheets hung on exterior doors should move too.
Evidence: `IsoDoor`, `IsoObject`, `IsoSpriteInstance` and `FBORenderCell` of the installed 42.21.0 jar, decompiled with
Vineflower 1.12 into the scratchpad (D71); `media/spriteModels.txt`, `media/tileGeometry.txt`.

**D95 · A door sheet is drawn by the door; while it can move, draw its 2D sprite and bend that.** Not an `IsoCurtain`:
`IsoDoor.addSheet` sets `hasCurtain`, `curtainInside` (hung from the door square's side), `curtainOpen` (rolled up);
`HasCurtains()` returns the door itself. Drawing (`IsoDoor.renderWallTile`, the path `FBORenderCell.renderTranslucent` /
`renderMinusFloor_DoorOrWall` takes): a door with a sprite model (`fixtures_doors_01/02` and `fixtures_doors_fences_01`
in `spriteModels.txt` — the ordinary house doors) calls `renderCurtainModel`, the `Base.SheetDoorClosed/Open` model at the
door's `curtain1/curtain2` attachment; a door without one draws `fixtures_windows_curtains_01_16..23` (the window-sheet
sprites) at 0.8 scale through `prerender2x*/postrender2x*`, with `IsoSpriteInstance.render(null, …)` — a **null object**.
Doors carry no `Translucent` in `tileGeometry.txt`, so they sit in the cached `MinusFloor` layer unless animating.
- **When it moves** (`DoorSheets.openness`): the sheet hangs (not rolled up) and is open to the air — its own square
  (`getSheetSquare`) is outdoors, or the door is open and outdoors is on either side. Indoors behind a closed door it
  stays the vanilla model. Exposure = `curtainExposure`, wind through `Curtains.throughWindow` with the sprite's facing.
- **Layer:** `onCalculateLayer` moves such a door to `Translucent` (as for flags), so the sheet is not baked.
- **Drawing:** new advice on `IsoDoor.render` and `renderWallTile` (enter/exit) remembers the door, and
  `onFrameEnter` takes it as the object of a null-object curtain-sprite draw — so the model-less 2D path reaches our
  Texture.render hook as any curtain does. New advice on the private `renderCurtainModel` (enter, skip) draws, instead
  of the model, the 2D sheet at vanilla's own 2D placement (`DoorSheets.placement`, the closed-sheet branch of
  `prerender2xN … postrender2xE` ported as a table) through the same sprite path; not while the door itself animates
  (`isAnimating`). Its return value is ignored by `renderWallTile`, and `renderCurtainSpriteOrModel` (which would read
  the skipped `false` as "draw the sprite") has no caller in this build. The cloth definition is the one generated from
  the sheet sprite (D64): the sprite's tile type gives its facing, the draw quad its 0.8 scale (`SpriteMesh.frameK`).
- **No bodies on door sheets:** the instance belongs to the door, whose square is not always the one the sheet is drawn
  on (S/E sprites are drawn on the neighbour), so world interactions would be a tile off. Wind only.
- Visible consequence (as D72): an exposed sheet on a model door switches from the 3D sheet to the 2D sheet art. Whether
  vanilla's 2D offsets line up with the 3D door's glass was the open question. **Verified in-game by the user
  (2026-11-19):** placement over the door, closed and open; one draw-order bug found and fixed (D96).
- Player-built doors (`IsoThumpable`) keep their own sheet code and are not handled.

**D96 · A door sheet on the camera's side of the leaf is drawn after the door (in-game report 2026-11-19).** Report: a
sheet on the outside of an exterior door, lowered and simulated, drew behind the door; it showed in front only while the
door was faded (player nearby). Cause (jar): in the per-frame pass `IsoSprite.startTileDepthShader` sets
`glDepthMask(false)` — 2D sprites test depth but never write it. D95 drew the 2D sheet where the 3D sheet model was drawn,
i.e. inside `renderCurtainModel`, which `renderWallTile` calls **before** the door model; the opaque door model drawn
afterwards then overwrote it (a faded door model blends instead, hence the report's difference). Vanilla's model-less
path avoids this by order alone: `postrender2x*` (the curtainN/W sprites, in front of the leaf) runs after the door,
`prerender2x*` (curtainS/E, behind it) before. *Fix:* `Placement.afterDoor()` (sprite N or W); such a sheet is held back
from `renderCurtainModel` (model still skipped, light colour copied) and drawn at the exit of `renderWallTile`, after the
door; S/E sheets are still drawn before it. Unit-tested against the table. **Verified in-game by the user (2026-11-19).**

## Sheets on the outdoor face of windows (2026-11-19)

Request (door sheets verified in-game): sheets hung on the **exterior** side of windows should move like a wall flag too.
Hanging there is vanilla (`IsoWindow.addSheet` hangs the sheet on the side the player stands on); the Fitted Sheets mod
(Workshop 3794207681, id `FittedSheets`, v1.0.4) keeps it and only swaps the sheet's sprite for one cut to the glass.
Evidence: its `FT_Core.lua` (it removes the vanilla curtain and places an identical `IsoCurtain` in the same slot,
wearing `fittedsheets_01_<class·8 + 4 + W/E/N/S>`; tile properties copied from the vanilla sheet tiles) and every sprite
of `FittedSheets.pack` extracted with `tools/flagtool.py` and measured: all 220 closed sprites of its 55 size classes
measure as hanging cloth (D64), all 220 rolled ones stay vanilla. So no Fitted Sheets-specific code is needed: its
sheets are generated curtain definitions like any other.

**D97 · A curtain whose own square is outdoors is in the open air.** D65 gated every window curtain on its window, so a
sheet hung outside a closed window never moved. `Curtains.outdoorFace` (curtain's square `isOutside()`, not a cover):
- openness is 1 whatever the window's state (also drives the per-frame layer and the 3D-sheet → 2D switch of D72/D76);
- the air is the wind itself (`Curtains.airOn`), not the through-the-window model of D67 — wind toward the wall
  presses it flat (plane clamp), wind away from or along the wall lifts and sways it, as on a wall flag;
- exposure 0.35, a wall flag's default (`Curtains.OUTDOOR_FACE_EXPOSURE`), instead of `curtainExposure` × openness;
- no curtain light (D73): there is no room on its side. Bodies act as on any live curtain.
Applies to vanilla sheets and curtains and to any mod's curtain tiles alike. **Verified in-game by the user
(2026-11-19)**, vanilla and Fitted Sheets sheets.

## Volleyball nets (2026-11-20)

Request: cloth simulation for the volleyball net sprites `recreational_sports_01_88..93`; each net is a multi-sprite
object and must move as one piece of fabric, while its poles stay still.
Evidence: the six sprites extracted from Tiles2x.pack (42.21) with `tools/flagtool.py extract` and measured column by
column; `tileGeometry.txt` (all six `Translucent`; `_88`'s box spans x ±0.8 m at z −0.1..0 about the square's centre,
`_91`'s the same along z); `newtiledefinitions.tiles` (only `BlocksPlacement`, no `SpriteGridPos`).

**D98 · A volleyball net is one confined, free-hanging cloth over three tiles.**
- **Layout from the art.** `_88/_89/_90` face S and run east: west pole (shaft x 33–41), middle, east pole (x 91–96).
  The net's top cable is the line y = 32 + x/2 in every one of the three frames, so with the D87 shift for (1, 0) and
  (2, 0) the three pieces join exactly (e.g. `_88`'s top at x 96 = 80, `_89`'s at x 32 = 48 + 32). `_91/_92/_93` are
  the same art mirrored (E sprite(x) = partner(125 − x), `_91`↔`_90`, `_92`↔`_89`, `_93`↔`_88`): facing E, running
  north from `_91`, offsets (0, 0), (0, −1), (0, −2). Placement direction is inferred from this continuity, as for the
  street banner; not yet observed in-game.
- **The cloth.** Net from its first to its last mesh column (cords to the poles excluded): S `{49, 56, 164, 70}` in the
  `_88` frame, E `{40, 74, 164, 70}` in the `_91` frame: 2.56 m × 0.89 m, a 16×6 grid (far 8×4). It stands on the
  middle line of its squares (`inset` 0.5, the line from screen x 32 to 96, matching the geometry box), so it is free
  hanging: no wall plane, touched from both sides. Pinned `top_sides` (cable on top, lashed to a pole at each end);
  the hem is free. Light and porous: 0.8 kg, Cd 0.35, almost no bending stiffness (0.02), exposure 1 (free-standing).
- **`confine` (new wall key).** A wall mesh covers the sprite's whole rectangle, and vertices outside the cloth take its
  nearest edge's displacement, so a free hem would have dragged the ground bar and pole feet with it. With `confine`
  the mesh gets columns at the cloth's side edges (as drapes, D82) and rows that follow its slope: the quad top, the top
  edge, `mesh` rows down to the hem, a still line `FlagDef.CONFINE_GAP_PX` (12 px) below the hem, the quad bottom.
  Vertices left/right of the cloth, above its top edge, or on/below the still line never move; the band between the hem
  and the still line holds only transparent texels and stretches with the hem. Rows of zero rest height (where the top
  edge meets the quad edge) are skipped. Not combinable with `topCurve`. Checked by drawing the layout over the six
  sprites: only net vertices move; the poles, cords and ground bar (y ≥ 200; hem + gap ≤ 161) are in still cells.
Unit-tested (grouping, pins, still poles and bar by the measured pixels; `confine` parsing). The fixed 3-tile grouping
was wrong for the map's nets and is superseded by D99; `confine` and the measurements stand.

**D99 · Variable-length runs; every tile draws its own piece (in-game report 2026-11-20).**
Report (screenshot): a net did not read as one object — a seam after its first tile and a separate bulge per tile — and
its right pole bent with the net while its foot stayed put. Two causes:
- **The map repeats the middle sprite.** The screenshot's net is six tiles (ground bar and pole spacing at the image's
  zoom: `_88`, `_89` × 4, `_90`). With fixed offsets (D98) each `_89` derived a different anchor square (its square − 1),
  so the net split into up to four unrelated simulations.
- **A D87 bug: tiles were drawn with the creator's definition.** `Hooks.simulateAndDraw` passed `inst.def` to
  `SpriteMesh.draw` — the definition of whichever tile created the shared instance — so every other tile mapped its
  pixels through that tile's offset. `_90` drawn with `_89`'s offset (1 instead of 2) put the cloth one tile right,
  over its pole: the pole sat between a moving cloth column and the still quad edge, hence the bend. The same bug
  affected the Fort Knox flag and the street banner (D87, never verified in-game). *Fix:* each tile draws with its own
  definition; the shared instance is created from `FlagDef.clothDef` (the cloth's own definition), never from the
  first-drawn piece.
**Design (`Runs`):**
- **Data:** a wall entry may carry `run {id, role: start|middle|end, next, cellsPerTile}`. Each role describes only its
  own tile's part of the cloth, in its own frame. `next` must be screen-rightward ((1, 0) for S/N, (0, −1) for E/W) so
  the run's cloth always grows right of its start tile. Not combinable with `group` or `topCurve`, not for curtains or
  drapes (validated at parse).
- **Load-time checks:** per run id: one start, at most one middle, one end; the same facing, line, `free`, `confine`
  and `next`; heights within 1 px; and every seam (start→middle, middle→middle, middle→end, or start→end) meets: the
  cloth's right edge equals the next tile's left edge shifted one square (±1 px), top edges meet (±1.5 px). A failing
  run is logged once and its tiles draw as vanilla — bad third-party data cannot produce a torn or misplaced cloth.
- **Draw-time discovery:** a tile walks its neighbours back to the start and forward to the end
  (`Runs.find`, through a `Grid` lookup so it is unit-tested without the game). It accepts only exactly start, middle*,
  end of the same run id and the current definitions, within 32 tiles (a hard bound on lookups); a gap, a foreign tile,
  a reversed order, a missing end or an unloaded square give no run → vanilla. Two nets end to end stay two nets.
- **Caching:** per object (weak keys), rechecked every 120 frames plus a per-object stagger, 30 after a failure, so
  picking up or building a tile is noticed within ~2 s and the cost is a handful of square lookups per tile per 2 s.
  Cleared with prototypes and instances on a detail change; rebuilt on every definitions load.
- **One simulation:** a run of n tiles is drawn through n synthesized group pieces (D87) of group `id#n`, offsets
  k·next, all carrying the whole cloth in the start tile's frame: width = end's right edge + 64·(n − 1) − start's left
  edge; columns `cellsPerTile` per 64 px + 1 (3..64; far LOD half); mass per tile × tiles. The anchor is the start
  square whichever tile is drawn first. Pieces are made once per (run, n), so all runs of a length share one prototype
  (no re-settling), and the length is in the key, so a run that grows or shrinks gets a fresh simulation while the old
  one is evicted when no longer drawn.
- **Mesh:** a confined piece gets `mesh` columns **per tile of cloth** (only those inside its quad are generated), so
  a long run stays as fine as a short one; vertex capacity raised to 72 × 40.
- **Nets:** start `_88 {49, 56.5, 47, 70}`, middle `_89 {32, 48, 64, 70}`, end `_90 {32, 48, 53, 70}`; E mirror
  `_91 {40, 74.5, 53}`, `_92 {29, 80, 64}`, `_93 {29, 80, 47}`; 5 columns per tile, 6 rows, 0.3 kg per tile.
Tests (`RunsTest`): a six-tile net found identically from every tile (one group, one anchor, one cloth definition);
each tile's own net maps to exactly its slice of [0, 1] with top edges on the cloth's top (the reported regression);
end poles outside the cloth; width, columns and mass scale with n; north-running E net; incomplete, reversed, mixed,
adjacent and over-long runs; load rejection of a bad seam and duplicate roles. 120 tests pass, `verifyPatches` applies
all advices. **Verified in-game by the user (2026-11-20):** the volleyball net moves as one piece, poles still. The Fort
Knox flag and the street banner (same draw fix) not yet re-checked.

## Car-wash entrance covers (2026-11-20)

Request: cloth simulation for the car-wash entrance covers `location_business_machinery_01_36` and `_37`.
Evidence: both sprites extracted from Tiles2x.pack (42.21) with `tools/flagtool.py extract` and classified column by
column (rail grey, strips yellow); `tileGeometry.txt` (each a thin vertical slab through the square's centre, rotated
for its facing, rail box ~2.2 m up); `newtiledefinitions.tiles` (only `Material = Fabric`, `AluminumScrap`, `CanScrap`:
not solid, so vehicles and people drive and walk through it).

**D100 · A car-wash entrance cover is a free-hanging curtain under its rail.**
- `_36` faces S (top edge slopes down to the right), `_37` faces E; the art is the same strip curtain mirrored. Five
  vertical strips hang from a grey rail across the middle of the square with a short mount post on top: the same
  geometry as the hospital and theatre curtains (D77), so `inset` 0.5 and the `curtain` profile.
- Cloth from the strips' first to last column, starting directly under the rail: S `{32, 34, 64, 159}`, E
  `{30, 65, 64, 158}`. The rail's lowest row lies one pixel above the top edge in every column and the mount post ends
  above it, so both stay still; `h` reaches the longest strip end (the strips hang unevenly, ±3 px). Checked by drawing
  the parallelograms over the sprites.
- The strips move as one cloth (the gaps between them stay as drawn); being free-hanging, it is pushed from both sides
  by people, zombies and vehicles passing through, and feels the wind on outside squares (exposure 0.35).
Unit tests unchanged in substance (`FlagsJsonTest` counts 62 entries); 120 tests pass. **Verified in-game by the user (2026-11-20).**


## Tents (2026-11-20)

Request: cloth simulation for the tents in the `camping_01`, `_03` and `_04` tilesets. Evidence: every sprite of the
three sheets extracted from Tiles2x.pack (42.21) and composed into whole tents by `SpriteGridPos`;
`newtiledefinitions.tiles` (`CustomName = Tent`/`Shelter`, `Facing`, `SpriteGridPos`, `GroupName`);
`lua/server/Camping/camping_tent.lua` (`camping_01_0..3` = the tarp tent), the entity scripts `LeanTo_Shelter`
(`camping_03_0..7`), `Tarp_Shelter` (`_8..15`), `Leather_Shelter` (`_40..47`) and `moveable.txt` (`TentYellow`,
`TentBlue`, `TentBrown`, `TentGreen` = `camping_04_0`, `_32`, `_64`, `_96`).

**D101 · A tent is a canopy without a valance.** Tent canvas is pegged at its hem and held by its poles and ridge, so,
like an awning (D81), it is held on every edge: what the eye reads is the canvas breathing and, in a gale,
flapping (D86) — not a hanging cloth. Each tile is one object with its own piece of canvas, so each is a `canopy` entry
(`flaps` 0) whose six membrane modes are zero on the whole outline of its piece; the seams between the tiles of one tent
are part of that outline and stay still, so the pieces cannot come apart.
- Sprites (104): `camping_01_0..3`; `camping_03_8..15` (tarp shelter), `_24..27` (improvised tent: pole and orange
  tarp), `_40..47` (hide shelter); `camping_04` in four colours × four facings on 2×4 grids, only the tiles that draw
  art (`0, 4..8, 12..15, 19..23, 27..31` + 32·k). Not fabric: the log lean-to `camping_03_0..7`.
- Outline per 4-px column from a **colour** mask, not alpha alone: olive tarp hue 38–75°, orange canvas bright and
  saturated, hide everything but the white fur (its poles, as brown as the hide, go with a 4-px opening instead of 2);
  `camping_04` nylon by alpha (guy lines and thin poles go with the opening; the inner tent moves with the fly). A pole
  standing in front of the canvas (a column more than half covered by opaque non-canvas pixels) becomes a zero-height
  column, so it stays still and the canvas on each side is pinned at it. Overlays checked by eye for every shape.
- Normal: the slope the camera sees — E when the tile group (the ridge) runs along y, S when along x; tilted 60° from
  vertical for tents, 45° for lean-tos; size per tile [1.0, 1.2] / [1.0, 1.4] m; exposure 0.5 (low to the ground).
- New canopy key `height` (m above the floor, default 2 = before): the canopy's centre for the gust field and the
  vehicle-wash box. Tents 0.7 m, lean-tos 1.0 m, so passing vehicles and runners at tent height move them.
Generated by `tools/decotool.py`; registry and previews regenerated. 121 tests pass (new: a tent at rest is vanilla,
its canvas moves in wind, its pole, ridge and the ground under its pegs stay still). **Verified in-game by the user
(2026-11-20)** after D102.

**D102 · Tents move at half the awning's pace.** Tested in-game by the user (2026-11-20): in a strong wind the tents
flapped too quickly; asked to halve the frequency. At 16 m/s the awning profile's fundamental crosses its mean about 39
times a second (flutter limit cycle, stiffened by amplitude, plus eddies at ≈ 0.6·U/width). Every tent entry now has
`timeScale` 0.5, and decorations (canopies and strings) now pass the gust/eddy clock scaled by `timeScale` as well as
the step: before, only the step was scaled, so the eddies kept their real-time frequency. The tent's motion is
therefore exactly the full-speed motion played at half speed — every frequency halves, amplitudes stay (test: the
modes of a half-speed tent after 2t match a full-speed one after t). Entries at `timeScale` 1 (all others) are
unchanged. 122 tests pass. **Verified in-game by the user (2026-11-20):** the tents look good at half speed.


## Military tent (2026-11-20)

Request: cloth simulation for the `location_military_tent_01` sprites. Evidence: all 104 sprites of the sheet extracted
from Tiles2x.pack (42.21) and checked by eye; `newtiledefinitions.tiles` (`WallW/N/NW/SE`, `WindowW/N`, `DoorWallW/N`,
`WestRoofB/M/T`, `isEave`, `curtainW/E/N/S`, `GroupName` Green/Tan Military); `IsoObject.renderWallTile` /
`renderWallTileDepth` (wall tiles go through `IsoSprite.renderDepth` with a `WallShaper` cutaway modifier, not through
`performRenderFrame`).

**D103 · The military tent's roof and gables are frame-held canopies; its eaves are valances; its walls stay vanilla.**
The sheet is a tent built like a house, green (0–63) and tan (+64). The user chose the scope (2026-11-20): roof,
gables and eaves; not the walls.
- Roof slopes (`16..31`, `80..95`): canopies without a valance like the tents (D101), membrane pinned on the whole
  outline, so ridge, eave line and the seams between tiles stay still. Facing read from each sprite's edges (the edge
  that keeps its height gives the ridge's axis): W `16, 17, 18, 22`, E `19, 20, 21, 23`, S `24, 25, 26, 30`,
  N `27, 28, 29, 31`. Tilt 25° (≈ 0.45 m rise per tile), size [1.0, 1.1] m, height by roof row
  (`WestRoofB/M/T` = 0.2 / 0.6 / 1.0 m above the level's floor).
- Gables (`40..45` along y facing E, `48..53` along x facing S; +64): the same, upright (normal horizontal).
- Eave strips (`32..34` out E, `37..39` out S; +64): the roof's edge past the wall, hanging between its guy ropes. All
  of the strip is valance (pivot = top: no panel), 4 flaps hinged at the roof's edge, its ends held (taper), so the
  corner where the rope is tied barely moves; the rope below fades out with the hem (LEG_FADE). `out` = the side the
  rope runs to its peg.
- Outline from alpha after a 5×5 opening (one canvas colour; the guy ropes go with the opening). Exposure 0.7 (up in
  the open), `timeScale` 0.5 like the tents (D102). Overlays checked by eye for every shape.
- Not animated: the walls `0..11` (vanilla wall renderer with cutaways: moving them would need a new hook and risks the
  see-through cutaway indoors); the ropes `35, 36`; the door/window flaps `56..63` are vanilla curtains and already
  follow the curtain rule (D63–D65; the rolled ones `60..63` are under `MIN_HEIGHT_PX`).
Generated by `tools/decotool.py`; registry and previews regenerated. 123 tests pass (new: the roof moves in wind and
stays still below its eave line, the gable stands upright, the eave swings below its hinge while the roof edge and the
rope's end stay put). **Verified in-game by the user (2026-11-20).**


## Training nets (2026-11-20)

Request: cloth simulation for the training net sprites `location_military_generic_01_48..59`. Evidence: the twelve
sprites (and the neighbouring 24–47, 60–63) extracted from Tiles2x.pack (42.21) with `tools/flagtool.py extract` and
measured column by column (rope = light pixels, wood = dark); `newtiledefinitions.tiles` (48–51 and 56–59
`BlocksPlacement`, `solidtrans`; 52–55 only `BlocksPlacement`; no `Facing`, no `SpriteGridPos`); no `tileGeometry.txt`
entry for any of them.

**D104 · The two training nets are runs with two middle sprites; the climbing ropes stay still.**
- **What the sheet holds.** Two nets, both facing E and running north (the beam and the net's top rise to the right):
  a cargo net under a beam, `_48` (south frame: post and knee brace), `_49`, `_50` (net), `_51` (north post); and a
  taller net between two staked posts, `_56` (south post and brace), `_57`, `_58` (net), `_59` (north post). Each net's
  pieces join exactly with the (0, −1) shift (top line y = c − x/2 in every frame). `_52..55` are a climbing-rope frame
  (two single ropes); not fabric, left as they are.
- **Runs may have several middles** (extends D99). Both nets have two different middle sprites, and a map may place them
  in any number and order, so a run id now takes any number of `middle` roles. Load checks every seam a middle can make:
  after the start, after every middle (itself included) and before the end. Discovery accepts any of the run's current
  middles. A tile draws the synthesized piece of its index with its own sprite, source and mesh
  (`Spec.piece(n, k, role)`; pieces of the first middle are the old `pieces(n)`, others are made once per
  (length, index, middle)). All pieces still share the start piece's cloth definition: one simulation per run.
- **Hanging net** (`training_net_hanging`): top line y = 152 − x/2, 21 px under the beam's lower edge (131 − x/2), so the
  beam, its lashings, `_48`'s knee brace (to x 76, 108 px down) and `_50`'s small bracket (to y 90 at x 121) are above
  the cloth and still; the net's top band is pinned anyway. `_48` from x 76 (the net between post and brace stays
  tied), `_49/_50` x 58, w 64, `_51` x 58, w 2 (its last rope stays tied to the post at x ≥ 72). Height 101 to the hem
  (251 − x/2). Inset 0.4 (post foot), 1 kg per tile, 5 × 7 grid, mesh 8 × 8.
- **Tall net** (`training_net_tall`): the art's top knots reach above the frame on `_57/_58`, so the top line is
  y = 66 − x/2 (≥ 5 px inside the frame at x 121); the knots above it are still. `_56` from x 72 (post x 32–50, brace
  to x 70), `_57/_58` x 57, w 64, `_59` x 57, w 10 (post from x 75). Height 172 to the hem (238 − x/2). The art's skewed
  lower-left skirt past `_56`'s post stays still (outside the cloth). Inset 0.5, 1.5 kg per tile, 5 × 10, mesh 8 × 10.
- Both: free-hanging and confined (D98), pinned `top_sides` (held at the top and at both ends), drag 0.35, almost no
  bending stiffness, exposure 1. Overlays of the cloth and still line drawn on all eight sprites and checked by eye.
Tests (`RunsTest`): every tile of 48-49-50-51, 48-50-49-50-49-51, 48-51, 56-57-58-59 and 56-58-58-57-59 finds the same
run, draws its own sprite and shares one cloth; mixed nets and headless runs are rejected; the wood of both nets lies
outside its cloth by the measured pixels. 125 tests pass. **Not yet verified in-game.**

## ZombieBuddy signing (2026-11-20)

Request: get a ZombieBuddy signature for the mod. Evidence: ZombieBuddy's `doc/ModSigning.md` and the
`zb-gradle-plugin` README (zed-0xff on GitHub); the installed ZombieBuddy 2.3.4 jar contains `ZBSVerifier` and
`KnownAuthors`, and its `ZBSVerifier.verify` parses our `.zbs` and fails only on the missing Steam-profile key.

**D105 · The jar is signed with the zb-gradle-plugin as Steam author svi_ra; the key lives outside the repo.**
- `pz-adapter` applies `io.github.zed-0xff.zb-gradle-plugin` 1.0.3 (latest on the Plugin Portal). `signJarZBS` signs
  the `jar` output (the plugin's default when there is no `shadowJar`) and writes `FloppyFabrics.jar.zbs` beside it.
- `assembleMod` depends on `signJarZBS` and copies the `.zbs` into `42/media/java/client/` next to the jar, so every
  `deployMod` / `deployWorkshop` ships a matching pair. Signing is on only when `zbsSteamID64` and `zbsPrivateKeyFile`
  are set (git-ignored `gradle.properties`); without them the jar ships unsigned, with a warning, and no stale `.zbs`.
- Signer: SteamID64 76561199001294613 (svi_ra), the account that uploads Workshop item 3842366760; ZombieBuddy checks
  that signer and uploader match. Key: Ed25519, PKCS#8 DER at `~/.signing/ed25519-private.der`, generated with the
  JDK's `KeyPairGenerator` (no OpenSSL on this machine). Public key
  `07747e406ab75140361389f88c0242f1ab458d897dcd686b56319d1e6d954c63`.
- Trust needs the public key published by the author: `JavaModZBS:<key>` in the Steam profile summary, and/or a PR
  adding `authors/svi_ra.json` to ZombieBuddy's registry. Both are manual; see `docs/ZOMBIEBUDDY_SIGNING.md`.
Checked: an independent Ed25519 check of the deployed Workshop-folder jar + `.zbs` passes. **Not yet verified in-game.**

**D106 · ZombieBuddy signing is paused until svi_ra is in the authors registry.**
- Players reported ZombieBuddy's "invalid ZBS" on 0.7.0. The live item was byte-identical to the build, and
  ZombieBuddy 2.3.4's `ZBSVerifier.check` on it returned ValidSignature. The failure is the key lookup: with no
  registry entry, ZombieBuddy fetches `steamcommunity.com/profiles/<id>` on every player's machine, and on any network
  or HTTP failure it returns "Could not verify signature" and blocks the mod. Reproduced with an empty trust store.
- An unsigned jar is allowed by default (`Loader.g_allowUnsignedMods = true`) and gets the normal approval prompt.
  So 0.7.1 ships without a `.zbs`: `zbsSigningPaused = true` in `pz-adapter/build.gradle` keeps `assembleMod` from
  signing or packaging one (`-PzbsSign=true` overrides it).
- Undo when zed-0xff/ZombieBuddy#148 is merged: ZombieBuddy downloads `authors.json` from GitHub master and caches it,
  so no ZombieBuddy release is needed. Set `zbsSigningPaused = false` and ship the next version signed.

## Compatibility with other Java mods that patch FBORenderCell (2026-11-21)

Report: on Big Bear Lake no cloth moved (flags, curtains, awnings), but hovering a tile with Better Tile Picker's
Tile layer info tool showed the simulation. Evidence: `console.txt` of 2026-11-21 has no "first flag seen" line;
ZombieBuddy logged `FBORenderCell` "Transformed (new load)" twice, first with our `calculateObjectRenderLayer` advice,
then with WindSway's four `FBORenderCell` patches. Across the saved logs, sessions with WindSway listed after
FloppyFabrics never classified a flag; the one WindSway session that worked (2026-11-09 19:54) applied ours later as
"retransformed" on top of WindSway's. Removing WindSway fixed it. The hover worked because highlighted objects are
drawn per frame by `FBORenderObjectHighlight`, whatever their layer.

**D107 · Cloth sprites reach the per-frame layer through their depth flag; the layer hook is watched and re-applied.**
- Cause: when two ZombieBuddy mods patch the same class before it loads, both transformers fire on the first load and
  the later one is built from the original bytes, so the earlier advice is lost. Mod order only picks the loser, and
  PZ's `loadModAfter=` only drives the mod list's auto-sort button, so neither is a guarantee.
- `LayerRoute` sets `IsoSprite.depthFlags` bit 2 (tile geometry "Translucent") on every non-curtain definition's sprite
  and its "_on_" overlay. `calculateObjectRenderLayer` then returns `Translucent`/`TranslucentSE` for them with no
  patch, which is where our hook put them. Bit 2 is read only there (bits 1 and 4 choose depth shaders), so drawing
  cost and depth are unchanged. The bits do not persist: loading a game rebuilds every sprite
  (`IsoSpriteManager.Dispose` clears `namedMap`) and `TileGeometryManager.initSpriteProperties` zeroes all bits. Marks
  are kept by sprite name and checked against the live sprite: a witness lookup each drawn frame plus a full re-check
  every 300 drawn frames, starting only once world sprites are drawn (the first build marked the loading world's
  sprites and missed the second world's). Each re-mark re-bakes the loaded chunks once. Only bits we set are cleared
  on disable/failure. The status line is logged once per world after 600 drawn frames, for reports.
- The hook stays for what is decided per object: curtains (window state), door sheets, banners drawn as attached
  sprites. `HookWatch`: if the world is drawn for 180 frames and the hook never ran, `LayerGuard` finds ZombieBuddy's
  `Instrumentation` (static field, `g_instrumentation` in 2.3.4) and calls `retransformClasses(FBORenderCell)`, which
  re-runs every installed transformer in a chain. If the hook is still silent 180 frames later it warns once.
- `FloppyFabrics_status()` shows `layerRoute=<sprites> layerHook=ok|restored|missing`.
Checked offline: 6 new unit tests; `verifyPatches` finds the Instrumentation and the retransform re-applies our advice.
Verified in-game 2026-11-21 (`layerRoute=194`, status logged per world). Upstream: the clobbering is ZombieBuddy's to
fix (not reported yet).

**D108 · The ObjectRenderEffects overload of Texture.render is hooked too.**
- Storm test with WindSway (2026-11-21): climate wind 103 km/h, layer route and hook fine, yet nothing moved. The
  counters stopped: `drawsReplaced` stayed at 96 from frame 608 to 7337, while `sheetsAs2D` (a window sheet drawn as
  a 2D sprite every frame) kept rising. `options.ini` has `doWindSpriteEffects=true`, and WindSway patches
  `Core.getOptionDoWindSpriteEffects` and `ObjectRenderEffects.update`.
- `IsoSprite.performRenderFrame` draws through `Texture.render(ObjectRenderEffects, x, y, w, h, r, g, b, a, modifier)`
  whenever `IsoObject.getObjectRenderEffectsToApply()` is non-null: vanilla's wind skew on `moveWithWind` sprites
  while that option is on, or a hit shake. That overload builds its own skewed quad and never calls the plain
  overload, so our draw hook never ran and the cloth stayed vanilla.
- `Patch_TextureRenderEffects` hooks it with the same `Hooks.onTextureRender` call. x and y are the same untrimmed
  position as in the plain overload (both add the texture offset), so nothing else changes; vanilla's skew is dropped
  because the cloth moves on its own. `verifyPatches`: each advice matches exactly one signature.
**Not yet verified in-game.**

**D109 · WindSway's object capture skips our cloth objects.**
- Toggle test (2026-11-21): switching WindSway off in mod options mid-game made the cloths move at once; on again,
  they were vanilla. `frameContexts` rose but `drawsReplaced` and the frame counters froze.
- Disassembled WindSway 0.6.0 (JDK 25 `java.lang.classfile`): its `FBORenderCell.renderMinusFloor_NotDoorOrWall` /
  `renderMinusFloor_DoorOrWall` patches call `GrassCapture.tryCaptureGrass` / `tryCaptureWall(IsoObject)` with
  `skipOn`. While WindSway is enabled, "wind sprite effects" is on and its drawer is ready, `captureGrassInner`
  takes almost every object in the per-frame pass (`renderTranslucentOnly`): it draws the plain tile in its own
  batch and vanilla's draw, ours included, is skipped. It leaves alone trees, characters, fires and a few other
  classes, classes with their own `render`, objects with a 3D model, highlighted objects (hence the tile picker's
  hover), WallOverlay/window tiles, roofs with seams, bloody walls, `depthFlags` bit 4 and objects with animated
  attachments. Not captured, it calls `BatchSequencer.onVanillaTranslucentDraw(object, wall)`.
- A first attempt cleared `moveWithWind` on cloth sprites; it changed nothing (the capture does not depend on it) and
  was reverted.
- `Patch_WindSwayCapture` hooks both methods on entry with `skipOn`: for objects `Hooks.keepFromWindSway` accepts (a
  cloth definition, an attached cloth, a door with a moving sheet) the method is skipped and returns false = "not
  captured", so vanilla draws them and our mesh replaces that draw. `WindSwayCompat` then makes WindSway's own
  `onVanillaTranslucentDraw` call (method handle, found once by reflection). Advice is inlined into WindSway's class,
  so it only calls the public `Hooks.onWindSwayCapture`. Without WindSway the classes never load; `verifyPatches`
  runs with and without its jar (`-PwindSwayJar=none`). `FloppyFabrics_status()` shows `windSwaySkips`.
Verified in-game 2026-11-21 with WindSway on: cloths move, `windSwaySkips` 13412 and `drawsReplaced` 13081 by
frame 615, 12 cloths at 4.8 ms per frame (detail 4.0x).

**D110 · Mod options: master switch, wind band, quality presets, feature switches.** Modelled on WindSway's options.
*Enable* calls `FloppyFabrics_setEnabled`. *Wind* is a band on the climate wind in the game's wind power units
(0..1, ×120 km/h, WindSway's scale): `WindProvider.band` raises the climate speed to the minimum and caps it at the
maximum (max ≤ min = steady at min; 1 = no cap); direction stays the climate's and the dev `forceWind` bypasses it.
Presets Vanilla (0, 1, default), Calm (0, 0.25), Breezy (0.1, 1), Windy (0.25, 1), Custom (two sliders). A floor
keeps every outdoor cloth awake, so it costs CPU on still days; that is the point of the setting. *Quality* sets
detail (D89), `maxActive`, `lodDistance` and `simDistance` together: Low 0.5×/16/6/25, Medium 0.75×/32/9/35,
High 1×/64/12/45 (shipped defaults), Ultra 2×/128/20/60, Custom (detail, cloths at once, movement distance; LOD at
12/45 of the movement distance). The Custom detail slider keeps the id `detail`, so a value saved by 0.6/0.7 survives,
but the preset defaults to High: players who raised detail must pick Custom. *Features*: interactions, curtains,
curtain light, decorations, through their existing Lua globals. Combo indices are stored in ModOptions.ini: append
only. Everything is applied on `OnGameStart` and from `options:apply()` (MainOptions calls it after every option has
stored its value); only a detail change rebuilds simulations. New Lua globals: `FloppyFabrics_windBand(min, max)`,
`FloppyFabrics_simDistance(tiles)`.

**D111 · Procedural fabric sound, driven by the simulated cloth.** Three field recordings (`flag new.wav` — it replaced `Flag.wav`, which sounded thin and unnatural in-game —, `Curtains.wav`,
`Tarp.wav`, kept outside the repo in `D:\Sounds source`) are turned into four materials by `tools/sound/fabricsfx.py`
(librosa analysis, SoX cleaning and effects, ffmpeg decode/loudness/encode; config `tools/sound/materials.json`, doc
`docs/SOUND_DESIGN.md`): **flag** (wall, pole, banner flags), **curtain** (curtains, door sheets, drapes), **tarp**
(fence covers, `tarp` profile, every canopy), **bunting** (derived from the flag recording sped up ×1.3 and thinned;
light strings make no sound). Each has a calm loop, a strong loop and six snaps, mono Ogg Vorbis 44.1 kHz in
`media/sound/floppyfabrics/` (≈1.2 MB), defined in the generated `media/scripts/FloppyFabrics_sounds.txt`
(`master = Ambient`, `is3D`, distance 2..22/26).
*Automatic decisions in the pipeline:* the high-pass sits where low bands stop following the 1–6 kHz flutter envelope
(correlation < 0.35: wind on the mic, not cloth), clamped per material; the low-pass at the recording's bandwidth;
noise reduction only when the quietest 0.5 s is ≥ 12 dB under the median (Curtains/Tarp have no background, and a
noise print of soft cloth carved holes into the loops); loops are concatenative (grains chosen to continue the
previous one's level and brightness, penalised for dropouts and for the hardest transients in calm loops, equal-power
crossfades) with a loop-point search over ±10 % length that matches level across the wrap; stateful effects
(compand, room reverb for curtains) run on the loop tiled ×3 so the seam stays clean; loudness by EBU R128 to
−26 LUFS calm / −20 strong, per-material offsets. QC in `build/sound/report.json` + `layers.png`; wind-sweep
previews `build/sound/preview_*.ogg` render the runtime mapping below.
*Runtime (`FabricSound`):* every simulated, drawn cloth reports position, wind at the cloth (after exposure and
draught) and its particles' mean frame-to-frame speed (`MotionProbe`, 8 sampled particles; canopies: panel modes and
flap swings). Full-scale speeds were measured in cloth-core at 16–20 m/s: wall/curtain 1.3 m/s, pole 2.4, canopy 4.0,
bunting 1.8. drive = 0.6·smoothstep(1, 14 m/s, wind) + 0.4·min(1, speed/full); level = drive^0.8; equal-power
crossfade calm→strong over drive 0.30..0.85; pitch rises with a fast follower of the drive (flutter rate) plus a slow
per-voice drift; snaps above drive 0.4 at a rate rising with drive and with fast−slow drive (a gust filling the cloth).
The cloth's own speed is why a zombie brushing a curtain rustles it in still air. Up to 3 voices per material and 10
in all, the most audible (drive × distance fade over the last quarter of 24 tiles) win; a voice is an own emitter
taken from the world pool (`takeOwnershipOfEmitter`, we tick it) and fades out when its cloth stops reporting
(off-screen or not simulated). Vanilla quirks handled: a file sound starts at the volume set before its first tick
(so volume is set, then tick, then pitch), and `setPitch` on a sound still waiting to start logs and repitches every
waiting sound. Updated from the UI render hook; any exception there turns sound off for the session without
touching the cloth. Option *Fabric sound volume* (0..1, default 0.8, 0 = off), Lua `FloppyFabrics_soundVolume(x)`;
`FloppyFabrics_status()` shows the voices. Not yet heard in-game.

**D112 · Highrise: the zoom lifts the ears.** The game's listener is the player, so zooming out changed nothing in the
fabric sound. `FabricSound` now derives a camera height h from the zoom: 0 at zoom ≤ 1, 1 at `Core.getMaxZoom()`
(smoothstep, smoothed over 0.3 s since scroll zoom is stepped). At height h every voice's level × (1 − 0.68·h), its
FMOD channel low-pass gain 1 → 0.16 along h^0.7 (the crackle goes first, already on the first zoom steps), and snaps a
further × (1 − 0.55·h): from above, cloth becomes a soft, dull part of the street instead of a sharp sound at your
feet. `javafmod.FMOD_Channel_SetLowPassGain` is a real binding and vanilla's per-tick file-sound update never touches
it (it rewrites volume, pitch, 3D position/level, occlusion and reverb sends every tick); a file sound's handle is its
FMOD channel, and snaps are filtered before their first tick. 3D spread was planned too, but
`FMOD_Channel_Set3DSpread` takes a SWIG pointer type, not a channel handle, so it is not usable. Status shows
`height=`. Not yet heard in-game.

## Compatibility — Functional Storm Shutters (2026-11-21)

Request: check Functional Storm Shutters (Workshop 3796645371, id `FunctionalStormShutters`, v3.1.1, authors
Pyronical, Cosmo) for conflicts. Evidence: its whole Lua (`FSS/Detect`, `State`, `Tools`, `ShutterAction`, `Visuals`,
`Client`, `Server`). It draws a closed shutter as a sprite attached to the `IsoWindow` (`AttachExistingAnim` of
`stormshutters_01_<style*2+north>`, swing frames `fssmp_swing_<n>_<0..12>` over 0.65 s, removed with
`RemoveAttachedAnim`), hides the map's painted open shutters (`fixtures_windows_detailing_01_16..35`) by alpha 0, and
blocks zombies with an invisible locked `IsoThumpable` on the window square. The window's own open/smashed state never
changes. None of its sprites carry a curtain tile type or match our registry, and we never look at `IsoThumpable`, so
there is no functional conflict.

**D113 · Closed storm shutters seal a curtain's window.** `Curtains.openness` only knew the window and its barricades,
so a curtain on an open or broken window kept billowing behind closed shutters, with curtain light (D73) and fabric
sound. That is the usual case, not an edge: FSS only lets you close shutters from inside through an open or broken
window. *Fix:* `Curtains.shuttered(window)`: any attached sprite whose name starts `stormshutters_` or `fssmp_swing_`
(the swing counts as closed: at most 0.65 s) gives openness 0, the same as a metal sheet; the existing settle-then-rebake
path (D66) takes the curtain back to the cached layer. Read from the attached sprites, not FSS's mod data or guard
object: the sprite is exactly what is drawn, is present on every client in MP, and stays while an outside barricade
suspends the shutter (no guard then). Re-classification when the shutters open: vanilla's window hooks never fire, so
`Patch_AttachSprite` (exit of `IsoObject.addAttachedAnimSpriteInstance`, the sink of every attach path) and
`Patch_RemoveAttachedSprite` (enter of `RemoveAttachedAnim(int)`, while the instance is still listed) call
`Hooks.onAttachedSprite`, which invalidates the window's curtains only for a shutter sprite on an `IsoWindow` (one
`instanceof` for every other attach). A sheet hung on the outdoor face (D97) is left as is: it hangs outside the
shutter. Not yet verified in-game.

**D114 · Read the render-path switch by name (42.23).** Build 42.23 removed `PerformanceSettings.fboRenderChunk` along
with the pre-FBO renderer; FBO render chunks are the only path. Our jar, compiled against 42.21, read the field in
`SpriteMesh.begin` (every cloth draw) and in `LayerGuard`, so on 42.23 every draw threw `NoSuchFieldError` and nothing
moved (Workshop report FF-1). *Fix:* `RenderPathCompat.fboRenderChunk()`: a static `VarHandle` found once with
`publicLookup().findStaticVarHandle`; no field means `true`. Kept rather than compiling against 42.23 only, so one jar
serves `versionMin=42.21` and later. Every `@Patch` target and reflected member (`IsoDoor.curtainInside`, the FMOD
emitter fields, `IsoSprite.depthFlags`) was listed by reflection from the 42.23 jar: same names and signatures. Verified in-game on 42.23.0 (2026-12-15, TestBridge): a pole flag simulates
(`awake=1 stepped=1`) and changes shape between frames at forced 70 km/h; no errors in console.txt.

**D115 · Awnings and canopies get their own switch.** One *decorations* option covered strings (bunting, string
lights) and canopies (awnings, market canopies, tarps). A canopy sways as one piece, so the seam between its tiles
shows; a server added a fix mod that forced *decorations* off to stop awnings, losing bunting too (Workshop FF-11).
*Fix:* `FloppyFabrics.canopies` beside `decorations`, checked per kind in `Decorations.draw` (LINE → decorations,
CANOPY → canopies); `FloppyFabrics_canopies(bool)` clears only the canopy instances. The option id `decorations` is
kept, so a saved value still applies to strings. Not done here: per-tile sway or hiding the seam itself.
Also in this pass (FF-10): default sound volume 0.4 instead of 0.8; the option keeps a player's saved value.

**D116 · Mod options applied from Java (FF-16).** ZombieBuddy exposes `@LuaMethod` globals only for jars of mods active
in the main-menu mod list at game start. Enabled only in a save, the jar loads and patches but `FloppyFabrics_*` are
nil, so the options file had nothing to call (console: `Lua global missing`). Players who wanted quieter sound could
not get it (FF-10). *Fix:* `SavedOptions.tick()` from `Hooks.onUiRender` (main thread): at a new world, then every 120
UI frames if the file's mtime changed, it reads `<cache>/Lua/ModOptions.ini`, keeps this mod's entries (regex over the
whole text, later entry wins: a real file had entries glued with no separator) and applies them through the
`LuaApi` setters, with the wind and quality presets resolved as in `FloppyFabricsOptions.lua`. A test parses the Lua
presets and the slider default so the two sides cannot drift. With the globals present both sides apply the same
values. Verified in-game on 42.23.0 with the mod off the main-menu list: globals missing, options applied from the
file (`canopies=false`, volume 0.15), and a mid-game edit of the file re-applied within two seconds.

**D117 · ZombieBuddy signing resumed.** D106 paused signing because, with svi_ra known only from the Steam profile,
players whose game could not reach steamcommunity.com got "invalid ZBS" and the mod was blocked. svi_ra is now in
ZombieBuddy's signed `authors.json` (#148 merged 2026-11-25), which ZombieBuddy downloads from GitHub and caches.
Verified: ZombieBuddy 2.3.4's verifier returns ValidSignature from the registry alone with steamcommunity.com
unresolvable; in game the approval dialog names svi_ra and offers *Trust author*. `zbsSigningPaused = false`.
Remaining risk: a player who can reach neither GitHub nor Steam and has no cached registry still gets "invalid ZBS";
check `ZBS verification invalid ... detailedMessage=` in their console.txt.

**D118 · Clean console in normal play.** Every option setter returned `LuaApi.status()`, which also printed the full
status line, so applying the options (Lua, and since D116 Java as well) wrote about two dozen status lines; several
one-off diagnostics (layer route, first flag seen, Lua help, simulation detail, options applied) printed too, and the
options file printed "Lua global missing" for every setter when the mod was enabled per save. Now a normal session
prints the version line, one status line per world, and WARN/ERROR only. Setters return `statusLine()` without
printing; the rest goes through `FloppyFabrics.debug`, on with `FloppyFabrics_verbose(true)` or
`-Dfloppyfabrics.verbose=true`. `ConsoleOutputTest` fails on any other `System.out`, an unlisted
`FloppyFabrics.log`, or a Lua `print` that is not a failure. Verified in game: 2 `[FloppyFabrics]` lines after loading
a world. Rule recorded in `CLAUDE.md` (deploy rules).

**D119 · Motion that follows the wind (replaces the oscillators of D81/D86).** Players found the motion strange, tents
most of all. Frame-by-frame statistics (`MotionReport`: 60 fps, climate wind to 33 m/s) showed why: tent and awning
panels were modelled as self-excited oscillators and vibrated at 12-23 Hz about zero with ranges near 22 px, so 40-80 %
of frames reversed direction; lashed banners stretched to 84 %; gusts were a function of wind × session time.
Now: (1) one `GustField` is advanced by the distance the air has travelled, so a change of wind changes its speed, never
its phase; (2) a canopy panel follows the static shape for the present pressure through a damped response, with a
stiffening load curve and a small travelling ripple; (3) cloths pinned at both ends get tethers with 3 % slack; (4) the
pole flag carries the air it drags along as added mass and steps at 120 Hz; (5) wind at a cloth above 12 m/s is
compressed, a concession to the frame rate: a real flag in a storm flaps too fast to show at 60 fps;
(6) drawing interpolates between steps. Result: tents 0.4-1.5 Hz, flags and bunting about 1 Hz in a breeze to
4-6 Hz in a storm, every kind moving more in more wind. `MotionTest` holds the limits. Known limits: each tent tile is
its own panel with still seams (D101); outdoor privacy curtains still lift very high at 33 m/s.

**D120 · Flags at twice the resolution.** Grid and render mesh doubled per side (four times the points) at both levels
of detail: wall 5x8 → 10x16 (far 4x6 → 8x12), pole 8x5 → 16x10 (far 6x4 → 12x8), the Knox pole flag 24x12 (far 12x8).
Cost in the headless benchmark, 50 near cloths, one step per frame: pole 25 → 143 µs each, wall 13 → 93 µs; a near pole
flag takes two steps per 60 fps frame. In game 160 flags at 33 m/s took 20 ms per frame (34 fps), so: at most
the 12 nearest finely meshed cloths (plus 4 of hysteresis) use the near grid (`Scheduler.rankFine`), and far grids take one step
per 60 fps frame. After that, in game at 33 m/s: 4 flags 1.3 ms, 12 flags 2.3 ms, 40 flags 4.2 ms, 160 flags 6.5 ms
(58 fps). Window curtains and fence sheets keep their old grids.

**D121 · Fabric loudness, measured in the running game.** Players (FF-10) still found the sound too loud and the slider dead
after 0.8.1. Three causes. (1) `PZAPI.ModOptions:save` writes the lines of inactive mods back without line breaks, so
any save made while this mod is off leaves a glued copy of its options at the end of `ModOptions.ini` for good. Vanilla
ignores it; `SavedOptions` (D116) let the last entry win and re-applied the stale value two seconds after Accept. A line
of its own now wins; among glued copies the first (the newest) does. (2) The game scales only FMOD Studio events
by its volume options; `master` means nothing for file sounds, so its Sound Volume had no effect (-30 LUFS at 1 and at
6 of 10). `FabricSound` now multiplies by `SoundManager.getSoundVolume()`. (3) The level itself: with the option at 0.8 one flag 3 tiles
away measured -23 LUFS, as an M9 shot (-22), already at half the strongest wind. Now the wind scale ends at 28 m/s, the
level is drive^1.3, tarps are 0.8, and N voices sum to at most two. Target: under the game's wind ambience at every wind,
near a wooden door (-39) in a strong one. Default 0.4 kept. Table and method: `docs/SOUND_DESIGN.md`.

**D122 · Curtain light replaces the closed curtain's daylight instead of adding to it (changes D73).** Player report: no
light change at all. Measured in 42.23 with `getLightInfo` per tile (closed bedroom, noon, one open window): the engine
does not add lights, each tile shows its **brightest** source. Vanilla lets 0.33 of the sky through a closed curtain, D73's
lamppost peaked at 0.12 x 2 = 0.24, so it could never show. Its radius 3 also fell off 1/3 per tile (daylight: 1/16), and
`getSkyLightLevel` returns a packed 0xRRGGBB, which was read as a 0..1 level, so the light was at full strength at night.
Now the lamppost is the daylight: `sky colour x (0.33 .. 1)` by the light level, radius 15 (falloff 1/15; checked per
tile: it stays in the room, not next door, outdoors or a floor below). It fades in from black below level 0.12, because at a
dim level a lamppost reaches farther than dim daylight and popped the far side of the room (0.20 <-> 0.26). Barricades cap it.
The level is no longer mean lift (constant 0.5 m from 60 km/h up, so no flutter) but the share of the window height the
cloth uncovers (75 %) and the hem's swing (25 %). tau 0.12 s, at most 10 updates/s of 3/48 (1/48 while fading in).
`FloppyFabrics_curtainLightGain` is now the share of an open curtain's daylight at full lift (0..1, default 0.9).

**D123 · One switch per kind of fabric (extends D115).** Rossilandia keeps an addon that holds awnings, bunting and string
lights still; its author asked for this upstream (FF-11). `Category` = flags, curtains, hangings, nets, bunting, lights,
awnings, tents; each `FlagDef` has one, derived from its kind, type and profile, or named by `"category"` in the JSON.
A category that is off is not a special case in the renderer: `FlagRegistry.forSprite` answers "not ours", so every hook leaves
the sprite to vanilla, `LayerRoute` takes its depth bit back and the chunks are re-baked into the cached layer. Before, a
switched-off decoration was still drawn every frame with vanilla's quad. `Interactions` asks `definedFor` instead: a still
flag is no wall for its neighbours. Window curtains keep `FloppyFabrics.curtains`, whose hooks also restore light and model.
Saved options: `decorations` and `canopies` keep their ids for bunting and awnings; `stringLights` and `tents` start at their
saved value until saved themselves (`SavedOptions.optionIds`, and `inheritSaved` in Lua, because vanilla's loader cannot).
The two old Lua functions switch both halves, so mods that force them off still work.
