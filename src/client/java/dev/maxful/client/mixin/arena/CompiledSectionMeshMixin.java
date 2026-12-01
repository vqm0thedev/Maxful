package dev.maxful.client.mixin.arena;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import dev.maxful.client.chunk.ArenaSectionBuffers;
import dev.maxful.client.chunk.ChunkArena;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionBuffers;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.util.Map;

/**
 * Replaces the vertex half of uploadMeshLayer with an arena slice. The index-buffer half is vanilla's logic.
 * Once a layer lives in the arena, every later upload for it goes through here (vanilla would write into the page
 * at offset 0), so this handler owns the whole method whenever the arena is on or the layer already has a slice.
 */
@Mixin(CompiledSectionMesh.class)
abstract class CompiledSectionMeshMixin {
	@Shadow @Final private Map<ChunkSectionLayer, SectionBuffers> buffers;

	@Inject(method = "uploadMeshLayer", at = @At("HEAD"), cancellable = true)
	private void maxful$upload(ChunkSectionLayer layer, MeshData mesh, long sectionNode, CallbackInfo ci) {
		SectionBuffers existing = buffers.get(layer);
		ChunkArena.Slice old = existing == null ? null : ((ArenaSectionBuffers) (Object) existing).maxful$slice();
		if (old == null && !ChunkArena.enabled()) return; // pure vanilla
		ci.cancel();

		ByteBuffer vertices = mesh.vertexBuffer();
		CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
		GpuBuffer vertexBuffer;
		ChunkArena.Slice slice;
		if (old != null && ChunkArena.fits(old, vertices)) {
			ChunkArena.write(old, vertices);
			slice = old;
			vertexBuffer = old.page();
		} else {
			if (old != null) ChunkArena.free(old);
			slice = ChunkArena.enabled() ? ChunkArena.allocate(vertices) : null;
			if (slice != null) {
				vertexBuffer = slice.page();
				if (existing != null && old == null) existing.getVertexBuffer().close(); // was a vanilla own buffer
			} else if (existing != null && old == null && existing.getVertexBuffer().size() >= vertices.remaining()
					&& !existing.getVertexBuffer().isClosed()) {
				enc.writeToBuffer(existing.getVertexBuffer().slice(), vertices); // vanilla buffer, big enough
				vertexBuffer = existing.getVertexBuffer();
			} else {
				if (existing != null && old == null) existing.getVertexBuffer().close();
				vertexBuffer = RenderSystem.getDevice().createBuffer(() -> "Section vertex buffer - layer: " + layer.label()
						+ "; cords: " + SectionPos.x(sectionNode) + ", " + SectionPos.y(sectionNode) + ", " + SectionPos.z(sectionNode), 40, vertices);
			}
		}

		// index buffer: vanilla behaviour
		ByteBuffer indices = mesh.indexBuffer();
		GpuBuffer indexBuffer = existing == null ? null : existing.getIndexBuffer();
		if (indices != null) {
			if (indexBuffer != null && indexBuffer.size() >= indices.remaining()) {
				if (!indexBuffer.isClosed()) enc.writeToBuffer(indexBuffer.slice(), indices);
			} else {
				if (indexBuffer != null) indexBuffer.close();
				indexBuffer = RenderSystem.getDevice().createBuffer(() -> "Section index buffer - layer: " + layer.label()
						+ "; cords: " + SectionPos.x(sectionNode) + ", " + SectionPos.y(sectionNode) + ", " + SectionPos.z(sectionNode), 72, indices);
			}
		} else if (indexBuffer != null) {
			indexBuffer.close();
			indexBuffer = null;
		}

		SectionBuffers target = existing;
		if (target == null) {
			target = new SectionBuffers(vertexBuffer, indexBuffer, mesh.drawState().indexCount(), mesh.drawState().indexType());
			buffers.put(layer, target);
		} else {
			target.setVertexBuffer(vertexBuffer);
			target.setIndexBuffer(indexBuffer);
			target.setIndexCount(mesh.drawState().indexCount());
			target.setIndexType(mesh.drawState().indexType());
		}
		((ArenaSectionBuffers) (Object) target).maxful$setSlice(slice);
	}
}
