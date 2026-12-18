package dev.maxful.client.mixin.occlusion;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.maxful.client.chunk.GpuSectionCuller;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
abstract class LevelRendererOcclusionMixin {
	@Unique private boolean maxful$active;
	@Unique private boolean maxful$sections;
	@Unique private Matrix4f maxful$projection;

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void maxful$frame(GraphicsResourceAllocator alloc, DeltaTracker delta, boolean renderOutline, Camera camera,
							  Matrix4f modelView, Matrix4f projection, Matrix4f cullingProjection, GpuBufferSlice fog,
							  Vector4f fogColor, boolean sky, CallbackInfo ci) {
		maxful$active = GpuSectionCuller.enabled() && Minecraft.getInstance().isWindowActive();
		if (maxful$active) {
			maxful$projection = projection;
		} else {
			GpuSectionCuller.stopTracking();
		}
	}

	@Inject(method = "prepareChunkRenders", at = @At("HEAD"))
	private void maxful$beginSections(Matrix4fc modelView, double x, double y, double z,
									 CallbackInfoReturnable<?> cir) {
		maxful$sections = false;
		if (!maxful$active || !(modelView instanceof Matrix4f matrix)) return;
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		GpuSectionCuller.beginFrame(matrix, maxful$projection, x, y, z, target.width, target.height);
		maxful$sections = GpuSectionCuller.activeForSections();
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void maxful$levelChanged(ClientLevel level, CallbackInfo ci) {
		GpuSectionCuller.stopTracking();
	}

	/** Every section vanilla is about to draw is recorded for this frame's GPU test; ones proven hidden get no draws. */
	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getSectionMesh()Lnet/minecraft/client/renderer/chunk/SectionMesh;"))
	private SectionMesh maxful$occlusion(SectionRenderDispatcher.RenderSection section, Operation<SectionMesh> original) {
		SectionMesh mesh = original.call(section);
		if (!maxful$sections || mesh == CompiledSectionMesh.UNCOMPILED || mesh == CompiledSectionMesh.EMPTY) return mesh;
		BlockPos o = section.getRenderOrigin();
		return GpuSectionCuller.recordAndShouldHide(section.getSectionNode(), o.getX(), o.getY(), o.getZ())
				? CompiledSectionMesh.EMPTY : mesh;
	}
}
