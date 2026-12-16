package dev.maxful.client;

import dev.maxful.ClientSessionReport;
import dev.maxful.client.bench.BenchRunner;
import dev.maxful.client.control.ControlServer;
import dev.maxful.client.cull.CullingManager;
import dev.maxful.client.gui.MenuAppearance;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

public final class MaxfulClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> MenuAppearance.begin(screen));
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
