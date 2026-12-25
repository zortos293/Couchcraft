package dev.couchcraft.compat.iris.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.irisshaders.iris.Iris;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The chunk vertex format is global in Iris: when a pack fails to build for one player's dimension (see {@link IrisMixin}), that
 * player draws with Sodium's own terrain shaders, but their chunks are still meshed in the pack's format. That format is Sodium's
 * with more attributes appended, so Sodium's shaders can read it, given the right vertex size. Iris always declares Sodium's plain
 * format on these pipelines, because its pack programs replace them; with nothing to replace them the terrain came out garbled.
 * <p>
 * Such a player gets pipelines of their own that declare the real format. Without a couch this never applies: Iris then goes back to
 * the plain format together with the vanilla pipeline.
 */
@Mixin(SodiumTerrainPipelines.class)
public abstract class SodiumTerrainPipelinesMixin {
	@Unique
	private static final Map<ShaderCompilationParameters, RenderPipeline> couchcraft$fallbackPrograms = new HashMap<>();
	@Unique
	private static @Nullable VertexFormat couchcraft$realFormat;

	@Shadow
	private static RenderPipeline createShader(final ShaderCompilationParameters parameters) {
		throw new AssertionError();
	}

	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
	private static void couchcraft$vanillaShadersOnPackMeshes(
		final ShaderCompilationParameters parameters, final CallbackInfoReturnable<RenderPipeline> cir
	) {
		if (parameters.vertexType() == ChunkMeshFormats.COMPACT || Iris.isPackInUseQuick()) {
			return;
		}

		RenderPipeline program = couchcraft$fallbackPrograms.get(parameters);
		if (program == null) {
			couchcraft$realFormat = parameters.vertexType().getVertexFormat();
			try {
				program = createShader(parameters);
			} finally {
				couchcraft$realFormat = null;
			}

			couchcraft$fallbackPrograms.put(parameters, program);
		}

		cir.setReturnValue(program);
	}

	@ModifyArg(
		method = "createShader",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;withVertexBinding(ILcom/mojang/blaze3d/vertex/VertexFormat;)Lcom/mojang/blaze3d/pipeline/RenderPipeline$Builder;"
		),
		index = 1
	)
	private static VertexFormat couchcraft$declareRealFormat(final VertexFormat format) {
		return couchcraft$realFormat != null ? couchcraft$realFormat : format;
	}
}
