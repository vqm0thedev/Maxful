package dev.maxful.client.mixin.cull;

import dev.maxful.client.cull.CullingManager;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	/** After vanilla's frustum + distance test: only entities vanilla would draw pay for Maxful's checks. */
	@Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
	private void maxful$cull(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && CullingManager.get().hideEntity(entity, x, y, z)) cir.setReturnValue(false);
	}
}
