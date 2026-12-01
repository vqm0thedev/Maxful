package dev.maxful.client.mixin.cull;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.client.cull.ChestFrustum;
import dev.maxful.client.cull.CullingManager;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class BlockEntityRenderDispatcherMixin {
	@WrapOperation(method = "tryExtractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/phys/Vec3;)Z"))
	private boolean maxful$cull(BlockEntityRenderer<?, ?> renderer, BlockEntity be, Vec3 camera, Operation<Boolean> original) {
		return !(renderer.getClass().equals(ChestRenderer.class) && ChestFrustum.outside(be.getBlockPos()))
				&& original.call(renderer, be, camera)
				&& !CullingManager.get().hideBlockEntity(be, camera, renderer.shouldRenderOffScreen());
	}
}
