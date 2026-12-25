# Couchcraft (fork: Alomare/Couchcraft)

Single-client split screen for Minecraft Java on Fabric. Upstream targets 26.3 on OpenGL and declares `breaks: sodium, iris`.
This fork's branch `port/26.4.1` ports it to 26.4.1 and makes it work on Vulkan with Sodium + Iris.

Read `docs/PORTING-26.4.1.md` before changing code: target environment, toolchain, known 26.4 API changes, and how the
per-player architecture collides with Sodium and Iris.

## Commands (Windows, run from the repo root)

- `./gradlew.bat build` : compile + jar in `build/libs/`
- `./gradlew.bat genSources` : decompiled Minecraft sources for reading signatures and Mixin targets
- `./gradlew.bat runClient -PcouchDev=Test` : scripted 1-4 player session with virtual SDL pads, captures PNGs to `run/couchcraft-dev/`
- add `-PwithIris` to put Sodium 0.9.4 + Iris 1.12.5 on the dev client's classpath (versions in `gradle.properties`)
- add `-PwithSodium` for Sodium alone, and `-PcouchSuite=gameplay` (fixed-seed 4p arena, End/Nether, pad interactions, settings, stress)
  or `-PcouchSuite=shaders` (every pack in `run/shaderpacks/`) instead of the default session script
- `./gradlew.bat deployToPrism` : copy the jar into `%APPDATA%/PrismLauncher/instances/26.4.1 A/minecraft/mods` (replaces older couchcraft jars)
- Backend for dev runs: `preferredGraphicsBackend:"vulkan"` or `"opengl"` in `run/options.txt`
- Iris in dev runs: shader packs go in `run/shaderpacks/`, selection in `run/config/iris.properties` (`enableShaders`, `shaderPack`)

## Rules

- Couchcraft must still work with no Sodium and no Iris. Compat code only runs behind `FabricLoader.getInstance().isModLoaded(...)`,
  and compat Mixins live in a separate mixin config with a plugin that skips them when the target mod is absent.
- Sodium is Polyform Shield licensed: read it, never copy its code. Iris is LGPL-3.0. Couchcraft is MIT.
- Confirm every Minecraft/Sodium/Iris signature in source before writing a Mixin. Don't guess targets.
- Match the existing code style: tabs, `final` params, `couchcraft$` prefix on Mixin members, Javadoc explaining why.
- Commit on `port/26.4.1` after each working step. Never push or open PRs unless the user asks.
