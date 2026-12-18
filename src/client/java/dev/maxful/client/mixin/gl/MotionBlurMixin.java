package dev.maxful.client.mixin.gl;

import com.llamalad7.mixinextras.sugar.Local;
import dev.maxful.client.MotionBlur;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class MotionBlurMixin {
	@Inject(method = "renderLevel", at = @At("RETURN"))
	private void maxful$blur(CallbackInfo ci, @Local(argsOnly = true) Camera camera,
			@Local(argsOnly = true, ordinal = 0) Matrix4f view,
			@Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
		MotionBlur.render(camera, view, projection);
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void maxful$resetBlur(CallbackInfo ci) {
		MotionBlur.resetHistory();
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void maxful$closeBlur(CallbackInfo ci) {
		MotionBlur.close();
	}
}
