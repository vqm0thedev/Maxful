package dev.maxful.client.cull;

import dev.maxful.Maxful;
import dev.maxful.compute.ComputeBackend;
import dev.maxful.compute.ComputeBackends;
import dev.maxful.config.MaxfulConfig;
import dev.maxful.cull.OccupancyGrid;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Distance + occlusion culling for entities and block entities.
 * Render thread: records what passed the frustum, and asks {@link #hideEntity}/{@link #hideBlockEntity}.
 * Each client tick: snapshots camera + boxes and hands them to one worker thread, which refreshes the
 * {@link OccupancyGrid} and runs the {@link ComputeBackend} (CPU or second GPU). Results older than
 * {@link #MAX_RESULT_AGE_TICKS} are ignored, so a slow worker can only make culling less aggressive, never wrong.
 */
public final class CullingManager {
	public static final int GRID_SIZE = 128;
	static final int MAX_RESULT_AGE_TICKS = 3;
	private static final double REBUILD_DISTANCE = 8;
	private static final double BOX_MARGIN = 0.5;
	private static final double MAX_CAMERA_DRIFT_SQR = 0.25;

	private static final CullingManager INSTANCE = new CullingManager();
	public static CullingManager get() { return INSTANCE; }

	private record Results(long tick, ClientLevel level, Vec3 camera, long terrainRevision,
						   Int2ObjectOpenHashMap<AABB> hiddenEntities, LongOpenHashSet hiddenBlockEntities) {}

	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Maxful Culling");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	private final AtomicBoolean busy = new AtomicBoolean();
	private final OccupancyGrid grid = new OccupancyGrid(GRID_SIZE);
	private volatile Results results;
	private volatile ComputeBackend backend;
	private volatile String backendMode;
	private long tick;
	private ClientLevel gridLevel;
	private volatile ClientLevel seenLevel;
	private boolean collectNextFrame;
	private boolean collectThisFrame;
	private long terrainRevision;
	private long gridRevision = -1; // written by the worker before releasing busy
	private BlockPos gridOrigin = BlockPos.ZERO;
	private double gridCx = Double.NaN, gridCy, gridCz;

	// render-thread only
	private final List<Entity> seenEntities = new ArrayList<>();
	private final IntOpenHashSet seenEntityIds = new IntOpenHashSet();
	private final LongOpenHashSet seenBlockEntityPos = new LongOpenHashSet();

	// stats (read by bench / control)
	public volatile int lastTested, lastHidden;
	public volatile double lastJobMs;

	private CullingManager() {}

	public void beginRenderFrame() {
		collectThisFrame = collectNextFrame;
		collectNextFrame = false;
	}

	// ---------- render thread ----------

	/**
	 * Called from EntityRenderDispatcher.shouldRender for every entity, every frame — keep it cheap:
	 * plain math and one hash lookup first; the expensive entity-data reads (glowing, name, passengers)
	 * only for an entity we are about to hide.
	 */
	public boolean hideEntity(Entity entity, double camX, double camY, double camZ) {
		MaxfulConfig c = Maxful.config();
		if (entity instanceof Player) {
			double limit = c.playerRenderDistance;
			return limit > 0 && entity.distanceToSqr(camX, camY, camZ) > limit * limit && !exempt(entity);
		}
		if (!c.entityCulling) return false;
		double d = c.entityCullDistance;
		double dx = entity.getX() - camX, dy = entity.getY() - camY, dz = entity.getZ() - camZ;
		boolean inRange = dx * dx + dy * dy + dz * dz <= d * d;
		boolean tooFar = !inRange && entity.getBbWidth() < 4 && entity.getBbHeight() < 4;
		if (!tooFar) {
			if (!c.occlusionCulling) return false;
			if (collectThisFrame && inRange && seenEntityIds.add(entity.getId())) seenEntities.add(entity);
			Results r = results;
			if (r == null) return false;
			AABB tested = r.hiddenEntities.get(entity.getId());
			if (tested == null || !current(r, camX, camY, camZ)) return false;
			AABB box = entity.getBoundingBox();
			if (box.minX < tested.minX || box.minY < tested.minY || box.minZ < tested.minZ
					|| box.maxX > tested.maxX || box.maxY > tested.maxY || box.maxZ > tested.maxZ) return false;
			if (entity.shouldShowName()) return false; // name tags show through walls
		}
		return !exempt(entity);
	}

	/** Called from BlockEntityRenderDispatcher.tryExtractRenderState. */
	public boolean hideBlockEntity(BlockEntity be, Vec3 cam, boolean rendersOffScreen) {
		MaxfulConfig c = Maxful.config();
		if (!c.blockEntityCulling || rendersOffScreen || cam == null) return false;
		BlockPos p = be.getBlockPos();
		double d = c.blockEntityCullDistance;
		if (p.distToCenterSqr(cam) > d * d) return true;
		if (!c.occlusionCulling) return false;
		long key = p.asLong();
		if (collectThisFrame) seenBlockEntityPos.add(key);
		Results r = results;
		return r != null && !r.hiddenBlockEntities.isEmpty()
				&& r.hiddenBlockEntities.contains(key) && current(r, cam.x, cam.y, cam.z);
	}

	private boolean current(Results r, double x, double y, double z) {
		return r.level == Minecraft.getInstance().level && tick - r.tick <= MAX_RESULT_AGE_TICKS
				&& r.terrainRevision == terrainRevision
				&& r.camera.distanceToSqr(x, y, z) <= MAX_CAMERA_DRIFT_SQR;
	}

	public void blockChanged(ClientLevel level, BlockPos pos) {
		if (level == gridLevel && inGrid(pos.getX(), gridOrigin.getX())
				&& inGrid(pos.getY(), gridOrigin.getY()) && inGrid(pos.getZ(), gridOrigin.getZ())) terrainRevision++;
	}

	public void chunkChanged(ClientLevel level, ChunkPos pos) {
		if (level == gridLevel && inGrid(pos.getMinBlockX(), gridOrigin.getX())
				&& inGrid(pos.getMinBlockZ(), gridOrigin.getZ())) terrainRevision++;
	}

	private static boolean inGrid(int block, int origin) {
		return block >= origin && block < origin + GRID_SIZE;
	}

	private static boolean exempt(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		Entity cam = mc.getCameraEntity();
		if (e == cam || e == mc.player) return true;
		if (e.isCurrentlyGlowing()) return true; // outlines show through walls
		return mc.player != null && (e.hasPassenger(mc.player) || mc.player.hasPassenger(e));
	}

	// ---------- client tick ----------

	public void tick(Minecraft mc) {
		tick++;
		MaxfulConfig c = Maxful.config();
		ClientLevel level = mc.level;
		if (seenLevel != level) {
			clearSeen();
			seenLevel = level;
			gridLevel = null;
			results = null;
		}
		boolean active = level != null && c.occlusionCulling && (c.entityCulling || c.blockEntityCulling);
		var window = mc.getWindow();
		boolean hidden = !mc.isWindowActive() || window.isIconified() || window.isMinimized();
		collectNextFrame = active && !hidden;
		if (!active) {
			clearSeen();
			results = null;
			gridLevel = null;
			return;
		}
		if (hidden) {
			clearSeen();
			results = null;
			return;
		}
		if (busy.get()) { clearSeen(); return; } // worker still on the previous job: keep last results

		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 cp = camera.position();
		if (level != gridLevel || cp.distanceToSqr(gridCx, gridCy, gridCz) > REBUILD_DISTANCE * REBUILD_DISTANCE) {
			gridLevel = level;
			gridCx = cp.x;
			gridCy = cp.y;
			gridCz = cp.z;
			gridOrigin = new BlockPos(origin(cp.x), origin(cp.y), origin(cp.z));
			terrainRevision++;
		}
		BlockPos origin = gridOrigin;
		int ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
		int ne = c.entityCulling ? seenEntities.size() : 0;
		int nb = c.blockEntityCulling ? seenBlockEntityPos.size() : 0;
		int n = ne + nb;
		if (n == 0) {
			clearSeen();
			results = null;
			lastTested = lastHidden = 0;
			lastJobMs = 0;
			return;
		}
		float[] boxes = new float[n * 6];
		int[] entityIds = new int[ne];
		AABB[] entityBounds = new AABB[ne];
		long[] bePos = new long[nb];
		for (int i = 0; i < ne; i++) {
			Entity e = seenEntities.get(i);
			entityIds[i] = e.getId();
			AABB bounds = e.getBoundingBox().inflate(BOX_MARGIN);
			entityBounds[i] = bounds;
			put(boxes, i, bounds, ox, oy, oz);
		}
		if (nb > 0) {
			var positions = seenBlockEntityPos.iterator();
			for (int i = 0; i < nb; i++) {
				long p = positions.nextLong();
				bePos[i] = p;
				int o = (ne + i) * 6;
				boxes[o] = BlockPos.getX(p) - ox;
				boxes[o + 1] = BlockPos.getY(p) - oy;
				boxes[o + 2] = BlockPos.getZ(p) - oz;
				boxes[o + 3] = boxes[o] + 1;
				boxes[o + 4] = boxes[o + 1] + 1;
				boxes[o + 5] = boxes[o + 2] + 1;
			}
		}
		clearSeen();

		long revision = terrainRevision;
		boolean rebuild = gridRevision != revision;
		// Subtract the origin in double precision before packing data for CPU or GPU.
		float[] cam = {(float) (cp.x - ox), (float) (cp.y - oy), (float) (cp.z - oz)};
		long jobTick = tick;
		String mode = c.computeBackend == null ? "auto" : c.computeBackend;
		var device = mode.equals(backendMode) ? null : RenderSystem.tryGetDevice();
		String vendor = device == null ? null : device.getVendor();
		busy.set(true);
		worker.execute(() -> {
			long t0 = System.nanoTime();
			try {
				if (seenLevel != level) return;
				ensureBackend(mode, vendor);
				if (rebuild) {
					GridBuilder.rebuild(grid, level, ox, oy, oz);
					gridRevision = revision;
				}
				if (seenLevel != level) return;
				BitSet visible = backend.cull(grid, cam, boxes, n);
				Int2ObjectOpenHashMap<AABB> he = new Int2ObjectOpenHashMap<>();
				LongOpenHashSet hb = new LongOpenHashSet();
				for (int i = 0; i < ne; i++) if (!visible.get(i)) he.put(entityIds[i], entityBounds[i]);
				for (int i = 0; i < nb; i++) if (!visible.get(ne + i)) hb.add(bePos[i]);
				if (seenLevel != level) return;
				results = new Results(jobTick, level, cp, revision, he, hb);
				lastTested = n;
				lastHidden = he.size() + hb.size();
			} catch (Throwable t) {
				// chunk data changed under us, or GPU lost: skip this round, vanilla rendering continues
				Maxful.LOG.debug("Culling job failed", t);
				results = null;
				if (backend instanceof dev.maxful.compute.VulkanBackend) {
					backend.close();
					backend = ComputeBackends.select("cpu", vendor);
					Maxful.LOG.warn("Vulkan culling failed, using the CPU", t);
				}
			} finally {
				lastJobMs = (System.nanoTime() - t0) / 1e6;
				busy.set(false);
			}
		});
	}

	private static int origin(double coordinate) {
		return ((int) Math.floor(coordinate) - GRID_SIZE / 2) & ~15;
	}

	private static void put(float[] boxes, int i, AABB a, int ox, int oy, int oz) {
		int o = i * 6;
		boxes[o] = (float) (a.minX - ox);
		boxes[o + 1] = (float) (a.minY - oy);
		boxes[o + 2] = (float) (a.minZ - oz);
		boxes[o + 3] = (float) (a.maxX - ox);
		boxes[o + 4] = (float) (a.maxY - oy);
		boxes[o + 5] = (float) (a.maxZ - oz);
	}

	private void clearSeen() {
		seenEntities.clear(); seenEntityIds.clear();
		seenBlockEntityPos.clear();
	}

	private void ensureBackend(String mode, String vendor) {
		if (mode.equals(backendMode) && backend != null) return;
		ComputeBackend old = backend;
		backend = ComputeBackends.select(mode, vendor);
		backendMode = mode;
		if (old != null) old.close();
	}

	public String backendName() {
		ComputeBackend b = backend;
		return b == null ? "none" : b.name();
	}

	public void shutdown() {
		worker.execute(() -> {
			ComputeBackend b = backend;
			if (b != null) b.close();
		});
		worker.shutdown();
	}
}
