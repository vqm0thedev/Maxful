package dev.maxful;

import dev.maxful.config.ConfigIO;
import dev.maxful.config.MaxfulConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

public final class Maxful implements ModInitializer {
	public static final String MOD_ID = "maxful";
	public static final Logger LOG = LoggerFactory.getLogger("Maxful");
	private static volatile MaxfulConfig config;

	@Override
	public void onInitialize() {
		config();
		LOG.info("Maxful initialised (profile {})", System.getProperty("maxful.profile", "default"));
	}

	/** Loaded lazily so mixins that run before onInitialize still see the user's settings. */
	public static MaxfulConfig config() {
		MaxfulConfig c = config;
		if (c == null) {
			synchronized (Maxful.class) {
				if (config == null) {
					try {
						config = ConfigIO.load(configPath(), System.getProperties());
					} catch (IOException e) {
						LOG.error("Could not read config, using defaults", e);
						config = new MaxfulConfig();
					}
				}
				c = config;
			}
		}
		return c;
	}

	public static void saveConfig() {
		if (System.getProperty("maxful.config") != null) return; // override files are read-only
		try {
			ConfigIO.save(configPath(), config());
		} catch (IOException e) {
			LOG.error("Could not save config", e);
		}
	}

	public static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("maxful.json");
	}

	public static boolean isLoaded(String modId) {
		return FabricLoader.getInstance().isModLoaded(modId);
	}
}
