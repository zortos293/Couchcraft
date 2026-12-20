# Porting Couchcraft to 26.4.1 (Vulkan + Sodium + Iris)

Research notes gathered 2026-12-20, before any code changed. Treat third-party summaries as leads, and confirm every
signature against the decompiled 26.4.1 sources (`./gradlew genSources`).

## Status (2026-12-20): paused, waiting for the controller test

Phases 0-4 of the port are done and committed on `port/26.4.1` (nothing pushed). Phase 5 hasn't started.

| Commit | What |
|---|---|
| 456e37c | Phase 0: toolchain (JDK 25, Loom 1.19.7, Gradle 9.8.0) |
| f8263cf | Phase 1: vanilla port, OpenGL + Vulkan |
| 1b971fc | Phase 2: Sodium 0.9.4 (no compat code needed; `breaks` removed) |
| b1f8a9c | Split-screen sound was silent on 26.4 (`Listener#update`), fixed |
| cde1a54 | Phase 3: Iris 1.12.5, one shader pipeline per player |
| 02f4f25 | Sound Physics Remastered paused while the screen is split |

Verified by the scripted 1-4 player session (`runClient -PcouchDev=Test`), every check passing:
- vanilla on Vulkan and OpenGL;
- Sodium with shaders off, Vulkan and OpenGL;
- Iris with Complementary Reimagined r5.10.1, Vulkan and OpenGL;
- all 25 other mods of the Prism instance loaded into the dev client, Vulkan + Complementary.

The Prism instance "26.4.1 A" has the current jar (still named `couchcraft-0.2.0.jar`). It launched into a world twice with no crash
or Mixin error. No mod is disabled; Controlify was never installed.

### Next steps

1. **The user tests with real controllers** in "Novo mundo" (Prism, Vulkan, Complementary on):
   1. START on a pad splits the screen and opens the profile picker; A spawns. Every viewport is fully shaded, nothing stretched or flickering.
   2. Sticks move and look; RB/LB change hotbar slot; Y opens the inventory with a pad cursor; B closes it.
   3. Sound: footsteps and block sounds from every player, not only music (never heard by a person since the fix).
   4. Extra pads: START on each gives the 3- and 4-player layouts.
   5. Optional: one player takes a Nether portal; only their view changes dimension.
   6. Holding BACK+START on a guest's pad removes that viewport.

   Problems: get `%APPDATA%/PrismLauncher/instances/26.4.1 A/minecraft/logs/latest.log`.
2. **Phase 5**:
   - README: 26.4.1, Sodium/Iris/Vulkan support, the known limits below, performance notes.
   - `fabric.mod.json` description.
   - `version=0.3.0-alpha` in `gradle.properties`.
   - `./gradlew.bat build deployToPrism` (it replaces the old couchcraft jar).
   - Final commit. Don't push.

### Known limits and costs, for the README

- Sound Physics Remastered's reverb and occlusion are paused while the screen is split (sounds play like vanilla); full effect solo.
- OpenGL + Iris: each player's pipeline compiles on the render thread, a freeze of a few seconds (once ~12 s) when a player joins or changes
  dimension. Vulkan compiles in the background and shares compiled shaders between players.
- Per-player cost: Sodium starts its own chunk builder threads per player (up to 10 each); Iris builds a full pipeline per player
  (render targets, shadow map, programs), so GPU memory grows with players.
- Iris's `WorldRenderingSettings` is global: a pack whose per-dimension programs use different AO settings meshes everyone with the most
  recently built pipeline's values.
- Tested with Sodium 0.9.4, Iris 1.12.5 and Complementary r5.10.1. The Iris and Sound Physics compat Mixin configs are `required`, so an
  incompatible future version fails at launch with a Mixin error instead of rendering wrong.

### Open questions (not bugs so far)

- Entity Culling culls on a background thread using whatever camera is live; watch for entities popping in guest viewports during the
  controller test.
- Seen once and not reproduced: a 12 s OpenGL freeze when a guest opened the inventory; one AMD GL debug message from Iris's
  `GlShaderBindings.bind` when the host rejoined.
- Harness quirks, not Couchcraft bugs: every virtual pad reports the name "Virtual Pad A"; the dev world gets a new random seed each run,
  so the Nether teleport to (0, 100, 0) sometimes lands inside netherrack (dark capture).

### Local dev state (gitignored, this machine only)

- `run/options.txt`: `preferredGraphicsBackend:"vulkan"`. `run/config/iris.properties`: Complementary enabled, `enableDebugOptions=false`
  (set it to `true` to dump patched shaders to `run/patched_shaders/`). `run/shaderpacks/` has Complementary. `run/mods/` is empty.
- `run/dev-tools/`: `run-dev.ps1` (runs the scripted session and archives logs and captures to `run/dev-tools/runs/<label>/`),
  `dump-at.ps1` (jstack during a run), `sheet.py`/`quaddiff.py` (capture contact sheets and 4p diffs). Usage in its `README.txt`.
- JDK 25: `C:\Program Files\Microsoft\jdk-25.0.5.103-hotspot`. The system `JAVA_HOME` is JDK 21, so set `JAVA_HOME` for each Gradle call.
- Decompiled sources: `.gradle/mcsrc/`, `.gradle/sodium-src/`, `.gradle/iris-src/`.

## Target environment (the user's Prism instance)

- Instance: `%APPDATA%/PrismLauncher/instances/26.4.1 A`, game dir `minecraft/`
- Minecraft 26.4.1, Fabric Loader 0.20.1, LWJGL 3.4.3
- Java: Prism runtime `C:/Users/vps26/AppData/Roaming/PrismLauncher/java/java-runtime-epsilon` (Microsoft 25.0.1), 4 GB heap
- GPU: AMD Radeon RX 9060 XT, Vulkan 1.4, AMD proprietary driver (Sodium applies `AMD_GAME_OPTIMIZATION_BROKEN`; Iris sets `isAMDWorkaroundNeeded=TRUE`)
- `options.txt`: `preferredGraphicsBackend:"vulkan"`
- Iris shaders confirmed running on Vulkan in this instance (`latest.log`: "Using shaderpack: ComplementaryReimagined_r5.10.1.zip", "Using Vulkan heap ..."). Packs installed: Complementary Reimagined r5.10.1, PSX-Core 0.1.7, Vanilla-Remake-Shader.
- Mods (26.4.x): sodium 0.9.4, iris 1.12.5 (requires sodium), fabric-api 0.170.0, controlify 4.1.0, immediatelyfast 1.18.0,
  entityculling 1.12.3, lithium 0.27.1, visuality 0.8.0, particlerain 4.0.5, dynamiccrosshair 9.16, notenoughanimations 1.12.8,
  presencefootsteps 1.15.0, sound-physics-remastered 1.5.5, farmersdelight (refabricated), badoptimizations 3.0.2 (built for 26.1),
  plus libraries (cloth-config, yacl, modmenu 22.0.0-rc.3, fabric-language-kotlin, placeholder-api, etc.)

### Likely conflicts in that instance
- **Controlify** reads the same SDL3 gamepads (its log shows `[SDLControllerBackend]`) and has its own split screen. With Couchcraft, P1's pad
  would drive both. Test with Controlify disabled (Prism: rename to `.jar.disabled`) first, decide on compat later.
- **ImmediatelyFast, EntityCulling, Visuality, ParticleRain, DynamicCrosshair, NotEnoughAnimations** hook rendering/HUD. Bisect only after
  Couchcraft works with Sodium + Iris alone.
- **BadOptimizations** is a 26.1 build running on 26.4.1; suspect it first if something odd happens.

## Toolchain

- Fabric blog for 26.4 (fabricmc.net/2026/12/08/264.html): Loom 1.19, Gradle 9.8.0, Loader 0.20.1.
  This branch pins Loom `1.19.7` (latest 1.19.x release on maven.fabricmc.net; 1.20.x also exists, untested here).
- Still the unobfuscated toolchain: plugin `net.fabricmc.fabric-loom`, no mappings, mod deps are plain `compileOnly`/`runtimeOnly`.
- JDK 25 for Gradle and compilation.
- Verified 2026-12-20: Loom 1.19.7 + Gradle 9.8.0 resolve 26.4.1 and `genSources` works with no build changes. JDK used:
  Microsoft OpenJDK 25.0.5 (`winget install Microsoft.OpenJDK.25`, lands in `C:/Program Files/Microsoft/jdk-25.0.5.103-hotspot`).
  The system `JAVA_HOME` on this machine is JDK 21, so set `JAVA_HOME` to the JDK 25 for every Gradle call. Prism's
  `java-runtime-epsilon` is a JRE (no `javac`) and can't run the build.
- Decompiled sources: `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.4.1/minecraft-merged-deobf-26.4.1-sources.jar`
  (unzipped into `.gradle/mcsrc/` for grepping; `.gradle/` is git-ignored).
- Modrinth maven coordinates (verified via Modrinth API): `maven.modrinth:sodium:mc26.4-0.9.4-fabric`, `maven.modrinth:iris:1.12.5+26.4.1-fabric`.

## Iris and Sodium status

- Sodium 0.9 moved all rendering onto Mojang's Blaze3D/RenderPearl API and supports Vulkan (since 0.9.0 for 26.2).
- Iris 1.12.3 (Dec 2026, for 26.3) was "a large rewrite of Iris, adding support for running shaders on top of Vulkan". Its notes say parts
  of the Vulkan rewrite were AI-generated and will be rewritten by hand: expect churn and bugs on their side too.
- Iris 1.12.5 for 26.4/26.4.1 depends on Sodium.
- Licenses: Couchcraft MIT. Iris LGPL-3.0. Sodium Polyform Shield 1.0.0: read its source to understand it, never copy its code into Couchcraft.
  Compat goes through Mixins/accessors targeting their classes, guarded by `FabricLoader.getInstance().isModLoaded(...)`.

## 26.3 -> 26.4 API changes that hit Couchcraft (from the NeoForged 26.4 primer changelog, unverified)

- `Gui#update` now takes a `DeltaTracker` -> `MinecraftMixin.couchcraft$guiUpdateAsPrimary` targets `Gui;update()V`.
- `Hud` implements `Renderable` and `Updatable`; `Hud#extractRenderState` no longer takes the `DeltaTracker` -> `CouchHud`, `GuiMixin`, `HudAccessor`.
- `GuiGraphicsExtractor` now carries `mouseX()`, `mouseY()`, `partialTicks()`; `Renderable` methods take only the extractor -> every Screen in `gui/`.
  GUI pipelines moved to `GuiPipeline` (e.g. `GuiPipeline.TEXTURED`).
- `MouseHandler#onDrop` lost the window handle; `isLeftPressed/isMiddlePressed/isRightPressed/xpos/ypos` removed -> `MouseHandlerMixin`, `PadController`.
- `Window` constructor takes a max window size int; new `isWayland`, `show`, `setNeedsBorderlessFullscreenPadding`.
- `LevelRenderer#render` lost the fog color `Vector4f` and the render-sky boolean. `LevelExtractor#sectionStatistics` takes a `BiConsumer` for
  `DebugFact`; `entityStatistics` removed.
- `CloudRenderer#renderOit` removed (check `CloudRendererInvoker`'s `prepare`/`apply`).
- `RenderTarget#blitAndBlendToTexture` lost the output depth view.
- `CommandEncoder`: `clearColorAndDepthTextures(...)` removed, `copyTextureToBuffer` lost its callback, `createRenderPass` takes a `RenderPassLayout`,
  `clearStencilTexture` added. `copyTextureToTexture`/`clearColorTexture` not mentioned: verify.
- `GlCommandEncoder#awaitSubmit` package-private, `beginSubpass` added. `DirectStateAccess` now takes `GlStateManager`; `bindFrameBufferTextures`
  gained a stencil handle and optional mip level -> re-check `GlCommandEncoderMixin`'s target descriptor.
- Vulkan: `VulkanRenderPass` lost its has-depth boolean, `VulkanDevice#renderpassCache` added.
- `AvatarRenderer#renderRightHand/renderLeftHand` -> `submitRightHand/submitLeftHand`.
- `ClientPacketListener#getCommands` replaced by `ClientCommonPacketListenerImpl#commandSuggestions`.
- `Minecraft` gains `localProfileResolver`, `canUseRestrictedDebugFeatures` (may matter for guest profiles/permissions).
- Texture loading rewritten (`AbstractTexture` gone, `TextureProvider`); `RenderPipelines` mostly dynamic via `dynamicPipeline`.
- `Window`, `GameRenderer`, `ParticleEngine`, `SDLEventHandler`, `TextInputManager`, `KeyMapping`, packet listeners, `IntegratedServer`,
  `SoundEngine`, `Screenshot`, `Tutorial`, `FirstPersonHandsAndItemsRenderer`: not covered by the primer. Mixin `required: true` with
  `defaultRequire: 1` makes every broken injection fail loudly at class load, which is the fastest way to find them.

### What actually changed for Couchcraft (verified against the 26.4.1 sources)

Most primer entries above did not touch Couchcraft (the Hud/`GuiGraphicsExtractor`/`Renderable` changes compiled as-is). Only these did:

- `Gui#update(DeltaTracker)`: `MinecraftMixin` target and the guest's call in `couchcraft$extractEveryPlayer`.
- `MouseHandler#xpos()/ypos()` removed (fields `xpos`/`ypos` still exist, private): new `access.MouseHandlerAccessor`, used by `PadController`.
- `KeyEvent` record gained a `boolean repeat` component.
- `Connection#initiateServerboundPlayConnection(ServerConnectionDetails, ClientLoginPacketListener)`; build the details with
  `ServerConnectionDetails.local(socketAddress)` exactly like `Minecraft#doWorldLoad`.
- **Vanilla fixed the GL blit bug**: `GlCommandEncoder#copyTextureToTexture` now passes end coordinates (`sourceX + width`, ...) to
  `DirectStateAccess#blitFrameBuffers`. `GlCommandEncoderMixin` would have added the offsets twice, so it was deleted.
- **Silent change, no compile error**: `com.mojang.blaze3d.audio.Listener#setTransform` now only stores the transform; the new
  `update()` makes the `alListener` calls, and vanilla's `SoundEngine#updateSource` calls both. `SoundEngineMixin` parked the listener
  with `setTransform` alone, so in split screen OpenAL kept the host's pre-split position while sounds were placed around the origin:
  everything but music (relative) went silent. It now calls `update()` too. Missed in the first pass because injection targets still
  matched; when porting, also diff the bodies of methods a Mixin replaces or cancels.
- Every other Mixin target (Minecraft, Gui, Window, SDLEventHandler, TextInputManager, Tutorial, Screenshot, SoundEngine, PauseScreen,
  packet listeners, IntegratedServer, PacketProcessor, ServerLoginPacketListenerImpl, LevelExtractor, all accessors) checked by hand: unchanged.

### Backend orientation (why Compositor needs no Vulkan special case)

- GL: `GlDevice` calls `glClipControl(GL_LOWER_LEFT, GL_ZERO_TO_ONE)`, so NDC y=-1 lands in memory row 0.
- Vulkan: `VulkanRenderPass#setViewport` uses a positive height (no flip), so NDC y=-1 also lands in memory row 0.
- So texture memory is laid out the same on both backends (row 0 = bottom of the picture). `VulkanGpuSurface#blitFromTexture` flips Y
  when presenting (`dstOffsets` run `copyHeight -> 0`), and `VulkanCommandEncoder#copyTextureToTexture` is a plain `vkCmdCopyImage` in memory
  coordinates, like GL's blit. Compositor's bottom-left math is therefore correct on both; confirmed with captures on both backends.

## How Couchcraft works (what the compat work must respect)

- `PlayerContext` holds everything vanilla keeps as "the" player on the `Minecraft` singleton. Guests get their own `GameRenderer`,
  `LevelRenderer`, `LevelExtractor`, `ParticleEngine`, `Gui`, `MouseHandler`; `loadInto`/`saveFrom` swap them onto the singleton
  (`MinecraftAccessor` setters) for each player's tick/extract/render.
- `VirtualWindow` + `WindowMixin` make `Window` report the active player's viewport size, so render targets, camera aspect and GUI scale
  are per player without touching the real window.
- `Compositor` copies each player's `mainRenderTarget` color texture into one window-sized `TextureTarget` with
  `CommandEncoder.copyTextureToTexture`, assuming a bottom-left origin on every backend. Vanilla then presents it.
- (26.3 only) `GlCommandEncoderMixin` fixed a GL-backend blit bug; 26.4.1 fixed it in vanilla and the mixin is gone (see above).
- `LevelExtractorMixin` broadcasts "rebuild all chunks" to every player's extractor.
- Each guest is a real player on the integrated server via a local connection (`net/`, the login/handshake mixins).

## Sodium 0.9.4 internals that matter (read from the decompiled jar, `.gradle/sodium-src/`)

Decompile with the Vineflower jar Loom already downloaded: `java -jar vineflower-1.12.0.jar -dgs=1 <sodium.jar> <outdir>`.
No `mc26.4` tag exists on GitHub yet; the Modrinth maven jar is byte-identical to the one in the Prism instance.

- **World renderer is per `LevelRenderer`.** `mixin.core.render.world.LevelRendererMixin` creates a `SodiumWorldRenderer` in
  `LevelRenderer.<init>` and stores it in a `@Unique` field (`LevelRendererExtension#sodium$getWorldRenderer`). Every guest's
  `LevelRenderer` therefore gets its own Sodium renderer: own `RenderSectionManager` (section tree, occlusion culler, render lists,
  translucency sorting), own `UniformBufferManager`, own `ChunkBuilder`. Nothing per-camera is static.
- **Lookups go through the singleton.** `SodiumWorldRenderer.instance()` reads `Minecraft.getInstance().levelRenderer`, and Sodium's
  `LevelExtractorMixin` re-resolves its renderer from the singleton on every call (`checkRenderer()` in `extract`, `setLevel`,
  `setBlocksDirty`, `setSectionDirty`, `setBlockDirty`, `setSectionDirtyWithNeighbors`, `sectionStatistics`, `countRenderedSections`),
  ignoring the extractor's own `levelRenderer` field. So a `LevelExtractor` method called while another player is live would hit the
  wrong Sodium renderer. Couchcraft already scopes every path that reaches them (packets via `PacketProcessorMixin`, `ClientLevel#update`
  per player, `setLevel` inside `Couch.enter`), so no fix was needed; keep it that way when adding code that touches another player's level.
- **Culling** runs in `LevelExtractor#extract` (inject before `SectionOcclusionGraph#consumeFrustumUpdate`), using the frustum, fog
  (`FogStorage` on that `GameRenderer`'s `FogRenderer`) and projection (`GameRendererStorage`, captured per `GameRenderer` in
  `renderLevel`). All per player because each guest has its own `GameRenderer`/`LevelExtractor`.
- **Chunk data** comes from `ChunkTrackerHolder.get(level)`, per `ClientLevel`. Guests have their own `ClientLevel` (own connection),
  so the event queue isn't shared.
- **Teardown**: `LevelExtractor#setLevel(null)` -> `SodiumWorldRenderer#setLevel(null)` destroys the section manager and stops its builder
  threads. Couchcraft calls that in `removeGuestNow` before `PlayerContext#destroy`, so nothing leaks when a guest leaves.
- `LevelRenderer#endFrame` -> `SodiumWorldRenderer#endFrame` (uniform ring buffer). Couchcraft's `couchcraft$endFrameEveryPlayer`
  already calls it for each guest.
- Sodium's video settings call `client.levelExtractor.allChanged()`, which Couchcraft's `LevelExtractorMixin` broadcasts to every player.
- **Cost**: each `ChunkBuilder` starts `clamp(max(cores/3, cores-6), 1, 10)` low-priority threads (or the "Chunk Builder Threads" option),
  so 4 players run up to 4x that many. Vanilla shares one background executor.
- Statics that exist are shared caches/config (`SodiumTerrainPipelines.programs`, options, `FrameTimeStatistics`, `Entity.setViewScale`
  from options): same value for every player.

Result: Sodium needs no compat code. Verified with `-PwithIris` (shaders off) on Vulkan and OpenGL: each viewport renders its own terrain,
and the static quadrants are pixel-identical between captures 0.4 s apart (no flicker).

## Iris 1.12.5 internals that matter (decompiled the same way, `.gradle/iris-src/`)

Compat code: `dev.couchcraft.compat` (`Compat` dispatches per-context hooks; `CompatMixinPlugin` skips a compat Mixin when the mod in its
package name, `compat.<modid>.mixin`, isn't loaded) and `compat.iris`, Mixin config `couchcraft.compat.iris.mixins.json`.

- **One static pipeline manager.** `Iris.pipelineManager` (private static) holds `pipelinesPerDimension`; `preparePipeline(dim)` builds
  lazily (from `MixinLevelRenderer` at the head of `LevelRenderer.render`, on dimension change, after a reload). A pipeline owns render
  targets resized to the live main render target in `beginLevelRendering`, the shadow map and `ShadowRenderer`, custom textures,
  previous-frame trackers (`MatrixUniforms.Previous`, `CameraPositionTracker`) and on Vulkan a `VulkanPackResources` with its own sampler
  heap. Shared, every player resized and overwrote the others' targets each frame (garbage and black regions in the captures).
  Fix: `IrisCompat` gives each `PlayerContext` its own `PipelineManager`, swapped onto the static in `loadInto`/`saveFrom`
  (`IrisAccessor`: static accessor + invoker for `Iris.createPipeline`, the factory Iris itself uses).
- **`Iris.lastDimension`** (public static) decides when the live manager's pipelines are thrown away:
  `MixinMinecraft_PipelineManagement.iris$resetPipeline` at the head of `updateLevelInEngines` destroys them all if the current dimension
  differs; `setLevel`/`clearClientLevel` update it. Shared, one player entering the Nether destroyed everyone's pipelines (the guest hung
  on "Loading terrain", the host went black). Swapped per player together with the manager.
- **Building a `PipelineManager` has a global side effect.** Its field initializer creates a `VanillaRenderingPipeline`, whose constructor
  writes vanilla values into `WorldRenderingSettings.INSTANCE` (chunk vertex format `COMPACT`, empty block IDs, AO 1.0). Iris's
  `MixinRenderSectionManager` reads that vertex format when Sodium builds a `RenderSectionManager`, so the next guest's Sodium renderer got
  the compact format; `SodiumTerrainPipelines.programs` is keyed by vertex type, so Sodium made a new `RenderPipeline`, Iris registered it
  (`IrisPipelines.registerPipeline` bumps a version), and the live pipeline patched its shadow terrain program against a format with no
  Iris attributes. Iris's fallback for a missing `iris_Normal` emits `const uint iris_Normal = uint(0, 0, 1);`, which doesn't compile:
  crash in `shadow_sodium_terrain_solid.vsh`. `VanillaRenderingPipelineMixin` sends those writes to a throwaway while Couchcraft builds a
  manager. Found by setting `enableDebugOptions=true` in `config/iris.properties`, which dumps every patched shader to `patched_shaders/`.
- **`WorldRenderingSettings` stays global**: chunk meshing reads it on builder threads, so it can't be swapped per player. Every player
  runs the same pack, so the values agree. Known limit: a pack whose per-dimension programs set different `ambientOcclusionLevel`,
  `separateAo` or `voxelizeLightBlocks` meshes everyone's chunks with the settings of the most recently built pipeline.
- **Rebuild flag.** `WorldRenderingSettings` setters flag `reloadRequired` (only the two pipeline types call them); `preparePipeline`
  rebuilds all chunks after building a pipeline if the flag is set and is the only place that clears it. A pipeline's first
  `beginLevelRendering` sets the block IDs and calls `levelExtractor.allChanged()` unconditionally. Through Couchcraft's broadcast, every
  guest's first shader frame rebuilt every player's chunks twice. `PipelineManagerMixin` and `IrisRenderingPipelineMixin` start a guest
  from a clear flag and only rebuild when the guest's pipeline really changed something.
- **Frame uniforms**: `SystemTimeUniforms.COUNTER`/`TIMER` are static, advanced at the head of `GameRenderer.render` (Iris
  `MixinGameRenderer.iris$startFrame`, so once per player) and reset by `preparePipeline` whenever a pipeline is built.
  `SystemTimeUniformsMixin` ignores both while a guest is live, so `frameCounter`/`frameTime` advance once per real frame.
- **Reloads**: `Iris.reload()` and the shader toggle go through private static `Iris.destroyEverything()`, which only sees the live
  manager. `IrisMixin` destroys the other players' pipelines too; each player rebuilds on their next frame.
- Global but harmless with sequential per-player rendering: `CapturedRenderingState.INSTANCE` (rewritten at the start of every
  `LevelRenderer.render`), `ShadowRenderer` statics (`MODELVIEW`, `PROJECTION`, `FRUSTUM`, `ACTIVE`, ...; set by each player's own shadow
  pass before their later passes read them), `HandRenderer.INSTANCE`, `PBRTextureManager.INSTANCE`, `TextureTracker`. Iris's Sodium shadow
  render lists hang off each `RenderSectionManager`, so they're per player.
- **Compile cost per player**: on Vulkan the `VulkanShaderCache` belongs to the render backend and caches SPIR-V by source hash, and
  compiles run on a thread pool, so a second player's pipeline is cheap. On OpenGL each player's pipeline compiles its programs on the
  render thread: a few seconds of freeze (up to ~12 s observed with Complementary on AMD) when a player joins or changes dimension.
- Harmless log noise from Complementary r5.10.1: "block ID map entry for block.10104: stone_slab has no property variant".

Verified with Complementary Reimagined r5.10.1 on Vulkan and OpenGL: each viewport has its own shading, shadows, sky and fog, the Nether
guest gets the Nether pipeline while the others keep the Overworld, and a guest joining causes no chunk rebuild for the others.

## Where Sodium and Iris collide with that design

These are hypotheses to verify in their sources, in this order:

1. **Sodium** attaches its world renderer to vanilla's `LevelRenderer`. If it is per-instance and looked up through
   `Minecraft.getInstance().levelRenderer`, Couchcraft's swap may already route each player to their own Sodium renderer. Look for static
   singletons (the world renderer instance, render section manager, async culling/occlusion jobs, the chunk builder, fog/camera state) that
   would leak between players.
2. **Iris** keeps a global pipeline manager with pipelines per dimension, each owning render targets sized to the main render target, plus
   shadow-pass and uniform state (frame counter, frame time, previous-frame matrices). Two players in one dimension would share one pipeline
   and resize its targets every frame. Likely fix: one pipeline manager (or pipeline set) per `PlayerContext`, swapped in `loadInto`/`saveFrom`,
   and frame-global uniforms advanced once per real frame, not once per player.
3. **Iris on Vulkan** is brand new. Keep a per-step check that the same behaviour holds on OpenGL (`preferredGraphicsBackend:"opengl"`) so a
   Vulkan-only Iris bug isn't mistaken for a Couchcraft bug.
