# Floppy Fabrics: working rules

## Deploy rules

- After every mod change: `.\gradlew.bat test :pz-adapter:deployMod`, never while the game runs (ZombieBuddy jar).
- The jar ships signed (`FloppyFabrics.jar.zbs`, D117); see `docs/ZOMBIEBUDDY_SIGNING.md`.
- **The console must be clean of debug output.** In a normal session the mod prints only:
  - the version line at launch (`[FloppyFabrics] v... loaded ...`),
  - one status line per world (`[FloppyFabrics] FloppyFabrics <version> enabled=...`, for bug reports),
  - `WARN` / `ERROR` lines when something actually goes wrong.

  Every other diagnostic uses `FloppyFabrics.debug(...)`, shown only with `FloppyFabrics_verbose(true)` or
  `-Dfloppyfabrics.verbose=true`. Lua prints only failures. `ConsoleOutputTest` enforces this in `gradlew test`;
  a new always-on line goes into its allow-list on purpose. Before an upload, load a world and check
  `grep "\[FloppyFabrics\]" ~/Zomboid/console.txt` shows nothing beyond the lines above.
- Player-facing notes go in `docs/WORKSHOP_UPDATE_NOTES.md`; decisions in `DECISIONS.md`; changes in `CHANGELOG.md`.
- Upload to the Workshop only when the user asks (steam-workshop skill).
