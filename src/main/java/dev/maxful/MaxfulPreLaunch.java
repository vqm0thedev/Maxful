package dev.maxful;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Runs before Minecraft touches LWJGL. */
public final class MaxfulPreLaunch implements PreLaunchEntrypoint {
	/** KB. LWJGL's default 64 KB thread stack overflows when VkInstance lists NVIDIA's device extensions. */
	public static final int LWJGL_STACK_KB = 256;

	@Override
	public void onPreLaunch() {
		if (System.getProperty("org.lwjgl.system.stackSize") == null) {
			System.setProperty("org.lwjgl.system.stackSize", String.valueOf(LWJGL_STACK_KB));
		}
		FabricLoader loader = FabricLoader.getInstance();
		if (loader.getEnvironmentType() == EnvType.CLIENT) ClientSessionReport.start(loader.getGameDir());
	}
}
