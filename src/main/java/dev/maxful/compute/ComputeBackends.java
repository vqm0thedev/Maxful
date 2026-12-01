package dev.maxful.compute;

import dev.maxful.Maxful;

/** Picks a backend from the config value {@code auto | cpu | secondary | primary}. Never returns null. */
public final class ComputeBackends {
	private ComputeBackends() {}

	public static ComputeBackend select(String mode, String glVendor) {
		int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 4));
		String m = mode == null ? "auto" : mode;
		if (m.equals("cpu")) return new CpuBackend(threads);
		VulkanBackend.Preference pref = m.equals("primary") ? VulkanBackend.Preference.PRIMARY : VulkanBackend.Preference.SECONDARY;
		VulkanBackend vk = VulkanBackend.tryCreate(pref, glVendor);
		if (vk != null) {
			Maxful.LOG.info("Compute backend: {} (mode {}, game GPU vendor {})", vk.name(), m, glVendor);
			return vk;
		}
		Maxful.LOG.info("Compute backend: CPU — no {} Vulkan compute device found (mode {}, game GPU vendor {})",
				pref.name().toLowerCase(), m, glVendor);
		return new CpuBackend(threads);
	}
}
