package dev.couchcraft.compat.xaerolib.mixin;

import dev.couchcraft.context.Couch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * XaeroLib (bundled with Xaero's Minimap and World Map) ends its GPU frame from the tail of {@code GameRenderer.extract}: it rotates
 * the {@code DynamicGpuDataStorageMapped} behind each custom uniform, clears its immediate-mode buffers and ends the frame of its
 * {@code StagedVertexBuffer}s. A uniform rotation steps a three-slot {@code MappableRingBuffer} and fences the slot it leaves for the
 * current submit. Couchcraft extracts once per player, so with three or more players the ring came back to a slot fenced in the same
 * frame, and the minimap's next uniform write waited on that fence: "Cannot wait on a fence for the current submit". Guests skip the
 * call, so the frame ends once, at the primary's extract, which runs first; every player's render then writes into the fresh slot,
 * the same order as one vanilla frame.
 */
@Mixin(targets = "xaero.lib.client.event.ClientEvents")
public abstract class XaeroClientEventsMixin {
	@Inject(method = "onPostRenderTick()V", at = @At("HEAD"), cancellable = true)
	private void couchcraft$endFrameOnce(final CallbackInfo ci) {
		if (Couch.isGuestActive()) {
			ci.cancel();
		}
	}
}
