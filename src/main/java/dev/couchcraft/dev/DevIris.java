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

	static boolean shadersEnabled() {
		return Iris.getIrisConfig().areShadersEnabled();
	}

	/** Saves first because {@code Iris.reload} reads the settings back from the file. */
	static void select(final String pack, final boolean enabled) {
		try {
			saveSettings(pack, enabled);
			Iris.reload();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Only the settings file, without loading anything. An empty name means no pack. */
	static void saveSettings(final String pack, final boolean enabled) throws IOException {
		IrisConfig config = Iris.getIrisConfig();
		config.setShaderPackName(pack);
		config.setShadersEnabled(enabled);
		config.save();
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

	/**
	 * Checks that this pack is loaded and running without a stored error, or with null that no pack is. Reads the error once:
	 * {@code Iris.getStoredError} clears it.
	 */
	static void checkActive(final String name, final @Nullable String pack) {
		Optional<Exception> error = Iris.getStoredError();
		boolean loaded = Iris.getCurrentPack().isPresent();
		boolean ok = pack == null ? !loaded : loaded && error.isEmpty() && pack.equals(Iris.getCurrentPackName());
		DevHarness.check(
			name, ok,
			"selected=" + selectedPack() + " enabled=" + shadersEnabled() + " current=" + Iris.getCurrentPackName() + " loaded=" + loaded
				+ error.map(e -> " error=" + e).orElse("")
		);
	}
}
