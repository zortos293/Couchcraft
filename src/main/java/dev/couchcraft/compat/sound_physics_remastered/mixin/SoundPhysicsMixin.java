package dev.couchcraft.compat.sound_physics_remastered.mixin;

import dev.couchcraft.sound.SoundRouter;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sound Physics Remastered raytraces occlusion and reverb between a sound's OpenAL position and {@code Minecraft.getInstance()}'s
 * player and camera, on the sound thread. In split screen Couchcraft gives OpenAL positions relative to the nearest player's head
 * (see {@link SoundRouter}), and the live player is whichever context the render thread has swapped in at that instant: the rays
 * went through the ground near the world origin and muffled everything, and a player picking a profile (no world yet) made it throw.
 * While the screen is split, every sound takes the same early exit Sound Physics uses for sounds it skips (default environment, no
 * new position); with one player it runs as usual. Its attenuation scaling stays on either way.
 */
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics")
public abstract class SoundPhysicsMixin {
	@Shadow
	public static void setDefaultEnvironment(final int sourceID, final float directGain) {
		throw new AssertionError();
	}

	@Inject(
		method = "processSound(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/Identifier;F)Lnet/minecraft/world/phys/Vec3;",
		at = @At("HEAD"),
		cancellable = true
	)
	private static void couchcraft$pauseWhileSplit(
		final int source,
		final double x,
		final double y,
		final double z,
		final SoundSource category,
		final Identifier sound,
		final float directGainScale,
		final CallbackInfoReturnable<Vec3> cir
	) {
		if (SoundRouter.active()) {
			setDefaultEnvironment(source, directGainScale);
			cir.setReturnValue(null);
		}
	}
}
