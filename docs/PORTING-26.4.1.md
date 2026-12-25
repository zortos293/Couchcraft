# Porting Couchcraft to 26.4.1 (Vulkan + Sodium + Iris)

Research notes gathered 2026-12-20, before any code changed. Treat third-party summaries as leads, and confirm every
signature against the decompiled 26.4.1 sources (`./gradlew genSources`).

## Status (2026-12-24): 0.3.0-alpha, port done

All five phases are done, plus a test round (gameplay and shader-pack suites over a configuration matrix) with its fixes and one
new feature (choosing each player's screen). Everything is on `port/26.4.1` and pushed to the fork. The user tested two real
controllers in Prism (2026-12-24): it worked.

| Commit | What |
|---|---|
| 456e37c | Phase 0: toolchain (JDK 25, Loom 1.19.7, Gradle 9.8.0) |
| f8263cf | Phase 1: vanilla port, OpenGL + Vulkan |
| 1b971fc | Phase 2: Sodium 0.9.4 (no compat code needed; `breaks` removed) |
| b1f8a9c | Split-screen sound was silent on 26.4 (`Listener#update`), fixed |
| cde1a54 | Phase 3: Iris 1.12.5, one shader pipeline per player |
| 02f4f25 | Sound Physics Remastered paused while the screen is split |
| 26278fe | Shared post chains (crash with 4 players and a glowing mob) and the terrain sampler, now per player |
| 073848c | Dev harness: `-PcouchSuite=gameplay` and `shaders`, `-PwithSodium` |
| faf0851 | Changed options (render distance) sent on every player's connection |
| 3e1e153 | Xaero's Minimap: two crashes fixed, one minimap per player |
| 86b9935 | Dev harness: holds up at low frame rates, view-distance check |
| 3b3cdd5 | JourneyMap: maps and shows player 1 only (was under 1 fps with players in 3 dimensions) |
| 35cb168 | Choose which screen each player gets (Couch Co-op screen, "Screen" per player) |
| 3eedbe0 | Phase 5: README for 26.4.1 and the fork, `fabric.mod.json`, `version=0.3.0-alpha` |
| 853fa6f | Dynamic Crosshair: each player's crosshair follows their own target (was shared) |
| b66cb04 | Iris: a pack that fails to build for one player's dimension no longer crashes everyone |
| e054e1c | Dev harness and `deployToPrism`: PR review fixes (arena suites only build in worlds the harness created) |
| 2ce3154 | Iris: a player whose dimension the pack fails in gets clean vanilla terrain |

Verified by the scripted session and the two suites in 18 configurations: vanilla, Sodium and Iris on Vulkan and OpenGL, 12 shader
packs, high and low presets, the Prism instance's 25 mods and 16 more. Every check passes (three configurations last ran before the
view-distance check existed); see "Test matrix" at the end for the list, the bugs each part caught and the frame rates.

The Prism instance "26.4.1 A" has the current jar (`couchcraft-0.3.0-alpha.jar`). No mod is disabled; Controlify was never
installed.

### Next steps

1. Upstream PR zortos293/Couchcraft#8 is open from `port/26.4.1`. The README and `fabric.mod.json` links point back at
   upstream (the fork note is gone); the contributors entry stays. A release is upstream's call once merged.
2. Not tested with real hardware yet: three or four real pads at once, and the new screen selector driven from a pad.
3. Open questions below.

### Known limits and costs, for the README

- Couchcraft runs the client tick, extract and render once per player. A mod that keeps "the" player's state on its own, or does
  once-per-frame work in those hooks, can break; the ones found so far have compat code (below).
- Xaero's Minimap: one minimap per player. JourneyMap: maps, and shows its minimap, for player 1 only. Dynamic Crosshair: per player.
- Sound Physics Remastered's reverb and occlusion are paused while the screen is split (sounds play like vanilla); full effect solo.
- Frame rate: four players cost 3-4.5x one player in a busy scene. On an RX 9060 XT at 1600x900: vanilla ~140 fps with four players,
  Complementary ~45 fps.
- OpenGL + Iris: each player's pipeline compiles on the render thread, a freeze of a few seconds (once ~12 s) when a player joins or changes
  dimension. Vulkan compiles in the background and shares compiled shaders between players.
- Per-player cost: Sodium starts its own chunk builder threads per player (up to 10 each); Iris builds a full pipeline per player
  (render targets, shadow map, programs), so GPU memory grows with players.
- Iris's `WorldRenderingSettings` is global: a pack whose per-dimension programs use different AO settings meshes everyone with the most
  recently built pipeline's values.
- A pack that fails to build for one dimension: the player there gets vanilla rendering and Iris's error message, everyone else keeps
  the pack. Their chunks stay meshed in the pack's vertex format (global in Iris); it is Sodium's format with attributes appended, so
  `SodiumTerrainPipelinesMixin` only has to declare the real vertex size. With a pack that uses separate AO, their terrain has no AO.
- Tested with Sodium 0.9.4, Iris 1.12.5, Complementary r5.10.1 and 11 other packs, Xaero's Minimap 26.6.4, JourneyMap 6.0.12. The
  compat Mixin configs (Iris, Sound Physics, XaeroLib, Xaero's Minimap, JourneyMap) are `required`, so an incompatible future version
  fails at launch with a Mixin error instead of rendering wrong.

### Open questions (not bugs so far)

- Entity Culling culls on a background thread using whatever camera is live; watch for entities popping in guest viewports during the
  controller test.
- Seen once and not reproduced: a 12 s OpenGL freeze when a guest opened the inventory; one AMD GL debug message from Iris's
  `GlShaderBindings.bind` when the host rejoined.
- JourneyMap's map executor reads `Minecraft.level`/`player` off-thread (see "Other mods that assume one player").
- Harness quirks, not Couchcraft bugs: every virtual pad reports the name "Virtual Pad A"; the session script's world gets a new
  random seed each run (the suites use a fixed seed), so its Nether teleport to (0, 100, 0) sometimes lands inside netherrack
  (dark capture).

### Local dev state (gitignored, this machine only)

- `run/options.txt`: `preferredGraphicsBackend:"vulkan"`. `run/config/iris.properties`: Complementary enabled, `enableDebugOptions=false`
  (set it to `true` to dump patched shaders to `run/patched_shaders/`). `run/shaderpacks/` has the 12 tested packs. `run/mods/` is
  empty (the matrix fills it per configuration and empties it again).
- `run/dev-tools/`: `run-dev.ps1` (runs the scripted session and archives logs and captures to `run/dev-tools/runs/<label>/`),
  `matrix.ps1` (the test matrix; `-List`, `-Only a,b`; base copies of the options in `base/`), `dump-at.ps1` (jstack during a run;
  PowerShell writes the dumps as UTF-16), `fetch-modrinth.py` (downloaded the extra mods and packs into `downloads/`),
  `sheet.py`/`quaddiff.py` (capture contact sheets and 4p diffs). Usage in its `README.txt`. `runs/pass1/` and `runs/pass2/` keep
  the summaries, logs and jstack dumps of the runs before the last fixes.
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
- Tested 2026-12-20: the instance's mods together pass the gameplay suite on Vulkan + Complementary and on OpenGL; only Sound Physics
  needed compat code (see "Test matrix").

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

### Vanilla state that is shared between players by default (found by the gameplay suite)

- **Post chains.** `ShaderManager.PostChainCache` keeps one `PostChain` per id for the whole client. `LevelRenderer` (entity outline,
  when a glowing entity is visible), `GameRenderer#processBlurEffect` (menu blur) and `GameRenderer#preparePostEffects` (spectator
  effects) all fetch from it, so every player ran the same `PostPass` objects. Each pass writes its `SamplerInfo` uniform into a
  `MappableRingBuffer` (3 buffers, one fence each) and calls `rotate()` after every run, which creates a fence for the submit being
  recorded. On the fourth run in one frame, `currentBuffer()` waits on a fence from the current submit, and both
  `VulkanCommandEncoder#awaitSubmitCompletion` and `GlCommandEncoder#awaitSubmit` throw "Cannot wait on a fence for the current
  submit". So four players looking at a glowing mob crashed, as would four pause menus with blur. Persistent post targets
  (`PostChain#persistentTargets`) and `closePersistentTargets()` were shared too. Fix: `PostChainCacheMixin` (targets
  `ShaderManager$PostChainCache`) loads a guest's chains from the same configs into `PlayerContext#postChains`; they are closed with the
  cache on a resource reload (`ShaderManager#apply` closes the old cache) and when the guest leaves.
- The other ring buffers are per instance and rotate once per frame per instance: `Lightmap` and `FogRenderer` (per `GameRenderer`),
  `CloudRenderer` and `SkyRenderer` (per `LevelRenderer`). `RenderSystem`'s `DynamicGpuData` is global but grows, and rotates once per
  frame in `endFrame`.
- **Terrain sampler.** `LevelRenderer#chunkLayerSampler` is per renderer and recreated when
  `levelRenderState.shouldResetChunkLayerSampler` is set by `LevelExtractor#resetSampler()`. The options callbacks for texture filtering
  and anisotropy (and Sodium's pixel filtering mode) call it on the live extractor only. Sodium samples terrain through it
  (`sodium$getTerrainSampler`). Fix: `LevelExtractorMixin` broadcasts it like `allChanged()`.
- **Client options.** `Options#save()` ends with `broadcastOptions()`, which sends `ClientInformation` (render distance, language, chat
  visibility, skin parts, main hand, particles) on `minecraft.player`'s connection only. The server caps each player's chunk radius
  at the distance that player asked for (`ChunkMap#getPlayerViewDistance` = `clamp(requestedViewDistance, 2, serverViewDistance)`).
  So in split screen a render distance change reached only the player whose scope saved the options. Fix: `OptionsMixin` sends them
  for every player.
- Already per player and fine: the camera (`gameRenderer.mainCamera()`), the `Gui` (so the screen, chat, toasts, boss bars, titles),
  `LevelLoadTracker` (one per guest connection; the respawn `LevelLoadingScreen` opens in the guest's `Gui`).

### Vanilla facts the dev suites depend on

- The guest LAN players get the server's movement checks, the host doesn't (`isSingleplayerOwner`). A frame stall right as a
  guest falls can log "Player moved too quickly" (seen twice, after a guest joined and while falling into the End portal). Harmless,
  same as a LAN player.
- `LevelLoadTracker`: after a respawn or dimension change the player waits up to 30 s (`CLIENT_WAIT_TIMEOUT_MS`) for their own section
  to compile; `ClientPacketListener#hasClientLoaded()` turns true when it has. A spectator is ready at once. The respawn
  `LevelLoadingScreen` opens in that player's `Gui`.
- Spectator to creative keeps `abilities.flying`, so a player put back in creative after spectating hangs in the air instead of falling.
- The End's obsidian pillars sit on a circle of radius 42 around (0, 0), one on the +X axis: (40, 80, 0) is inside a pillar (black
  view, no hand). The suites use (15.5, 80, 25.5).
- `/tp ... facing <pos>` turns the player's feet to the point unless the command runs `anchored eyes`.
- `/summon` loads the NBT before moving the entity, so an item frame or painting with `block_pos` but no `Pos` is compared against
  (0, 0, 0) and logs "Block-attached entity at invalid position".
- In creative an empty map stays in hand when used; the filled map goes to another slot.
- Holding use longer than `rightClickDelay` (4 ticks) repeats it. At a low frame rate a short scripted trigger press can place two blocks.
- 26.4 SNBT: block states are plain strings (`block_state:"minecraft:diamond_block"`); game rules are snake_case (`advance_time`,
  `spawn_mobs`, ...).
- `GameRenderer.END_OF_FRAME_POST_EFFECT` (`minecraft:end_of_frame`) doesn't exist in vanilla resources: "Requested post effect does not
  exist" once per `GameRenderer` and per reload is noise.
- `FramerateLimitTracker` drops to 30 fps after 60 s and 10 fps after 10 min without input. Couchcraft counts pad input, but idle
  virtual pads don't make any, so the matrix sets `inactivityFpsLimit:"minimized"`.
- SDL virtual gamepads take the full axis range for triggers: minimum is released and 0 reads as half pulled (`DevPad#trigger`).
  Real pads report 0..32767.
- Exclusive fullscreen fails on this machine with `DISP_CHANGE_BADMODE`; the matrix uses borderless (`exclusiveFullscreen:false`).

## How Couchcraft works (what the compat work must respect)

- `PlayerContext` holds everything vanilla keeps as "the" player on the `Minecraft` singleton. Guests get their own `GameRenderer`,
  `LevelRenderer`, `LevelExtractor`, `ParticleEngine`, `Gui`, `MouseHandler`; `loadInto`/`saveFrom` swap them onto the singleton
  (`MinecraftAccessor` setters) for each player's tick/extract/render.
- `VirtualWindow` + `WindowMixin` make `Window` report the active player's viewport size, so render targets, camera aspect and GUI scale
  are per player without touching the real window.
- `Compositor` copies each player's `mainRenderTarget` color texture into one window-sized `TextureTarget` with
  `CommandEncoder.copyTextureToTexture`, assuming a bottom-left origin on every backend. Vanilla then presents it.
- (26.3 only) `GlCommandEncoderMixin` fixed a GL-backend blit bug; 26.4.1 fixed it in vanilla and the mixin is gone (see above).
- `LevelExtractorMixin` broadcasts "rebuild all chunks" and "rebuild the terrain sampler" to every player's extractor.
- `PostChainCacheMixin` gives each guest their own post chains (entity outline, blur, spectator effects), and `OptionsMixin` sends
  changed options on every player's connection; see "Vanilla state that is shared between players by default" above.
- Each guest is a real player on the integrated server via a local connection (`net/`, the login/handshake mixins).
- Mod compat lives in `compat/<mod id>/` with its own `couchcraft.compat.<mod id>.mixins.json`; `CompatMixinPlugin` applies a config
  only when that mod is installed. Mixins into other mods use string targets, so there is no build dependency on them.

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

## Other mods that assume one player (found by the extra-mods run)

Xaero's Minimap 26.6.4 with its bundled XaeroLib 1.8.12 crashed split screen twice, and JourneyMap 6.0.12 slowed it to under 1 fps.
All three are All Rights Reserved: only their class and method signatures were read, with `javap`, to place the Mixins.

- **XaeroLib ends its GPU frame per extract.** `MixinGameRendererFabric` injects at the tail of `GameRenderer#extract` and calls
  `ClientEvents#onPostRenderTick`, which rotates the `DynamicGpuDataStorageMapped` behind each `CustomUniform`, clears its immediate
  buffers and ends its `StagedVertexBuffer` frames. Couchcraft extracts once per player, so three players rotated the uniforms'
  three-slot ring all the way round within one submit, and the minimap's next uniform write waited on a current-submit fence (the same
  crash as the shared post chains). Fix: `compat/xaerolib` cancels `onPostRenderTick` for guests; the primary extracts first, so the
  frame ends once, before any player renders.
- **Xaero's Minimap closes the other connection's session.** Sessions are per `ClientPacketListener` (`HudSession#getForPlayer` reads
  `LocalPlayer.connection`), but `XaeroMinimapCore#onPlayNetHandler`, run at each login, closes the static `currentSession` first
  ("Previous hud session still active. Probably using MenuMobs. Forcing it to end..."). A guest joining closed the primary's session,
  chunk textures included, and the primary's minimap then wrote into a closed texture. Fix: `compat/xaerominimap` skips that first
  `cleanupCurrentSession()` during a guest's login, so every player keeps their own minimap session; each still closes with its own
  connection. Each viewport then shows its own minimap, position and dimension. (The log line still appears; it comes before the
  skipped call.)
- **JourneyMap maps for one player.** Its client tick (`StateTickHandler#onClientTick`, on Fabric's END_CLIENT_TICK, which Couchcraft
  fires per player) runs `MappingMonitorTask`, which stops and restarts mapping whenever the player's dimension differs from the last
  one it saw. With players in three dimensions that ran several times per frame, each time closing its chunk cache files (with an
  fsync) and reloading its config files: 2-3 s frames, found with `jstack` during the run. Its minimap is one instance too, so guests
  saw the host's coordinates and the last ticked player's biome. Fix: `compat/journeymap` skips the tick and the minimap
  (`HudOverlayHandler#onRenderOverlay`) for guests, so JourneyMap maps and shows player 1 only; the three-dimension phase went from
  0.6 to 84 fps. Open: its map tasks run on its own executor, and the bytecode shows them reading `Minecraft.level`
  (`BaseMapTask#performTask`, null checks) and `Minecraft.player` (`MapPlayerTask#isTaskObsolete`) there, which can be a guest at
  that instant. Not seen to put a guest's chunks into the host's map, but not ruled out either.
- **Dynamic Crosshair shares one crosshair.** (9.16, LGPL-3.0.) `CrosshairHandler#tick`, on END_CLIENT_TICK, decides whether to
  show the crosshair and which one, and keeps that in statics (`shouldShowCrosshair`, `activeCrosshair`, `forceShowCrosshair`,
  `crosshairVisibleFor`, `state`) that its `Hud#extractCrosshair` Mixin reads. `checkShowCrosshair` also drops its cached `State`
  and hides the crosshair whenever that state belongs to another player than `Minecraft.player`. Ticked once per player, every
  viewport drew the last ticked player's result. Fix: `compat/dynamiccrosshair` (a `ContextCompat`, no Mixin) swaps a per-player
  copy of those statics through VarHandles; `defaultCrosshair` (the configured style) stays shared. Checked by the gameplay suite's
  `dynamic-crosshair-P*` checks and capture `g01d-4p-crosshairs`.
- The other extra mods went through both suites with no compat code, no errors and no failed checks (not inspected feature by
  feature): Jade, AppleSkin, Dynamic FPS, LambDynamicLights, JEI, EMF + ETF, 3D Skin Layers, Mouse Tweaks, Sodium Extra, Reese's
  Sodium Options, C2ME, FerriteCore. AppleSkin's JEI integration Mixin fails to apply
  (`JEIRenderHelperMixin`, invalid descriptor against JEI 32.5.0.18): an AppleSkin/JEI version mismatch, logged and skipped, not
  Couchcraft.

## Test matrix (2026-12-20)

Run with the local `run/dev-tools/matrix.ps1` (gitignored; the suites themselves are in the repo: `-PcouchSuite=gameplay|shaders`).
Each configuration writes `run/options.txt`, `run/config/iris.properties`, `run/config/sodium-options.json` and `run/mods/`, runs one
suite and summarizes the CHECK and PERF lines. Every run: no vsync, max framerate 260 (which vanilla treats as unlimited), AFK
throttle off, borderless fullscreen. Window 1600x900, so each 4p viewport is 798x448. AMD RX 9060 XT, AMD proprietary driver.

| Configuration | Suite | Result |
|---|---|---|
| vanilla, Vulkan / OpenGL | gameplay | 59/59 each |
| Sodium, Vulkan / OpenGL | gameplay | 55/55 (before the view-distance check existed) / 59/59 |
| Sodium, Vulkan | session (the original script) | 18 captures, all correct |
| Sodium + Iris, shaders off, Vulkan | gameplay | 55/55 |
| Sodium + Iris + Complementary Reimagined, Vulkan / OpenGL | gameplay | 59/59 each |
| 12 shader packs, Vulkan / OpenGL | shaders | 17/17 each |
| "high" preset (render distance 24, improved transparency, mipmaps 4, anisotropic x8, biome blend 7, clouds 128), vanilla / Sodium, Vulkan | gameplay | 59/59 each |
| "low" preset (render distance 4, simulation 5, no AO, no clouds, minimal particles, GUI scale 2), Iris + Complementary, Vulkan | gameplay | 59/59 |
| Sodium with fog occlusion, entity and face culling and terrain sorting off, 1 builder thread, Vulkan | gameplay | 55/55 |
| The Prism instance's 25 mods (Sodium, Iris, ImmediatelyFast, Entity Culling, Lithium, Visuality, Particle Rain, ...), Vulkan + Complementary | gameplay | 59/59 |
| The same, OpenGL, shaders off | gameplay | 59/59 |
| The same plus 16 more (Jade, AppleSkin, Xaero's Minimap, JourneyMap, Dynamic FPS, LambDynamicLights, JEI + MezzConfig, EMF + ETF, 3D Skin Layers, Mouse Tweaks, Sodium Extra, Reese's Sodium Options, C2ME, FerriteCore), Vulkan + Complementary | gameplay, session | 59/59; 18 captures, all correct (after the Xaero and JourneyMap fixes below; before them it crashed) |

Shader packs: Bliss 2.1.2, BSL 10.1.10, Complementary Reimagined and Unbound r5.10.1, MakeUp UltraFast 9.6b, Miniature 2.19, Photon 1.4,
PSX-Core 0.1.7, Sildur's Vibrant 2.03 Extreme, Solas 3.10, superDuperVanilla, Vanilla-Remake. Each one renders in all four viewports
(overworld, the End, the Nether) with no errors, only pack-side warnings (block ID map entries for blocks that don't exist in 26.4,
unknown mod tags). Turning shaders off and on, and a reload started from a guest's context, also work. A pack switch is ready in
1-3 s on Vulkan and 2-12 s on OpenGL, which compiles on the render thread. Not available for 26.4.1 Fabric on Modrinth at the time:
Continuity, MoreCulling, ModernFix, Distant Horizons, EMI, BetterF3, Krypton.

What the gameplay suite caught in Couchcraft (all fixed): the shared post chains crash, the terrain sampler only being rebuilt for one
player, and the options (render distance) only reaching one player's server connection (see "Vanilla state that is shared between
players by default" above). With other mods: two Xaero's Minimap crashes and a JourneyMap stall (see "Other mods that assume one
player"). Everything else it covers already worked: per-player effects and overlays, spectating, HUD elements, pad block
interactions, three dimensions at once, the dragon fight and credits for one player only, resource reloads, settings changes,
fullscreen, and four players leaving one by one.

Frame rates, average fps over 3-5 s (the 400 entities and particles numbers vary ±40% between runs):

| Configuration | 1p arena | 4p arena | 4p in 3 dimensions | 4p spread, rd 16 | 4p, 400 entities | + particles | 4p TNT chain |
|---|---|---|---|---|---|---|---|
| vanilla, Vulkan | 458 | 142 | 269 | 609 | 75 | 41 | 44 |
| vanilla, OpenGL | 364 | 135 | 268 | 693 | 56 | 39 | 42 |
| Sodium, Vulkan | 497 | 127 | 307 | 708 | 66 | 49 | 56 |
| Sodium, OpenGL | 503 | 126 | 282 | 1022 | 101 | 63 | 68 |
| Iris + Complementary, Vulkan | 204 | 44 | 120 | 161 | 19 | 16 | 19 |
| Iris + Complementary, OpenGL | 184 | 45 | 97 | 286 | 29 | 16 | 18 |
| Prism modpack, Vulkan + Complementary | 147 | 54 | 121 | 170 | 31 | 18 | 21 |
| Prism modpack + 16 extras, Vulkan + Complementary | 145 | 40 | 84 | 69 | 20 | 9 | 11 |
| vanilla, Vulkan, high preset | 439 | 127 | 196 | 557 | 65 | 35 | 40 |

Four players cost 3-4.5x one player in the arena: each player renders the world again, and with shaders every pass runs per player.
With Complementary, four players run at roughly 45 fps in the arena; the 12 packs ran at 77-195 fps on Vulkan and 77-162 fps on
OpenGL with four players in a lighter view (two in the overworld, one in the End, one in the Nether).
