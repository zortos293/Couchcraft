package dev.couchcraft.compat.dynamiccrosshair;

import com.mojang.logging.LogUtils;
import dev.couchcraft.compat.Compat;
import dev.couchcraft.compat.ContextCompat;
import dev.couchcraft.context.PlayerContext;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.IdentityHashMap;
import java.util.Map;
import org.slf4j.Logger;

/**
 * Dynamic Crosshair decides whether to draw the crosshair, and which one, in {@code CrosshairHandler.tick()} on every client
 * tick, and keeps the result in statics that {@code Hud.extractCrosshair} reads. Couchcraft ticks the client once per player,
 * so every player's tick overwrote the others' result and every viewport drew whatever the last player ticked. Worse, the
 * handler throws its cached {@code State} away whenever it belongs to a different player than {@code Minecraft.player} and
 * hides the crosshair for that tick, so with two players the crosshair only showed when one particular player looked at
 * something.
 * <p>
 * So every player keeps their own copy of those statics, swapped onto the handler with the rest of the player's state. The
 * fields are reached by reflection, not Mixin accessors, so Couchcraft needs no compile-time dependency on the mod; they are
 * resolved once here, so a renamed field fails at startup with a clear message, not mid-game. {@code defaultCrosshair}
 * stays shared: it is the configured style, the same for everyone.
 */
public final class DynamicCrosshairCompat implements ContextCompat {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String HANDLER = "mod.crend.dynamiccrosshair.component.CrosshairHandler";
	private static final Map<PlayerContext, State> STATES = new IdentityHashMap<>();

	private final VarHandle activeCrosshair;
	private final VarHandle shouldShowCrosshair;
	private final VarHandle forceShowCrosshair;
	private final VarHandle crosshairVisibleFor;
	private final VarHandle state;

	private DynamicCrosshairCompat(final Class<?> handler) throws ReflectiveOperationException {
		MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(handler, MethodHandles.lookup());
		this.activeCrosshair = lookup.findStaticVarHandle(handler, "activeCrosshair", fieldType(handler, "activeCrosshair"));
		this.shouldShowCrosshair = lookup.findStaticVarHandle(handler, "shouldShowCrosshair", boolean.class);
		this.forceShowCrosshair = lookup.findStaticVarHandle(handler, "forceShowCrosshair", boolean.class);
		this.crosshairVisibleFor = lookup.findStaticVarHandle(handler, "crosshairVisibleFor", int.class);
		this.state = lookup.findStaticVarHandle(handler, "state", fieldType(handler, "state"));
	}

	private static Class<?> fieldType(final Class<?> owner, final String name) throws NoSuchFieldException {
		return owner.getDeclaredField(name).getType();
	}

	/** Only called when Dynamic Crosshair is installed. */
	public static void register() {
		try {
			// Not initialized here: the handler's static init reads the mod's config, which may not be loaded yet.
			Class<?> handler = Class.forName(HANDLER, false, DynamicCrosshairCompat.class.getClassLoader());
			Compat.register(new DynamicCrosshairCompat(handler));
			LOGGER.info("[Couchcraft] Dynamic Crosshair found: every player gets their own crosshair state");
		} catch (ReflectiveOperationException | RuntimeException e) {
			LOGGER.error("[Couchcraft] Dynamic Crosshair found but its crosshair state could not be reached; crosshairs will be shared", e);
		}
	}

	/** One player's copy of the handler's statics. {@code state} starts empty: the handler builds it on the player's first tick. */
	private static final class State {
		private Object activeCrosshair;
		private boolean shouldShowCrosshair;
		private boolean forceShowCrosshair;
		private int crosshairVisibleFor;
		private Object state;
	}

	@Override
	public void create(final PlayerContext context) {
		// The handler replaces the crosshair component instead of changing it, so starting from the host's is safe.
		State fresh = new State();
		fresh.activeCrosshair = this.activeCrosshair.get();
		fresh.shouldShowCrosshair = true;
		STATES.put(context, fresh);
	}

	@Override
	public void save(final PlayerContext context) {
		// The host's copy is the handler's own, picked up the first time the host stops being live.
		State saved = STATES.computeIfAbsent(context, ignored -> new State());
		saved.activeCrosshair = this.activeCrosshair.get();
		saved.shouldShowCrosshair = (boolean)this.shouldShowCrosshair.get();
		saved.forceShowCrosshair = (boolean)this.forceShowCrosshair.get();
		saved.crosshairVisibleFor = (int)this.crosshairVisibleFor.get();
		saved.state = this.state.get();
	}

	@Override
	public void load(final PlayerContext context) {
		State saved = STATES.get(context);
		if (saved != null) {
			this.activeCrosshair.set(saved.activeCrosshair);
			this.shouldShowCrosshair.set(saved.shouldShowCrosshair);
			this.forceShowCrosshair.set(saved.forceShowCrosshair);
			this.crosshairVisibleFor.set(saved.crosshairVisibleFor);
			this.state.set(saved.state);
		}
	}

	@Override
	public void destroy(final PlayerContext context) {
		STATES.remove(context);
	}
}
