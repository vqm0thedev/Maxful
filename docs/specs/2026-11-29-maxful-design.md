# Maxful — design

All-in-one performance mod for Minecraft Java 1.21.11 (Fabric).

## Intent / why

The user wants one mod with its own optimized logic for everything, instead of stacking Sodium, Lithium, FerriteCore, C2ME, Distant Horizons, etc. Every feature is toggleable from Mod Menu and enabled by default. It should also put the second GPU in the user's machine to work.

Target machine (the user's): Linux (CachyOS), 8 threads, 14 GB RAM (heavily used), hybrid laptop GPUs — NVIDIA RTX 2050 (dGPU) + AMD Radeon Vega (Cezanne iGPU). Java 27 is installed; the mod itself targets Java 21 (Minecraft 1.21.11's requirement).

## Goals

1. **A scriptable test instance** (built first, before any optimization):
   - Fabric Loom dev environment, `./gradlew runClient` / `runServer`.
   - Deterministic benchmark: fixed seed world generated on first run, fixed render distance, scripted camera path (fly-through + spin), N seconds, then quit.
   - Writes results to `run/maxful-bench/<timestamp>.json`: avg FPS, 1%/0.1% lows, frame-time percentiles, heap used / GC pauses, chunk build times, per-feature timers.
   - Every Maxful option can be set from the command line / a JSON file (`-Dmaxful.config=…`) so runs can A/B each feature: `vanilla` (all off) vs `all on` vs single-feature.
   - A local control channel (dev-only, bound to 127.0.0.1) to send commands to the running client: toggle features, teleport, set render distance, take screenshot, dump stats. Disabled in release builds.
2. **Phase 1 optimizations** (each a module, each toggleable):
   - *Debloat*: disable telemetry, Realms checks/news, chat reporting/profile-key fetching, narrator init, unused startup work; faster startup.
   - *Entity & block-entity culling*: skip rendering what's occluded or out of range (configurable distances).
   - *Block-entity hybrid rendering*: static block entities (signs, chests at rest, banners, beds, skulls…) baked into cached meshes and drawn in batches; switch to the normal dynamic path only while animating (chest opening, etc.).
   - *Memory*: deduplicate block-state / model / property data, intern repeated strings, shrink caches; measured with the benchmark heap stats.
   - *JVM helper*: detect current JVM flags/GC/heap and show recommended launcher flags in the config screen (a mod cannot change flags after launch).
   - *Config*: one config file + Mod Menu screen (Cloth Config or YACL), all defaults on, per-feature description and safe fallbacks.
3. **GPU compute backend** (foundation in phase 1, used by later phases):
   - Abstraction `ComputeBackend` with implementations: `Cpu` (multithreaded fallback, always available), `GlCompute` (OpenGL 4.3 compute shaders on the rendering GPU), `VulkanSecondary` (LWJGL Vulkan compute on a second physical device, e.g. the Vega iGPU).
   - Device detection at startup; config chooses `auto | cpu | primary | secondary`. Auto picks the secondary GPU if present and the job benchmarks faster there.
   - First real workloads: frustum/occlusion culling tests for entities/block entities (phase 1), light propagation (phase 2), LOD mesh generation (phase 4).
   - Results come back asynchronously; the game never waits on the compute backend on the render thread — it uses last-frame results or falls back to CPU.

## Success bar

The user wants Maxful to be better than Sodium/Iris and friends. The benchmark therefore has a `sodium` comparison profile (same world/path with Sodium installed instead of Maxful). Each phase reports Maxful vs vanilla vs Sodium; the long-term target (after phase 3's chunk renderer) is beating Sodium on avg FPS and 1% lows on the user's machine. Phase 1 alone will not beat Sodium on chunk rendering — that is expected.

## Later phases (planned, not built now)

- Phase 2: own lighting engine ("scalable lux" — exact meaning to be defined with the user), GPU-computable.
- Phase 3: own chunk renderer (meshing, batching, texture/atlas handling, better culling).
- Phase 4: LOD for distant terrain.
- Phase 5: networking (packet batching, compression tuning), more threading where safe (chunk gen/IO, lighting, meshing — not game logic ticks).

## Non-goals

- OpenGL→Vulkan translator for other mods; Vulkan as the game's renderer.
- Second GPU rendering frames or doing frame generation (not reachable from OpenGL inside a mod). It does compute only.
- Multithreading entity/block/redstone ticking (breaks determinism and other mods).
- Compatibility with Sodium/Iris etc. in phase 1: Maxful detects them and disables its overlapping modules instead of fighting them.

## Anti-goals

- Anything that changes vanilla gameplay behaviour (redstone timing, mob AI outcomes, world gen output).
- A feature that is on by default but slower than vanilla in the benchmark — such features ship off by default until fixed.
- Crashing when a GPU/Vulkan isn't available: always fall back to CPU.

## Constraints

- Fabric Loader + Fabric API for 1.21.11, Mixins, Java 21 bytecode, Gradle + Loom.
- Mod Menu integration is optional at runtime (soft dependency).
- LWJGL Vulkan bindings: Minecraft ships LWJGL core/OpenGL; Vulkan module must be bundled (jar-in-jar) for the secondary-GPU backend.
- Mod id `maxful`, name "Maxful" (from the project folder — rename freely).

## Approaches considered

1. **Phased, module-by-module (chosen by the user).** Self-contained wins first, each measured against vanilla; big rewrites later.
2. Chunk renderer rewrite first — biggest FPS win but months before anything usable.
3. Shallow version of everything at once — all features visible, none good.

## Builder's calls

- Exact Fabric/Loom/Fabric API/Mod Menu versions (latest for 1.21.11).
- Config library (Cloth Config vs YACL), package layout, mixin targets.
- Benchmark world seed and camera path.
- How the control channel is implemented (simple line-based TCP is fine).
