package dev.couchcraft.dev;

import static dev.couchcraft.dev.DevHarness.asGuest;
import static dev.couchcraft.dev.DevHarness.capture;
import static dev.couchcraft.dev.DevHarness.check;
import static dev.couchcraft.dev.DevHarness.holdUntil;
import static dev.couchcraft.dev.DevHarness.holdUntilStable;
import static dev.couchcraft.dev.DevHarness.perfBegin;
import static dev.couchcraft.dev.DevHarness.serverCommand;

import com.mojang.logging.LogUtils;
import dev.couchcraft.context.Couch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

/**
 * The {@code shaders} dev suite: four players in the gameplay arena (two in the overworld, one in the End, one in the Nether), then
 * every pack in {@code shaderpacks/} is selected in turn while they play, as from Iris's pack screen. Ends with shaders off and on
 * again, a reload started from a guest's context, and the pack that was selected at the start. Needs Iris; Iris classes are only
 * touched in {@link DevIris}.
 */
final class DevShaders {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static List<DevHarness.Step> steps = new ArrayList<>();
	private static long time;
	private static String startPack = "";

	private DevShaders() {
	}

	static void addSteps(final List<DevHarness.Step> target) {
		steps = target;
		time = 0L;
		boolean iris = FabricLoader.getInstance().isModLoaded("iris");
		at(500L, "world rules, origin, forceload Nether and End", DevGameplay::setupWorld);
		at(1_500L, "build the arena", DevGameplay::buildArena);
		at(2_500L, "host to the north viewpoint; three guests join", () -> {
			DevGameplay.tp(0, 0.5, 0, -15.5, 0.5, 1.0, 0.5);
			for (int i = 0; i < 3; i++) {
				Couch.addGuestWithFreeProfile(Minecraft.getInstance(), null);
			}
		});
		at(1_000L, "wait for four players in the world", () -> holdUntil("4 players in world", 120_000L, DevGameplay::allInWorld));
		at(500L, "P2 east, P3 to the End, P4 to a room in the Nether", () -> {
			DevGameplay.tp(1, 16.5, 0, 0.5, 0.5, 1.0, 0.5);
			DevGameplay.cmd("execute in minecraft:the_nether run fill -6 60 -6 6 66 6 minecraft:air");
			DevGameplay.cmd("execute in minecraft:the_nether run fill -6 59 -6 6 59 6 minecraft:glowstone");
			serverCommand("execute in minecraft:the_end run tp " + DevGameplay.name(2) + " 15.5 80 25.5 facing 0 70 0");
			serverCommand("execute in minecraft:the_nether run tp " + DevGameplay.name(3) + " 0.5 60 0.5 facing 10 63 0.5");
		});
		at(1_000L, "wait for every pipeline", () -> holdUntilStable("four players, three dimensions", 240_000L));
		at(3_000L, "capture the starting pack", () -> {
			DevGameplay.checkDimension(2, Level.END);
			DevGameplay.checkDimension(3, Level.NETHER);
			startPack = iris ? DevIris.selectedPack() : "";
			capture("s00-start-" + slug(startPack));
		});
		if (!iris) {
			at(500L, "no Iris", () -> check("iris-loaded", false, "the shaders suite needs -PwithIris or Iris in run/mods"));
			at(500L, "done", () -> LOGGER.info("[Couchcraft/dev] Script complete"));
			return;
		}

		List<String> packs = packs();
		LOGGER.info("[Couchcraft/dev] Shader packs to cycle: {}", packs);
		for (int i = 0; i < packs.size(); i++) {
			String pack = packs.get(i);
			String label = String.format(Locale.ROOT, "s%02d-%s", i + 1, slug(pack));
			at(500L, "select pack " + pack, () -> DevIris.select(pack));
			at(1_000L, "wait for every player's " + pack + " pipeline", () -> holdUntilStable(pack, 240_000L));
			at(3_000L, "capture " + pack, () -> {
				check("pack-" + slug(pack), DevIris.isActive(pack), DevIris.status());
				capture(label);
			});
			at(200L, "", () -> perfBegin("4p-" + slug(pack)));
			at(3_000L, "", DevHarness::perfEnd);
		}

		at(500L, "shaders off (K)", () -> DevIris.setEnabled(false));
		at(1_000L, "", () -> holdUntilStable("shaders off", 120_000L));
		at(2_000L, "capture shaders off", () -> {
			check("shaders-off", !DevIris.isActive(null), DevIris.status());
			capture("s90-shaders-off");
		});
		at(500L, "back to the starting pack, shaders on", () -> DevIris.select(startPack));
		at(1_000L, "", () -> holdUntilStable("shaders on", 240_000L));
		at(2_000L, "capture shaders on", () -> {
			check("shaders-on", DevIris.isActive(startPack), DevIris.status());
			capture("s91-shaders-on");
		});
		at(500L, "reload (R) from P2's context", () -> asGuest(1, minecraft -> DevIris.reload()));
		at(1_000L, "", () -> holdUntilStable("guest reload", 240_000L));
		at(2_000L, "capture after the guest's reload", () -> {
			check("guest-reload", DevIris.isActive(startPack), DevIris.status());
			capture("s92-guest-reload");
		});
		at(500L, "done", () -> LOGGER.info("[Couchcraft/dev] Script complete"));
	}

	private static void at(final long delay, final String label, final Runnable action) {
		time += delay;
		steps.add(new DevHarness.Step(time, label, action));
	}

	/** Zips and folders in {@code shaderpacks/}, by name. */
	private static List<String> packs() {
		Path directory = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
		try (Stream<Path> files = Files.list(directory)) {
			return files.filter(path -> Files.isDirectory(path) || path.getFileName().toString().endsWith(".zip"))
				.map(path -> path.getFileName().toString())
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();
		} catch (IOException e) {
			LOGGER.warn("[Couchcraft/dev] Could not list {}", directory, e);
			return List.of();
		}
	}

	private static String slug(final String pack) {
		String slug = pack.replaceAll("\\.zip$", "").replaceAll("[^A-Za-z0-9.]+", "-");
		return slug.length() > 40 ? slug.substring(0, 40) : slug;
	}
}
