package dev.couchcraft.compat.iris.mixin;

import dev.couchcraft.context.Couch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code frameCounter}, {@code frameTime} and {@code frameTimeCounter} advance at the head of {@code GameRenderer#render}, which
 * runs once per player per frame. Packs use the counter for temporal jitter (with two players each would only ever see even or
 * odd frames) and the frame time for smoothing and animation. They advance in the host's render, which comes first every frame,
 * and a guest's new pipeline doesn't reset them for everyone.
 */
@Mixin(targets = {"net.irisshaders.iris.uniforms.SystemTimeUniforms$FrameCounter", "net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer"})
public abstract class SystemTimeUniformsMixin {
	@Inject(method = {"beginFrame", "reset"}, at = @At("HEAD"), cancellable = true)
	private void couchcraft$oncePerRealFrame(final CallbackInfo ci) {
		if (Couch.isGuestActive()) {
			ci.cancel();
		}
	}
}
