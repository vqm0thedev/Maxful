# Maxful Phase 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Fabric 1.21.11 mod "Maxful" with a scriptable benchmark/test instance, a Mod Menu config, phase-1 optimizations (debloat, occlusion/distance culling, block-entity hybrid rendering, memory dedup, JVM helper) and a compute backend that can run culling on a second GPU via Vulkan.

**Architecture:** Pure-Java logic (config, stats, command parsing, occupancy grid + DDA raycasts, compute backends) lives in plain classes with JUnit tests; Minecraft is touched only through thin mixins and client hooks that call into that logic. Every mixin checks a `MaxfulConfig` flag so `profile=vanilla` is byte-for-byte vanilla behaviour.

**Tech Stack:** Gradle 9.8.2 wrapper, Loom `net.fabricmc.fabric-loom-remap` 1.19-SNAPSHOT, official Mojang mappings, Fabric Loader 0.20.1, Fabric API 0.141.6+1.21.11, Mod Menu 17.0.1 (compile-only), LWJGL Vulkan (jar-in-jar, same LWJGL version Minecraft ships), JUnit 5, glslc for SPIR-V.

**Spec:** `docs/specs/2026-11-29-maxful-design.md`

## Global Constraints

- Minecraft 1.21.11 only; Java 21 bytecode (`options.release = 21`).
- Mod id `maxful`, package `dev.maxful`, client code in `src/client`, common in `src/main`.
- All features enabled by default; any feature slower than vanilla in the benchmark ships disabled.
- No gameplay behaviour change (ticking, redstone, AI, worldgen untouched).
- Vulkan/GPU missing → CPU fallback, never a crash.
- Control channel binds 127.0.0.1 only and is on only with `-Dmaxful.control=true`.
- Mod Menu is optional at runtime.

## Review Focus

1. Config file missing, corrupt, or from an older version → defaults load, bad file is backed up as `maxful.json.bad`, game starts.
2. Machine with only one GPU / no Vulkan loader → backend `auto` resolves to `cpu`, log line says why.
3. Entity standing in a 1-block gap or player camera inside a block → never culled wrongly (camera-inside-opaque counts as not occluded).
4. Chest/sign opened, edited, or broken while baked → static mesh disappears and dynamic render takes over the same frame the section rebuild lands; no doubled chest.
5. Sodium present → overlapping modules (block-entity baking) auto-disable with a log line.

---

### Task 1: Project scaffold

**Files:** `settings.gradle`, `build.gradle`, `gradle.properties`, `gradle/wrapper/*`, `src/main/resources/fabric.mod.json`, `src/main/resources/maxful.mixins.json`, `src/client/resources/maxful.client.mixins.json`, `src/main/java/dev/maxful/Maxful.java`, `src/client/java/dev/maxful/client/MaxfulClient.java`, `.gitignore`

- [ ] `git init`, generate wrapper (`gradle wrapper --gradle-version 9.8.2`).
- [ ] Build files from the Fabric example mod template with the versions above; JUnit 5 on `test`.
- [ ] `./gradlew build` → BUILD SUCCESSFUL; `./gradlew genSources` so mixin targets can be read.
- [ ] Commit.

### Task 2: Config

**Files:** `src/main/java/dev/maxful/config/MaxfulConfig.java`, `ConfigIO.java`, test `src/test/java/dev/maxful/config/ConfigIOTest.java`

**Produces:** `MaxfulConfig` (public mutable fields, all `true` / sensible defaults): `debloat`, `entityCulling`, `blockEntityCulling`, `occlusionCulling`, `entityCullDistance=96`, `blockEntityCullDistance=64`, `blockEntityBaking`, `memoryDedup`, `computeBackend="auto"` (`auto|cpu|secondary`). `ConfigIO.load(Path file, Properties sys) -> MaxfulConfig`, `ConfigIO.save(Path, MaxfulConfig)`, `MaxfulConfig.applyProfile(String)` (`vanilla` = all booleans false), `MaxfulConfig.set(String key, String value) -> boolean`. Static access `Maxful.config()`.

- [ ] Tests: missing file → defaults and file written; corrupt JSON → defaults + `.bad` backup; `maxful.profile=vanilla` → all flags false; `-Dmaxful.config=<path>` overrides; `set("entityCullDistance","32")` works, unknown key returns false.
- [ ] Implement with Gson (shipped with Minecraft), reflection over public fields for `set`.
- [ ] Tests pass, commit.

### Task 3: Benchmark stats + control commands

**Files:** `src/main/java/dev/maxful/bench/FrameStats.java`, `src/main/java/dev/maxful/control/Command.java`, `CommandParser.java`; tests for both.

**Produces:** `FrameStats.record(long frameNanos)`, `avgFps()`, `low1Fps()` (avg FPS of worst 1% frames), `low01Fps()`, `percentileMs(double p)`, `toJson() -> JsonObject`. `CommandParser.parse(String line) -> Command` (record `Command(String name, List<String> args)`, throws `IllegalArgumentException` on empty / unknown). Commands: `set`, `get`, `tp`, `rd`, `screenshot`, `stats`, `bench`, `quit`, `profile`.

- [ ] Tests: frame times [10ms×99, 100ms×1] → avg≈91.7 fps, 1% low = 10 fps; parse `"set entityCulling false"`; unknown command throws.
- [ ] Implement, pass, commit.

### Task 4: Test instance (client hooks)

**Files:** `src/client/java/dev/maxful/client/bench/BenchRunner.java`, `CameraPath.java`, `src/client/java/dev/maxful/client/control/ControlServer.java`, `src/client/java/dev/maxful/client/mixin/MinecraftFrameMixin.java`, `build.gradle` (run config `bench`)

- [ ] `ControlServer` (port `-Dmaxful.controlPort`, default 25599): daemon thread, line protocol, executes on client thread via `Minecraft.execute`, replies one line (`ok …` / `err …`).
- [ ] `BenchRunner`: with `-Dmaxful.bench=<seconds>`, on title screen create-or-open world `maxful-bench` (seed `8675309`, creative, peaceful, cheats on, daylight/weather locked), render distance 16, wait until chunk-build queue empty, fly `CameraPath` (straight 400-block flight at y=110 then 360° spin), record frames into `FrameStats`, write `run/maxful-bench/<profile>-<timestamp>.json` with stats + heap/GC + config, then quit.
- [ ] Loom run config `runBench` = runClient with `-Dmaxful.bench=60 -Dmaxful.control=true`.
- [ ] Verify: `./gradlew runBench` produces a JSON file; `echo stats | nc 127.0.0.1 25599` answers. Commit.

### Task 5: Mod Menu config screen + JVM helper

**Files:** `src/client/java/dev/maxful/client/gui/MaxfulConfigScreen.java`, `ModMenuIntegration.java`, `src/main/java/dev/maxful/jvm/JvmAdvisor.java` + test

**Produces:** `JvmAdvisor.advise(List<String> inputArgs, long maxHeap, int cpus, long totalRam) -> List<String>` advice lines (e.g. missing `-XX:+UseZGC`/G1 tuning, heap > half RAM, heap < 2 GB).

- [ ] Test advisor: `-Xmx12G` on 14 GB → warns heap too big; no GC flag → recommends `-XX:+UseZGC -XX:+ZGenerational`… (Java 21+: ZGC generational is default on 23+, so recommend `-XX:+UseZGC` only).
- [ ] Screen built from vanilla widgets (no config lib): toggle per boolean, slider per distance, cycle for backend, JVM advice text, Save/Cancel. Mod Menu `modmenu` entrypoint.
- [ ] Verify in client via screenshot command. Commit.

### Task 6: Debloat

**Files:** `src/client/java/dev/maxful/client/mixin/debloat/*.java`

- [ ] Read decompiled 1.21.11 sources, pick targets: telemetry sender creation, Realms availability/news/notification fetches, profile key-pair fetch, narrator native init (only when narrator off in options), chat-reporting context. Each mixin returns early only when `debloat` is on.
- [ ] Verify: client starts, singleplayer works, log shows no Realms/telemetry requests; startup time recorded before/after. Commit.

### Task 7: Occupancy grid + culling

**Files:** `src/main/java/dev/maxful/cull/OccupancyGrid.java`, `Raycaster.java`, tests; `src/client/java/dev/maxful/client/cull/CullingWorker.java`, mixins on entity render dispatcher and block-entity render dispatcher.

**Produces:** `OccupancyGrid(int size=128)` bitset centred at `originX/Y/Z`, `set(x,y,z,boolean)`, `opaque(x,y,z)`; `Raycaster.visible(OccupancyGrid g, double cx,cy,cz, AABB-like double[6]) -> boolean` (3D DDA to box corners + centre; any clear ray → visible; outside grid → visible; camera inside opaque → visible). `CullTarget` list in, `BitSet` out.

- [ ] Tests: wall between camera and box → invisible; gap in wall aligned → visible; camera in block → visible; box outside grid → visible.
- [ ] `CullingWorker`: background thread, rebuilds grid around camera from loaded chunk sections (`BlockState.canOcclude()`), each tick runs the compute backend over all entity/BE targets, publishes results; render-thread mixins skip entities/BEs that are beyond distance or marked hidden (results ≤2 ticks old, else render).
- [ ] Benchmark A/B. Commit.

### Task 8: Compute backend

**Files:** `src/main/java/dev/maxful/compute/ComputeBackend.java`, `CpuBackend.java`, `VulkanBackend.java`, `ComputeBackends.java`, `src/main/resources/assets/maxful/shaders/cull.comp` + prebuilt `cull.spv`, test `ComputeBackendTest.java`

**Produces:** `interface ComputeBackend extends AutoCloseable { String name(); BitSet cull(OccupancyGrid g, double[] camera, double[] boxes /*6 per target*/); }`. `ComputeBackends.select(String mode) -> ComputeBackend` (`auto` prefers a Vulkan device that is *not* the one driving OpenGL — matched by vendor vs `GL_VENDOR` — else CPU).

- [ ] Test: CPU and Vulkan backends return identical BitSets on a random 128³ grid with 2,000 boxes (Vulkan test skipped when no device).
- [ ] `cull.comp`: one invocation per box, same DDA as `Raycaster`, grid as `uint[]` SSBO. Gradle task `compileShaders` runs `glslc` if present; `.spv` committed.
- [ ] Vulkan: LWJGL instance/device/queue/compute pipeline, host-visible buffers (cheap on iGPU), fence wait on the worker thread only.
- [ ] Benchmark CPU vs secondary per-batch time; `auto` keeps the faster one. Commit.

### Task 9: Block-entity hybrid rendering

**Files:** `src/client/java/dev/maxful/client/bake/*`, `src/client/resources/assets/minecraft/atlases/blocks.json` (adds `entity/chest`, `entity/signs` to the block atlas), mixins in section compilation and chest render-shape.

- [ ] Closed chests (single/double/trapped/ender) are meshed into the chunk section from their `ModelPart` cuboids using block-atlas sprites; their BER is skipped while lid progress is 0. On open, mark section dirty and fall back to BER until closed again.
- [ ] Disable when Sodium is loaded.
- [ ] Verify visually (screenshot open/closed/double chest) and benchmark a 2,000-chest room. Commit.

### Task 10: Memory dedup

**Files:** `src/client/java/dev/maxful/client/mixin/memory/*`, `src/main/java/dev/maxful/memory/Dedup.java` + test

- [ ] `Dedup.intern(T)` weak-interner; apply to model quads' vertex arrays / identical `BakedQuad` data and `ResourceLocation` strings after resource reload.
- [ ] Benchmark heap-after-load before/after. Commit.

### Task 11: Final benchmark report

- [ ] `runBench` with `profile=vanilla` and `profile=all`; write `docs/bench/2026-11-29-phase1.md` with the numbers. Sodium comparison profile if Sodium jar present in `run/mods-sodium`.
