package dev.maxful.client;

import dev.maxful.ClientSessionReport;
import dev.maxful.client.bench.BenchRunner;
import dev.maxful.client.control.ControlServer;
import dev.maxful.client.cull.CullingManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class MaxfulClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ClientSessionReport.clientTick();
			CullingManager.get().tick(mc);
			BenchRunner.tick(mc);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> CullingManager.get().shutdown());
		if (System.getProperty("maxful.bench") != null) {
			// benchmark runs are silent
			ClientLifecycleEvents.CLIENT_STARTED.register(mc ->
					mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
		}
		ControlServer.startIfEnabled();
		BenchRunner.autoStartFromProperty();
	}
}
