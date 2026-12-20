package dev.couchcraft.compat.iris.mixin;

import dev.couchcraft.compat.iris.IrisCompat;
import net.irisshaders.iris.Iris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every shader reload, shader toggle and pack change goes through {@code Iris.destroyEverything}, which only knows the live
 * player's pipeline manager. The other players' pipelines would keep the old pack's programs and GPU resources; destroy them too,
 * and each player builds a fresh one on their next frame.
 */
@Mixin(Iris.class)
public abstract class IrisMixin {
	@Inject(method = "destroyEverything", at = @At("HEAD"))
	private static void couchcraft$destroyEveryPlayersPipelines(final CallbackInfo ci) {
		IrisCompat.destroyOtherPlayers();
	}
}
