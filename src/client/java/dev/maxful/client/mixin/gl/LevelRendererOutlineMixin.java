package dev.maxful.client.mixin.gl;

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
	@Unique private boolean maxful$frameWithoutOutline;

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void maxful$beginOutlineFrame(CallbackInfo ci) {
		maxful$frameWithoutOutline = false;
		maxful$outlineActivity().maxful$resetOutlineActivity();
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/state/LevelRenderState;reset()V"))
	private void maxful$recordOutlineFrame(CallbackInfo ci) {
		maxful$frameWithoutOutline = !levelRenderState.haveGlowingEntities;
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
}
