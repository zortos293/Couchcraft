package dev.couchcraft.compat.iris.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.couchcraft.compat.iris.IrisCompat;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Iris applies a pipeline's world settings (chunk vertex format, block IDs, AO level) to the global {@link WorldRenderingSettings}
 * from the pipeline's constructor, and every {@code PipelineManager} starts out holding a fresh vanilla pipeline. Building a guest's
 * manager therefore reset the live shader pipeline's settings to vanilla: the guest's Sodium renderer was then built for the
 * vanilla vertex format, and the pack's terrain shaders, patched against it, failed to compile. While {@link IrisCompat} builds a
 * manager, those vanilla settings go to a throwaway instead. So do those of the vanilla pipeline a player falls back to when the pack
 * fails to build for their dimension (see {@link IrisMixin}). Every player runs the same pack, so the live settings stay right.
 */
@Mixin(VanillaRenderingPipeline.class)
public abstract class VanillaRenderingPipelineMixin {
	@ModifyExpressionValue(
		method = "<init>",
		at = @At(
			value = "FIELD",
			target = "Lnet/irisshaders/iris/shaderpack/materialmap/WorldRenderingSettings;INSTANCE:Lnet/irisshaders/iris/shaderpack/materialmap/WorldRenderingSettings;"
		)
	)
	private WorldRenderingSettings couchcraft$keepLiveSettings(final WorldRenderingSettings original) {
		return IrisCompat.isKeepingLiveSettings() ? new WorldRenderingSettings() : original;
	}
}
