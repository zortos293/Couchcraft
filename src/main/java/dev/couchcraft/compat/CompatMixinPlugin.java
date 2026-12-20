package dev.couchcraft.compat;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Plugin for the compat mixin configs ({@code couchcraft.compat.<mod>.mixins.json}, package {@code dev.couchcraft.compat.<mod>.mixin}):
 * a config's mixins only apply when the mod named by its package is installed, so Couchcraft runs unchanged without it.
 */
public final class CompatMixinPlugin implements IMixinConfigPlugin {
	private static final String PREFIX = "dev.couchcraft.compat.";
	private boolean modLoaded;

	@Override
	public void onLoad(final String mixinPackage) {
		String rest = mixinPackage.startsWith(PREFIX) ? mixinPackage.substring(PREFIX.length()) : "";
		int dot = rest.indexOf('.');
		String modId = dot < 0 ? rest : rest.substring(0, dot);
		this.modLoaded = !modId.isEmpty() && FabricLoader.getInstance().isModLoaded(modId);
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
		return this.modLoaded;
	}

	@Override
	public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
	}
}
