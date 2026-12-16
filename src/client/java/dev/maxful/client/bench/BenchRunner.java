package dev.maxful.client.bench;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.maxful.Maxful;
import dev.maxful.client.RecordingPreset;
import dev.maxful.bench.FrameStats;
import dev.maxful.client.cull.CullingManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic benchmark. Enabled by {@code -Dmaxful.bench=<seconds>} (auto-start from the title screen)
 * or the control command {@code bench <seconds>} (starts in the current bench world).
 * World {@code maxful-bench}: seed 8675309, creative, peaceful, time/weather frozen, a chest field and a pig
 * herd in a cave under spawn (hidden), plus a visible chest ring — so culling has work to do.
 */
public final class BenchRunner {
	public static final String WORLD = "maxful-bench";
	public static final long SEED = 8675309L;
	private static final int RENDER_DISTANCE = 12, SIMULATION_DISTANCE = 12;
	private static final int SETUP_FORCELOAD_TICKS = 100;
	private static final int MAX_WARMUP_TICKS = 20 * 60;
	private static final int SETTLE_TICKS = 20 * 2;
	private static final double PATH_SECONDS = 60;
	private static final double CIRCLE_RADIUS = 48, FLY_Y = 110;
	private static final String SERVER = System.getProperty("maxful.benchServer");
	private static final String FRAMEBUFFER = System.getProperty("maxful.benchFramebuffer");
	private static final int FRAMEBUFFER_WIDTH = FRAMEBUFFER == null ? 0 : Integer.parseInt(FRAMEBUFFER.split("x", 2)[0]);
	private static final int FRAMEBUFFER_HEIGHT = FRAMEBUFFER == null ? 0 : Integer.parseInt(FRAMEBUFFER.split("x", 2)[1]);
	private static final View VIEW = View.parse(System.getProperty("maxful.benchView"));

	private record View(ResourceKey<Level> dimension, Vec3 position, float yaw, float pitch) {
		static View parse(String value) {
			if (value == null) return null;
			String[] parts = value.split(",", -1);
			if (parts.length != 6) throw new IllegalArgumentException("Expected dimension,x,y,z,yaw,pitch for maxful.benchView");
			Vec3 position = new Vec3(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
			float yaw = Float.parseFloat(parts[4]), pitch = Float.parseFloat(parts[5]);
			if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || !Double.isFinite(position.z)
					|| !Float.isFinite(yaw) || !Float.isFinite(pitch) || pitch < -90 || pitch > 90) {
				throw new IllegalArgumentException("Benchmark view needs finite coordinates and angles, with pitch between -90 and 90");
			}
			return new View(ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0])), position, yaw, pitch);
		}

		boolean reached(Minecraft mc) {
			return mc.level.dimension().equals(dimension) && mc.player.position().distanceToSqr(position) < 0.01;
		}
	}

	private enum State { IDLE, WAIT_TITLE, WAIT_WORLD, SETUP, WARMUP, RUN, DONE }

	private static State state = State.IDLE;
	private static int seconds;
	private static boolean quitAfter;
	private static boolean measureCurrentView;
	private static int stateTicks;
	private static int settledTicks;
	private static long runStartNanos;
	private static int shotsTaken;
	private static FrameStats stats;
	private static long gcCount0, gcTime0;
	private static double cullJobMsSum; private static int cullSamples; private static long hiddenSum;
	private static Path lastResult;

	private BenchRunner() {}

	public static void autoStartFromProperty() {
		String s = System.getProperty("maxful.bench");
		if (s == null) return;
		seconds = Integer.parseInt(s);
		quitAfter = seconds > 0; // 0 = just open + prepare the bench world, then hand control to the control channel
		state = State.WAIT_TITLE;
		Maxful.LOG.info("Benchmark armed: {} s, profile {}", seconds, System.getProperty("maxful.profile", "default"));
	}

	/** Control command entry: start a run of {@code secs} in the current world (or load the bench world). */
	public static String start(int secs) {
		if (state != State.IDLE && state != State.DONE) return "busy: " + state;
		seconds = secs;
		quitAfter = false;
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		measureCurrentView = mc.level != null && (CURRENT || server == null
				|| !WORLD.equals(server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString()));
		state = mc.level == null ? State.WAIT_TITLE : State.SETUP;
		stateTicks = 0;
		return "started " + secs + "s";
	}

	public static boolean ready() {
		return state == State.IDLE && Minecraft.getInstance().level != null;
	}

	public static String status() {
		return state + (lastResult != null ? " last=" + lastResult : "");
	}

	public static void tick(Minecraft mc) {
		stateTicks++;
		switch (state) {
			case IDLE, DONE -> {}
			case WAIT_TITLE -> {
				if (mc.screen instanceof TitleScreen) {
					if (SERVER == null) openOrCreateWorld(mc);
					else ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(SERVER),
							new ServerData("Maxful benchmark", SERVER, ServerData.Type.OTHER), true, null);
					next(State.WAIT_WORLD);
				}
			}
			case WAIT_WORLD -> {
				if (mc.level != null && mc.player != null && (SERVER != null || mc.getSingleplayerServer() != null)) {
					if (SERVER != null && !CURRENT && !mc.player.getAbilities().mayfly) {
						abort(mc, "The dedicated benchmark needs creative or spectator mode");
					} else {
						measureCurrentView = CURRENT;
						next(State.SETUP);
					}
				} else if (SERVER != null && stateTicks > MAX_WARMUP_TICKS) {
					abort(mc, "The dedicated benchmark could not join " + SERVER);
				}
			}
			case SETUP -> setup(mc);
			case WARMUP -> {
				boolean reached = mc.level != null && mc.player != null && (VIEW == null || measureCurrentView || VIEW.reached(mc));
				if (reached) placeCamera(mc, 0);
				boolean ready = mc.level != null && mc.player != null
						&& reached
						&& mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x, mc.player.chunkPosition().z)
						&& mc.levelRenderer.hasRenderedAllSections();
				settledTicks = ready ? settledTicks + 1 : 0;
				if (settledTicks >= SETTLE_TICKS) beginRun(mc);
				else if (stateTicks > MAX_WARMUP_TICKS) abort(mc, "The benchmark scene did not finish loading");
			}
			case RUN -> {
				if (mc.level == null || mc.player == null) {
					abort(mc, "Disconnected during the benchmark");
					return;
				}
				if (VIEW != null && !measureCurrentView && !mc.level.dimension().equals(VIEW.dimension())) {
					abort(mc, "Changed dimension during the fixed-view benchmark");
					return;
				}
				if (Boolean.getBoolean("maxful.benchShots")) {
					double el = (System.nanoTime() - runStartNanos) / 1e9;
					for (int sec : new int[]{8, 16, 24}) {
						if (el >= sec && shotsTaken < sec) {
							shotsTaken = sec;
							net.minecraft.client.Screenshot.grab(mc.gameDirectory, System.getProperty("maxful.profile", "run") + "-t" + sec + ".png",
									mc.getMainRenderTarget(), 1, m -> {});
						}
					}
				}
				CullingManager cm = CullingManager.get();
				cullJobMsSum += cm.lastJobMs; cullSamples++; hiddenSum += cm.lastHidden;
				if ((System.nanoTime() - runStartNanos) / 1e9 >= seconds) finish(mc);
			}
		}
	}

	private static void abort(Minecraft mc, String reason) {
		FrameClock.recordInto(null);
		FramePhases.cancel();
		next(State.DONE);
		Maxful.LOG.error("Benchmark aborted: {}", reason);
		if (quitAfter) mc.stop();
	}

	/** Called every frame so the camera moves smoothly regardless of tick rate. */
	public static void frame(Minecraft mc) {
		if (state == State.RUN) {
			if (!checkFramebuffer(mc)) return;
			// fixed speed: the path always takes PATH_SECONDS, a shorter run just stops earlier on the same path
			double t = (System.nanoTime() - runStartNanos) / 1e9 / PATH_SECONDS;
			placeCamera(mc, Math.min(1, t));
		}
	}

	private static void next(State s) {
		state = s;
		stateTicks = 0;
		settledTicks = 0;
	}

	private static void openOrCreateWorld(Minecraft mc) {
		if (mc.getLevelSource().levelExists(WORLD)) {
			mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
			return;
		}
		GameRules rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
		LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
				WorldDataConfiguration.DEFAULT);
		mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(SEED, false, false),
				WorldPresets::createNormalWorldDimensions, new TitleScreen());
	}

	private static void setup(Minecraft mc) {
		IntegratedServer server = mc.getSingleplayerServer();
		if (mc.player == null || mc.level == null) {
			abort(mc, "Disconnected while preparing the benchmark");
			return;
		}
		if (Boolean.getBoolean("maxful.benchRecording")) {
			RecordingPreset.apply(mc.options);
		} else {
			mc.options.renderDistance().set(RENDER_DISTANCE);
			mc.options.simulationDistance().set(SIMULATION_DISTANCE);
			// uncapped: the default 120 FPS limit and V-Sync hide every difference above 120
			mc.options.framerateLimit().set(net.minecraft.client.Options.UNLIMITED_FRAMERATE_CUTOFF);
			mc.options.enableVsync().set(false);
		}
		// the default "AFK" mode caps at 30 FPS after 60 s without input — a benchmark never touches the input
		mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
		if (VIEW != null && !measureCurrentView) {
			if (server == null) {
				abort(mc, "BENCH_VIEW needs the local benchmark world. Use PATHMODE=current on a dedicated server.");
				return;
			}
			prepareView(mc, server);
			next(seconds > 0 ? State.WARMUP : State.IDLE);
			return;
		}
		if (measureCurrentView || server == null) {
			if (!measureCurrentView) {
				double x = BASE ? BASE_X : GROUND || STILL ? GROUND_CX + GROUND_RADIUS : CIRCLE_RADIUS;
				double z = BASE ? BASE_Z : GROUND || STILL ? GROUND_CZ : 0;
				double y = BASE ? BASE_Y : GROUND || STILL ? mc.player.getY() : FLY_Y;
				if (mc.player.distanceToSqr(x, y, z) > 64) {
					abort(mc, "The player must start within 8 blocks of the dedicated benchmark path");
					return;
				}
				mc.player.getAbilities().flying = true;
				mc.player.onUpdateAbilities();
			}
			groundY = Double.NaN;
			next(seconds > 0 ? State.WARMUP : State.IDLE);
			return;
		}
		if (stateTicks == 1) {
			run(server, "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
					"time set noon", "weather clear", "forceload add -48 -48 48 48");
			mc.player.getAbilities().flying = true;
		}
		if (stateTicks == SETUP_FORCELOAD_TICKS) {
			// idempotent: re-running on an existing world just refills the same blocks
			// one layer per command: /fill is capped at 32768 blocks
			for (int y = 37; y <= 44; y++) run(server, "fill -40 " + y + " -40 40 " + y + " 40 air");
			run(server, "fill -40 45 -40 40 45 40 stone", "fill -40 35 -40 40 35 40 stone",
					"fill -40 36 -40 40 36 40 chest[facing=north]",
					"kill @e[type=pig]");
			for (int x = -36; x <= 36; x += 4) for (int z = -36; z <= 36; z += 4) {
				run(server, "summon pig " + x + " 37 " + z + " {NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b}");
			}
			// visible ring of floating chests around the flight circle
			for (int i = 0; i < 360; i += 3) {
				int x = (int) Math.round(Math.cos(Math.toRadians(i)) * (CIRCLE_RADIUS + 12));
				int z = (int) Math.round(Math.sin(Math.toRadians(i)) * (CIRCLE_RADIUS + 12));
				run(server, "setblock " + x + " " + (int) (FLY_Y - 6) + " " + z + " chest");
			}
			run(server, "forceload remove all");
		}
		if (stateTicks > SETUP_FORCELOAD_TICKS + 20) next(seconds > 0 ? State.WARMUP : State.IDLE);
	}

	private static void run(IntegratedServer server, String... cmds) {
		server.execute(() -> {
			var src = server.createCommandSourceStack().withSuppressedOutput();
			for (String c : cmds) server.getCommands().performPrefixedCommand(src, c);
		});
	}

	private static void prepareView(Minecraft mc, IntegratedServer server) {
		var playerId = mc.player.getUUID();
		var target = VIEW.position();
		server.execute(() -> {
			ServerLevel level = server.getLevel(VIEW.dimension());
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (level == null || player == null) {
				mc.execute(() -> abort(mc, "Could not place the player in " + VIEW.dimension().identifier()));
				return;
			}
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			player.teleportTo(level, target.x, target.y, target.z, Set.of(), VIEW.yaw(), VIEW.pitch(), true);
		});
	}

	/** "sky" (default), "ground" (terrain-following), or "still" (hold the starting ground pose). */
	private static final boolean GROUND = "ground".equals(System.getProperty("maxful.benchPath"));
	private static final boolean STILL = "still".equals(System.getProperty("maxful.benchPath"));
	private static final boolean BASE = "base".equals(System.getProperty("maxful.benchPath"));
	private static final boolean CURRENT = "current".equals(System.getProperty("maxful.benchPath"));
	private static final double GROUND_CX = -60, GROUND_CZ = -60, GROUND_RADIUS = 40, EYE_ABOVE = 1.6;
	private static final double BASE_X = -33.5, BASE_Y = 37, BASE_Z = -33.5;
	private static double groundY = Double.NaN;
	private static long lastGroundSample;

	/** t in [0,1]: first 70% one lap of a circle looking along it, last 30% a 360° spin on the spot. */
	private static void placeCamera(Minecraft mc, double t) {
		if (mc.player == null || measureCurrentView) return;
		if (VIEW != null) {
			Vec3 target = VIEW.position();
			mc.player.getAbilities().flying = true;
			mc.player.setDeltaMovement(0, 0, 0);
			mc.player.snapTo(target.x, target.y, target.z, VIEW.yaw(), VIEW.pitch());
			return;
		}
		if (BASE) {
			mc.player.getAbilities().flying = true;
			mc.player.setDeltaMovement(0, 0, 0);
			mc.player.snapTo(BASE_X, BASE_Y, BASE_Z, (float) (-45 + 30 * Math.sin(t * Math.PI * 6)), 7f);
			return;
		}
		if (GROUND || STILL) {
			placeGround(mc, STILL ? 0 : t);
			return;
		}
		double angle, yaw;
		if (t < 0.7) {
			angle = t / 0.7 * Math.PI * 2;
			yaw = Math.toDegrees(angle);
		} else {
			angle = Math.PI * 2;
			yaw = Math.toDegrees(angle) + (t - 0.7) / 0.3 * 360;
		}
		double x = Math.cos(angle) * CIRCLE_RADIUS, z = Math.sin(angle) * CIRCLE_RADIUS;
		mc.player.getAbilities().flying = true;
		mc.player.setDeltaMovement(0, 0, 0);
		mc.player.snapTo(x, FLY_Y, z, (float) yaw, 20f);
	}

	private static void placeGround(Minecraft mc, double t) {
		double angle = (t < 0.7 ? t / 0.7 : 1) * Math.PI * 2;
		double yaw = Math.toDegrees(angle) + (t < 0.7 ? 0 : (t - 0.7) / 0.3 * 360);
		double x = GROUND_CX + Math.cos(angle) * GROUND_RADIUS, z = GROUND_CZ + Math.sin(angle) * GROUND_RADIUS;
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		if (!mc.level.getChunkSource().hasChunk(bx >> 4, bz >> 4)) {
			mc.player.getAbilities().flying = true;
			mc.player.snapTo(x, FLY_Y, z, (float) yaw, 5f);
			return;
		}
		int top = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx, bz);
		double target = top + EYE_ABOVE - mc.player.getEyeHeight();
		long now = System.nanoTime();
		double blend = STILL ? 1 : -Math.expm1(-25e-9 * (now - lastGroundSample));
		groundY = Double.isNaN(groundY) ? target : groundY + (target - groundY) * blend;
		lastGroundSample = now;
		mc.player.getAbilities().flying = true;
		mc.player.setDeltaMovement(0, 0, 0);
		mc.player.snapTo(x, groundY, z, (float) yaw, 5f);
	}

	private static void beginRun(Minecraft mc) {
		if (!checkFramebuffer(mc)) return;
		stats = new FrameStats();
		FrameClock.recordInto(stats);
		FramePhases.start();
		gcCount0 = gcCount(); gcTime0 = gcTime();
		cullJobMsSum = 0; cullSamples = 0; hiddenSum = 0;
		shotsTaken = 0;
		runStartNanos = System.nanoTime();
		next(State.RUN);
		Maxful.LOG.info("Benchmark running for {} s", seconds);
	}

	private static boolean checkFramebuffer(Minecraft mc) {
		if (FRAMEBUFFER == null) return true;
		var target = mc.getMainRenderTarget();
		if (target.width == FRAMEBUFFER_WIDTH && target.height == FRAMEBUFFER_HEIGHT) return true;
		abort(mc, "Expected framebuffer " + FRAMEBUFFER + ", got " + target.width + "x" + target.height);
		return false;
	}

	private static void finish(Minecraft mc) {
		FrameClock.recordInto(null);
		next(State.DONE);
		Runtime rt = Runtime.getRuntime();
		JsonObject o = new JsonObject();
		o.addProperty("profile", System.getProperty("maxful.profile", "default"));
		o.addProperty("seconds", seconds);
		o.addProperty("minecraft", net.minecraft.SharedConstants.getCurrentVersion().id());
		o.addProperty("session", mc.getSingleplayerServer() == null ? "multiplayer" : "singleplayer");
		o.addProperty("path", measureCurrentView ? "current" : VIEW != null ? "fixed" : System.getProperty("maxful.benchPath", "sky"));
		o.addProperty("dimension", mc.level.dimension().identifier().toString());
		o.addProperty("cameraX", mc.player.getX());
		o.addProperty("cameraY", mc.player.getY());
		o.addProperty("cameraZ", mc.player.getZ());
		o.addProperty("cameraYaw", mc.player.getYRot());
		o.addProperty("cameraPitch", mc.player.getXRot());
		o.addProperty("textureFiltering", mc.options.textureFiltering().get().toString());
		o.add("frames", stats.toJson());
		JsonObject mem = new JsonObject();
		mem.addProperty("heapUsedMB", (rt.totalMemory() - rt.freeMemory()) >> 20);
		mem.addProperty("heapMaxMB", rt.maxMemory() >> 20);
		mem.addProperty("gcCount", gcCount() - gcCount0);
		mem.addProperty("gcTimeMs", gcTime() - gcTime0);
		mem.addProperty("dedupVectors", dev.maxful.client.memory.ModelDedup.POSITIONS.requests());
		mem.addProperty("dedupUnique", dev.maxful.client.memory.ModelDedup.POSITIONS.unique());
		mem.addProperty("dedupSavedKB", dev.maxful.client.memory.ModelDedup.savedBytes() >> 10);
		o.add("memory", mem);
		JsonObject cull = new JsonObject();
		cull.addProperty("backend", CullingManager.get().backendName());
		cull.addProperty("avgJobMs", cullSamples == 0 ? 0 : cullJobMsSum / cullSamples);
		cull.addProperty("avgHidden", cullSamples == 0 ? 0 : (double) hiddenSum / cullSamples);
		cull.addProperty("gpuSectionsHidden", dev.maxful.client.chunk.GpuSectionCuller.lastHidden);
		cull.addProperty("gpuSectionsTested", dev.maxful.client.chunk.GpuSectionCuller.lastTested);
		cull.addProperty("chestsOutsideView", Maxful.config().chestFrustumCulling
				? dev.maxful.client.cull.ChestFrustum.lastHidden() : 0);
		o.add("culling", cull);
		var dev = RenderSystem.tryGetDevice();
		o.addProperty("gpu", dev == null ? "?" : dev.getRenderer() + " / " + dev.getVendor());
		o.addProperty("renderDistance", mc.options.renderDistance().get());
		o.addProperty("simulationDistance", mc.options.simulationDistance().get());
		o.addProperty("effectiveRenderDistance", mc.options.getEffectiveRenderDistance());
		o.addProperty("framebufferWidth", mc.getMainRenderTarget().width);
		o.addProperty("framebufferHeight", mc.getMainRenderTarget().height);
		o.add("config", new GsonBuilder().create().toJsonTree(Maxful.config()));
		try {
			Path dir = mc.gameDirectory.toPath().resolve("maxful-bench");
			Files.createDirectories(dir);
			String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			lastResult = dir.resolve(o.get("profile").getAsString() + "-" + stamp + ".json");
			Files.writeString(lastResult, new GsonBuilder().setPrettyPrinting().create().toJson(o));
			FramePhases.stopAndWrite(dir.resolve(o.get("profile").getAsString() + "-" + stamp + "-frames.csv"));
			Maxful.LOG.info("Benchmark result: avg {} fps, 1% low {} fps -> {}",
					String.format(Locale.ROOT, "%.3f", stats.avgFps()), String.format(Locale.ROOT, "%.3f", stats.low1Fps()), lastResult);
		} catch (Exception e) {
			Maxful.LOG.error("Could not write benchmark result", e);
		}
		if (quitAfter) mc.stop();
	}

	private static long gcCount() {
		long n = 0;
		for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionCount());
		return n;
	}

	private static long gcTime() {
		long n = 0;
		for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionTime());
		return n;
	}
}
