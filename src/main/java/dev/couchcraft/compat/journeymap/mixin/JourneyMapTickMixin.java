package dev.couchcraft.compat.journeymap.mixin;

import dev.couchcraft.context.Couch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JourneyMap maps for one player: its client tick (Fabric's END_CLIENT_TICK, which Couchcraft fires once per player) runs
 * {@code MappingMonitorTask}, which stops mapping and starts it again whenever {@code Minecraft.player}'s dimension differs from the
 * last one it saw. With players in different dimensions that happened several times per frame, and each switch closes its chunk cache
 * files (with an fsync) and reloads its config files: 2-3 s frames. Guests skip the tick, so JourneyMap keybindings, render queue and mapping follow
 * player 1 only.
 */
@Mixin(targets = "journeymap.client.event.handlers.StateTickHandler")
public abstract class JourneyMapTickMixin {
	@Inject(method = "onClientTick()V", at = @At("HEAD"), cancellable = true)
	private void couchcraft$hostOnly(final CallbackInfo ci) {
		if (Couch.isGuestActive()) {
			ci.cancel();
		}
	}
}
