# Changelog

All notable changes to this project. Format: [Keep a Changelog](https://keepachangelog.com/), versioning: SemVer.

## [Unreleased]

## [0.10.0] - 2026-12-29

### Added
- **A switch for every kind of fabric** (D123, FF-11): flags and banners, window curtains, hospital and stage curtains,
  awnings, tents, bunting, string lights, nets. A kind that is off goes back to vanilla completely: picture, cached layer,
  cost and sound. Lua: `FloppyFabrics_category(id, bool)`; data: optional `category` in flags.json. In all 28 languages.

### Changed
- *Bunting and string lights* and *Awnings, tarps and canopies* are split in two each. A saved "off" applies to both halves
  until the new switch is saved. `FloppyFabrics_decorations(bool)` and `FloppyFabrics_canopies(bool)` still switch both.

## [0.9.0] - 2026-12-27

### Changed
- **Fabric motion reworked for every wind force** (D119): tents, awnings and canopies belly with the wind and breathe
  with the gusts instead of vibrating at 12-23 Hz; flags, banners, bunting and lashed covers speed up with the wind
  without strobing or stretching like rubber (up to 84 % before, now under 30 %).
- **Flags have twice the resolution per side** at both levels of detail (D120): wall 10x16 near / 8x12 far, pole
  16x10 near / 12x8 far. At most the 12 nearest flags use the near grid at once; curtains keep their resolution.
- Cloth is interpolated between physics steps, so it moves on every frame above 60 fps.
- **Fabric sounds are much quieter and grow with the wind** (D121): at the default setting one cloth nearby measures
  about -50 LUFS in a breeze and -32 to -45 in the strongest wind, always under the game's own wind ambience. Many cloths
  together are no louder than two.

### Fixed
- **Daylight past a fluttering curtain was never visible** (D122): the engine shows each tile's brightest light, and ours
  was always dimmer than what the closed curtain already lets through. The room now brightens and dims with the cloth. The
  light also follows the real sky colour; before, it stayed at full daylight strength at night.
- **The sound volume setting was overridden** (D121): stale copies of the options that vanilla leaves glued to the end
  of `ModOptions.ini` won over the saved value, so every option snapped back about two seconds after Accept.
- **The game's Sound Volume option now applies to fabric sounds** (D121); vanilla ignores it for sounds shipped as files.
- Gusts were computed from wind speed × total session time, so any change of wind made the pattern jump.

### Added
- `tools/sound/gamerec.cs`: records only the game's audio output, for loudness measurements.
- `gradlew :pz-adapter:motionReport` (per-frame motion statistics) and `MotionTest` (limits on frequency, step,
  jitter and stretch at 5, 12 and 33 m/s).

## [0.8.1] - 2026-12-15

### Changed
- **Quiet console** (D118): the mod no longer floods console.txt (the status line was printed for every option
  applied). A session now logs the version, one status line per world and real warnings/errors;
  `FloppyFabrics_verbose(true)` brings back the diagnostics.
- **The jar is signed again** (D117): ZombieBuddy shows svi_ra as the author and players can trust the author once,
  so later updates load without the approval prompt. The key now comes from ZombieBuddy's authors registry, not
  only the Steam profile, which removes the "invalid ZBS" block of 0.7.0.
- **Awnings and canopies have their own switch** (D115, FF-11): option *Awnings, tarps and canopies* (`canopies`,
  Lua `FloppyFabrics_canopies(bool)`); *decorations* now covers bunting and string lights only. Labels and tooltips
  updated in all 28 languages. A server-side mod that forced *decorations* off to stop awnings must force
  `canopies` instead.
- **Default fabric sound volume 0.8 → 0.4** (FF-10): players found it too loud. A value already saved in the mod
  options is kept.

### Fixed
- **Mod options did nothing when the mod was enabled only in a save** (D116, FF-16): ZombieBuddy exposes a jar's
  Lua globals only for mods active in the main-menu list at start-up, so `FloppyFabricsOptions.lua` had nothing to
  call and every option stayed at its default. `SavedOptions` now reads `Lua/ModOptions.ini` on the Java side when a
  world starts and whenever the file changes, and applies it through the same setters. Tolerates entries glued
  together without line breaks (seen in a real file).
- **Nothing worked on B42.23** (D114, FF-1): 42.23 removed `PerformanceSettings.fboRenderChunk` with the old
  renderer, and the jar read it directly in `SpriteMesh.begin` and `LayerGuard`, so the first cloth draw threw
  `NoSuchFieldError`. `RenderPathCompat` looks the field up once by name and treats a missing field as `true`; one jar
  still runs on 42.21 to 42.23. Patch targets and reflected fields were checked against the 42.23 jar: unchanged.
- **Curtains behind closed Functional Storm Shutters** (D113): a curtain on an open or broken window kept billowing,
  letting curtain light in and rustling, while that mod's shutters were closed over it. `Curtains.openness` now treats
  a window carrying a `stormshutters_*` / `fssmp_swing_*` attached sprite as sealed; new patches on
  `IsoObject.addAttachedAnimSpriteInstance` (exit) and `RemoveAttachedAnim` (enter) re-classify the window's curtains
  when the shutters close or open.

## [0.8.0] - 2026-11-21

### Added
- **Fabric sound** (D111): flags, curtains, tarps/canopies and bunting flap, rustle and snap, driven per cloth by the
  wind at it and the simulated cloth's own motion (`FabricSound`, `MotionProbe`). Four materials × (calm loop,
  strong loop, 6 snaps) built from field recordings by the new pipeline `tools/sound/fabricsfx.py` (librosa, SoX,
  ffmpeg; `docs/SOUND_DESIGN.md`). Option *Fabric sound volume* in all 28 languages; Lua
  `FloppyFabrics_soundVolume(x)`.
- **Highrise effect** (D112): zooming out lowers and low-passes every fabric sound (FMOD channel low-pass gain)
  and softens snaps further, from the camera height derived from the zoom.
- **More mod options** (D110), modelled on WindSway's: a master *Enable* switch; a *Wind* band (Vanilla / Calm /
  Breezy / Windy / Custom with minimum and maximum sliders, game wind power 0..1) applied to the climate wind in
  `WindProvider`; *Quality* presets (Low / Medium / High / Ultra / Custom) setting simulation detail, cloths simulated
  at once, LOD distance and simulation distance together; switches for interactions, curtains, curtain light and
  decorations. New Lua globals `FloppyFabrics_windBand(min, max)` and `FloppyFabrics_simDistance(tiles)`.
- **Translations** for every language the game ships (27 besides EN): `Translate/<LANG>/UI.json` for the mod
  options and `Mod.json` (`description`) for the mod-manager entry; the name stays "Floppy Fabrics". AR, ES_CL and
  ES_MX are Spain Spanish (AR with *vos*). The joke language STREW is skipped and falls back to EN.

### Fixed
- **Nothing moved alongside WindSway** (D107): two ZombieBuddy mods patching `FBORenderCell` as it first loads lose
  the earlier patch, so our `calculateObjectRenderLayer` hook could vanish depending on mod order. Cloth sprites now
  reach the per-frame layer through `IsoSprite.depthFlags` bit 2 (`LayerRoute`), with no patch. The remaining hook
  (curtains, door sheets, attached banners) is watched; if it never runs it is re-applied through ZombieBuddy's
  `Instrumentation` (`LayerGuard`, `HookWatch`). `FloppyFabrics_status()` reports both, and is logged once per world.
- **Cloths with vanilla wind effects stayed vanilla** (D108): with "wind sprite effects" on, vanilla draws
  `moveWithWind` sprites through `Texture.render(ObjectRenderEffects, ...)`, which we did not hook. Now hooked
  (`Patch_TextureRenderEffects`).
- **WindSway drew cloths itself** (D109): with WindSway and wind sprite effects on, its `GrassCapture` takes almost
  every object in the per-frame pass, draws the plain tile in its own batch and skips vanilla's draw. Its
  `tryCaptureGrass`/`tryCaptureWall` are now skipped for our cloth objects (`Patch_WindSwayCapture`), which are drawn
  by us; everything else stays WindSway's.

## [0.7.1] - 2026-11-20

Hotfix. Player-facing summary: [docs/WORKSHOP_UPDATE_NOTES.md](docs/WORKSHOP_UPDATE_NOTES.md).

### Fixed
- **"invalid ZBS" from ZombieBuddy** (D106): the jar ships unsigned again (no `FloppyFabrics.jar.zbs`). With svi_ra
  not yet in ZombieBuddy's authors registry, every player's ZombieBuddy reads the key from the author's Steam profile;
  when that request fails, ZombieBuddy 2.3.4 blocks the mod as `invalid ZBS` instead of treating it as unsigned.
  Unsigned jars get the normal approval prompt (`allow_unsigned_mods` defaults to true). Signing is paused by
  `zbsSigningPaused` in `pz-adapter/build.gradle` and comes back once zed-0xff/ZombieBuddy#148 is merged.

## [0.7.0] - 2026-11-20

Decisions D94–D105. Unit-tested (125 tests) and patch-verified offline. Verified in-game by the user: D94–D97
(2026-11-19), the volleyball nets of D98–D99, the car-wash covers of D100, the tents of D101–D102 and
the military tent of D103 (2026-11-20).
Player-facing summary for the Workshop page: [docs/WORKSHOP_UPDATE_NOTES.md](docs/WORKSHOP_UPDATE_NOTES.md).

### Added
- **ZombieBuddy signature** (D105): the jar now ships with `FloppyFabrics.jar.zbs` (Ed25519, signed as Steam author
  svi_ra) via `io.github.zed-0xff.zb-gradle-plugin` 1.0.3; `assembleMod` signs and packages it. Players see a signed
  author and can trust it once. Needs the public key on the author's Steam profile (or in ZombieBuddy's authors
  registry), see [docs/ZOMBIEBUDDY_SIGNING.md](docs/ZOMBIEBUDDY_SIGNING.md). Not yet verified in-game.
- **Training nets move** (D104): the cargo net under a beam (`location_military_generic_01_48`, `_49`/`_50` × n, `_51`)
  and the tall net between staked posts (`_56`, `_57`/`_58` × n, `_59`) are each one cloth over their whole length,
  held at the top and both ends; frames, posts and braces stay still. Runs now accept several middle sprites in any
  order. The climbing ropes (`_52..55`) stay vanilla. Not yet verified in-game.
- **Military tent moves** (D103): the roof slopes and gables of `location_military_tent_01` (green and tan) breathe in
  the wind and flap in a gale, held at ridge, eaves and seams; the eave strips flap below the roof's edge between their
  guy ropes. Walls stay vanilla (wall renderer with cutaways). Verified in-game by the user (2026-11-20).
- **Tents move** (D101): the tarp tent (`camping_01_0..3`), the tarp shelter, improvised tent and hide shelter
  (`camping_03_8..15, 24..27, 40..47`) and the four colours of camping tent (`camping_04`) breathe in the wind and flap
  in a gale; poles, ridges, pegs, floors and bedding stay still. New canopy key `height`. Tested in-game: they moved
  too quickly in strong wind, so tents now run at half speed (D102: `timeScale` 0.5, which for canopies and strings now
  also slows the gusts and eddies).
- **Car-wash entrance covers move** (D100): the strip covers `location_business_machinery_01_36` (S) and `_37` (E)
  hang free under their rail across the middle of the square; cars, people and zombies passing through push them
  aside, and they feel the wind outdoors. The rail and its mount stay still.
- **Volleyball nets move** (D98, D99): each vanilla volleyball net (`recreational_sports_01_88`, `_89` × n, `_90`, and
  `_91`, `_92` × n, `_93`) is one cloth over its whole length, held by the top cable and both poles and free at the hem.
  The poles, their tie cords and the ground bar stay still. New wall key `confine` keeps the art around a cloth still.
- **Variable-length multi-tile cloths** (D99): new wall key `run` (start, repeatable middle, end). The run is found
  from the neighbouring squares at draw time (bounded, cached, rechecked every ~2 s) and simulated as one cloth sized to
  its length; incomplete runs draw as vanilla; seams are checked at load.

- **Fence Sheets compatibility** (D94): sheets and tarps hung with the Fence Sheets mod on fences and door frames now
  move. They have no window, so they are always open to the air: wind through the fence bellies them out, people
  walking through a covered doorway push the cloth aside. Tarps are heavier and stay tied along their top and sides, so
  a run of tarp segments never opens at its seams. Rolled-up covers stay as drawn. Nothing changes without that mod.
- **Sheets on doors move** (D95) while open to the air: hung on the outside of a door, or on an open door with outdoors
  on either side. While they move they are drawn as the 2D sheet sprite (vanilla's model-less door path) instead of the
  3D sheet model. Wind only; people do not push them. Player-built doors are not covered.
- **Sheets hung on the outside of a window move** (D97) whatever the window does: they hang in the open air and feel
  the wind like a wall flag. Works with the Fitted Sheets mod's fitted sheets, which need nothing special.

### Fixed
- **Multi-tile cloths drew every tile as the first tile drawn** (D99): a piece was drawn with the definition of
  whichever tile created the shared simulation, so other tiles mapped the wrong part of the cloth (seams opening, a
  volleyball net's end pole bending with the net; also the Fort Knox flag and the Riverside street banner). Each tile
  now draws with its own definition, and the simulation is always created from the cloth's own definition.
- A moving sheet on the outside of a door drew behind the door unless the door was faded; it is now drawn after the
  door, as vanilla orders it (D96).

## [0.6.0] — 2026-11-19 — flutter, multi-tile cloths, banners, soft contacts, detail setting

Decisions D86–D90. Unit-tested (103 tests) and patch-verified offline; not yet tested in-game.

### Added
- Empty `common/` folder (with a README.txt so it survives git and Workshop uploads), as Build 42 expects.

### Fixed
- Curtains hanging on the far side of a wall (seen from outside, behind the window) no longer draw over the wall
  around the window; they stay hidden behind it as in vanilla (D93).

### Changed
- **Renamed to Floppy Fabrics** (D92), everywhere: display name, mod id and folder `FloppyFabrics`, jar
  `FloppyFabrics.jar`, package `pzmod.floppyfabrics`, data folder `media/floppyfabrics/`, Lua commands
  `FloppyFabrics_*`, Options > Mods key and log tag `[FloppyFabrics]`. The mod now presents itself as general dynamic
  physics for all fabrics, not just flags. Planned: garments on clothing racks (docs/HANGING_CLOTHES_FUTURE.md).
- **No more Any Wall Flags 3D dependency** (D91): the pole flag canvas is now `media/floppyfabrics/pole_flag.png`, shipped
  with the mod (generated with Magnific, creation `YMjQSixWeC`, downscaled to 512×286); `mod.info` is
  `require=\ZombieBuddy` only. Pole physics is unchanged. The texture is full-bleed, so `canvas.uv` is `[0,0,1,1]`.
- **Floppier fabric** (D86): canopies keep six membrane modes (local ripples) with a Van der Pol flutter term, much
  softer stiffening (15 cm at a 15 m/s gale, cap 25 cm) and turbulence whose frequency rises with the wind: strong wind
  gives continuous, fast, large flapping instead of a static bulge. Valance flaps are coupled along the hem and driven
  by vortex shedding (Strouhal 0.14) as a wave; pennants flap the same way, with less damping. Strings gained
  long-range tethers so the flutter never stretches them.
- **Softer contacts** (D88): characters are soft bodies (30 % of the penetration resolved per step, friction likewise),
  slimmer (0.2 m), and a runner's air wash is 0.08 of its speed within 0.6 m (was 0.35 within 1.2 m). Vehicles unchanged.

### Added
- **Multi-tile cloths** (D87): `group` and `topCurve` in flags.json; the tiles of one cloth share a single simulation.
  The Fort Knox flags (`location_military_knox_01_8..13`) are now two 3-tile cloths with no seams.
- **Riverside street banner** `signs_one-off_09_312..327`: one 16 m cloth hung from a sagging cable, lashed at both ends
  (`top_sides`), free in the air (`free`).
- **Pole banners** `signs_one-off_09_336..337` on the `lighting_outdoor_01_4` light poles (D90), tied down at their
  lower corners (`top_and_bottom_corners`); drawn as their own objects or as attached sprites of the pole (an object
  with a cloth among its attached sprites is drawn every frame).
- **Simulation detail** (D89): 0.5×–4× of every cloth grid, string, valance and render mesh; Options > Mods > Floppy Fabrics
  (`media/lua/client/FloppyFabrics/FloppyFabricsOptions.lua`, PZAPI.ModOptions) and `FloppyFabrics_setDetail(x)`.
- One object may carry several cloths (instances chained per definition).
- 11 tests (`SoftContactTest`, `GroupsAndDetailTest`, new `CanopyTest` cases).

## [0.5.0] — unreleased — strings, canopies and drapes

Decisions D80–D85. Unit-tested (92 tests) and patch-verified offline; not yet tested in-game.

### Added
- **Strings** (`cloth-core` `StringLine`, D80): bunting (`walls_decoration_01_64..67, 72..75, 80..83`,
  `location_restaurant_bar_smutz_32..35`) and string lights (`walls_decoration_01_76..79, 88..91, 96..99`). A chain
  pinned at both ends, sagging into its catenary, with a pennant (swings only about the string, flat-plate drag) or a
  bulb (free pendulum, sphere drag) under every node. Each vanilla string spans two tiles; both share one simulation.
- **Lit string lights** bend their `_on_` overlay sprite with the same motion, so the glow follows the bulbs (D84).
- **Canopies** (`cloth-core` `Canopy`, D81): all 84 awnings and market canopies of `walls_decoration_01` and the
  restaurant atlases. The panel breathes (two membrane modes with large-deflection stiffening, driven by wind pressure,
  lift over the top and gust fluctuation); the valance is a row of hinged flaps along the hem, tapered to still at its
  corners; the frame's bars and legs stay still.
- **Drapes** (D82): the altar cloths `location_community_church_small_01_40..43` hang down the altar's face and move
  when bodies brush them; only the cloth's columns of the sprite move.
- **Shared, advected gust field** (`GustField`, D83) for strings and canopies; vehicles and runners move air around
  them; vehicles push strings (`BodyScan`).
- `tools/decotool.py` generates `media/floppyfabrics/decorations.json` (116 entries) from `Tiles2x.pack`.
- `flags.json`: kinds `line`, `canopy`, `drape`. Lua `FloppyFabrics_decorations(bool)`; status and overlay counters.
- 23 tests (`StringLineTest`, `CanopyTest`, `DecorationsTest`).

### Changed
- `SpriteMesh`: a generic displacement-field mesh for decorations; the flag and curtain paths are unchanged.

## [0.4.0] — unreleased — fabric decorations

Decisions D77–D79. Unit-tested and patch-verified offline; not yet tested in-game.

### Added
- **31 more fabric tiles move** (data in `flags.json`, now 36 entries):
  - church banners `location_community_church_small_01_76..78, 84..86`;
  - Fort Knox flags `location_military_knox_01_8..13` (one flag over 3 tiles; each tile is its own cloth);
  - the white bar banner `location_restaurant_bar_smutz_23`;
  - hospital privacy curtains `location_community_medical_01_41..43, 45..47` (blue) and `_144..149` (white);
  - theatre stage curtains `location_entertainment_theatre_01_92..94, 101..103`.
  Indoors (most of them) there is no wind: they move when people, zombies or vehicles push them.
- **`inset`** for wall cloths (flags.json): a cloth hanging inside its square instead of on its edge. Hospital and theatre
  curtains hang from a rail across the middle of their square (`inset` 0.5): no wall plane clamp, touched from both
  sides, never blocked. Rails stay still (the cloth is measured below them).

### Changed
- The toward-viewer depth bias for wall cloths now also covers tiles attached to a wall (`attachedN`/`attachedW`) that are
  not `WallOverlay` tiles, e.g. the church banners (D78). Free-hanging cloths keep vanilla depth.

### Not animated (reasons in D79)
- Bunting (`walls_decoration_01_64..67, 72..75, 80..83`, `location_restaurant_bar_smutz_32..35`), awnings (`walls_decoration_01_68..71,
  84..87, 92..95, 100..103, 108..167`, `location_restaurant_pileocrepe_01_4..5`, `location_restaurant_pie_01_4..5`,
  `location_restaurant_bar_smutz_12..15`), the church altar cloth (`location_community_church_small_01_40..43`),
  and rails/rods without cloth (`location_community_medical_01_40, 44`, `location_entertainment_theatre_01_95, 100`).

## [0.3.0] — unreleased — window curtains

Decisions D63–D76. Verified in-game by user report (2026-11-09); per-step results and CPU figures of `docs/PHASE7_TEST.md` not recorded.

### Added
- **Curtains move while their window is open or broken.** Every curtain tile (vanilla `fixtures_windows_curtains_01/02`
  and modded ones, detected by their `curtainN/S/W/E` tile type) is simulated as a wall cloth hanging from its rod, with
  no data file: its shape is measured from the sprite. Wind from outside comes in through the window (×0.6 for an opened
  sash, ×1 smashed or an empty frame, reduced by barricades); people, zombies and vehicles push it like a flag. Behind a
  closed window a curtain stays in vanilla's cached layer at zero cost; if the window closes while it moves, it settles
  first. Rolled-up sheets and blinds stay vanilla.
- Patches on `IsoWindow.ToggleWindow`, `smashWindow(boolean, boolean)` and `syncIsoObjectReceive` re-classify a
  window's curtains when it opens, closes or breaks.
- **Sheets hung by the player move too** (D72; fixed in D76 — the first build never switched them off the 3D model,
  because curtain tiles are already in vanilla's per-frame layer). They are 3D models in Build 42, which nothing can bend; while their
  window is open or broken they are drawn as their 2D sheet sprite instead (new advice on `IsoObject.getSpriteModel`),
  and become the 3D model again once the window is closed and they have settled.
- **Daylight flickers in past a closed curtain** the wind lifts off an open window (D73): one dim, building-local light
  per curtain, following how far the cloth billows × outside daylight. Smoothed, slew-limited and updated at most
  4×/s, so it ramps rather than flickers; nothing at night or when the curtain hangs still.
- **Metal-sheet barricades seal the window** (D74): the curtain behaves as behind a closed window. Planks let less air
  through per plank (×0.2 at four), metal bars do not slow the air.
- Lua: `FloppyFabrics_curtains(bool)`, `FloppyFabrics_curtainExposure(x)`, `FloppyFabrics_curtainLight(bool)`,
  `FloppyFabrics_curtainLightGain(x)`; curtain, sheet and light counters in `FloppyFabrics_status()`.
- `cloth-core`: `ClothProfiles.CURTAIN`, `AnchorFrame.flipNormal`, `StaticAnchor.of(…, flipNormal)`.
- Wall facings `N`/`W` (cloth on the square's south/east edge, facing into it). 9 tests (`CurtainsTest`,
  `CurtainLightTest`).

## [0.2.1] — unreleased — fixes from the first in-game test of 0.2.0

Decisions D61–D62. Verified in-game by user report (2026-11-09); per-step results and CPU figures not recorded.

### Fixed
- **Wall flags sank into the wall when a character pushed them.** The physics kept the cloth in front of the wall; the
  renderer gave moved vertices their rest-pose depth, so cloth pushed up or sideways along the wall ended up "behind"
  the wall pixels it was drawn over. Moved vertices now take the depth of the wall surface under them (D61).
- **Wall flags could stay folded for ever** after a body walked through them (4 of 12 directions in a probe). Pose
  memory now strengthens gradually while a calm cloth is not home, so folds let go (D62).

### Changed
- **Gentler return to rest after an interaction:** pose memory fades in over 3 s (from 50%), no sleep for 4 s after the
  last contact, and the final snap waits until the cloth is within 4 mm of its rest pose (D62).
- **Thick wall:** the flag's wall has a real thickness (from its tile geometry, + cloth thickness). Bodies never push
  cloth into the wall — it slides out sideways, over or under them — and cloth pushed along the wall stands slightly
  off it (D61).

## [0.2.0] — unreleased — flags meet the world

Decisions D55–D60. The first in-game test found three issues (flag sank into the wall when pushed, returned to rest
too quickly, wall too thin); fixed in 0.2.1.

### Added
- **Players and zombies** push flags they walk into and drag them along (cylinder bodies; low when crawling or sitting).
- **Vehicles** push flags they drive into (oriented box from the vehicle's footprint) and blow them about as they pass
  (air wash and bow wave added to the flag's wind; works indoors too, where there is no climate wind).
- **Running** characters stir nearby flags.
- **Scenery**: flags collide with the solid shapes of nearby walls, furniture and fences, read from Build 42's tile
  geometry (`media/tileGeometry.txt`, plus mods' own). A pole flag stops at the building beside it; a wall flag drapes
  over a counter. Shapes the flag's rest pose already touches are ignored, so calm flags still look exactly vanilla.
- **Blocked wall flags**: a wall flag with an object in front of it taller than 1.5 m (1.5 tiles) — a fridge, wardrobe,
  tall shelf — is not simulated and stays the vanilla picture. Re-checked about once a second.
- `cloth-core`: `Colliders` (static/dynamic bodies, projection + friction), `Cloth.setColliders`,
  `Cloth.resetToReference`, `Cloth.referenceBounds`; 7 tests.
- Adapter: `Interactions`, `Scenery`, `Projection.clothOrigin`; 5 tests (placement against the measured pixels, real
  geometry bounds, the blocking rule with the real fridge geometry).
- Lua: `FloppyFabrics_interactions(bool)`, `FloppyFabrics_blockHeight(m)`. Status and overlay show blocked flags, flags in
  contact, nearby bodies, scenery boxes and geometry cache counts.

### Changed
- `mod.info` description mentions the interactions; version 0.2.0.

## [0.1.0] — 2026-11-06 — MVP

Wind-reactive cloth for the vanilla American Flag pole (with a DGVFlags canvas) and four vanilla wall flags, on
Build 42.21.0 via ZombieBuddy 2.3.4. Acceptance status: DECISIONS.md "Acceptance status (MVP)".

### Added — Phase 5 (documentation)
- `README.md`: install, build, ZombieBuddy setup and pitfalls, how it works, adding flags via flags.json, tuning guide,
  measured performance, known limitations.
- `tools/flagtool.py`: extract sprites from `.pack` files and measure a wall flag into a ready flags.json entry.
- `docs/FLAGS_JSON.md` updated for the current schema (`lodGrid`, defaults, multi-file merge).

### Fixed — Phase 5
- Other mods can now add or override flags by shipping `media/floppyfabrics/*.json` (any file name, merged across all
  active mods in load order). Previously only one `flags.json` path was read, so another mod's file would have
  replaced ours (D52). New test `FlagMergeTest`.

### Added — Phase 4 (instance manager, overlay, failure path)
- `cloth-core`: `Cloth(Cloth prototype)` (shared settled pose) and `Cloth.resampleFrom(Cloth)` (LOD switch that keeps
  the motion); 3 new tests.
- Adapter: `Prototypes` (one settle per flag type and LOD), far LOD profiles (wall 4×6, pole 6×4, 4 iterations; halved
  wall render mesh), distance × zoom LOD with hysteresis, `Scheduler` (nearest-64 cap, per-frame stats, 60-frame
  CPU window, eviction), calm wall flags drawn by vanilla, `simDistance` gate.
- Debug overlay (`FloppyFabrics_overlay`) via a new `UIManager.render` patch: flags drawn/awake/stepped/far/frozen,
  CPU ms last/avg/max, wind.
- Lua: `FloppyFabrics_overlay`, `FloppyFabrics_stress` (ghost copies for the 50-flag measurement), `FloppyFabrics_setCap`,
  `FloppyFabrics_lodDistance`, `FloppyFabrics_testFailure`.
- 4 adapter tests (far profiles, shared prototype, LOD switch keeps motion, cap ranks the nearest).
- `docs/PHASE4_TEST.md` (measurement protocol).
- `cloth-demo --mode calm` (time-to-rest probe after storms from 12 directions).

### Changed — Phase 4 (after the first in-game measurement)
- Near LOD defaults: wall 5×8, pole 8×5, 4 iterations, wall render mesh 5×8. Measured in-game, 50 flags at the old
  near defaults cost ≈1.5 ms; offline the simulation now costs ≈11–12 µs/flag instead of ≈22–24 µs (D49).
- Pole pose memory 3 → 5 /s, so it always returns to its own limp fold (D50).
- Canvas and static-quad textures preload on flags.json load: no vanilla-flag flash on first sight (D51).

### Verified in-game — Phase 4 run 2
- User report: all Phase 4 checks pass with the cheaper near LOD, including 50 flags at full detail under the 1 ms
  target and no canvas flash on first sight (exact overlay figures not recorded).

### Verified in-game — Phase 4 run 1
- Far LOD: 50 flags ≈ 0.47 ms (from 30 flags at 0.279 ms). Cap, eviction, shared prototypes, calm→vanilla, and the
  fail-once → disable → vanilla path all behave as specified.

### Added — Phase 3 (pole + wall flag animated end-to-end)
- `flags.json` schema v2 (`FlagJson`, documented in `docs/FLAGS_JSON.md`): wall `facing` + measured `cloth`
  parallelogram + render `mesh`; pole `anchor`, `depthPoint`, `size`, `canvas` {texture, uv}, `staticQuads`; per-flag
  `exposure`, `timeScale`, `physics` overrides. Bad entries are reported and skipped.
- Starter data measured from the sprites: 4 wall flags (`walls_decoration_01_16..19`) and the American Flag pole
  (`street_decoration_01_16`) with the DGVFlags US canvas, pole rebuilt from vanilla art.
- `Projection` (world ↔ screen, wind convention, wall inverse mapping, grid sampling), `WindProvider`,
  `FlagInstance` (cloth + per-flag gusts, once-per-frame step, real-time, frozen while paused), `Instances` (weak,
  lazy), `Canvases` (cached textures, missing mod → vanilla + one WARN).
- `SpriteMesh` now renders wall flags as the vanilla image bent by the cloth (identical at zero wind) and pole flags
  as rebuilt pole + simulated canvas.
- Lua: `FloppyFabrics_forceWind(kph, deg)`, `FloppyFabrics_forceWindOff()`; status shows instances and wind.
- 11 adapter tests (projection vs IsoUtils, rain-sample wind direction, wall mapping round trip, schema, overrides).
- `docs/PHASE3_TEST.md`.

### Changed — Phase 3
- Debug overlay off by default. Wall-flag depth bias default 2e-4 confirmed in-game.

### Verified in-game — Phase 3 (2026-11-06)
- Pole and wall flags wave and react to wind strength (10/40/70 km/h) and direction (308° → screen-left, 135° →
  screen-right, matching the rain); wall flags respond only to wind blowing off their wall; zero wind returns to
  vanilla; pause freezes; indoor flags stay still; picking works. Wind convention (D32) confirmed for both directions.

### Added — Phase 2 (adapter hello-jar)
- `pz-adapter` module (package `pzmod.floppyfabrics`), compile-only against `projectzomboid.jar` 42.21.0 and
  ZombieBuddy 2.3.4; ships as one jar with cloth-core bundled.
- Patches: `FBORenderCell.calculateObjectRenderLayer` (flags → per-frame layer), `IsoSprite.performRenderFrame`
  (draw context), `Texture.render(float×8, Consumer)` (replace the flag's quad).
- `SpriteMesh`: captures vanilla's depth/seam modifier output and re-emits the flag as a 4×4 grid of sub-quads with
  bilinearly interpolated attributes (identity → looks like vanilla) plus a pulsing magenta debug overlay.
- Failure isolation: every hook catches everything; the first error logs once, disables the mod for the session and
  invalidates reclassified flags so they re-bake as vanilla. Fallback counters per reason.
- `flags.json` (`media/floppyfabrics/`) with the 5 starter sprites; strict `MiniJson` reader with line/column errors.
- Lua debug globals: `FloppyFabrics_status`, `FloppyFabrics_debug`, `FloppyFabrics_setEnabled`, `FloppyFabrics_wind`, plus A/B
  toggles `FloppyFabrics_mesh` (sub-quads vs vanilla quad) and `FloppyFabrics_depthBias`.
- In-game confirmed (2026-11-06): loads clean; pole flag redrawn every frame by our mesh with the debug overlay
  (2.0 s pulse measured from the user's video); pole halves aligned; Lua API works.
- Mod template `mod/42/mod.info` (`require=\ZombieBuddy,\DGVFlags`, `javaJarFile=media/java/client/FloppyFabrics.jar`).
- Gradle tasks: `:pz-adapter:deployMod` (→ `mods/FloppyFabrics`), `:pz-adapter:verifyPatches` (offline ZombieBuddy
  patch-application probe against the real game classes).
- 5 adapter unit tests (JSON parsing, shipped flags.json, bad-entry tolerance).
- `docs/PHASE2_TEST.md`: in-game test checklist.

### Fixed — Phase 2
- Wall flags z-fought with their wall in the per-frame pass (stipple, seen in-game). Cause: wall overlays use the
  wall's own depth preset, compared `GL_LEQUAL` against the cached chunk depth. New patch
  `IsoSprite.startTileDepthShader` applies a toward-viewer depth bias to wall-overlay flags (DECISIONS D30).
  Vanilla's 5e-5 left edge bands in-game; the default is now 2e-4, tunable via `FloppyFabrics_depthBiasAmount` (D33).
- Wind direction convention adopted: blows toward `(sin θ, cos θ)`, matching the in-game rain direction (D32).
- Patch classes moved from `pzmod.floppyfabrics.patches` to `pzmod.floppyfabrics`: ZombieBuddy only collects patches from the
  exact `javaPkgName` package (found by the offline probe before any game launch).

### Added — Phase 1 (cloth-core, tests, demo)
- Gradle 9.5.0 multi-module build (`cloth-core`, `cloth-demo`), Java release 25, `-Werror`; `checkNoPzImports` guard.
- `cloth-core` (package `pzmod.floppyfabrics.cloth`, zero dependencies):
  - `Cloth`: Verlet + PBD particle grid; structural, shear and bend distance constraints; long-range tethers; pinned
    particles following a `ClothAnchor`; fixed 1/60 s step with accumulator, substep cap and backlog drop; damping;
    gravity-settled reference pose; sleep with exact snap to the reference; pose memory fading with wind; health
    check with reset counter; per-constraint and per-triangle `alive` flags (reserved for tearing); allocation-free stepping.
  - `WindForce`: spec drag formula per triangle plus skin friction, deterministic gusts and per-triangle turbulence,
    overshoot cap. `ForceSource` interface for future sources.
  - `ClothProfile` (validated, builder) and built-in `ClothProfiles.WALL` / `POLE`; `PinLayout`; `AnchorFrame`,
    `StaticAnchor`; `GustNoise`.
- 18 JUnit tests: pinned particles never move; zero-wind bit-identical rest; return-home and sleep (wall, and pole
  from 6 directions); no blow-up at huge/invalid dt; edge stretch bound in storms; monotonic strength (wall, pole,
  light breeze); direction response (wall half-plane, pole 8 compass directions); determinism with fixed seed; plane
  clamp; tearing flags; texture coordinates; profile validation; noise bounds.
- `cloth-demo` headless harness: `png` (scripted gust: calm → breeze → gusts → direction swing → storm → calm, PNG
  frames, contact sheet, metrics CSV, optional real texture), `ascii`, `sweep` (steady-wind response table), `bench`.
- Decisions D16–D22 in `DECISIONS.md` (incl. measured performance table).

### Phase 0
- Phase 0 recon: `RECON.md` (game build 42.21.0, ZombieBuddy 2.3.4, flag sprites and atlas coordinates, render call
  path and hooks, wind API, threading model) and `DECISIONS.md` (decisions D1–D10, open questions Q1–Q4).
- Recorded your answers to Q1–Q4 as D11–D15. Added RECON §3b: DGVFlags as the pole-flag canvas source, texture
  loading path, rod-strip UV, `require=` syntax, and pole/cloth pixel split of `street_decoration_01_16`.

### Changed
- Project named **FloppyFabrics**. The docs moved from `mods/ClothFlags` to `D:\Floppy-Fabrics`, and the old folder was
  removed. The mod folder `mods/FloppyFabrics` will be generated by the build.
- No code yet.
