package dev.couchcraft.compat.journeymap.mixin;

import dev.couchcraft.context.Couch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JourneyMap only maps for player 1 (see {@link JourneyMapTickMixin}), and its minimap is one client-wide instance: in a guest's
 * viewport it showed the host's map, coordinates and biome. Guests don't draw it.
 */
@Mixin(targets = "journeymap.client.event.handlers.HudOverlayHandler")
public abstract class JourneyMapHudMixin {
	@Inject(method = "onRenderOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
	private void couchcraft$hostOnly(final CallbackInfo ci) {
		if (Couch.isGuestActive()) {
			ci.cancel();
		}
	}
}
