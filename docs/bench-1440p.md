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
