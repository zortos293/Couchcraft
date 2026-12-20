package dev.couchcraft.mixin;

import dev.couchcraft.context.Couch;
import dev.couchcraft.context.PlayerContext;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every player gets their own post chains. Vanilla caches one {@code PostChain} per id, so with four players the entity outline
 * (or blur, or a spectator effect) runs the same passes four times a frame. A pass rotates its three-slot uniform ring buffer
 * on every run, so the fourth run waits on a fence from the frame that is still being recorded and the backend throws
 * "Cannot wait on a fence for the current submit". Shared persistent targets would also leak between players.
 * <p>
 * Guests load their chains from the same configs into {@link PlayerContext#postChains}. When the cache is replaced on a resource
 * reload, theirs go with it.
 */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$PostChainCache")
public abstract class PostChainCacheMixin {
	@Shadow
	@Final
	private Map<Identifier, Optional<PostChain>> postChains;

	@Shadow
	private @Nullable PostChain loadPostChain(final Identifier id, final Set<Identifier> allowedTargets) throws ShaderManager.CompilationException {
		throw new AssertionError();
	}

	@Inject(method = "getOrLoadPostChain", at = @At("HEAD"), cancellable = true)
	private void couchcraft$guestsOwnTheirChains(
		final Identifier id, final Set<Identifier> allowedTargets, final CallbackInfoReturnable<@Nullable PostChain> cir
	) throws ShaderManager.CompilationException {
		if (!Couch.isGuestActive()) {
			return;
		}

		// A chain that failed to compile is marked empty in the shared map; don't retry it for every guest every frame.
		Optional<PostChain> shared = this.postChains.get(id);
		if (shared != null && shared.isEmpty()) {
			cir.setReturnValue(null);
			return;
		}

		PlayerContext guest = Couch.current();
		Optional<PostChain> own = guest.postChains.get(id);
		if (own == null) {
			own = Optional.ofNullable(this.loadPostChain(id, allowedTargets));
			guest.postChains.put(id, own);
		}

		cir.setReturnValue(own.orElse(null));
	}

	@Inject(method = "close", at = @At("TAIL"))
	private void couchcraft$closeGuestChains(final CallbackInfo ci) {
		for (PlayerContext context : Couch.contexts()) {
			context.closePostChains();
		}
	}
}
