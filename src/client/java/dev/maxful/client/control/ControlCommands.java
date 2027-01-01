package dev.maxful.client.control;

import com.google.gson.Gson;
import dev.maxful.Maxful;
import dev.maxful.client.bench.BenchRunner;
import dev.maxful.client.cull.CullingManager;
import dev.maxful.compute.VulkanBackend;
import dev.maxful.config.MaxfulConfig;
import dev.maxful.control.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.util.List;

/** Executes control commands on the client thread. */
final class ControlCommands {
	private ControlCommands() {}

	static String run(Minecraft mc, Command c) {
		List<String> a = c.args();
		MaxfulConfig cfg = Maxful.config();
		return switch (c.name()) {
			case "set" -> {
				if (!cfg.set(a.get(0), a.get(1))) throw new IllegalArgumentException("bad option or value");
				Maxful.saveConfig();
				if (!"gpuOcclusionCulling".equals(a.get(0)) && !"skipRedundantFrameClears".equals(a.get(0)) && !"bulkModelVertices".equals(a.get(0))) {
					mc.levelRenderer.allChanged();
				}
				yield a.get(0) + "=" + cfg.get(a.get(0));
			}
			case "get" -> a.get(0) + "=" + cfg.get(a.get(0));
			case "config" -> new Gson().toJson(cfg);
			case "profile" -> {
				if (a.get(0).equals("all")) {
					MaxfulConfig fresh = new MaxfulConfig();
					for (var f : MaxfulConfig.options()) cfg.set(f.getName(), fresh.get(f.getName()));
				} else {
					cfg.applyProfile(a.get(0));
				}
				mc.levelRenderer.allChanged();
				yield "profile " + a.get(0);
			}
			case "tp" -> {
				if (mc.player == null) throw new IllegalStateException("no player");
				float yaw = a.size() > 3 ? Float.parseFloat(a.get(3)) : mc.player.getYRot();
				float pitch = a.size() > 4 ? Float.parseFloat(a.get(4)) : mc.player.getXRot();
				mc.player.snapTo(Double.parseDouble(a.get(0)), Double.parseDouble(a.get(1)), Double.parseDouble(a.get(2)), yaw, pitch);
				yield "tp";
			}
			case "rd" -> {
				mc.options.renderDistance().set(Integer.parseInt(a.get(0)));
				yield "rd " + mc.options.renderDistance().get();
			}
			case "screenshot" -> {
				String name = a.isEmpty() ? null : a.get(0) + ".png";
				Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> {});
				yield "screenshots/" + (name == null ? "<timestamp>.png" : name);
			}
			case "stats" -> {
				CullingManager cm = CullingManager.get();
				Runtime rt = Runtime.getRuntime();
				yield "fps=" + mc.getFps() + " heapMB=" + ((rt.totalMemory() - rt.freeMemory()) >> 20)
						+ " cullTested=" + cm.lastTested + " cullHidden=" + cm.lastHidden
						+ " cullJobMs=" + String.format("%.2f", cm.lastJobMs) + " backend=" + cm.backendName()
						+ " " + dev.maxful.client.chunk.ChunkArena.stats()
						+ " gpuCull=" + dev.maxful.client.chunk.GpuSectionCuller.lastHidden + "/" + dev.maxful.client.chunk.GpuSectionCuller.lastTested
						+ " dedupSavedKB=" + (dev.maxful.client.memory.ModelDedup.savedBytes() >> 10)
						+ " bench=" + BenchRunner.status() + " ready=" + BenchRunner.ready();
			}
			case "bench" -> BenchRunner.start(Integer.parseInt(a.get(0)));
			case "gpu" -> "vulkanDevices=" + VulkanBackend.listDevices() + " backend=" + CullingManager.get().backendName();
			case "lid" -> {
				// client-side lid animation, same path as the server's block event: lid x y z 0|1
				var pos = new net.minecraft.core.BlockPos(Integer.parseInt(a.get(0)), Integer.parseInt(a.get(1)), Integer.parseInt(a.get(2)));
				var be = mc.level.getBlockEntity(pos);
				if (be == null) throw new IllegalArgumentException("no block entity at " + pos);
				be.triggerEvent(1, Integer.parseInt(a.get(3)));
				yield "lid " + pos.toShortString() + " " + a.get(3);
			}
			case "cmd" -> {
				var server = mc.getSingleplayerServer();
				if (server == null) throw new IllegalStateException("not singleplayer");
				String line = String.join(" ", a);
				server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), line));
				yield "ran " + line;
			}
			case "gui" -> {
				mc.setScreen(new dev.maxful.client.gui.MaxfulConfigScreen(mc.screen));
				yield "config screen open";
			}
			case "quit" -> {
				mc.stop();
				yield "bye";
			}
			default -> throw new IllegalArgumentException("unhandled " + c.name());
		};
	}
}
