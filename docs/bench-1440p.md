# 300 FPS at 2560×1440

The target is at least 300 average FPS in each dimension at native 2560×1440, or an average frame
budget of 3.33 ms. Record 1% lows alongside each average to show frame pacing.

## Reproduce the fixed views

Use the same graphics options and mods for every run. The local benchmark creates a world from seed
`8675309` with a view distance and simulation distance of 12 chunks. The renderer rejects a sample
if its main framebuffer differs from the requested resolution.

```bash
export BENCH_RUN_DIR=run/perf-1440 BENCH_WINDOW=2560x1440 MIN_FPS=300
BENCH_VIEW=minecraft:overworld,2310,190,-1190,180,8 ./bench.sh all 30
BENCH_VIEW=minecraft:overworld,15.5,-27,27.5,90,0 ./bench.sh all 30
BENCH_VIEW=minecraft:the_nether,-64,64,256,180,0 ./bench.sh all 30
BENCH_VIEW=minecraft:the_end,75,75,0,90,0 ./bench.sh all 30
```

`BENCH_VIEW` takes the dimension ID, player coordinates, yaw, and pitch. The camera stays fixed so
the same terrain is visible across runs. Use `SHOTS=1` to inspect the scene. For a moving camera with
the same resolution guard, use `PATHMODE=ground` or `PATHMODE=base`. The dense chest-hall baseline
used the latter with the dedicated server fixture.

## Baseline

Minecraft 1.21.11, Sodium 0.8.14, RTX 2050, native 2560×1440, 12 chunks, and RGSS texture filtering.

| Scene | Run | Average FPS | 1% low FPS |
|---|---:|---:|---:|
| Overworld chest hall, camera sweep | 18 s | 133.2 | 9.0 |
| Overworld mountain view | 15 s | 174.7 | 26.4 |
| Nether basalt cavern | 12 s | 205.4 | 43.2 |
| End island and obsidian towers | 12 s | 255.0 | 55.7 |

The chest hall and mountain runs recorded JFR profiles. Chest-hall samples concentrated in entity
model rendering, with pigs among the most frequently sampled entities. The mountain had a median
GPU render time of about 0.8 ms and a median frame time of 4.4 ms after the first three seconds.
Terrain setup and presentation accounted for CPU time in that view.

## Empty outline compositing

Maxful skips blending the full-screen entity-outline texture on frames with no glowing entities or
outline buffer submissions. With the other settings held fixed, four 20-second End runs gave:

| Run order | Skip empty outline blend | Average FPS | 1% low FPS |
|---|---|---:|---:|
| 1 | Off | 275.4 | 71.7 |
| 2 | On | 294.6 | 112.6 |
| 3 | On | 296.5 | 119.7 |
| 4 | Off | 289.6 | 104.1 |

The mean of the two enabled runs was 295.6 FPS, versus 282.5 FPS for the two disabled runs.
Frame rates varied between runs, and the 300 FPS threshold remains unmet.

To repeat the disabled run, create a config containing `{"skipEmptyOutlineComposite":false}` and
pass its path as the third argument to `./bench.sh`.

## Redundant framebuffer clears

Maxful skips the initial framebuffer clear when the normal world frame will clear both attachments
again. The outline target can also reuse its cleared color and depth textures while the target stays
empty. The **Skip redundant frame clears** setting controls both changes.

The December 12 comparison used Sodium 0.8.14 and an RTX 2050 at native 2560×1440, with 12 chunks,
RGSS, and the same view in each pair. The benchmark held time and weather fixed, and used two
12-second samples per setting in the same client session. The surface and Nether views ran off/on/on/off.
The cave and End views used the reverse order.

| Scene | Average FPS off | Average FPS on | 1% low off | 1% low on |
|---|---:|---:|---:|---:|
| Overworld mountain and forest | 143.9 | 225.4 | 60.9 | 83.6 |
| Overworld deepslate cave | 208.5 | 193.5 | 75.6 | 69.3 |
| Nether basalt cavern | 166.2 | 230.1 | 59.4 | 75.1 |
| End island and obsidian towers | 161.9 | 162.6 | 32.3 | 53.4 |

Buffer-swap time varied widely. The first run after entering a scene was the slowest in the surface,
cave, and Nether comparisons. The paired averages include those runs and did not reach 300 FPS.
The surface render phase averaged 3.00 ms off and 2.57 ms on across the two run medians. In the cave it
averaged 2.84 ms off and 2.15 ms on, while longer buffer swaps lowered the enabled FPS average.
A separate pair with the cave already loaded measured 162.9 → 190.7 average FPS and 36.4 → 48.2 FPS
for the 1% low. The cave results varied between sessions. A live test in the cave also verified that
a glowing entity's outline appeared and cleared after the entity was removed.

To repeat with the optimization disabled, pass a config containing `{"skipRedundantFrameClears":false}`
as the third argument to `./bench.sh`.
