package dev.maxful.client.mixin.occlusion;

import com.mojang.blaze3d.textures.GpuSampler;
import dev.maxful.client.chunk.GpuSectionCuller;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkSectionsToRender.class)
abstract class ChunkSectionsToRenderMixin {
	/** Opaque terrain is done and entities aren't drawn yet: the depth buffer holds terrain only. */
	@Inject(method = "renderGroup", at = @At("TAIL"))
	private void maxful$afterOpaque(ChunkSectionLayerGroup group, GpuSampler sampler, CallbackInfo ci) {
		if (group == ChunkSectionLayerGroup.OPAQUE && GpuSectionCuller.enabled()) GpuSectionCuller.afterOpaque(group.outputTarget());
	}
}
