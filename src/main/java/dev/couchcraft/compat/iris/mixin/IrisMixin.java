package dev.couchcraft.compat.iris.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.couchcraft.compat.iris.IrisCompat;
import dev.couchcraft.context.Couch;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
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

	/**
	 * When a pipeline fails to build (a pack with a broken program for one dimension), Iris closes every storage buffer there is. By
	 * then the failed pipeline has closed its own, so on the couch the only ones left belong to other players' working pipelines, which
	 * throw on their next frame.
	 */
	@WrapWithCondition(
		method = "createPipeline",
		at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/gl/buffer/ShaderStorageBufferHolder;forceDeleteBuffers()V")
	)
	private static boolean couchcraft$keepOtherPlayersBuffers() {
		return !Couch.isSplit();
	}

	/** The same failure's fallback pipeline must not switch the players whose pipelines work to vanilla's world settings. */
	@WrapOperation(method = "createPipeline", at = @At(value = "NEW", target = "()Lnet/irisshaders/iris/pipeline/VanillaRenderingPipeline;", ordinal = 1))
	private static VanillaRenderingPipeline couchcraft$keepOtherPlayersSettings(final Operation<VanillaRenderingPipeline> original) {
		return Couch.isSplit() ? IrisCompat.keepLiveSettings(original::call) : original.call();
	}
}
