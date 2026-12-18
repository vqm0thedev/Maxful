import java.lang.management.ManagementFactory;

// A repeatable allocation sample, independent of the Minecraft world and resource packs.
public class HeapProbe {
    record Position(int x, int y, int z, int state) {}
    static final Position[] live = new Position[2_000_000];

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < live.length; i++) live[i] = new Position(i, i >> 4, i >> 8, i % 32);
        System.gc();
        Thread.sleep(500);
        var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        System.out.printf("Retained heap %.1f MiB, committed %.1f MiB%n",
                heap.getUsed() / 1048576.0, heap.getCommitted() / 1048576.0);
    }
}
