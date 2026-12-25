package dev.couchcraft.compat.iris.mixin;

import dev.couchcraft.context.Couch;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * After building a pipeline, Iris rebuilds all chunks if {@link WorldRenderingSettings} is flagged as changed. The flag is only
 * cleared there, so it is still set from the host's first frame (block IDs) when a guest's first pipeline gets built, and every
 * player's chunks would be rebuilt for settings that didn't change: all players run the same pack. Everything that flagged it
 * before was already followed by a rebuild, so for a guest the flag starts clear, and the rebuild only happens if the guest's
 * pipeline really changes the settings. {@link IrisRenderingPipelineMixin} covers the guest's first frame.
 */
@Mixin(PipelineManager.class)
public abstract class PipelineManagerMixin {
	@Inject(
		method = "preparePipeline",
		at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;")
	)
	private void couchcraft$onlyRebuildForRealChanges(final CallbackInfoReturnable<?> cir) {
		if (Couch.isGuestActive()) {
			WorldRenderingSettings.INSTANCE.clearReloadRequired();
		}
	}
}
