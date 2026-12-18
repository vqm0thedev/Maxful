# Maxful

Maxful is a performance mod for Minecraft **1.21.11** on Fabric. It can run entity occlusion checks
on a second GPU while Minecraft renders on your usual GPU. Its searchable Video Settings screen brings
Minecraft’s graphics controls and Maxful’s optimizations together.

## Install

1. Set up Minecraft 1.21.11 with Fabric Loader 0.20 or newer, Fabric API and [Resourceful Config](https://modrinth.com/mod/resourceful-config) for 1.21.11, and Java 21 or newer.
2. Download the latest `maxful-<version>.jar` and put it in the instance’s `mods` folder. [Latest GitHub release](https://github.com/vqm0thedev/Maxful/releases/latest)
3. Open **Options → Video Settings**. **Mod Menu → Maxful → Configure** and **OneConfig → Maxful** also open the Maxful editor when those menus are installed.

**General** and **Quality** contain settings such as render distance, simulation distance, frame rate,
particles, and texture filtering. **Chunks**, **Performance**, and **Advanced** contain Maxful’s chunk,
culling, and startup controls. Use the search field to find a setting across all sections.

## Motion blur and recording

Open **Video Settings → Quality → Motion blur** to adjust the strength from 0 to 1.
The default is **0.3**. Set it to **0** to disable the effect. Moving and turning
the camera blurs the world according to speed and depth. The HUD stays sharp.
The effect uses OpenGL compute shaders and skips Iris and Canvas installations.

**Performance → Recording preset → Apply** reduces render and simulation distances
and several graphics settings while keeping the current resolution. The
[RTX 2050 recording tests](docs/obs-1440p.md) predate motion blur.

## Startup and menus

Maxful includes NoobTrieu's [Reimagined Intro 4.0.0 for Fabric 1.21.11](https://modrinth.com/mod/reimagined-intro/version/ot64jWoj).
The title buttons sit in the center and turn toward the pointer as it moves to either side. The
multiplayer and world selection screens tilt their controls with the panel. Mouse input follows the
tilt. **Advanced** has controls for the floating menus, menu motion, and rounded buttons. FancyMenu
takes precedence on the title screen.

## Expired sessions

When Minecraft’s session service rejects the current session during a multiplayer join, Maxful opens
a recovery screen. Select **Sign in with Microsoft** to reauthenticate in-game using the included
[Auth Me](https://modrinth.com/mod/auth-me) integration. After sign-in, join the server again from the
multiplayer screen.

## How two-GPU culling works

Minecraft draws the world through OpenGL on the GPU selected by your launcher or operating system.
Maxful builds a compact grid of nearby solid blocks and collects the bounds of entities and block entities.
A worker sends this data to a Vulkan compute shader on the second GPU. The shader traces sight lines
through the grid and returns visibility results. Minecraft can then skip drawing hidden objects while the
results still match the current view and world.

On a hybrid laptop, for example, the NVIDIA GPU can render Minecraft while the AMD or Intel integrated
GPU checks visibility. Maxful chooses Vulkan devices using the OpenGL vendor, so both adapters may be
harder to distinguish when they come from the same vendor.

To use it, go to **Performance**, enable **Entity occlusion culling** and either **Entity culling** or
**Block entity culling**, and leave **Occlusion compute device** on **Auto**. Auto tries a suitable
second Vulkan GPU and falls back to the CPU if a device is unavailable or the GPU job fails. You can
also explicitly select **CPU**, **Second GPU**, or **Game GPU**. After joining a world, look for
`Compute backend:` in the instance’s `logs/latest.log` to see what Auto selected.

The separate **GPU chunk culling** option uses the game GPU’s terrain depth buffer. It and the shared
chunk memory arena are experimental and off by default.

## What Maxful optimizes

| Feature | What it does |
|---|---|
| Entity and block-entity culling | Skips drawing faraway or occluded objects. A chest-specific check also skips chests outside the camera view. |
| Chest rendering | Bakes closed vanilla chests into the chunk mesh and switches to the animated renderer as the lid moves. Uses the vanilla terrain renderer. |
| Chunk uploads and draw setup | Spreads mesh uploads across frames, skips OpenGL error round trips, and reuses draw setup data when preparing vanilla terrain. These options target frame-time spikes while chunks load. |
| Model memory and texture uploads | Shares identical block-model data and batches uploads of static sprites during resource loading. |
| Particle culling | Checks visibility for large batches of particles on a worker thread. |
| Crowds and particles | Optional player and particle render distances reduce what the client draws in crowded areas. |
| Lighting updates | Drops duplicate section redraw requests within a client light-update batch. |
| Startup | Defers narrator initialization when narration is off and can skip telemetry and background Realms notification checks. |
| JVM guidance | Checks heap size and garbage collector flags and shows advice in the **Advanced** tab. |

Maxful stores its options in `config/maxful.json`. Benchmarks include the hardware, test conditions, and
frame-time measurements. [Benchmark results](docs/bench-2026-11-29.md)

## Crash diagnostics

If the client exits before completing shutdown, the next launch of the same instance saves the last
Maxful session snapshot to `crash-reports/maxful-interrupted-*.txt`. It records the last client tick,
minimized state, Java version, and heap usage. For a stack trace or the cause of the exit, check any
Minecraft crash report, the launcher output, the previous log under `logs/`, and any JVM fatal-error
log (`hs_err_pid*.log`). A forced close can also produce a session snapshot.

## Multiplayer privacy and latency

The sign editor keeps literal text and explicit fallback text from multiplayer servers. This prevents
locally resolved translations or key bindings from being included in sign edit replies. In Advanced, **Refuse server custom packets** defaults to on. It blocks incoming mod channels
and channel registration during multiplayer configuration and play. Disable it and reconnect for
voice chat or servers that require mod handshakes. It leaves local worlds, outgoing traffic and
protocol translation alone. Servers may still identify ViaFabricPlus.

Turn off **Advanced → Custom title screen** for vanilla main menu buttons and background without changing other menus.
If client ticks stop for five seconds, check `logs/latest.log` for the sampled client stack.

Minecraft already handles socket I/O on Netty threads and uses TCP_NODELAY. A Minecraft connection
uses the route selected by the operating system. Combining Ethernet and Wi‑Fi for one connection
requires multipath support at the other endpoint or a compatible relay. Connection latency depends on
server location, routing, and congestion.

## Distant terrain and LOD

Level of detail (LOD) uses simpler meshes for distant terrain so the game can draw a wider view with
less geometry. Distant-terrain LOD is planned for Maxful. The current release uses the regular terrain
mesh within Minecraft’s render distance. Its chunk optimizations focus on preparing, uploading, and
culling those meshes. [Design notes](docs/specs/2026-11-29-maxful-design.md)

## Updates

- **Players** can download a new JAR from Releases and replace the previous Maxful JAR in their instance’s `mods` folder. Release notes describe the changes for each version. [Releases](https://github.com/vqm0thedev/Maxful/releases)
- **Source builds** can update with `git pull --ff-only` from a cloned repository, then run `./gradlew build`.
- **Development builds** are available as a JAR artifact after each successful push to `main`. Open the run and download its artifact while signed in to GitHub. [Builds](https://github.com/vqm0thedev/Maxful/actions/workflows/build.yml)

To publish a version, update `version` in `gradle.properties`, push the commit, and push a Git tag
matching that version, such as `v0.1.2`. GitHub Actions builds and tests the tag, then attaches the JAR
to its release.

## Build

```bash
./gradlew build
```

The jar is `build/libs/maxful-<version>.jar`. Needs Fabric Loader ≥ 0.20 and Fabric API.

## Test instance (dev)

```bash
./bench.sh vanilla 60   # every Maxful feature off
./bench.sh all 60       # defaults
PATHMODE=ground ./bench.sh all   # low flight over hills instead of the high circle
SHOTS=1 ./bench.sh all           # also save screenshots at 8, 16 and 24 s
SERVER=127.0.0.1:25579 PATHMODE=ground BENCH_WINDOW=1280x720 MIN_FPS=300 ./bench.sh all 30
```

Each run opens Minecraft, creates or loads the `maxful-bench` world (seed 8675309, chest field + pig herd in a cave,
ring of chests in the sky), flies a fixed camera path and writes `run/maxful-bench/<profile>-<time>.json`
(avg FPS, 1%/0.1% lows, frame-time percentiles, GC, culling stats). On hybrid-GPU Linux laptops the script puts
the game on the NVIDIA GPU so the iGPU is free for Maxful.

The 300 FPS target uses separate native 2560×1440 runs for the Overworld, Nether, and End.
[1440p benchmark procedure and results](docs/bench-1440p.md)

For the dedicated-server benchmark, copy the benchmark world into a separate Minecraft 1.21.11 server bound to localhost. The dev client uses a fresh offline player name for each run. Use a view distance of 12 and creative flight or spectator mode. Set the world spawn within eight blocks of `(-20, 68, -60)` for `ground` or `still`, and `(48, 110, 0)` for `sky`. Run `./bench.sh vanilla 30` with the same environment and without `MIN_FPS` to get a baseline. The result records the actual framebuffer size, effective view distance, average FPS, and 1% lows.

Use `PATHMODE=still SHOTS=1 BENCH_WINDOW=1279x719` with both `./bench.sh all 12` and `./bench.sh all 12 bench/configs/gpu-cull.json` to compare the same stationary view with GPU culling off and on. On Linux with EGL and OpenGL development headers, the shader regression test checks odd-sized mip edges with an actual compute dispatch.

```bash
mkdir -p build/bench
cc -std=c11 -O2 bench/test-hiz.c -o build/bench/test-hiz $(pkg-config --cflags --libs egl gl)
EGL_PLATFORM=surfaceless build/bench/test-hiz
```

Drive a running dev client (started with `./gradlew runBench -PbenchSeconds=0` or `runClient`):

```bash
./mx stats                      # fps, heap, culling counts, compute backend
./mx set entityCullDistance 48  # change any option live
./mx profile vanilla            # all features off (profile all = defaults)
./mx tp 0 110 0 -90 20          # x y z [yaw pitch]
./mx screenshot name            # run/screenshots/name.png
./mx lid 57 105 2 1             # open/close a chest lid client-side
./mx cmd time set night         # run a server command
./mx gui                        # open the Maxful config screen
./mx bench 60                   # sample your current view outside the benchmark world
./mx quit
```

The control channel only exists when the game is started with `-Dmaxful.control=true` and only listens on 127.0.0.1.

## Layout

- `src/main` — logic with no Minecraft rendering dependency: config, frame stats, command parser, occupancy grid + raycaster, compute backends (CPU, Vulkan), memory interner, JVM advisor. Unit tested (`./gradlew test`).
- `src/main/shaders/cull.comp` — the GPU version of the raycaster (`glslc` rebuilds `cull.spv` via `./gradlew compileShaders`).
- `src/client` — hooks into the game (mixins), benchmark runner, control channel, config screen, chest baker.
- `docs/` — design and plan.

## License

Maxful is licensed under the MIT License. [License text](LICENSE)
