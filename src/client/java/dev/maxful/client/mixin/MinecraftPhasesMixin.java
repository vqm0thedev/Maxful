package dev.maxful.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import dev.maxful.client.bench.FramePhases;
import dev.maxful.client.bench.GpuTimer;
import dev.maxful.client.cull.CullingManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times frame phases during benchmarks and wraps world rendering. */
@Mixin(Minecraft.class)
abstract class MinecraftPhasesMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void maxful$frame(boolean advance, CallbackInfo ci) { FramePhases.frameBoundary(); }

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
	private void maxful$tasksBegin(boolean advance, CallbackInfo ci) { FramePhases.begin(FramePhases.TASKS); }

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V", shift = At.Shift.AFTER))
	private void maxful$tasksEnd(boolean advance, CallbackInfo ci) { FramePhases.end(FramePhases.TASKS); }

	@Inject(method = "tick", at = @At("HEAD"))
	private void maxful$tickBegin(CallbackInfo ci) { FramePhases.begin(FramePhases.TICK); }

	@Inject(method = "tick", at = @At("TAIL"))
	private void maxful$tickEnd(CallbackInfo ci) { FramePhases.end(FramePhases.TICK); }

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;executePendingTasks()V"))
	private void maxful$gpuBegin(boolean advance, CallbackInfo ci) { FramePhases.begin(FramePhases.GPU_ASYNC); }

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;executePendingTasks()V", shift = At.Shift.AFTER))
	private void maxful$gpuEnd(boolean advance, CallbackInfo ci) { FramePhases.end(FramePhases.GPU_ASYNC); }

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
	private void maxful$render(GameRenderer renderer, DeltaTracker delta, boolean advance, Operation<Void> original) {
		Minecraft mc = (Minecraft) (Object) this;
		Window window = mc.getWindow();
		// Loading overlays and synchronous loading frames can advance through rendering.
		if (advance && (window.isIconified() || window.isMinimized()) && mc.getOverlay() == null) return;
		CullingManager.get().beginRenderFrame();
		FramePhases.begin(FramePhases.RENDER);
		boolean recording = FramePhases.recording();
		if (recording) GpuTimer.beginFrame();
		original.call(renderer, delta, advance);
		FramePhases.end(FramePhases.RENDER);
		if (recording) GpuTimer.endFrame();
	}

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay(Lcom/mojang/blaze3d/TracyFrameCapture;)V"))
	private void maxful$swapBegin(boolean advance, CallbackInfo ci) { FramePhases.begin(FramePhases.SWAP); }

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay(Lcom/mojang/blaze3d/TracyFrameCapture;)V", shift = At.Shift.AFTER))
	private void maxful$swapEnd(boolean advance, CallbackInfo ci) { FramePhases.end(FramePhases.SWAP); }
}
