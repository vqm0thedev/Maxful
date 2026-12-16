package dev.maxful.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class ConfigIO {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private ConfigIO() {}

	/**
	 * Loads the config. {@code maxful.config} (system property) points at an override file that is read
	 * instead of {@code file} and never written; {@code maxful.profile=vanilla} turns every feature off.
	 */
	public static MaxfulConfig load(Path file, Properties sys) throws IOException {
		String override = sys.getProperty("maxful.config");
		MaxfulConfig cfg;
		if (override == null && "all".equalsIgnoreCase(sys.getProperty("maxful.profile"))) {
			// benchmark profile: built-in defaults, never whatever was last saved in the file
			return new MaxfulConfig();
		}
		if (override != null) {
			cfg = read(Path.of(override));
			if (cfg == null) cfg = new MaxfulConfig();
		} else {
			cfg = Files.exists(file) ? read(file) : null;
			if (cfg == null) {
				if (Files.exists(file)) {
					Files.copy(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
				}
				cfg = new MaxfulConfig();
				save(file, cfg);
			}
		}
		String profile = sys.getProperty("maxful.profile");
		if (profile != null) cfg.applyProfile(profile);
		return cfg;
	}

	public static void save(Path file, MaxfulConfig cfg) throws IOException {
		if (file.getParent() != null) Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(cfg));
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static MaxfulConfig read(Path file) throws IOException {
		try {
			MaxfulConfig c = GSON.fromJson(Files.readString(file), MaxfulConfig.class);
			if (c == null) return null;
			if (c.computeBackend == null) c.computeBackend = "auto";
			c.motionBlurStrength = Float.isFinite(c.motionBlurStrength)
					? Math.clamp(c.motionBlurStrength, 0f, 1f) : 0.3f;
			return c;
		} catch (JsonParseException e) {
			return null;
		}
	}
}
