package dev.couchcraft.compat.iris.mixin;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** {@code Iris.pipelineManager} is private and created lazily; {@code createPipeline} is the factory Iris gives its own manager. */
@Mixin(Iris.class)
public interface IrisAccessor {
	@Accessor("pipelineManager")
	static PipelineManager couchcraft$pipelineManager() {
		throw new AssertionError();
	}

	@Accessor("pipelineManager")
	static void couchcraft$setPipelineManager(final PipelineManager manager) {
		throw new AssertionError();
	}

	@Invoker("createPipeline")
	static WorldRenderingPipeline couchcraft$createPipeline(final NamespacedId dimension) {
		throw new AssertionError();
	}
}
