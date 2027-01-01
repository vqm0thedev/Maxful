package dev.maxful.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.maxful.ClientSessionReport;
import dev.maxful.Maxful;
import dev.maxful.client.bench.BenchRunner;
import dev.maxful.client.bench.FrameClock;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFrameMixin {
	@Unique private static final boolean MAXFUL_CUSTOM_RENDERER = Maxful.isLoaded("iris") || Maxful.isLoaded("canvas");

	@Inject(method = "runTick", at = @At("HEAD"))
	private void maxful$frame(boolean advance, CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		Window window = mc.getWindow();
		ClientSessionReport.clientFrame();
		ClientSessionReport.windowState(window.isIconified() || window.isMinimized());
		FrameClock.onFrame();
		BenchRunner.frame(mc);
	}

	@WrapWithCondition(method = "runTick", at = @At(value = "INVOKE", target =
			"Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V"))
	private boolean maxful$clearVisibleFrame(CommandEncoder encoder, GpuTexture color, int rgba, GpuTexture depth,
			double clearDepth, @Local(argsOnly = true) boolean advance) {
		Minecraft mc = (Minecraft) (Object) this;
		Window window = mc.getWindow();
		if (!advance || mc.getOverlay() != null) return true;
		if (window.isIconified() || window.isMinimized()) return false;
		// In normal gameplay LevelRenderer clears both attachments again before drawing the world.
		return MAXFUL_CUSTOM_RENDERER || !Maxful.config().skipRedundantFrameClears
				|| !mc.isGameLoadFinished() || mc.noRender || mc.level == null || mc.screen != null
				|| mc.gameRenderer.isPanoramicMode();
	}

	@WrapWithCondition(method = "runTick", at = @At(value = "INVOKE", target =
			"Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
	private boolean maxful$blitVisibleFrame(RenderTarget target) {
		return !((Minecraft) (Object) this).getWindow().isIconified();
	}

	@Inject(method = "close", at = @At("RETURN"))
	private void maxful$recordCleanExit(CallbackInfo ci) {
		ClientSessionReport.cleanExit();
	}
}
