package dev.maxful.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ConfigIOTest {
	@Test
	void titleAndNetworkOptionsAreIndependent() throws Exception {
		Path file = dir.resolve("maxful.json");
		Files.writeString(file, "{}");
		MaxfulConfig config = ConfigIO.load(file, new Properties());
		assertTrue(config.customTitleScreen);
		assertFalse(config.refuseServerCustomPackets);
		assertTrue(config.set("customTitleScreen", "false"));
		assertFalse(config.refuseServerCustomPackets);
		assertTrue(config.set("refuseServerCustomPackets", "true"));
		ConfigIO.save(file, config);
		config = ConfigIO.load(file, new Properties());
		assertFalse(config.customTitleScreen);
		assertTrue(config.floatingMenus && config.styledMenus && config.refuseServerCustomPackets);
	}

	@Test
	void motionBlurConfig() throws Exception {
		Path file = dir.resolve("maxful.json");
		Files.writeString(file, "{}");
		MaxfulConfig config = ConfigIO.load(file, new Properties());
		assertEquals(0.3f, config.motionBlurStrength);
		for (String bad : new String[]{"-0.1", "1.01", "NaN", "Infinity"}) {
			assertFalse(config.set("motionBlurStrength", bad));
		}
		assertTrue(config.set("motionBlurStrength", "0.65"));
		ConfigIO.save(file, config);
		assertEquals(0.65f, ConfigIO.load(file, new Properties()).motionBlurStrength);
		config.applyProfile("vanilla");
		assertEquals(0f, config.motionBlurStrength);
	}

	@TempDir Path dir;

	@Test
	void missingFileGivesDefaultsAndWritesFile() throws Exception {
		Path f = dir.resolve("maxful.json");
		MaxfulConfig c = ConfigIO.load(f, new Properties());
		assertTrue(c.entityCulling);
		assertEquals(96, c.entityCullDistance);
		assertEquals("auto", c.computeBackend);
		assertTrue(Files.exists(f));
	}

	@Test
	void corruptFileGivesDefaultsAndBackup() throws Exception {
		Path f = dir.resolve("maxful.json");
		Files.writeString(f, "{ not json");
		MaxfulConfig c = ConfigIO.load(f, new Properties());
		assertTrue(c.debloat);
		assertTrue(Files.exists(dir.resolve("maxful.json.bad")));
	}

	@Test
	void savedValuesRoundTrip() throws Exception {
		Path f = dir.resolve("maxful.json");
		MaxfulConfig c = new MaxfulConfig();
		c.entityCullDistance = 40;
		c.occlusionCulling = false;
		ConfigIO.save(f, c);
		MaxfulConfig r = ConfigIO.load(f, new Properties());
		assertEquals(40, r.entityCullDistance);
		assertFalse(r.occlusionCulling);
	}

	@Test
	void vanillaProfileDisablesEverything() throws Exception {
		Properties p = new Properties();
		p.setProperty("maxful.profile", "vanilla");
		MaxfulConfig c = ConfigIO.load(dir.resolve("maxful.json"), p);
		assertFalse(c.debloat);
		assertFalse(c.entityCulling);
		assertFalse(c.blockEntityBaking);
		assertFalse(c.memoryDedup);
		assertFalse(c.fastChunkDrawSetup);
		assertEquals("cpu", c.computeBackend);
		assertFalse(c.skipGlErrorChecks);
		assertEquals(0, c.uploadBudgetMicros);
	}

	@Test
	void configPropertyOverridesFile() throws Exception {
		Path other = dir.resolve("bench.json");
		Files.writeString(other, "{\"entityCullDistance\": 12}");
		Properties p = new Properties();
		p.setProperty("maxful.config", other.toString());
		MaxfulConfig c = ConfigIO.load(dir.resolve("maxful.json"), p);
		assertEquals(12, c.entityCullDistance);
	}

	@Test
	void setByName() {
		MaxfulConfig c = new MaxfulConfig();
		assertTrue(c.set("entityCullDistance", "32"));
		assertEquals(32, c.entityCullDistance);
		assertTrue(c.set("entityCulling", "false"));
		assertFalse(c.entityCulling);
		assertTrue(c.set("computeBackend", "secondary"));
		assertFalse(c.set("nope", "1"));
		assertFalse(c.set("entityCullDistance", "abc"));
		assertEquals("32", c.get("entityCullDistance"));
	}

	@Test
	void allProfileIgnoresSavedFile() throws Exception {
		Path f = dir.resolve("maxful.json");
		Files.writeString(f, "{\"gpuOcclusionCulling\": true, \"entityCullDistance\": 5}");
		Properties p = new Properties();
		p.setProperty("maxful.profile", "all");
		MaxfulConfig c = ConfigIO.load(f, p);
		assertEquals(new MaxfulConfig().gpuOcclusionCulling, c.gpuOcclusionCulling);
		assertEquals(96, c.entityCullDistance);
	}
}
