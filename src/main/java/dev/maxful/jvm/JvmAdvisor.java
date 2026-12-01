package dev.maxful.jvm;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/** JVM flags can't change after launch; this checks them and suggests better launcher arguments. */
public final class JvmAdvisor {
	public static final String ALL_GOOD = "JVM settings look good.";
	private static final long GB = 1L << 30;

	private JvmAdvisor() {}

	public static List<String> current() {
		long totalRam = 0;
		if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
			totalRam = os.getTotalMemorySize();
		}
		return advise(ManagementFactory.getRuntimeMXBean().getInputArguments(), Runtime.getRuntime().maxMemory(),
				Runtime.getRuntime().availableProcessors(), totalRam);
	}

	public static List<String> advise(List<String> args, long maxHeap, int cpus, long totalRam) {
		List<String> out = new ArrayList<>();
		boolean gcSet = args.stream().anyMatch(a -> a.startsWith("-XX:+Use") && a.endsWith("GC"));
		boolean xms = args.stream().anyMatch(a -> a.startsWith("-Xms"));
		long recommended = totalRam > 0 ? Math.max(2 * GB, Math.min(6 * GB, totalRam / 3)) : 4 * GB;

		if (totalRam > 0 && maxHeap > totalRam / 2) {
			out.add("Heap (" + gb(maxHeap) + ") is more than half your RAM (" + gb(totalRam) + "); the OS and GPU driver will swap. Try -Xmx" + gb(recommended).replace(" GB", "G") + ".");
		}
		if (maxHeap < 2 * GB) {
			out.add("Heap is below 2 GB; expect GC stutter. Try -Xmx" + gb(recommended).replace(" GB", "G") + ".");
		}
		if (!gcSet) {
			out.add("No garbage collector chosen. Add -XX:+UseZGC (low-pause, generational on Java 23+).");
		}
		if (!xms) {
			out.add("Set -Xms equal to -Xmx so the heap doesn't resize mid-game.");
		}
		if (gcSet && !args.contains("-XX:+AlwaysPreTouch") && totalRam > 8 * GB) {
			out.add("Optional: -XX:+AlwaysPreTouch avoids page-fault stutter early in a session.");
		}
		if (cpus <= 4 && args.contains("-XX:+UseZGC")) {
			out.add("Only " + cpus + " CPU threads: G1 (-XX:+UseG1GC) may give higher FPS than ZGC.");
		}
		if (out.isEmpty()) out.add(ALL_GOOD);
		return out;
	}

	private static String gb(long bytes) {
		return Math.round(bytes / (double) GB) + " GB";
	}
}
