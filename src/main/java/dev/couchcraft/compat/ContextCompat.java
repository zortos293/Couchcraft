package dev.couchcraft.compat;

import dev.couchcraft.context.PlayerContext;

/**
 * State another mod keeps in globals that must be per player on the couch. {@link PlayerContext} calls these while it swaps
 * players on and off the {@code Minecraft} singleton, so the mod's globals always belong to whoever is live.
 */
public interface ContextCompat {
	/** A guest's engines were just built. The guest is not live yet. */
	void create(PlayerContext context);

	/** {@code context} is about to stop being live: take the mod's global state back into it. */
	void save(PlayerContext context);

	/** {@code context} just became live: put its state into the mod's globals. */
	void load(PlayerContext context);

	/** A guest left and is no longer live: free what it owned. */
	void destroy(PlayerContext context);
}
