package dev.maxful.client.mixin.arena;

import com.mojang.blaze3d.buffers.GpuBuffer;
import dev.maxful.client.chunk.ArenaSectionBuffers;
import dev.maxful.client.chunk.ChunkArena;
import net.minecraft.client.renderer.chunk.SectionBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionBuffers.class)
abstract class SectionBuffersMixin implements ArenaSectionBuffers {
	@Shadow private GpuBuffer indexBuffer;
	@Unique private ChunkArena.Slice maxful$slice;
	@Unique private boolean maxful$released;

	@Override public ChunkArena.Slice maxful$slice() { return maxful$slice; }

	@Override public void maxful$setSlice(ChunkArena.Slice slice) { maxful$slice = slice; maxful$released = false; }

	/** The vertex buffer is a shared arena page: free the slice, never close the page. */
	@Inject(method = "close", at = @At("HEAD"), cancellable = true)
	private void maxful$close(CallbackInfo ci) {
		// A repeated close must never fall through to vanilla and delete the shared page.
		if (maxful$released) {
			ci.cancel();
			return;
		}
		if (maxful$slice == null) return;
		maxful$released = true;
		ChunkArena.free(maxful$slice);
		maxful$slice = null;
		if (indexBuffer != null) indexBuffer.close();
		ci.cancel();
	}
}
