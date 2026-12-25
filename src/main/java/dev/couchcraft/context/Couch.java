package dev.couchcraft.context;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import dev.couchcraft.CouchConfig;
import dev.couchcraft.dev.DevHarness;
import dev.couchcraft.gui.CouchScreen;
import dev.couchcraft.gui.ProfileSelectScreen;
import dev.couchcraft.profile.Profile;
import dev.couchcraft.profile.Profiles;
import net.minecraft.client.server.IntegratedServer;
import dev.couchcraft.input.Gamepad;
import dev.couchcraft.input.Gamepads;
import dev.couchcraft.net.GuestConnector;
import dev.couchcraft.render.Compositor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Owns every couch player and decides whose state is live on the {@link Minecraft} singleton.
 * <p>
 * The resting state, outside of any {@link #enter} scope, is always the primary player with no virtual window,
 * which is exactly vanilla. Everything Couchcraft does happens inside short, nested scopes.
 */
public final class Couch {
	public static final int MAX_PLAYERS = 4;
	private static final Logger LOGGER = LogUtils.getLogger();

	private static final List<PlayerContext> CONTEXTS = new ArrayList<>();
	private static final Map<Connection, PlayerContext> BY_CONNECTION = new IdentityHashMap<>();
	private static final Set<Connection> GUEST_CONNECTIONS = Collections.newSetFromMap(new WeakHashMap<>());
	/** Lower-case names of guests that are, or may still be, logged in. Read from the server thread. */
	private static final Map<String, UUID> GUEST_IDS = new ConcurrentHashMap<>();
	private static final List<PlayerContext> PENDING_REMOVALS = new ArrayList<>();

	private static @Nullable PlayerContext current;
	private static boolean layoutDirty = true;
	private static int lastWidth = -1;
	private static int lastHeight = -1;
	private static int lastGuiScaleOption = -1;

	private Couch() {
	}

	// ---------------------------------------------------------------- lifecycle

	public static boolean ready() {
		return !CONTEXTS.isEmpty();
	}

	/** Called at the top of every frame, in the resting state. */
	public static void frameStart(final Minecraft minecraft) {
		if (!ready()) {
			if (!minecraft.isGameLoadFinished()) {
				return;
			}

			PlayerContext primary = PlayerContext.primary(minecraft);
			CONTEXTS.add(primary);
			current = primary;
			LOGGER.info("[Couchcraft] Ready. Press START on a controller in a singleplayer world to join.");
		}

		if (!PENDING_REMOVALS.isEmpty()) {
			for (PlayerContext context : List.copyOf(PENDING_REMOVALS)) {
				removeGuestNow(minecraft, context);
			}

			PENDING_REMOVALS.clear();
		}

		processPendingJoins(minecraft);
		DevHarness.frame(minecraft);
		Gamepads.poll();
		handleControllerJoins(minecraft);
		handleKeyboardShortcuts(minecraft);
		handleAutoGuests(minecraft);
		updateLayout(minecraft);

		for (PlayerContext context : List.copyOf(CONTEXTS)) {
			if (!context.removed) {
				try (Scope ignored = enter(context)) {
					context.controller.frame(minecraft);
				}
			}
		}
	}

	private static void handleControllerJoins(final Minecraft minecraft) {
		PlayerContext primary = primary();
		for (Gamepad pad : Gamepads.connected()) {
			if (pad.isActive()) {
				// Vanilla only counts keyboard/mouse as activity and throttles to 30 (then 10) FPS when "AFK".
				minecraft.getFramerateLimitTracker().onInputReceived();
			}

			if (pad.owner() != null) {
				continue;
			}

			boolean inWorld = minecraft.level != null && minecraft.player != null;
			if (pad.pressed(Gamepad.START) && inWorld && canAddGuest(minecraft)) {
				PlayerContext padless = firstPadlessGuest();
				if (padless != null) {
					attachPad(padless, pad);
				} else {
					beginJoin(minecraft, pad);
				}
			} else if (pad.pressed(Gamepad.BACK)) {
				// BACK on any free pad hands it to P1, also when P1 already has one: P1 switches controllers and the
				// old pad becomes free. The keyboard and mouse keep working for P1 either way.
				attachPad(primary, pad);
			} else if (primary.pad == null && pad.anyPressed() && (!inWorld || !minecraft.hasSingleplayerServer())) {
				// Outside a couch world (title screen, remote server) any button claims a pad for a padless P1.
				attachPad(primary, pad);
			}
		}

		for (PlayerContext context : CONTEXTS) {
			if (context.pad != null && !context.pad.isConnected()) {
				LOGGER.info("[Couchcraft] Controller for {} disconnected", context.name);
				context.pad.release();
				context.pad = null;
			}
		}
	}

	private static int autoGuestsRemaining = Integer.getInteger("couchcraft.autoGuests", 0);

	/** Development aid: {@code -Dcouchcraft.autoGuests=N} adds N guests once the host has spawned. */
	private static void handleAutoGuests(final Minecraft minecraft) {
		if (autoGuestsRemaining > 0 && minecraft.player != null && minecraft.gui.screen() == null && canAddGuest(minecraft)) {
			autoGuestsRemaining--;
			addGuestWithFreeProfile(minecraft, null);
		}
	}

	private static final boolean[] SHORTCUT_WAS_DOWN = new boolean[4];

	/**
	 * Ctrl+Shift+J adds a player (they can pick up a controller later with START), Ctrl+Shift+K removes the last one,
	 * Ctrl+Shift+L flips the two-player layout between stacked and side by side, Ctrl+Shift+C opens the controller
	 * settings (players, controllers, vibrate-to-identify).
	 */
	private static void handleKeyboardShortcuts(final Minecraft minecraft) {
		boolean modifiers = minecraft.isWindowActive()
			&& InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
			&& InputConstants.isKeyDown(InputConstants.KEY_LSHIFT);
		int[] keys = {InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_L, InputConstants.KEY_C};
		for (int i = 0; i < keys.length; i++) {
			boolean down = modifiers && InputConstants.isKeyDown(keys[i]);
			boolean pressed = down && !SHORTCUT_WAS_DOWN[i];
			SHORTCUT_WAS_DOWN[i] = down;
			if (!pressed) {
				continue;
			}

			switch (i) {
				case 0 -> {
					// Add a player from the keyboard: P1 picks the profile for them.
					Screen open = minecraft.gui.screen();
					minecraft.gui.setScreen(new ProfileSelectScreen(open, null, null, profile -> {
						minecraft.gui.setScreen(open);
						requestAddGuest(null, profile);
					}, () -> minecraft.gui.setScreen(open)));
				}
				case 1 -> {
					PlayerContext last = CONTEXTS.getLast();
					if (!last.primary) {
						requestRemove(last);
					}
				}
				case 3 -> {
					Screen open = minecraft.gui.screen();
					if (open instanceof CouchScreen couchScreen) {
						couchScreen.onClose();
					} else {
						minecraft.gui.setScreen(new CouchScreen(open));
					}
				}
				default -> {
					CouchConfig config = CouchConfig.get();
					config.twoPlayerLayout = (config.twoPlayerLayout() == Layouts.TwoPlayer.STACKED ? Layouts.TwoPlayer.SIDE_BY_SIDE : Layouts.TwoPlayer.STACKED).name();
					CouchConfig.save();
					markLayoutDirty();
				}
			}
		}
	}

	private static @Nullable PlayerContext firstPadlessGuest() {
		for (PlayerContext context : CONTEXTS) {
			if (!context.primary && context.pad == null) {
				return context;
			}
		}

		return null;
	}

	public static void attachPad(final PlayerContext context, final Gamepad pad) {
		if (context.pad != null) {
			context.pad.release();
		}

		context.pad = pad;
		pad.claim(context);
		pad.consumeAll();
		context.badgeSince = System.currentTimeMillis();
		LOGGER.info("[Couchcraft] {} is now using controller '{}'", context.name, pad.name());
	}

	/**
	 * Gives {@code pad} to {@code context}, or takes its controller away when {@code pad} is null. If another player
	 * holds that pad, the two players swap: the other player gets {@code context}'s previous controller (or none).
	 */
	public static void assignPad(final PlayerContext context, final @Nullable Gamepad pad) {
		Gamepad previous = context.pad;
		if (pad == previous) {
			return;
		}

		PlayerContext otherOwner = pad == null ? null : pad.owner();
		if (previous != null) {
			previous.release();
			context.pad = null;
		}

		if (otherOwner != null && otherOwner != context) {
			otherOwner.pad = null;
			pad.release();
			if (previous != null) {
				attachPad(otherOwner, previous);
			}
		}

		if (pad != null) {
			attachPad(context, pad);
		} else {
			LOGGER.info("[Couchcraft] {} no longer uses a controller", context.name);
		}
	}

	// ---------------------------------------------------------------- scopes

	public static PlayerContext primary() {
		return CONTEXTS.getFirst();
	}

	public static @Nullable PlayerContext current() {
		return current;
	}

	/** True while a guest's state is live on the singleton. */
	public static boolean isGuestActive() {
		return current != null && !current.primary;
	}

	public static boolean isSplit() {
		return CONTEXTS.size() > 1;
	}

	public static List<PlayerContext> contexts() {
		return Collections.unmodifiableList(CONTEXTS);
	}

	/** Makes {@code context} live on the singleton (and its viewport the window) until the scope closes. Nestable. */
	public static Scope enter(final PlayerContext context) {
		Minecraft minecraft = Minecraft.getInstance();
		PlayerContext previous = current;
		VirtualWindow.Frame previousFrame = VirtualWindow.active();
		if (previous != context) {
			if (previous != null) {
				previous.saveFrom(minecraft);
			}

			context.loadInto(minecraft);
			current = context;
		}

		VirtualWindow.set(isSplit() ? context.frame : null);
		return new Scope(previous, previousFrame);
	}

	public static Scope enterPrimary() {
		return enter(primary());
	}

	public static final class Scope implements AutoCloseable {
		private final @Nullable PlayerContext previous;
		private final VirtualWindow.@Nullable Frame previousFrame;

		private Scope(final @Nullable PlayerContext previous, final VirtualWindow.@Nullable Frame previousFrame) {
			this.previous = previous;
			this.previousFrame = previousFrame;
		}

		@Override
		public void close() {
			Minecraft minecraft = Minecraft.getInstance();
			if (this.previous != null && current != this.previous) {
				current.saveFrom(minecraft);
				this.previous.loadInto(minecraft);
				current = this.previous;
			}

			VirtualWindow.set(this.previousFrame);
		}
	}

	/** Runs {@code action} once per player, each inside their own scope. Without guests it just runs it. */
	public static void forEachPlayer(final Runnable action) {
		if (!isSplit()) {
			action.run();
			return;
		}

		for (PlayerContext context : List.copyOf(CONTEXTS)) {
			if (!context.removed) {
				try (Scope ignored = enter(context)) {
					action.run();
				}
			}
		}
	}

	/** Runs {@code action} for every guest, each inside their own scope. */
	public static void forEachGuest(final Runnable action) {
		for (PlayerContext context : List.copyOf(CONTEXTS)) {
			if (!context.primary && !context.removed) {
				try (Scope ignored = enter(context)) {
					action.run();
				}
			}
		}
	}

	/** Runs {@code action} as the primary player, inside its viewport when split. */
	public static void asPrimary(final Runnable action) {
		if (!isSplit()) {
			action.run();
			return;
		}

		try (Scope ignored = enterPrimary()) {
			action.run();
		}
	}

	public static boolean allPausing() {
		for (PlayerContext context : CONTEXTS) {
			if (!context.gui.isPausing()) {
				return false;
			}
		}

		return true;
	}

	// ---------------------------------------------------------------- layout

	public static void markLayoutDirty() {
		layoutDirty = true;
	}

	private static final Comparator<PlayerContext> SCREEN_ORDER = Comparator.<PlayerContext>comparingInt(context -> context.screenOrder)
		.thenComparingInt(context -> context.slot);

	/** The players in the order their viewports are laid out (top-left first). Slot order unless someone moved screens. */
	public static List<PlayerContext> byScreen() {
		List<PlayerContext> sorted = new ArrayList<>(CONTEXTS);
		sorted.sort(SCREEN_ORDER);
		return sorted;
	}

	/** Which viewport {@code context} has, counted in layout order. */
	public static int screenOf(final PlayerContext context) {
		return byScreen().indexOf(context);
	}

	/**
	 * Puts {@code context} on viewport {@code screen} (layout order), and whoever had it on {@code context}'s old one. Only the
	 * viewports change hands: slots, colors, pads, profiles and the keyboard stay with their players.
	 */
	public static void moveToScreen(final PlayerContext context, final int screen) {
		List<PlayerContext> order = byScreen();
		int from = order.indexOf(context);
		if (from < 0 || screen < 0 || screen >= order.size() || screen == from) {
			return;
		}

		// Renumber first, so equal orders (a slot refilled after someone moved) can't make the swap a no-op.
		for (int i = 0; i < order.size(); i++) {
			order.get(i).screenOrder = i;
		}

		PlayerContext other = order.get(screen);
		other.screenOrder = from;
		context.screenOrder = screen;
		LOGGER.info("[Couchcraft] P{} moved to screen {}, P{} to screen {}", context.slot + 1, screen + 1, other.slot + 1, from + 1);
		markLayoutDirty();
	}

	private static void updateLayout(final Minecraft minecraft) {
		var window = minecraft.getWindow();
		int width = window.getWidth();
		int height = window.getHeight();
		int guiScaleOption = minecraft.options.guiScale().get();
		if (!layoutDirty && width == lastWidth && height == lastHeight && guiScaleOption == lastGuiScaleOption) {
			return;
		}

		boolean wasSplit = lastWidth >= 0 && CONTEXTS.stream().anyMatch(c -> c.frame != null);
		layoutDirty = false;
		lastWidth = width;
		lastHeight = height;
		lastGuiScaleOption = guiScaleOption;
		if (width <= 0 || height <= 0) {
			return;
		}

		if (!isSplit()) {
			// Alone again: the next split starts from slot order, not from an old arrangement.
			primary().screenOrder = 0;
			primary().viewport = new Viewport(0, 0, width, height);
			primary().frame = null;
			if (wasSplit) {
				// Back to one player: let vanilla re-measure the real window and the primary's screen.
				minecraft.resizeGui();
			}

			return;
		}

		double screenPerPixelX = (double)window.getScreenWidth() / width;
		double screenPerPixelY = (double)window.getScreenHeight() / height;
		List<Viewport> viewports = Layouts.compute(CONTEXTS.size(), width, height, CouchConfig.get().twoPlayerLayout());
		List<PlayerContext> order = byScreen();

		for (int i = 0; i < order.size(); i++) {
			PlayerContext context = order.get(i);
			Viewport viewport = viewports.get(i);
			int scale = VirtualWindow.Frame.calculateScale(viewport.width(), viewport.height(), guiScaleOption, minecraft.isEnforceUnicode());
			context.viewport = viewport;
			context.frame = VirtualWindow.Frame.of(viewport, screenPerPixelX, screenPerPixelY, scale);
		}

		for (PlayerContext context : CONTEXTS) {
			try (Scope ignored = enter(context)) {
				Screen screen = context.gui.screen();
				if (screen != null) {
					screen.resize(context.frame.guiScaledWidth(), context.frame.guiScaledHeight());
				}

				context.mouseHandler.setIgnoreFirstMove();
			}
		}
	}

	// ---------------------------------------------------------------- guests

	public static boolean canAddGuest(final Minecraft minecraft) {
		return ready() && CONTEXTS.size() < MAX_PLAYERS && minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer() != null;
	}

	private static int freeSlot() {
		for (int slot = 1; slot < MAX_PLAYERS; slot++) {
			final int s = slot;
			if (CONTEXTS.stream().noneMatch(c -> c.slot == s)) {
				return slot;
			}
		}

		return -1;
	}

	/** A free pad pressed START: the new player gets their viewport straight away and picks who they are there. */
	public static @Nullable PlayerContext beginJoin(final Minecraft minecraft, final Gamepad pad) {
		PlayerContext guest = createGuest(minecraft);
		if (guest == null) {
			return null;
		}

		attachPad(guest, pad);
		String deviceKey = pad.deviceKey();
		try (Scope ignored = enter(guest)) {
			guest.gui.setScreen(new ProfileSelectScreen(null, guest, deviceKey, profile -> requestConnect(guest, profile), () -> requestRemove(guest)));
		}

		LOGGER.info("[Couchcraft] Player {} is choosing a profile", guest.slot + 1);
		return guest;
	}

	/** Adds a guest who plays as {@code profile} at the start of the next frame. Safe to call from any screen. */
	public static void requestAddGuest(final @Nullable Gamepad pad, final Profile profile) {
		PENDING_JOINS.add(new PendingJoin(pad, profile));
	}

	/** Adds a guest with the first free profile (or a new one). For shortcuts and development tools. */
	public static @Nullable PlayerContext addGuestWithFreeProfile(final Minecraft minecraft, final @Nullable Gamepad pad) {
		Profile profile = Profiles.firstFree();
		return addGuest(minecraft, pad, profile != null ? profile : Profiles.create(Profiles.suggestName()));
	}

	public static @Nullable PlayerContext addGuest(final Minecraft minecraft, final @Nullable Gamepad pad, final Profile profile) {
		if (Profiles.inUse(profile)) {
			LOGGER.warn("[Couchcraft] Profile {} is already playing", profile.name());
			return null;
		}

		PlayerContext guest = createGuest(minecraft);
		if (guest == null) {
			return null;
		}

		if (pad != null) {
			attachPad(guest, pad);
		}

		connectGuest(minecraft, guest, profile);
		return guest;
	}

	/** Logs a waiting guest in as {@code profile} at the start of the next frame. */
	public static void requestConnect(final PlayerContext guest, final Profile profile) {
		PENDING_CONNECTS.put(guest, profile);
	}

	private record PendingJoin(@Nullable Gamepad pad, Profile profile) {
	}

	private static final List<PendingJoin> PENDING_JOINS = new ArrayList<>();
	private static final Map<PlayerContext, Profile> PENDING_CONNECTS = new IdentityHashMap<>();

	private static void processPendingJoins(final Minecraft minecraft) {
		if (!PENDING_CONNECTS.isEmpty()) {
			Map<PlayerContext, Profile> connects = new IdentityHashMap<>(PENDING_CONNECTS);
			PENDING_CONNECTS.clear();
			connects.forEach((guest, profile) -> {
				if (!guest.removed && guest.connection == null) {
					connectGuest(minecraft, guest, profile);
				}
			});
		}

		if (!PENDING_JOINS.isEmpty()) {
			List<PendingJoin> joins = List.copyOf(PENDING_JOINS);
			PENDING_JOINS.clear();
			for (PendingJoin join : joins) {
				addGuest(minecraft, join.pad(), join.profile());
			}
		}
	}

	/** Creates a guest's viewport and engines, without logging in yet. Must run in the resting state. */
	private static @Nullable PlayerContext createGuest(final Minecraft minecraft) {
		if (!canAddGuest(minecraft) || current != primary()) {
			return null;
		}

		int slot = freeSlot();
		if (slot < 0) {
			return null;
		}

		String placeholder = "Player" + (slot + 1);
		UUID placeholderId = UUIDUtil.createOfflinePlayerUUID(placeholder);

		// Insert in slot order, then lay out so the new player's engines are created at their final size.
		int index = 0;
		while (index < CONTEXTS.size() && CONTEXTS.get(index).slot < slot) {
			index++;
		}

		// The new player's viewport, in layout order: a guest starts with screenOrder == slot (see SCREEN_ORDER).
		int screen = (int)CONTEXTS.stream().filter(context -> context.screenOrder < slot || context.screenOrder == slot && context.slot < slot).count();
		List<Viewport> viewports = Layouts.compute(CONTEXTS.size() + 1, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), CouchConfig.get().twoPlayerLayout());
		Viewport viewport = viewports.get(screen);
		var window = minecraft.getWindow();
		int scale = VirtualWindow.Frame.calculateScale(viewport.width(), viewport.height(), minecraft.options.guiScale().get(), minecraft.isEnforceUnicode());
		VirtualWindow.Frame frame = VirtualWindow.Frame.of(
			viewport, (double)window.getScreenWidth() / window.getWidth(), (double)window.getScreenHeight() / window.getHeight(), scale
		);

		PlayerContext guest;
		VirtualWindow.Frame previous = VirtualWindow.active();
		VirtualWindow.set(frame);
		try {
			guest = PlayerContext.guest(minecraft, slot, placeholder, placeholderId);
		} finally {
			VirtualWindow.set(previous);
		}

		guest.viewport = viewport;
		guest.frame = frame;
		CONTEXTS.add(index, guest);
		layoutDirty = true;
		updateLayout(minecraft);
		return guest;
	}

	/** Logs {@code guest} into the world as {@code profile}: the server saves them under the profile's fixed ID. */
	private static void connectGuest(final Minecraft minecraft, final PlayerContext guest, final Profile profile) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || Profiles.inUse(profile)) {
			requestRemove(guest);
			return;
		}

		// Never log in over someone already on the server (a LAN friend with the same name would be kicked).
		if (server.getPlayerList().getPlayerByName(profile.name()) != null) {
			LOGGER.warn("[Couchcraft] {} is already on this server; pick another profile", profile.name());
			requestRemove(guest);
			return;
		}

		guest.profile = profile;
		guest.name = profile.name();
		guest.profileId = profile.id();
		guest.badgeSince = System.currentTimeMillis();
		GUEST_IDS.put(guest.name.toLowerCase(Locale.ROOT), guest.profileId);
		Profiles.markPlayed(profile, guest.pad != null ? guest.pad.deviceKey() : null);
		try (Scope ignored = enter(guest)) {
			guest.gui.setScreen(new GenericMessageScreen(Component.translatableWithFallback("couchcraft.joining", "%s is joining…", guest.name)));
		}

		Connection connection = GuestConnector.connect(minecraft, guest);
		guest.connection = connection;
		BY_CONNECTION.put(connection, guest);
		GUEST_CONNECTIONS.add(connection);
		LOGGER.info("[Couchcraft] {} joined as player {}", guest.name, guest.slot + 1);
	}

	/** Schedules a guest to leave at the start of the next frame. Safe to call from inside any scope. */
	public static void requestRemove(final PlayerContext context) {
		if (!context.primary && !PENDING_REMOVALS.contains(context)) {
			PENDING_REMOVALS.add(context);
		}
	}

	public static void removeAllGuests(final Minecraft minecraft) {
		for (PlayerContext context : List.copyOf(CONTEXTS)) {
			if (!context.primary) {
				removeGuestNow(minecraft, context);
			}
		}

		PENDING_REMOVALS.clear();
	}

	private static void removeGuestNow(final Minecraft minecraft, final PlayerContext context) {
		if (context.removed || context.primary) {
			return;
		}

		if (current == context) {
			// Never tear down the live context; it will be handled when the scope unwinds.
			requestRemove(context);
			return;
		}

		LOGGER.info("[Couchcraft] {} left", context.name);
		try (Scope ignored = enter(context)) {
			if (context.connection != null && context.connection.isConnected()) {
				context.connection.disconnect(Component.translatableWithFallback("couchcraft.left", "Left the couch"));
			}

			context.levelExtractor.setLevel(null);
			context.particleEngine.setLevel(null);
			context.gameRenderer.setLevel(null);
			context.gameRenderer.resetData();
			minecraft.player = null;
			minecraft.level = null;
			minecraft.gameMode = null;
			minecraft.hitResult = null;
			minecraft.crosshairPickEntity = null;
		}

		context.removed = true;
		if (context.connection != null) {
			BY_CONNECTION.remove(context.connection);
		}

		CONTEXTS.remove(context);
		if (context.connection != null) {
			GUEST_IDS.remove(context.name.toLowerCase(Locale.ROOT));
		}
		if (context.pad != null) {
			context.pad.release();
			context.pad = null;
		}

		context.destroy();
		layoutDirty = true;
		updateLayout(minecraft);
		if (!isSplit()) {
			Compositor.release();
		}
	}

	// ---------------------------------------------------------------- lookups

	public static @Nullable PlayerContext byConnection(final @Nullable Connection connection) {
		return connection == null ? null : BY_CONNECTION.get(connection);
	}

	/** True for any connection that ever belonged to a guest, including ones that already left. */
	public static boolean isGuestConnection(final @Nullable Connection connection) {
		return connection != null && GUEST_CONNECTIONS.contains(connection);
	}

	public static boolean isGuestName(final String name) {
		return GUEST_IDS.containsKey(name.toLowerCase(Locale.ROOT));
	}

	/** The fixed save ID of the guest logging in as {@code name}. Read on the server thread. */
	public static @Nullable UUID guestId(final String name) {
		return GUEST_IDS.get(name.toLowerCase(Locale.ROOT));
	}

	/** Called when a resource reload finishes, so guests' private renderers pick up the new resources. */
	public static void onResourcesReloaded(final Minecraft minecraft) {
		for (PlayerContext context : CONTEXTS) {
			context.reloadResources(minecraft);
		}
	}
}
