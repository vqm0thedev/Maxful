package dev.maxful.client.mixin.arena;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.maxful.client.chunk.ArenaDraw;
import dev.maxful.client.chunk.ArenaSectionBuffers;
import dev.maxful.client.chunk.ChunkArena;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BiConsumer;

@Mixin(LevelRenderer.class)
abstract class LevelRendererArenaMixin {
	/** Chunk draws for arena-backed sections carry their base vertex inside the uniform callback. */
	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "NEW", target = "com/mojang/blaze3d/systems/RenderPass$Draw"))
	private RenderPass.Draw<GpuBufferSlice[]> maxful$arenaDraw(int slot, GpuBuffer vertexBuffer, GpuBuffer indexBuffer,
			VertexFormat.IndexType indexType, int firstIndex, int indexCount,
			BiConsumer<GpuBufferSlice[], RenderPass.UniformUploader> uniforms,
			Operation<RenderPass.Draw<GpuBufferSlice[]>> original, @Local SectionBuffers sectionBuffers) {
		ChunkArena.Slice slice = ((ArenaSectionBuffers) (Object) sectionBuffers).maxful$slice();
		if (slice != null) uniforms = new ArenaDraw(slice.baseVertex(), uniforms);
		return original.call(slot, vertexBuffer, indexBuffer, indexType, firstIndex, indexCount, uniforms);
	}
}
