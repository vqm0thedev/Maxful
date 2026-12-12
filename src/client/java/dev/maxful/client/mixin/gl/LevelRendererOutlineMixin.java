package dev.maxful.client.mixin.gl;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.maxful.Maxful;
import dev.maxful.client.OutlineBufferActivity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererOutlineMixin {
	@Shadow @Final private RenderBuffers renderBuffers;
	@Shadow @Final private LevelRenderState levelRenderState;
	@Unique private static final boolean MAXFUL_CUSTOM_RENDERER = Maxful.isLoaded("iris") || Maxful.isLoaded("canvas");
	@Unique private boolean maxful$frameWithoutOutline;
	@Unique private GpuTexture maxful$blankOutlineColor;
	@Unique private GpuTexture maxful$blankOutlineDepth;

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void maxful$beginOutlineFrame(CallbackInfo ci) {
		maxful$frameWithoutOutline = false;
		OutlineBufferActivity activity = maxful$outlineActivity();
		if (activity.maxful$hasOutlineActivity()) maxful$forgetBlankOutline();
		activity.maxful$resetOutlineActivity();
	}

	@WrapOperation(method = "method_62214", at = @At(value = "INVOKE", target =
			"Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V"))
	private void maxful$clearOutlineTarget(CommandEncoder encoder, GpuTexture color, int rgba, GpuTexture depth,
			double clearDepth, Operation<Void> original) {
		var config = Maxful.config();
		boolean reusable = !MAXFUL_CUSTOM_RENDERER && config.skipRedundantFrameClears
				&& config.skipEmptyOutlineComposite && !levelRenderState.haveGlowingEntities
				&& rgba == 0 && clearDepth == 1.0;
		// Resizing or reloading replaces the attachments and requires a fresh clear.
		if (reusable && color == maxful$blankOutlineColor && depth == maxful$blankOutlineDepth) return;
		original.call(encoder, color, rgba, depth, clearDepth);
		if (reusable) {
			maxful$blankOutlineColor = color;
			maxful$blankOutlineDepth = depth;
		} else {
			maxful$forgetBlankOutline();
		}
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/state/LevelRenderState;reset()V"))
	private void maxful$recordOutlineFrame(CallbackInfo ci) {
		maxful$frameWithoutOutline = !levelRenderState.haveGlowingEntities;
		if (!maxful$frameWithoutOutline) maxful$forgetBlankOutline();
	}

	@Inject(method = "doEntityOutline", at = @At("HEAD"), cancellable = true)
	private void maxful$skipEmptyOutline(CallbackInfo ci) {
		if (maxful$frameWithoutOutline && Maxful.config().skipEmptyOutlineComposite
				&& !maxful$outlineActivity().maxful$hasOutlineActivity()) {
			ci.cancel();
		}
		maxful$frameWithoutOutline = false;
	}

	@Unique
	private OutlineBufferActivity maxful$outlineActivity() {
		return (OutlineBufferActivity) renderBuffers.outlineBufferSource();
	}

	@Unique
	private void maxful$forgetBlankOutline() {
		maxful$blankOutlineColor = null;
		maxful$blankOutlineDepth = null;
	}
}
