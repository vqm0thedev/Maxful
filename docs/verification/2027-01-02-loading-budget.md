World-entry hitch investigation

The per-frame synchronous rebuild limit exempted all player-marked sections, allowing a burst of edits to bypass the limit. The limit now applies to every rebuild after the time budget is spent; excess jobs use Minecraft's existing asynchronous queue. An individual rebuild remains indivisible and may overrun the soft limit.

Mesh disposal formerly drained the entire queue each frame, regardless of the upload deadline. Disposal now shares that deadline with uploads, with at least one job from each queue per frame to guarantee progress. Disposal goes first so old meshes cannot be starved by uploads. Full dispatcher disposal and disabled budgets retain vanilla full-drain behavior.

Deterministic regression: 1,000 queued jobs at a simulated 400 microseconds each, with a 1,000 microsecond budget, execute 3 jobs (1,200 microseconds) on the first frame rather than draining 1,000 (400,000 microseconds). Subsequent drains preserve every job and its order. This validates scheduling bounds, not actual GPU performance or FPS.

Session reporting now watches the frame heartbeat, including loading-screen frames. A gap of five seconds captures the client thread stack in logs/maxful-session.txt and latest.log, even if gameplay ticks have not started.

Offline build and all 47 tests pass. No shader FPS improvement or resolution of the reported freeze has yet been established in the user's full mod setup.

Temurin 25.0.4.1 experiments (RTX 2050, 2560×1440, isolated mod set, 12 render/simulation chunks):

- Moving End scene: motion blur enabled 281.0 average FPS / 117.3 FPS 1% low; disabled 316.9 / 181.6. Single runs, no repeat: not an established speedup. Production preference unchanged.
- Crowded overworld fixture at (-33.5, 38.6, -33.5), yaw -45, pitch 7: standard cube transforms 48.773 / 27.626; cached shared-corner transforms 48.330 / 27.886. Reverted the model optimization: no improvement. An intermediate 35.600 / 15.759 sample overlapped build/test activity and was discarded.
- Geometry-equivalence tests for the discarded experiment passed for rotated, scaled, and mirrored models; they were removed with the discarded implementation.
- A separate 854×480 Sodium smoke run loaded a world and completed at 636.3 / 155.2; this checks startup compatibility, not the vanilla terrain budget mixin. Native-resolution Maxful runs without Sodium also entered the world and completed.

These scenes do not reproduce the user's full OneClient multiplayer setup or prove the reported freeze fixed. No 50–100 FPS gain is claimed. Other installed mods and gameplay options were left unchanged.
