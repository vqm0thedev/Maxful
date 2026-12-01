package dev.maxful.client.mixin.gl;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import dev.maxful.Maxful;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Every chunk-mesh upload creates a buffer from a ByteBuffer, and vanilla brackets that with glGetError calls.
 * Each glGetError is a round trip into the driver (a sync point on NVIDIA), so while chunks load this alone
 * stalls the render thread. Skipping them only delays out-of-memory reporting to the next vanilla error check.
 */
@Mixin(GlDevice.class)
abstract class GlDeviceMixin {
	private static final String CREATE_FROM_DATA =
			"createBuffer(Ljava/util/function/Supplier;ILjava/nio/ByteBuffer;)Lcom/mojang/blaze3d/buffers/GpuBuffer;";

	@Redirect(method = CREATE_FROM_DATA, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlStateManager;clearGlErrors()V"))
	private void maxful$skipClear() {
		if (!Maxful.config().skipGlErrorChecks) GlStateManager.clearGlErrors();
	}

	@Redirect(method = CREATE_FROM_DATA, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_getError()I"))
	private int maxful$skipGetError() {
		return Maxful.config().skipGlErrorChecks ? 0 : GlStateManager._getError();
	}
}
