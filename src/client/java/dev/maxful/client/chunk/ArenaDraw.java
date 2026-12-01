package dev.maxful.client.chunk;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;

import java.util.function.BiConsumer;

/**
 * Wraps a chunk draw's uniform callback so the draw also carries its base vertex. RenderPass.Draw has no field for it;
 * the GlCommandEncoder mixin reads it back from here.
 */
public record ArenaDraw(int baseVertex, BiConsumer<GpuBufferSlice[], RenderPass.UniformUploader> delegate)
		implements BiConsumer<GpuBufferSlice[], RenderPass.UniformUploader> {
	@Override
	public void accept(GpuBufferSlice[] slices, RenderPass.UniformUploader uploader) {
		delegate.accept(slices, uploader);
	}
}
