package dev.maxful.client.mixin.occlusion;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.maxful.client.chunk.GpuSectionCuller;
import dev.maxful.client.chunk.GroundVisibility;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import dev.maxful.client.mixin.cull.FrustumAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.injection.Redirect;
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
	@Shadow private double prevCamRotX;
	@Unique private final GroundVisibility maxful$ground = new GroundVisibility();
	@Unique private Frustum maxful$buffer;
	@Unique private Frustum maxful$view;
	@Unique private float maxful$lastScale;
	@Unique private boolean maxful$active;
	@Unique private boolean maxful$sections;
	@Unique private long maxful$drawTime;
	@Unique private Matrix4f maxful$projection;

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void maxful$frame(GraphicsResourceAllocator alloc, DeltaTracker delta, boolean renderOutline, Camera camera,
							  Matrix4f modelView, Matrix4f projection, Matrix4f cullingProjection, GpuBufferSlice fog,
							  Vector4f fogColor, boolean sky, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		boolean first = mc.options.getCameraType().isFirstPerson() && camera.entity() == mc.player
				&& mc.player != null && !mc.player.isSpectator() && mc.level != null
				&& ((LevelRenderer)(Object)this).getCapturedFrustum() == null && cullingProjection.m11() > 0;
		float scale = first ? cullingProjection.m11() : 0;
		if ((scale == 0) != (maxful$lastScale == 0) || Math.abs(scale - maxful$lastScale) > 0.02F) {
			prevCamRotX = Double.NaN;
			maxful$lastScale = scale;
		}
		maxful$view = maxful$buffer = null;
		if (first) {
			var pos = camera.position();
			double half = Math.atan(1.0 / scale);
			float ratio = (float)(Math.tan(half) / Math.tan(half + Math.min(Math.toRadians(10), (Math.PI / 2 - half) / 2)));
			Matrix4f wider = new Matrix4f(cullingProjection).scale(ratio, ratio, 1);
			maxful$buffer = new Frustum(modelView, wider);
			maxful$buffer.prepare(pos.x, pos.y, pos.z);
			maxful$view = new Frustum(modelView, projection);
			maxful$view.prepare(pos.x, pos.y, pos.z);
			maxful$ground.prepare(mc.level, pos, mc.player.getBlockY());
		}
		maxful$active = GpuSectionCuller.enabled() && Minecraft.getInstance().isWindowActive();
		if (maxful$active) {
			maxful$projection = projection;
		} else {
			GpuSectionCuller.stopTracking();
		}
	}

	// Only terrain preparation gets the wider frustum. Keep entity and particle tests unchanged.
	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;cullTerrain(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Z)V"), index = 1)
	private Frustum maxful$predict(Frustum original) {
		return maxful$buffer == null ? original : maxful$buffer;
	}

	@Inject(method = "prepareChunkRenders", at = @At("HEAD"))
	private void maxful$beginSections(Matrix4fc modelView, double x, double y, double z,
									 CallbackInfoReturnable<?> cir) {
		maxful$drawTime = Util.getMillis();
		maxful$sections = false;
		if (!maxful$active || !(modelView instanceof Matrix4f matrix)) return;
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		GpuSectionCuller.beginFrame(matrix, maxful$projection, x, y, z, target.width, target.height);
		maxful$sections = GpuSectionCuller.activeForSections();
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void maxful$levelChanged(ClientLevel level, CallbackInfo ci) {
		GroundVisibility.invalidate();
		GpuSectionCuller.stopTracking();
	}

	@Redirect(method = "prepareChunkRenders", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/util/Util;getMillis()J"))
	private long maxful$frameTime() {
		return maxful$drawTime;
	}

	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getSectionMesh()Lnet/minecraft/client/renderer/chunk/SectionMesh;"))
	private SectionMesh maxful$occlusion(SectionRenderDispatcher.RenderSection section, Operation<SectionMesh> original) {
		SectionMesh mesh = original.call(section);
		if (mesh == CompiledSectionMesh.UNCOMPILED || mesh == CompiledSectionMesh.EMPTY) return mesh;
		if (maxful$view != null) {
			BlockPos pos = section.getRenderOrigin();
			int x = pos.getX(), y = pos.getY(), z = pos.getZ();
			FrustumAccessor planes = (FrustumAccessor) maxful$view;
			if (planes.maxful$testBox(x - 1, y - 1, z - 1, x + 17, y + 17, z + 17) >= 0
					|| maxful$ground.hidden(pos)) return CompiledSectionMesh.EMPTY;
		}
		if (!maxful$sections) return mesh;
		BlockPos o = section.getRenderOrigin();
		return GpuSectionCuller.recordAndShouldHide(section.getSectionNode(), o.getX(), o.getY(), o.getZ())
				? CompiledSectionMesh.EMPTY : mesh;
	}
}
