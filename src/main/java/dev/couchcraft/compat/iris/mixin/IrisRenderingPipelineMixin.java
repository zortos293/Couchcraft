package dev.couchcraft.compat.iris.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.couchcraft.context.Couch;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On a pipeline's first frame Iris writes the pack's block IDs into the global {@link WorldRenderingSettings} and rebuilds all
 * chunks, which Couchcraft forwards to every player's world. For a guest's pipeline the IDs are the ones the host's pipeline
 * already set (same pack), so the rebuild is skipped unless setting them flagged a real change. Without this, every guest
 * joining or changing dimension with shaders on made all players' terrain disappear and rebuild. See {@link PipelineManagerMixin}.
 */
@Mixin(IrisRenderingPipeline.class)
public abstract class IrisRenderingPipelineMixin {
	@Inject(method = "beginLevelRendering", at = @At("HEAD"))
	private void couchcraft$startClean(final CallbackInfo ci) {
		// Whatever flagged a change before this frame was followed by a rebuild already.
		if (Couch.isGuestActive()) {
			WorldRenderingSettings.INSTANCE.clearReloadRequired();
		}
	}

	@WrapWithCondition(
		method = "beginLevelRendering",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;allChanged()V")
	)
	private boolean couchcraft$onlyRebuildForRealChanges(final LevelExtractor instance) {
		return !Couch.isGuestActive() || WorldRenderingSettings.INSTANCE.isReloadRequired();
	}
}
