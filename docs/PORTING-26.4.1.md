# Porting Couchcraft to 26.4.1 (Vulkan + Sodium + Iris)

Research notes gathered 2026-12-20, before any code changed. Treat third-party summaries as leads, and confirm every
signature against the decompiled 26.4.1 sources (`./gradlew genSources`).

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
