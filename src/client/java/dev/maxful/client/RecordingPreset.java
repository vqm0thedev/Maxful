package dev.maxful.client;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.server.level.ParticleStatus;

/** One-time video settings change shared by the menu and the recording benchmark. */
public final class RecordingPreset {
	private RecordingPreset() {}

	public static void apply(Options options) {
		options.renderDistance().set(8);
		options.simulationDistance().set(5);
		options.cloudStatus().set(CloudStatus.OFF);
		options.entityShadows().set(false);
		options.textureFiltering().set(TextureFilteringMethod.NONE);
		if (options.particles().get() == ParticleStatus.ALL) options.particles().set(ParticleStatus.DECREASED);
		options.enableVsync().set(false);
		options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
	}
}
