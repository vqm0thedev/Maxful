package dev.maxful.client.mixin;

import dev.maxful.client.bench.FrameClock;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftFrameMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void maxful$frame(boolean advance, CallbackInfo ci) {
		FrameClock.onFrame();
		dev.maxful.client.bench.BenchRunner.frame((Minecraft) (Object) this);
	}
}
