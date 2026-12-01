package dev.maxful.client.mixin.occlusion;

import dev.maxful.client.chunk.GpuSectionCuller;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class RenderSectionOcclusionMixin {
	@Inject(method = "setSectionMesh", at = @At("RETURN"))
	private void maxful$meshChanged(SectionMesh mesh, CallbackInfo ci) {
		GpuSectionCuller.terrainChanged();
	}

	@Inject(method = "reset", at = @At("RETURN"))
	private void maxful$meshRemoved(CallbackInfo ci) {
		GpuSectionCuller.terrainChanged();
	}
}
