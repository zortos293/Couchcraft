package dev.couchcraft.mixin.access;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.4 removed {@code MouseHandler#xpos()}/{@code ypos()}; P1's pad cursor still follows the raw OS cursor position. */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
	@Accessor("xpos")
	double couchcraft$xpos();

	@Accessor("ypos")
	double couchcraft$ypos();
}
