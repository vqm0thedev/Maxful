package dev.maxful.client.chunk;

/** Added to SectionBuffers by mixin: the arena slice holding this layer's vertices, if any. */
public interface ArenaSectionBuffers {
	ChunkArena.Slice maxful$slice();

	void maxful$setSlice(ChunkArena.Slice slice);
}
