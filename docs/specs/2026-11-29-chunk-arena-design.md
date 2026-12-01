# Phase 3, step 1 — chunk vertex arena

## Why
Frame-phase recording showed the remaining stutter while chunks load sits in rendering and GPU waits. Vanilla gives
every chunk-section layer its own GPU vertex buffer: each upload of a new or grown mesh creates a buffer (driver
allocation), and drawing rebinds the vertex buffer for nearly every section.

## What
- `VertexArena` (pure Java, tested): first-fit free-list allocator in vertex units over fixed-size pages, with
  coalescing on free. No GL.
- `ChunkArena` (client): pages are 64 MB GPU buffers (usage VERTEX|COPY_DST, created once). A section-layer mesh is
  written into its slice with `CommandEncoder.writeToBuffer` — no buffer creation on the hot path.
- `SectionBuffers` gains (via mixin) an arena allocation; `close()` frees the slice instead of closing the shared page.
- Draws: `LevelRenderer.prepareChunkRenders` creates `RenderPass.Draw`s whose uniform consumer is an `ArenaDraw`
  carrying the base vertex; a mixin in `GlCommandEncoder.executeDrawMultiple` passes it to the existing
  `drawFromBuffers(baseVertex, …)` (→ `glDrawElementsBaseVertex`). Draws are sorted by page so the vertex buffer is
  bound once per page instead of once per section (vanilla's VertexArrayCache already skips same-buffer rebinds).
  Translucent order is preserved (no reordering for that layer).
- Translucent index buffers stay per-section (re-sorted often; indices are section-relative, so base vertex works).

## Fallbacks
Mesh larger than a page, arena full and page limit reached, or `chunkArena` option off → vanilla per-section buffer.
Never a crash; GL backend only (the mixins target the OpenGL classes 1.21.11 uses).

## Success
Same image as vanilla (screenshots), and burst 1% low / worst frame better than the current build in ABBA runs.
