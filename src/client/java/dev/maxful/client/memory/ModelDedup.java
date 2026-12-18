package dev.maxful.client.memory;

import dev.maxful.memory.Dedup;
import org.joml.Vector3fc;

public final class ModelDedup {
	/** Quad corner positions. JOML Vector3f equals/hashCode compare values. */
	public static final Dedup<Vector3fc> POSITIONS = new Dedup<>(65536);
	/** Bytes per Vector3f object on a 64-bit JVM with compressed oops (12 header + 3×4 floats, padded). */
	public static final int VECTOR_BYTES = 24;

	private ModelDedup() {}

	public static long savedBytes() {
		return (POSITIONS.requests() - POSITIONS.unique()) * VECTOR_BYTES;
	}
}
