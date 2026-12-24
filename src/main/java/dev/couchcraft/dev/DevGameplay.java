package dev.couchcraft.dev;

import static dev.couchcraft.dev.DevHarness.asGuest;
import static dev.couchcraft.dev.DevHarness.capture;
import static dev.couchcraft.dev.DevHarness.check;
import static dev.couchcraft.dev.DevHarness.holdUntil;
import static dev.couchcraft.dev.DevHarness.holdUntilStable;
import static dev.couchcraft.dev.DevHarness.perfBegin;
import static dev.couchcraft.dev.DevHarness.perfEnd;
import static dev.couchcraft.dev.DevHarness.serverCommand;
import static dev.couchcraft.dev.DevHarness.slot;

import com.mojang.logging.LogUtils;
import dev.couchcraft.context.Couch;
import dev.couchcraft.context.PlayerContext;
import dev.couchcraft.context.Viewport;
import dev.couchcraft.gui.CouchScreen;
import dev.couchcraft.input.Gamepad;
import dev.couchcraft.input.Gamepads;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLGamepad;
import org.slf4j.Logger;

/**
 * The {@code gameplay} dev suite: four players in a test arena built next to spawn, then per-player screen effects, block
 * interaction on the virtual pad, three dimensions at once, the end credits, settings changes and a resource reload with guests in,
 * fullscreen, and a stress phase measured with {@link DevHarness#perfBegin}. Every machine-checkable result is a {@code CHECK} line.
 * <p>
 * Arena layout around the origin O (floor top at {@code fy}): block entities north (z -8), fluids and translucency east (x +8),
 * misc entities and a wall of frames west (x -8), mobs south (z +8..+12), a glass water tank in the middle. P1..P4 stand north,
 * east, west and south, each looking at the middle, so translucency and billboards are seen from four sides.
 */
final class DevGameplay {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String MOB = "NoAI:1b,Silent:1b,PersistenceRequired:1b,Invulnerable:1b";
	private static List<DevHarness.Step> steps = new ArrayList<>();
	/** Where the last {@link #tp} put each slot's feet, and the point it looks at. */
	private static final Vec3[] TP_FEET = new Vec3[4];
	private static final Vec3[] TP_LOOK = new Vec3[4];
	private static long time;
	static int ox;
	static int oy;
	static int oz;
	static int fy;
	private static @Nullable BlockPos placedAt;
	private static @Nullable BlockPos brokenAt;
	private static final Map<PlayerContext, Object> SAMPLERS = new IdentityHashMap<>();

	private DevGameplay() {
	}

	static void addSteps(final List<DevHarness.Step> target) {
		steps = target;
		time = 0L;
		at(500L, "world rules, origin, forceload Nether and End", DevGameplay::setupWorld);
		at(1_500L, "build the arena", DevGameplay::buildArena);
		at(2_500L, "host to the north viewpoint", () -> tp(0, 0.5, 0, -15.5, 0.5, 1.0, 0.5));
		at(500L, "wait for a smooth frame rate", () -> holdUntilStable("1p arena", 60_000L));
		at(1_000L, "capture 1p arena", () -> capture("g00-1p-arena"));
		at(200L, "perf 1p", () -> perfBegin("1p-arena"));
		at(5_000L, "perf end", DevHarness::perfEnd);

		// Each press waits for what it needs: on OpenGL with shaders the render thread can stall for seconds while pipelines compile,
		// and a press before the pad is seen (or before the picker is open) is lost.
		at(500L, "attach pad, P2 joins with it", () -> {
			DevHarness.PAD.attach();
			holdUntil("pad connected", 30_000L, () -> !Gamepads.connected().isEmpty());
		});
		at(500L, "pad presses START", () -> DevHarness.PAD.button(Gamepad.START, true));
		at(300L, "pad releases START", () -> {
			DevHarness.PAD.button(Gamepad.START, false);
			holdUntil("P2's profile picker", 30_000L, () -> Couch.contexts().stream().anyMatch(context -> context.slot == 1 && context.gui.screen() != null));
		});
		at(500L, "pad presses A (suggested profile)", () -> DevHarness.PAD.button(Gamepad.A, true));
		at(300L, "pad releases A", () -> DevHarness.PAD.button(Gamepad.A, false));
		at(1_000L, "P3 and P4 join without pads", () -> {
			Couch.addGuestWithFreeProfile(Minecraft.getInstance(), null);
			Couch.addGuestWithFreeProfile(Minecraft.getInstance(), null);
		});
		at(1_000L, "wait for four players in the world", () -> holdUntil("4 players in world", 90_000L, DevGameplay::allInWorld));
		at(500L, "guests to their viewpoints", () -> {
			check("players", Couch.contexts().size() == 4, Couch.contexts().size() + " players (expected 4)");
			tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
			glowPigs();
		});
		at(500L, "wait for a smooth frame rate", () -> holdUntilStable("4p arena", 90_000L));
		at(2_000L, "capture 4p arena", () -> capture("g01-4p-arena"));
		at(200L, "perf 4p arena", () -> perfBegin("4p-arena"));
		at(5_000L, "perf end", DevHarness::perfEnd);

		// Moving screens: only the viewports change hands; everyone keeps their slot, color and inputs.
		at(300L, "P1 moves to the bottom-right screen", () -> {
			rememberViewports();
			Couch.moveToScreen(slot(0), 3);
		});
		at(1_500L, "capture P1 and P4 swapped", () -> {
			checkViewport("swap-P1", 0, 3);
			checkViewport("swap-P4", 3, 0);
			checkViewport("swap-P2-stays", 1, 1);
			checkViewport("swap-P3-stays", 2, 2);
			capture("g01b-4p-p1-p4-swapped");
		});
		at(300L, "P1 opens the Couch Co-op screen", () -> Couch.asPrimary(() -> Minecraft.getInstance().gui.setScreen(new CouchScreen(null))));
		at(1_500L, "capture the screen selectors", () -> capture("g01c-couch-screen-swapped"));
		at(300L, "P1 closes it", () -> Couch.asPrimary(() -> Minecraft.getInstance().gui.setScreen(null)));
		at(300L, "P1 moves back to the top-left", () -> Couch.moveToScreen(slot(0), 0));
		at(1_500L, "check the layout is back", () -> {
			for (int i = 0; i < 4; i++) {
				checkViewport("swap-back-P" + (i + 1), i, i);
			}
		});

		// Crosshair per player: P1 looks at the floor, everyone else at the sky. Mods that pick the crosshair from what the player
		// targets (Dynamic Crosshair) must decide for each viewport on its own.
		at(300L, "P1 looks at the floor, P2-P4 at the sky", () -> {
			tp(0, 0.5, 0, -15.5, 0.5, -0.5, -13.5);
			tp(1, 16.5, 0, 0.5, 16.5, 60.0, 1.5);
			tp(2, -15.5, 0, 0.5, -15.5, 60.0, 1.5);
			tp(3, 0.5, 0, 16.5, 0.5, 60.0, 17.5);
		});
		for (int slot = 0; slot < 4; slot++) {
			final int s = slot;
			at(100L, "P" + (slot + 1) + " sees the crosshair aim", () -> holdForTeleport(s));
		}
		at(1_000L, "capture crosshairs", () -> {
			capture("g01d-4p-crosshairs");
			for (int slot = 0; slot < 4; slot++) {
				final int s = slot;
				asGuest(slot, minecraft -> {
					HitResult.Type hit = minecraft.hitResult == null ? HitResult.Type.MISS : minecraft.hitResult.getType();
					check("crosshair-aim-P" + (s + 1), (hit == HitResult.Type.BLOCK) == (s == 0), "P" + (s + 1) + " hit " + hit);
					Boolean shown = dynamicCrosshairShown();
					if (shown != null) {
						check("dynamic-crosshair-P" + (s + 1), shown == (s == 0), "P" + (s + 1) + " crosshair shown " + shown);
					}
				});
			}
		});
		at(300L, "guests back to their viewpoints", () -> {
			tp(0, 0.5, 0, -15.5, 0.5, 1.0, 0.5);
			tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
		});

		// Per-player effects: each must stay in its own viewport.
		at(500L, "effects: P2 night vision, P3 blindness, P4 darkness + pumpkin", () -> {
			serverCommand("effect give " + name(1) + " minecraft:night_vision infinite 0 true");
			serverCommand("effect give " + name(2) + " minecraft:blindness infinite 0 true");
			serverCommand("effect give " + name(3) + " minecraft:darkness infinite 0 true");
			serverCommand("item replace entity " + name(3) + " armor.head with minecraft:carved_pumpkin");
		});
		at(3_000L, "capture effects", () -> {
			capture("g02-4p-effects");
			for (int slot = 0; slot < 4; slot++) {
				final int s = slot;
				asGuest(slot, minecraft -> check(
					"effects-P" + (s + 1),
					minecraft.player.hasEffect(MobEffects.BLINDNESS) == (s == 2) && minecraft.player.hasEffect(MobEffects.NIGHT_VISION) == (s == 1)
						&& minecraft.player.hasEffect(MobEffects.DARKNESS) == (s == 3),
					"blind=" + minecraft.player.hasEffect(MobEffects.BLINDNESS) + " nightVision=" + minecraft.player.hasEffect(MobEffects.NIGHT_VISION)
						+ " darkness=" + minecraft.player.hasEffect(MobEffects.DARKNESS)
				));
			}
		});
		at(500L, "clear effects; P2 into lava, P3 into the water tank, survival P4 into powder snow", () -> {
			serverCommand("effect clear @a");
			serverCommand("item replace entity " + name(3) + " armor.head with minecraft:air");
			// A two-block lava pocket in a glass shell, so the lava cannot spread over the arena.
			cmd("fill %d %d %d %d %d %d minecraft:glass", ox + 11, fy - 1, oz - 15, ox + 13, fy + 2, oz - 13);
			cmd("fill %d %d %d %d %d %d minecraft:lava", ox + 12, fy, oz - 14, ox + 12, fy + 1, oz - 14);
			tp(1, 12.5, 0, -13.5, 6.5, 1.0, -13.5);
			tp(2, 0.5, 0, 0.5, 0.5, 0.5, 3.0);
			// Creative players never freeze.
			serverCommand("gamemode survival " + name(3));
			cmd("fill %d %d %d %d %d %d minecraft:powder_snow", ox, fy, oz + 16, ox, fy + 1, oz + 16);
		});
		at(3_500L, "capture fluid overlays", () -> {
			capture("g03-4p-fluid-overlays");
			asGuest(1, minecraft -> check("in-lava-P2", minecraft.player.isEyeInFluid(net.minecraft.tags.FluidTags.LAVA), "P2 eye in lava"));
			asGuest(2, minecraft -> check("in-water-P3", minecraft.player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER), "P3 eye in water"));
			asGuest(3, minecraft -> check("freezing-P4", minecraft.player.getTicksFrozen() > 0, "P4 frozen ticks " + minecraft.player.getTicksFrozen()));
			asGuest(0, minecraft -> check("dry-P1", !minecraft.player.isInWater() && !minecraft.player.isInLava() && minecraft.player.getTicksFrozen() == 0, "P1 untouched"));
		});
		at(500L, "back to viewpoints; P3 spectates a creeper, P4 an enderman; P2 third person", () -> {
			serverCommand("gamemode creative " + name(3));
			cmd("fill %d %d %d %d %d %d minecraft:air", ox, fy, oz + 16, ox, fy + 1, oz + 16);
			tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
			serverCommand("gamemode spectator " + name(2));
			serverCommand("gamemode spectator " + name(3));
			DevHarness.PAD.button(Gamepad.DPAD_UP, true);
		});
		at(300L, "spectate", () -> {
			DevHarness.PAD.button(Gamepad.DPAD_UP, false);
			serverCommand("spectate @e[tag=couch_creeper,limit=1] " + name(2));
			serverCommand("spectate @e[tag=couch_enderman,limit=1] " + name(3));
		});
		at(2_500L, "capture spectating and third person", () -> {
			capture("g04-4p-spectate-third-person");
			asGuest(1, minecraft -> check("third-person-P2", minecraft.options.getCameraType() == CameraType.THIRD_PERSON_BACK, "P2 camera " + minecraft.options.getCameraType()));
			asGuest(0, minecraft -> check("first-person-P1", minecraft.options.getCameraType() == CameraType.FIRST_PERSON, "P1 camera " + minecraft.options.getCameraType()));
			asGuest(2, minecraft -> check("spectate-P3", cameraIs(minecraft, EntityTypes.CREEPER), "P3 camera entity " + minecraft.getCameraEntity()));
			asGuest(3, minecraft -> check("spectate-P4", cameraIs(minecraft, EntityTypes.ENDERMAN), "P4 camera entity " + minecraft.getCameraEntity()));
			asGuest(0, minecraft -> check("camera-P1", minecraft.getCameraEntity() == minecraft.player, "P1 camera entity " + minecraft.getCameraEntity()));
		});
		at(500L, "stop spectating; P2 back to first person (two more presses)", () -> {
			serverCommand("execute as " + name(2) + " run spectate");
			serverCommand("execute as " + name(3) + " run spectate");
			serverCommand("gamemode creative " + name(2));
			serverCommand("gamemode creative " + name(3));
			DevHarness.PAD.button(Gamepad.DPAD_UP, true);
		});
		at(200L, "", () -> DevHarness.PAD.button(Gamepad.DPAD_UP, false));
		at(300L, "", () -> DevHarness.PAD.button(Gamepad.DPAD_UP, true));
		at(200L, "", () -> DevHarness.PAD.button(Gamepad.DPAD_UP, false));
		at(500L, "per-player HUD: title P3, actionbar P4, boss bar P2, toast P4, chat from P2, sidebar", () -> {
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
			serverCommand("title " + name(2) + " times 10 100 10");
			serverCommand("title " + name(2) + " title \"Title for P3\"");
			serverCommand("title " + name(3) + " actionbar \"Action bar for P4\"");
			serverCommand("bossbar add couch:p2 \"Boss bar for P2\"");
			serverCommand("bossbar set couch:p2 players " + name(1));
			serverCommand("advancement grant " + name(3) + " only minecraft:story/mine_stone");
			serverCommand("scoreboard objectives add couch dummy \"Couch\"");
			for (int slot = 0; slot < 4; slot++) {
				serverCommand("scoreboard players set " + name(slot) + " couch " + (slot + 1));
			}
			serverCommand("scoreboard objectives setdisplay sidebar couch");
			asGuest(1, minecraft -> minecraft.player.connection.sendChat("hello from P2"));
			asGuest(0, minecraft -> check("third-person-restored-P1", minecraft.options.getCameraType() == CameraType.FIRST_PERSON, "P1 camera " + minecraft.options.getCameraType()));
			asGuest(1, minecraft -> check("third-person-restored-P2", minecraft.options.getCameraType() == CameraType.FIRST_PERSON, "P2 camera " + minecraft.options.getCameraType()));
		});
		at(1_500L, "capture per-player HUD", () -> capture("g05-4p-hud"));
		at(500L, "clear HUD extras", () -> {
			serverCommand("bossbar remove couch:p2");
			serverCommand("scoreboard objectives remove couch");
			serverCommand("title @a clear");
		});

		// Block interaction with the virtual pad (P2): place, break, survival crack, chest, map.
		at(500L, "P2 holds stone, looks at the floor", () -> {
			serverCommand("item replace entity " + name(1) + " weapon.mainhand with minecraft:stone 64");
			tp(1, 16.5, 0, 0.5, 16.5, -0.5, 3.5);
			holdForTeleport(1);
		});
		at(300L, "P2 presses LT (place)", () -> {
			asGuest(1, minecraft -> {
				HitResult hit = minecraft.hitResult;
				placedAt = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos().relative(block.getDirection()) : null;
				LOGGER.info("[Couchcraft/dev] P2 expects a block at {}", placedAt);
			});
			logAim("before LT");
			DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, true);
		});
		at(60L, "", () -> logAim("LT pulled"));
		at(60L, "P2 releases LT", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, false));
		at(100L, "", () -> logAim("LT released"));
		at(900L, "check the placed block everywhere", () -> {
			checkBlockEverywhere("pad-place", placedAt, state -> state.is(Blocks.STONE), "stone");
			capture("g06-p2-placed");
		});
		at(300L, "P2 presses RT (break)", () -> {
			// Whatever P2 aims at now: at a low frame rate LT can stay down past the use delay and place a second block in front.
			asGuest(1, minecraft -> brokenAt = minecraft.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null);
			DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, true);
		});
		at(120L, "P2 releases RT", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, false));
		at(1_000L, "check the block is gone everywhere", () -> checkBlockEverywhere("pad-break", brokenAt, BlockState::isAir, "air"));
		at(300L, "survival P2 starts breaking planks", () -> {
			serverCommand("gamemode survival " + name(1));
			if (brokenAt != null) {
				cmd("setblock %d %d %d minecraft:oak_planks", brokenAt.getX(), brokenAt.getY(), brokenAt.getZ());
			}
		});
		at(500L, "P2 holds RT", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, true));
		at(1_300L, "capture the crack overlay mid-break", () -> capture("g07-p2-breaking"));
		at(300L, "P2 releases RT", () -> {
			DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, false);
			serverCommand("gamemode creative " + name(1));
		});
		at(500L, "chest in front of P2", () -> {
			cmd("setblock %d %d %d minecraft:chest[facing=east]", ox + 13, fy, oz);
			cmd("item replace block %d %d %d container.0 with minecraft:diamond 5", ox + 13, fy, oz);
			tp(1, 16.5, 0, 0.5, 13.5, 0.5, 0.5);
			holdForTeleport(1);
		});
		at(300L, "P2 presses LT (open chest)", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, true));
		at(120L, "P2 releases LT", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, false));
		at(1_000L, "capture P2's chest screen", () -> {
			capture("g08-p2-chest");
			asGuest(1, minecraft -> check("pad-open-chest", minecraft.gui.screen() instanceof AbstractContainerScreen<?>, "P2 screen " + minecraft.gui.screen()));
			asGuest(0, minecraft -> check("chest-only-P2", minecraft.gui.screen() == null, "P1 screen " + minecraft.gui.screen()));
		});
		at(300L, "P2 presses B (close)", () -> DevHarness.PAD.button(Gamepad.B, true));
		at(200L, "P2 releases B", () -> DevHarness.PAD.button(Gamepad.B, false));
		at(500L, "P2 holds an empty map, looks up", () -> {
			serverCommand("item replace entity " + name(1) + " weapon.mainhand with minecraft:map");
			tp(1, 16.5, 0, 0.5, 6.5, 6.0, 0.5);
			holdForTeleport(1);
		});
		at(300L, "P2 presses LT (make a map)", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, true));
		at(120L, "P2 releases LT", () -> DevHarness.PAD.trigger(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER, false));
		at(2_000L, "capture the map in P2's hand", () -> {
			capture("g09-p2-map");
			// Creative keeps the empty map in hand and puts the filled one in another slot.
			asGuest(1, minecraft -> check(
				"pad-use-map", minecraft.player.getInventory().contains(stack -> stack.is(Items.FILLED_MAP)), "P2 holds " + minecraft.player.getMainHandItem()
			));
		});

		// World changes everyone sees: TNT, lightning, fireworks.
		at(500L, "TNT at the north-west corner, lightning and fireworks", () -> {
			cmd("summon minecraft:tnt %d %d %d {fuse:30s}", ox - 12, fy, oz - 12);
			cmd("summon minecraft:lightning_bolt %d %d %d", ox - 12, fy, oz + 12);
			for (int i = 0; i < 3; i++) {
				cmd(
					"summon minecraft:firework_rocket %d %d %d {LifeTime:20,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,components:{\"minecraft:fireworks\":{explosions:[{shape:\"large_ball\",colors:[I;16711680,65280],has_twinkle:1b}],flight_duration:1b}}}}",
					ox - 4 + i * 4, fy + 2, oz + 4
				);
			}
		});
		at(2_200L, "capture explosion", () -> capture("g10-4p-explosion"));
		at(1_000L, "check the crater everywhere", () -> checkBlockEverywhere("tnt-crater", new BlockPos(ox - 12, fy - 1, oz - 12), BlockState::isAir, "air"));

		// Three dimensions at once, the host joining the End, the dragon dying and a guest's end credits.
		at(500L, "P4 to a room in the Nether, P3 to the End", () -> {
			cmd("execute in minecraft:the_nether run fill -6 60 -6 6 66 6 minecraft:air");
			cmd("execute in minecraft:the_nether run fill -6 59 -6 6 59 6 minecraft:glowstone");
			serverCommand("execute in minecraft:the_nether run tp " + name(3) + " 0.5 60 0.5 facing 10 63 0.5");
			// Inside the ring of obsidian pillars (radius 42, one on the +X axis): (40, 80, 0) is inside a pillar.
			serverCommand("execute in minecraft:the_end run tp " + name(2) + " 15.5 80 25.5 facing 0 70 0");
		});
		for (int i = 0; i < 6; i++) {
			at(i == 0 ? 200L : 1_000L, "", () -> logLoad("after the End/Nether teleport"));
		}
		at(500L, "wait for the new dimensions", () -> holdUntilStable("three dimensions", 90_000L));
		at(4_000L, "capture three dimensions", () -> {
			capture("g11-4p-three-dimensions");
			checkDimension(0, Level.OVERWORLD);
			checkDimension(1, Level.OVERWORLD);
			checkDimension(2, Level.END);
			checkDimension(3, Level.NETHER);
		});
		at(200L, "perf three dimensions", () -> perfBegin("4p-three-dimensions"));
		at(5_000L, "perf end", DevHarness::perfEnd);
		at(300L, "host to the End", () -> serverCommand("execute in minecraft:the_end run tp " + name(0) + " 30.5 80 30.5 facing 0 70 0"));
		for (int i = 0; i < 4; i++) {
			at(i == 0 ? 200L : 1_000L, "", () -> logLoad("after the host's End teleport"));
		}
		at(500L, "wait for the host's End", () -> holdUntilStable("host in the End", 90_000L));
		at(3_000L, "capture host and P3 in the End", () -> {
			capture("g12-host-in-end");
			checkDimension(0, Level.END);
		});
		at(300L, "the dragon takes a fatal explosion", () -> serverCommand("execute in minecraft:the_end run damage @e[type=minecraft:ender_dragon,limit=1] 1000 minecraft:explosion"));
		at(3_000L, "capture the dragon dying", () -> capture("g13-dragon-dying"));
		at(9_000L, "P3 drops into the exit portal", () -> {
			serverCommand("execute in minecraft:the_end run kill @e[type=minecraft:ender_dragon]");
			serverCommand("execute in minecraft:the_end run tp " + name(2) + " 1.5 90 0.5");
		});
		at(1_000L, "wait for P3's credits", () -> holdUntil("P3 credits", 20_000L, () -> {
			boolean[] credits = new boolean[1];
			asGuest(2, minecraft -> credits[0] = minecraft.gui.screen() instanceof WinScreen);
			return credits[0];
		}));
		at(2_000L, "capture P3's credits", () -> {
			capture("g14-p3-credits");
			asGuest(2, minecraft -> check("credits-P3", minecraft.gui.screen() instanceof WinScreen, "P3 screen " + minecraft.gui.screen()));
			asGuest(0, minecraft -> check("no-credits-P1", !(minecraft.gui.screen() instanceof WinScreen), "P1 screen " + minecraft.gui.screen()));
		});
		at(500L, "P3 skips the credits", () -> asGuest(2, minecraft -> {
			if (minecraft.gui.screen() != null) {
				minecraft.gui.screen().onClose();
			}
		}));
		at(3_000L, "everyone back to the arena", () -> {
			tp(0, 0.5, 0, -15.5, 0.5, 1.0, 0.5);
			tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
		});
		at(1_000L, "wait for the overworld", () -> holdUntilStable("back in the overworld", 90_000L));
		at(2_000L, "capture everyone back", () -> {
			capture("g15-4p-back");
			for (int slot = 0; slot < 4; slot++) {
				checkDimension(slot, Level.OVERWORLD);
			}
		});

		// Settings changed while the screen is split: every player must follow.
		at(500L, "improved transparency (Fabulous) on", () -> Couch.asPrimary(() -> Minecraft.getInstance().options.improvedTransparency().set(true)));
		at(4_000L, "capture improved transparency", () -> capture("g16-improved-transparency"));
		at(300L, "transparency off, smooth lighting off, GUI scale 4, clouds off", () -> Couch.asPrimary(() -> {
			var options = Minecraft.getInstance().options;
			options.improvedTransparency().set(false);
			options.ambientOcclusion().set(false);
			options.guiScale().set(4);
			options.cloudStatus().set(CloudStatus.OFF);
		}));
		at(4_000L, "capture changed settings", () -> capture("g17-ao-off-gui4-no-clouds"));
		at(300L, "settings back; change texture filtering", () -> {
			rememberSamplers();
			Couch.asPrimary(() -> {
				var options = Minecraft.getInstance().options;
				options.ambientOcclusion().set(true);
				options.guiScale().set(0);
				options.cloudStatus().set(CloudStatus.FANCY);
				// Anisotropic x8 unless a preset already has it (setting an option to its current value calls nothing).
				boolean anisotropic = options.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC;
				options.maxAnisotropyBit().set(anisotropic ? 2 : 3);
				options.textureFiltering().set(anisotropic ? TextureFilteringMethod.RGSS : TextureFilteringMethod.ANISOTROPIC);
			});
		});
		at(1_000L, "every player rebuilt their terrain sampler", DevGameplay::checkSamplers);
		at(300L, "filtering back to none, render distance 6", () -> {
			rememberSamplers();
			Couch.asPrimary(() -> {
				var options = Minecraft.getInstance().options;
				options.textureFiltering().set(TextureFilteringMethod.NONE);
				options.maxAnisotropyBit().set(2);
				options.renderDistance().set(6);
			});
		});
		at(4_000L, "capture render distance 6", () -> {
			checkSamplers();
			capture("g18-render-distance-6");
		});
		at(300L, "resource reload (F3+T) with guests in", () -> Couch.asPrimary(() -> Minecraft.getInstance().reloadResourcePacks()));
		at(1_000L, "wait for the reload", () -> holdUntil("resource reload", 120_000L, () -> Minecraft.getInstance().gui.overlay() == null));
		at(500L, "", () -> holdUntilStable("after reload", 90_000L));
		at(1_500L, "capture after the resource reload", () -> capture("g19-after-reload"));
		at(300L, "fullscreen (F11)", () -> Couch.asPrimary(() -> toggleFullscreen()));
		at(4_000L, "capture fullscreen", () -> capture("g20-fullscreen"));
		at(300L, "windowed again", () -> Couch.asPrimary(() -> toggleFullscreen()));
		at(4_000L, "capture windowed", () -> capture("g21-windowed"));

		// Stress: far apart at render distance 16, then hundreds of entities, particles and a TNT chain.
		at(300L, "render distance 16, players spread 400 blocks apart", () -> {
			Couch.asPrimary(() -> {
				// Saving is what sends the new render distance to the server, as closing the video settings screen does.
				Minecraft.getInstance().options.renderDistance().set(16);
				Minecraft.getInstance().options.save();
			});
			serverCommand("gamemode spectator @a");
			tp(1, 400.5, 40, 0.5, 600.5, 0.0, 0.5);
			tp(2, -399.5, 40, 0.5, -600.5, 0.0, 0.5);
			tp(3, 0.5, 40, 400.5, 0.5, 0.0, 600.5);
			tp(0, 0.5, 40, -399.5, 0.5, 0.0, -600.5);
		});
		at(1_000L, "perf spread (chunks loading)", () -> perfBegin("4p-spread-rd16-loading"));
		// Four new areas at render distance 16 are thousands of chunks for the integrated server to generate.
		at(500L, "wait until every player has 500 chunks", () -> holdUntil("4p spread terrain loaded", 120_000L, () -> minChunks() >= 500));
		at(200L, "perf end", () -> {
			perfEnd();
			logLoad("spread");
			checkViewDistances(16);
		});
		at(2_000L, "", () -> capture("g22-4p-spread-rd16"));
		at(200L, "perf spread (settled)", () -> perfBegin("4p-spread-rd16"));
		at(5_000L, "perf end", DevHarness::perfEnd);
		at(300L, "back to the arena, 400 chickens", () -> {
			serverCommand("gamemode creative @a");
			tp(0, 0.5, 0, -15.5, 0.5, 1.0, 0.5);
			tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(2, -15.5, 0, 0.5, 0.5, 1.0, 0.5);
			tp(3, 0.5, 0, 16.5, 0.5, 1.0, 0.5);
			for (int i = 0; i < 400; i++) {
				cmd("summon minecraft:chicken %d %d %d {%s,Tags:[\"couch_stress\"]}", ox - 10 + i % 20, fy + 6 + i / 100, oz - 10 + i / 20 % 20, MOB);
			}
		});
		at(1_000L, "wait for the arena", () -> holdUntilStable("arena with 400 chickens", 90_000L));
		at(500L, "perf entities", () -> perfBegin("4p-400-entities"));
		at(5_000L, "perf end, particles on", () -> {
			perfEnd();
			particles();
		});
		at(200L, "perf entities and particles", () -> perfBegin("4p-entities-particles"));
		at(1_000L, "", DevGameplay::particles);
		at(1_000L, "", DevGameplay::particles);
		at(1_000L, "capture stress", () -> {
			particles();
			capture("g23-4p-stress");
		});
		at(1_000L, "", DevGameplay::particles);
		at(1_000L, "perf end, TNT chain", () -> {
			perfEnd();
			cmd("fill %d %d %d %d %d %d minecraft:tnt", ox - 4, fy, oz + 28, ox + 4, fy + 1, oz + 32);
			cmd("setblock %d %d %d minecraft:redstone_block", ox, fy + 2, oz + 30);
		});
		at(500L, "perf TNT chain", () -> perfBegin("4p-tnt-chain"));
		at(3_500L, "capture TNT chain", () -> capture("g24-4p-tnt-chain"));
		at(4_000L, "perf end, clean up", () -> {
			perfEnd();
			serverCommand("kill @e[tag=couch_stress]");
			serverCommand("kill @e[type=minecraft:item]");
		});
		at(3_000L, "perf after the stress", () -> perfBegin("4p-after-stress"));
		at(5_000L, "perf end", DevHarness::perfEnd);

		// Leaving: back to one player, which should perform like at the start.
		at(500L, "P3 and P4 leave", () -> {
			Couch.requestRemove(slot(2));
			Couch.requestRemove(slot(3));
		});
		at(3_000L, "capture 2p after leaving", () -> {
			check("players-after-leave", Couch.contexts().size() == 2, Couch.contexts().size() + " players (expected 2)");
			capture("g25-2p-after-leave");
		});
		at(300L, "P2 moves to the top screen", () -> {
			rememberViewports();
			Couch.moveToScreen(slot(1), 0);
		});
		at(1_500L, "capture P2 on top", () -> {
			checkViewport("swap-2p-P1", 0, 1);
			checkViewport("swap-2p-P2", 1, 0);
			capture("g25b-2p-p2-on-top");
		});
		// A player joining after a move takes the next free screen; the moved players keep theirs.
		at(300L, "P3 joins after the move", () -> Couch.addGuestWithFreeProfile(Minecraft.getInstance(), null));
		at(500L, "wait for P3", () -> holdUntil("P3 in the world", 60_000L, () -> Couch.contexts().size() == 3 && slot(2).player() != null));
		at(1_500L, "capture three players after the move", () -> {
			List<PlayerContext> order = Couch.byScreen();
			boolean ok = order.size() == 3 && order.get(0).slot == 1 && order.get(1).slot == 0 && order.get(2).slot == 2;
			check("swap-join-order", ok, "screens " + order.stream().map(context -> "P" + (context.slot + 1)).toList() + " (expected [P2, P1, P3])");
			Viewport p3 = slot(2).viewport();
			check("swap-join-viewport", p3.x() > 0 && p3.y() > 0, "P3 at " + p3 + " (expected bottom right)");
			capture("g25c-3p-joined-after-move");
		});
		at(500L, "P3 leaves again", () -> Couch.requestRemove(slot(2)));
		at(500L, "P2 leaves", () -> Couch.requestRemove(slot(1)));
		at(3_000L, "capture 1p at the end", () -> {
			check("players-at-end", Couch.contexts().size() == 1, Couch.contexts().size() + " players (expected 1)");
			capture("g26-1p-end");
		});
		at(200L, "perf 1p at the end", () -> perfBegin("1p-end"));
		at(5_000L, "perf end", DevHarness::perfEnd);
		at(500L, "done", () -> LOGGER.info("[Couchcraft/dev] Script complete"));
	}

	private static void at(final long delay, final String label, final Runnable action) {
		time += delay;
		steps.add(new DevHarness.Step(time, label, action));
	}

	/** Game rules, a fixed time of day, and the origin; the Nether and End around (0, 0) are force-loaded so they are ready later. */
	static void setupWorld() {
		LocalPlayer host = Minecraft.getInstance().player;
		BlockPos origin = host.blockPosition();
		ox = origin.getX();
		oy = origin.getY();
		oz = origin.getZ();
		fy = oy + 30;
		LOGGER.info("[Couchcraft/dev] Arena origin {} {} {}, floor top at {}", ox, oy, oz, fy);
		for (String rule : List.of("advance_time", "advance_weather", "spawn_mobs", "spawn_monsters", "spawn_phantoms", "spawn_patrols", "spawn_wandering_traders")) {
			serverCommand("gamerule " + rule + " false");
		}

		serverCommand("gamerule max_block_modifications 200000");
		serverCommand("gamerule show_advancement_messages true");
		serverCommand("time set 6000");
		serverCommand("weather clear");
		serverCommand("difficulty normal");
		serverCommand("execute in minecraft:the_nether run forceload add -16 -16 15 15");
		serverCommand("execute in minecraft:the_end run forceload add -16 -16 15 15");
	}

	/** See the class Javadoc for the layout. Mobs carry {@link #MOB} so the arena stays the same while the script runs. */
	static void buildArena() {
		cmd("fill %d %d %d %d %d %d minecraft:air", ox - 22, fy, oz - 22, ox + 22, fy + 24, oz + 22);
		cmd("fill %d %d %d %d %d %d minecraft:smooth_stone", ox - 22, fy - 2, oz - 22, ox + 22, fy - 1, oz + 22);

		// North: block entities, facing P1.
		String[] blockEntities = {
			"minecraft:chest[facing=north]",
			"minecraft:ender_chest[facing=north]",
			"minecraft:purple_shulker_box",
			"minecraft:white_banner[rotation=8]{patterns:[{pattern:\"minecraft:cross\",color:\"red\"},{pattern:\"minecraft:border\",color:\"blue\"}]}",
			"minecraft:oak_sign[rotation=8]{front_text:{has_glowing_text:1b,color:\"lime\",messages:[\"Couchcraft\",\"split screen\",\"sign text\",\"P1 reads this\"]}}",
			"minecraft:bell[attachment=floor,facing=north]",
			"minecraft:enchanting_table",
			"minecraft:beacon",
			"minecraft:end_portal_frame[eye=true,facing=north]",
			"minecraft:spawner{SpawnData:{entity:{id:\"minecraft:blaze\"}}}",
			"minecraft:campfire[lit=true]",
			"minecraft:dragon_head[rotation=8]",
			"minecraft:decorated_pot",
			"minecraft:brewing_stand",
			"minecraft:end_gateway",
		};
		for (int i = 0; i < blockEntities.length; i++) {
			int x = ox - 14 + i * 2;
			if (blockEntities[i].equals("minecraft:beacon")) {
				cmd("fill %d %d %d %d %d %d minecraft:iron_block", x - 1, fy - 1, oz - 9, x + 1, fy - 1, oz - 7);
			}

			cmd("setblock %d %d %d %s", x, fy, oz - 8, blockEntities[i]);
		}

		cmd("setblock %d %d %d minecraft:end_portal", ox, fy - 1, oz - 11);

		// East: fluids and translucency, facing P2.
		cmd("fill %d %d %d %d %d %d minecraft:water", ox + 6, fy - 1, oz - 10, ox + 10, fy - 1, oz - 6);
		cmd("fill %d %d %d %d %d %d minecraft:lava", ox + 6, fy - 1, oz - 4, ox + 10, fy - 1, oz - 2);
		cmd("setblock %d %d %d minecraft:stone", ox + 8, fy + 3, oz - 8);
		cmd("setblock %d %d %d minecraft:water", ox + 8, fy + 4, oz - 8);
		String[] glass = {"red", "blue", "lime", "yellow", "white"};
		for (int i = 0; i < glass.length; i++) {
			cmd("fill %d %d %d %d %d %d minecraft:%s_stained_glass", ox + 8, fy, oz + 1 + i, ox + 8, fy + 3, oz + 1 + i, glass[i]);
		}

		String[] see = {"minecraft:ice", "minecraft:slime_block", "minecraft:honey_block", "minecraft:tinted_glass", "minecraft:glass"};
		for (int i = 0; i < see.length; i++) {
			cmd("setblock %d %d %d %s", ox + 6 + i, fy, oz + 7, see[i]);
		}

		cmd("fill %d %d %d %d %d %d minecraft:obsidian", ox + 8, fy - 1, oz + 8, ox + 8, fy + 3, oz + 11);
		cmd("fill %d %d %d %d %d %d minecraft:air", ox + 8, fy, oz + 9, ox + 8, fy + 2, oz + 10);
		cmd("setblock %d %d %d minecraft:fire", ox + 8, fy, oz + 9);

		// Middle: a glass tank of water with glowing and swimming mobs, seen from four sides.
		cmd("fill %d %d %d %d %d %d minecraft:glass", ox - 2, fy, oz - 2, ox + 2, fy + 3, oz + 2);
		cmd("fill %d %d %d %d %d %d minecraft:water", ox - 1, fy, oz - 1, ox + 1, fy + 3, oz + 1);
		cmd("summon minecraft:glow_squid %d %d %d {%s}", ox, fy + 1, oz, MOB);
		cmd("summon minecraft:tropical_fish %d %d %d {%s}", ox, fy + 2, oz, MOB);

		// West: a wall with frames and paintings, armor stands, displays, vehicles and loose entities, facing P3.
		cmd("fill %d %d %d %d %d %d minecraft:stone_bricks", ox - 7, fy, oz - 4, ox - 7, fy + 3, oz + 4);
		// Pos too: summon loads the NBT before moving the entity, and block_pos must be within 16 blocks of it.
		cmd("summon minecraft:item_frame %d %d %d {Facing:4b,Pos:[%dd,%dd,%dd],block_pos:[I;%d,%d,%d],Item:{id:\"minecraft:compass\",count:1}}", ox - 8, fy + 1, oz - 3, ox - 8, fy + 1, oz - 3, ox - 8, fy + 1, oz - 3);
		cmd("summon minecraft:glow_item_frame %d %d %d {Facing:4b,Pos:[%dd,%dd,%dd],block_pos:[I;%d,%d,%d],Item:{id:\"minecraft:clock\",count:1}}", ox - 8, fy + 1, oz - 2, ox - 8, fy + 1, oz - 2, ox - 8, fy + 1, oz - 2);
		cmd("summon minecraft:painting %d %d %d {facing:1b,Pos:[%dd,%dd,%dd],block_pos:[I;%d,%d,%d],variant:\"minecraft:kebab\"}", ox - 8, fy + 2, oz, ox - 8, fy + 2, oz, ox - 8, fy + 2, oz);
		cmd("summon minecraft:painting %d %d %d {facing:1b,Pos:[%dd,%dd,%dd],block_pos:[I;%d,%d,%d],variant:\"minecraft:wanderer\"}", ox - 8, fy + 1, oz + 3, ox - 8, fy + 1, oz + 3, ox - 8, fy + 1, oz + 3);
		cmd(
			"summon minecraft:armor_stand %d %d %d {ShowArms:1b,Rotation:[90f,0f],equipment:{head:{id:\"minecraft:diamond_helmet\",count:1,components:{\"minecraft:enchantments\":{\"minecraft:protection\":1}}},chest:{id:\"minecraft:netherite_chestplate\",count:1},mainhand:{id:\"minecraft:trident\",count:1}}}",
			ox - 11, fy, oz - 8
		);
		cmd("summon minecraft:mannequin %d %d %d {Rotation:[90f,0f]}", ox - 11, fy, oz - 6);
		cmd("summon minecraft:text_display %d %d %d {text:\"Faces every camera\",billboard:\"center\"}", ox - 11, fy + 2, oz - 4);
		cmd("summon minecraft:item_display %d %d %d {item:{id:\"minecraft:diamond_sword\",count:1},billboard:\"vertical\"}", ox - 11, fy + 1, oz - 2);
		cmd("summon minecraft:block_display %d %d %d {block_state:\"minecraft:diamond_block\"}", ox - 11, fy, oz);
		cmd("setblock %d %d %d minecraft:rail", ox - 11, fy, oz + 2);
		cmd("summon minecraft:chest_minecart %d %d %d", ox - 11, fy, oz + 2);
		cmd("summon minecraft:oak_chest_boat %d %d %d {Rotation:[90f,0f]}", ox - 11, fy, oz + 4);
		cmd("summon minecraft:end_crystal %d %d %d {ShowBottom:1b,beam_target:[I;%d,%d,%d]}", ox - 11, fy, oz + 7, ox - 11, fy + 8, oz + 7);
		cmd("summon minecraft:falling_block %d %d %d {BlockState:\"minecraft:red_sand\",NoGravity:1b,Time:-2147483648}", ox - 13, fy + 2, oz - 8);
		cmd("summon minecraft:tnt %d %d %d {fuse:32000s}", ox - 13, fy, oz - 6);
		cmd("summon minecraft:item %d %d %d {Item:{id:\"minecraft:golden_apple\",count:1},PickupDelay:32767s,Age:-32768s}", ox - 13, fy + 1, oz - 4);
		cmd("summon minecraft:experience_orb %d %d %d {Value:7s}", ox - 13, fy + 1, oz - 2);

		// South: passive mobs in front, hostile mobs behind, a wither and a ghast, facing P4.
		String[] passive = {
			"cow", "pig", "sheep", "chicken", "horse", "villager", "iron_golem", "wolf", "cat", "fox", "panda", "axolotl", "frog", "allay", "sniffer",
		};
		for (int i = 0; i < passive.length; i++) {
			String extra = switch (passive[i]) {
				case "sheep" -> ",Color:14b";
				case "villager" -> ",CustomName:\"Bob\",CustomNameVisible:1b,VillagerData:{profession:\"minecraft:librarian\",level:2,type:\"minecraft:plains\"}";
				default -> "";
			};
			cmd("summon minecraft:%s %d %d %d {%s,Rotation:[0f,0f]%s}", passive[i], ox - 14 + i * 2, fy, oz + 8, MOB, extra);
		}

		String[] hostile = {
			"zombie", "skeleton", "creeper", "spider", "enderman", "slime", "blaze", "wither_skeleton", "piglin", "witch", "drowned", "breeze", "bogged", "warden",
			"shulker",
		};
		for (int i = 0; i < hostile.length; i++) {
			String extra = switch (hostile[i]) {
				case "creeper" -> ",powered:1b,Tags:[\"couch_creeper\"]";
				case "enderman" -> ",carriedBlockState:\"minecraft:grass_block\",Tags:[\"couch_enderman\"]";
				case "skeleton" -> ",equipment:{mainhand:{id:\"minecraft:bow\",count:1}}";
				case "zombie" -> ",equipment:{head:{id:\"minecraft:golden_helmet\",count:1}}";
				case "slime" -> ",Size:1";
				default -> "";
			};
			cmd("summon minecraft:%s %d %d %d {%s,Rotation:[0f,0f]%s}", hostile[i], ox - 14 + i * 2, fy, oz + 12, MOB, extra);
		}

		cmd("summon minecraft:wither %d %d %d {%s,Health:150f,Rotation:[0f,0f]}", ox + 7, fy, oz + 15, MOB);
		cmd("summon minecraft:ghast %d %d %d {%s}", ox - 8, fy + 7, oz + 19, MOB);
	}

	private static int minChunks() {
		int min = Integer.MAX_VALUE;
		for (PlayerContext context : Couch.contexts()) {
			int[] chunks = new int[1];
			asGuest(context.slot, minecraft -> chunks[0] = minecraft.level == null ? 0 : minecraft.level.getChunkSource().getLoadedChunksCount());
			min = Math.min(min, chunks[0]);
		}

		return min;
	}

	/** Where each player is in loading their world: 26.4 holds a player in place until their own section has been compiled. */
	private static void logLoad(final String when) {
		for (PlayerContext context : Couch.contexts()) {
			asGuest(context.slot, minecraft -> LOGGER.info(
				"[Couchcraft/dev] Load {} P{}: {} at {} loaded={} chunks={} screen={}",
				when,
				context.slot + 1,
				minecraft.level == null ? "none" : minecraft.level.dimension().identifier(),
				minecraft.player.blockPosition().toShortString(),
				minecraft.player.connection.hasClientLoaded(),
				minecraft.level == null ? 0 : minecraft.level.getChunkSource().getLoadedChunksCount(),
				minecraft.gui.screen() == null ? "none" : minecraft.gui.screen().getClass().getSimpleName()
			));
		}
	}

	/** Everything that decides whether P2's trigger does something, for when a pad check fails. */
	private static void logAim(final String when) {
		PlayerContext context = slot(1);
		asGuest(1, minecraft -> LOGGER.info(
			"[Couchcraft/dev] P2 aim {}: hit={} {} eye={} look={} reach={} mode={} LT={} RT={} use={} attack={}",
			when,
			minecraft.hitResult == null ? "none" : minecraft.hitResult.getType(),
			minecraft.hitResult == null ? "" : minecraft.hitResult.getLocation(),
			minecraft.player.getEyePosition(),
			minecraft.player.getViewVector(1.0F),
			minecraft.player.blockInteractionRange(),
			minecraft.gameMode == null ? "none" : minecraft.gameMode.getPlayerMode(),
			context.pad == null ? "no pad" : context.pad.held(Gamepad.LT),
			context.pad == null ? "no pad" : context.pad.held(Gamepad.RT),
			minecraft.options.keyUse.isDown(),
			minecraft.options.keyAttack.isDown()
		));
	}

	/** What F11 does ({@code Minecraft#toggleFullscreen} is private): flip the option, whose callback switches the window. */
	private static void toggleFullscreen() {
		var fullscreen = Minecraft.getInstance().options.fullscreen();
		fullscreen.set(!fullscreen.get());
	}

	private static void glowPigs() {
		serverCommand("effect give @e[type=minecraft:pig] minecraft:glowing infinite 0 true");
	}

	private static void particles() {
		cmd("particle minecraft:flame %d %d %d 8 3 8 0.01 3000 force", ox, fy + 3, oz);
		cmd("particle minecraft:cherry_leaves %d %d %d 10 4 10 0 1500 force", ox, fy + 6, oz);
	}

	static void cmd(final String format, final Object... args) {
		serverCommand(String.format(Locale.ROOT, format, args));
	}

	static String name(final int slot) {
		LocalPlayer player = slot(slot).player();
		return player == null ? slot(slot).name : player.getGameProfile().name();
	}

	/** Teleports a player to arena coordinates (relative to the origin; y relative to the floor top), eyes on another point. */
	static void tp(final int slot, final double x, final double y, final double z, final double lookX, final double lookY, final double lookZ) {
		serverCommand(String.format(
			// "facing" turns the target's feet towards the point unless the command is anchored at the eyes.
			Locale.ROOT, "execute in minecraft:overworld anchored eyes run tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", name(slot), ox + x, fy + y, oz + z, ox + lookX, fy + lookY, oz + lookZ
		));
		TP_FEET[slot] = new Vec3(ox + x, fy + y, oz + z);
		TP_LOOK[slot] = new Vec3(ox + lookX, fy + lookY, oz + lookZ);
	}

	/**
	 * Holds until the slot's client shows its last {@link #tp}. After a stall the next step can run in the frame right after the command,
	 * before the client has the teleport, and a pad press would then use the old aim.
	 */
	private static void holdForTeleport(final int slot) {
		holdUntil("P" + (slot + 1) + " sees the teleport", 5_000L, () -> {
			LocalPlayer player = slot(slot).player();
			if (player == null || player.position().distanceToSqr(TP_FEET[slot]) > 1.0E-3) {
				return false;
			}

			Vec3 wanted = TP_LOOK[slot].subtract(player.getEyePosition()).normalize();
			return player.getViewVector(1.0F).dot(wanted) > 0.999;
		});
	}

	private static final List<Viewport> VIEWPORTS = new ArrayList<>();

	/** Notes each slot's viewport before a screen move. */
	private static void rememberViewports() {
		VIEWPORTS.clear();
		for (PlayerContext context : Couch.contexts()) {
			VIEWPORTS.add(context.viewport());
		}
	}

	/** Slot {@code slot} must now have the viewport that slot {@code from} had when {@link #rememberViewports} ran. */
	private static void checkViewport(final String name, final int slot, final int from) {
		Viewport now = slot(slot).viewport();
		Viewport expected = VIEWPORTS.get(from);
		check(name, now.equals(expected), "P" + (slot + 1) + " at " + now + " (expected P" + (from + 1) + "'s " + expected + ")");
	}

	static boolean allInWorld() {
		if (Couch.contexts().size() < 4) {
			return false;
		}

		for (PlayerContext context : Couch.contexts()) {
			if (context.player() == null || context.gui.screen() != null) {
				return false;
			}
		}

		return true;
	}

	/** Whether Dynamic Crosshair would draw the live player's crosshair, or null when the mod is not installed. */
	private static @Nullable Boolean dynamicCrosshairShown() {
		if (!FabricLoader.getInstance().isModLoaded("dynamiccrosshair")) {
			return null;
		}

		try {
			return (Boolean)Class.forName("mod.crend.dynamiccrosshair.component.CrosshairHandler").getMethod("shouldShowCrosshair").invoke(null);
		} catch (ReflectiveOperationException e) {
			LOGGER.warn("[Couchcraft/dev] Dynamic Crosshair state unreadable", e);
			return null;
		}
	}

	private static boolean cameraIs(final Minecraft minecraft, final EntityType<?> type) {
		return minecraft.getCameraEntity() != null && minecraft.getCameraEntity().getType() == type;
	}

	static void checkDimension(final int slot, final ResourceKey<Level> dimension) {
		asGuest(slot, minecraft -> check(
			"dimension-P" + (slot + 1) + "-" + dimension.identifier().getPath(),
			minecraft.level != null && minecraft.level.dimension() == dimension,
			"P" + (slot + 1) + " in " + (minecraft.level == null ? "none" : minecraft.level.dimension().identifier())
		));
	}

	/** The block as the server sees it, and as every overworld player's own client world sees it. */
	private static void checkBlockEverywhere(final String name, final @Nullable BlockPos pos, final Predicate<BlockState> expected, final String what) {
		if (pos == null) {
			check(name, false, "no target position (P2 aimed at nothing)");
			return;
		}

		var server = Minecraft.getInstance().getSingleplayerServer();
		server.execute(() -> {
			BlockState state = server.overworld().getBlockState(pos);
			check(name + "-server", expected.test(state), pos.toShortString() + " is " + state + " (expected " + what + ")");
		});
		for (PlayerContext context : Couch.contexts()) {
			asGuest(context.slot, minecraft -> {
				if (minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD) {
					BlockState state = minecraft.level.getBlockState(pos);
					check(name + "-P" + (context.slot + 1), expected.test(state), pos.toShortString() + " is " + state + " (expected " + what + ")");
				}
			});
		}
	}

	/** The server sends each player chunks only as far as the render distance that player's client last reported. */
	private static void checkViewDistances(final int expected) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		for (PlayerContext context : Couch.contexts()) {
			String player = name(context.slot);
			server.execute(() -> {
				ServerPlayer serverPlayer = server.getPlayerList().getPlayerByName(player);
				int requested = serverPlayer == null ? -1 : serverPlayer.requestedViewDistance();
				check("view-distance-P" + (context.slot + 1), requested == expected, player + " asked for " + requested + " (expected " + expected + ")");
			});
		}
	}

	/** Each player's {@link LevelRenderer} owns the terrain sampler (Sodium uses it too); a filtering change must replace all of them. */
	private static void rememberSamplers() {
		SAMPLERS.clear();
		for (PlayerContext context : Couch.contexts()) {
			SAMPLERS.put(context, sampler(context.levelRenderer));
		}
	}

	private static void checkSamplers() {
		for (PlayerContext context : Couch.contexts()) {
			Object before = SAMPLERS.get(context);
			Object after = sampler(context.levelRenderer);
			check("terrain-sampler-P" + (context.slot + 1), before != null && after != before, "sampler " + before + " -> " + after);
		}
	}

	private static @Nullable Object sampler(final LevelRenderer renderer) {
		try {
			Field field = LevelRenderer.class.getDeclaredField("chunkLayerSampler");
			field.setAccessible(true);
			return field.get(renderer);
		} catch (ReflectiveOperationException e) {
			LOGGER.warn("[Couchcraft/dev] No chunkLayerSampler field", e);
			return null;
		}
	}
}
