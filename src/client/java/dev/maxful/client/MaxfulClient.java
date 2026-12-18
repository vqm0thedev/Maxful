package dev.maxful.client;

import dev.maxful.ClientSessionReport;
import dev.maxful.Maxful;
import dev.maxful.client.chunk.ChunkArena;
import net.minecraft.client.gui.screens.TitleScreen;
import noobtrieu.reimaginedintro.client.config.ModConfig;
import dev.maxful.client.bench.BenchRunner;
import dev.maxful.client.control.ControlServer;
import dev.maxful.client.cull.CullingManager;
import dev.maxful.client.gui.MenuAppearance;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

public final class MaxfulClient implements ClientModInitializer {
	private int menuTicks;

	@Override
	public void onInitializeClient() {
		// Scope the bundled background override to this screen. Preserve the intro settings on disk.
		ScreenEvents.BEFORE_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof TitleScreen) || Maxful.config().customTitleScreen) return;
			ModConfig intro = ModConfig.get();
			if (!intro.enableTitleScreenLoop) return;
			intro.enableTitleScreenLoop = false;
			ScreenEvents.remove(screen).register(removed -> intro.enableTitleScreenLoop = true);
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> MenuAppearance.begin(screen));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ClientSessionReport.clientTick();
			// Keep buffers warm for short transfers, release unused storage on a longer menu stay.
			if (mc.level != null) menuTicks = 0;
			else if (++menuTicks == 100) {
				ChunkArena.releaseUnused();
				MotionBlur.close();
			}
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
