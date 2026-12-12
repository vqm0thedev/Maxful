package dev.maxful.client.mixin.gl;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderSystem.class)
abstract class RenderSystemMixin {
	@WrapWithCondition(method = "flipFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V", remap = false))
	private static boolean maxful$swapVisibleFrame(long handle, @Local(argsOnly = true) Window window) {
		// Keep vanilla event polling and frame cleanup running, including while waiting for restore.
		return !window.isIconified() && !window.isMinimized();
	}
}
