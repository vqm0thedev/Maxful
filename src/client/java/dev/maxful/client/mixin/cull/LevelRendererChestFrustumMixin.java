package dev.maxful.client.mixin.cull;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.maxful.Maxful;
import dev.maxful.client.cull.ChestFrustum;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererChestFrustumMixin {
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;extractVisibleBlockEntities(Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/state/LevelRenderState;)V"))
	private void maxful$extractWithFrustum(LevelRenderer renderer, Camera camera, float tickDelta, LevelRenderState state,
			Operation<Void> original, @Local(argsOnly = true, ordinal = 0) Matrix4f view,
			@Local(argsOnly = true, ordinal = 1) Matrix4f projection) {
		if (!Maxful.config().chestFrustumCulling || Maxful.isLoaded("entity_model_features")) {
			original.call(renderer, camera, tickDelta, state);
			return;
		}
		ChestFrustum.begin(view, projection, camera.position());
		try {
			original.call(renderer, camera, tickDelta, state);
		} finally {
			ChestFrustum.end();
		}
	}
}
