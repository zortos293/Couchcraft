package dev.couchcraft.dev;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** The calls Iris's own pack screen and keybinds make, for {@link DevShaders}. Only loaded when Iris is installed. */
final class DevIris {
	private DevIris() {
	}

	static String selectedPack() {
		return Iris.getIrisConfig().getShaderPackName().orElse("");
	}

	static void select(final String pack) {
		try {
			IrisConfig config = Iris.getIrisConfig();
			config.setShaderPackName(pack);
			config.setShadersEnabled(true);
			config.save();
			Iris.reload();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void setEnabled(final boolean enabled) {
		try {
			Iris.toggleShaders(Minecraft.getInstance(), enabled);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void reload() {
		try {
			Iris.reload();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Whether this pack (or with null, any pack) is loaded and running without a stored error. */
	static boolean isActive(final @Nullable String pack) {
		boolean loaded = Iris.getCurrentPack().isPresent() && Iris.getStoredError().isEmpty();
		return pack == null ? loaded : loaded && pack.equals(Iris.getCurrentPackName());
	}

	static String status() {
		Optional<Exception> error = Iris.getStoredError();
		return "selected=" + selectedPack() + " enabled=" + Iris.getIrisConfig().areShadersEnabled() + " current=" + Iris.getCurrentPackName()
			+ " loaded=" + Iris.getCurrentPack().isPresent() + error.map(e -> " error=" + e).orElse("");
	}
}
