# Changelog

## 0.1.12 — 2027-01-02

### Changed
- Batch entity-model vertex writes to reduce CPU work while preserving vertex data. The Performance menu includes a toggle; custom renderers retain their existing paths.

### Fixed
- Restore closed-chest baking by using the correct block-atlas ID. Atlas lookup errors previously forced chests into the per-frame renderer.
- Apply the synchronous chunk rebuild budget to bursts of player-marked updates, and budget old mesh disposal alongside uploads.
- Track loading-screen frames in freeze diagnostics, including before gameplay ticks begin.

### Validation
- Built and tested on Temurin 25; 48 automated tests pass, including native vertex-output comparisons with vanilla.
- At 2560×1440 in a synthetic crowded scene, bulk writes averaged 56.9 → 64.1 FPS with chest baking unavailable. Separately, restored chest baking averaged 64.8 → 157.8 FPS with bulk writes held off. These gains are scene-dependent and are not additive or guarantees for multiplayer or shaders.
- See [the FPS measurements](docs/verification/2027-01-02-fps.md) for individual runs and limitations.
