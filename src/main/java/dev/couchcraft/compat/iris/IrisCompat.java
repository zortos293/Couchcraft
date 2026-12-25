package dev.couchcraft.compat.iris;

import com.mojang.logging.LogUtils;
import dev.couchcraft.compat.Compat;
import dev.couchcraft.compat.ContextCompat;
import dev.couchcraft.compat.iris.mixin.IrisAccessor;
import dev.couchcraft.context.PlayerContext;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.shaderpack.DimensionId;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Iris keeps one {@link PipelineManager} in a static and resolves "the" shader pipeline through it everywhere. A pipeline owns
 * render targets sized to the main render target, a shadow map, previous-frame matrices and camera positions, and on Vulkan a
 * descriptor heap whose per-frame slot is rewritten by every {@code beginFrame}. Shared by the couch, each player resized and
 * overwrote the others' every frame, and one player changing dimension destroyed everyone's pipelines.
 * <p>
 * So every player gets their own manager, plus their own {@code Iris.lastDimension} (which decides when Iris throws its pipelines
 * away), swapped onto Iris's statics together with the rest of the player's state. Frame-global uniforms are handled by
 * {@link dev.couchcraft.compat.iris.mixin.SystemTimeUniformsMixin}.
 */
public final class IrisCompat implements ContextCompat {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Map<PlayerContext, State> STATES = new IdentityHashMap<>();
	private static boolean keepingLiveSettings;

	private IrisCompat() {
	}

	/** Only called when Iris is installed; this is the first point where Iris classes get loaded. */
	public static void register() {
		Compat.register(new IrisCompat());
		LOGGER.info("[Couchcraft] Iris found: every player gets their own shader pipelines");
	}

	private static final class State {
		private PipelineManager manager;
		private @Nullable NamespacedId lastDimension;

		private State(final PipelineManager manager, final @Nullable NamespacedId lastDimension) {
			this.manager = manager;
			this.lastDimension = lastDimension;
		}
	}

	@Override
	public void create(final PlayerContext context) {
		// Same starting point Iris gives the host when loading completes; the pipeline itself is built on the guest's first frame.
		PipelineManager manager = keepLiveSettings(() -> new PipelineManager(IrisAccessor::couchcraft$createPipeline));
		STATES.put(context, new State(manager, DimensionId.OVERWORLD));
	}

	/** See {@link dev.couchcraft.compat.iris.mixin.VanillaRenderingPipelineMixin}. */
	public static <T> T keepLiveSettings(final Supplier<T> build) {
		keepingLiveSettings = true;
		try {
			return build.get();
		} finally {
			keepingLiveSettings = false;
		}
	}

	public static boolean isKeepingLiveSettings() {
		return keepingLiveSettings;
	}

	@Override
	public void save(final PlayerContext context) {
		// The host's state is Iris's own manager, picked up the first time the host stops being live.
		PipelineManager live = Iris.getPipelineManager();
		State state = STATES.get(context);
		if (state == null) {
			STATES.put(context, new State(live, Iris.lastDimension));
		} else {
			state.manager = live;
			state.lastDimension = Iris.lastDimension;
		}
	}

	@Override
	public void load(final PlayerContext context) {
		State state = STATES.get(context);
		if (state != null) {
			IrisAccessor.couchcraft$setPipelineManager(state.manager);
			Iris.lastDimension = state.lastDimension;
		}
	}

	@Override
	public void destroy(final PlayerContext context) {
		State state = STATES.remove(context);
		if (state != null && state.manager != IrisAccessor.couchcraft$pipelineManager()) {
			state.manager.destroyPipeline();
		}
	}

	/** Iris is about to destroy the live player's pipelines (shader reload, toggle, pack change): everyone else's must go too. */
	public static void destroyOtherPlayers() {
		PipelineManager live = IrisAccessor.couchcraft$pipelineManager();
		for (State state : STATES.values()) {
			if (state.manager != live) {
				state.manager.destroyPipeline();
			}
		}
	}
}
