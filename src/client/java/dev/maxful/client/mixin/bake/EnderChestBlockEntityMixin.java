package dev.maxful.client.mixin.bake;

import dev.maxful.client.bake.ChestBaker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderChestBlockEntity.class)
abstract class EnderChestBlockEntityMixin implements ChestBaker.LidStateAccess {
	@Shadow @Final private ChestLidController chestLidController;

	@Inject(method = "triggerEvent", at = @At("HEAD"))
	private void maxful$lidEvent(int id, int count, CallbackInfoReturnable<Boolean> cir) {
		if (id == 1) ChestBaker.onLidEvent((EnderChestBlockEntity) (Object) this, count > 0);
	}

	@Inject(method = "lidAnimateTick", at = @At("TAIL"))
	private static void maxful$lidTick(Level level, BlockPos pos, BlockState state, EnderChestBlockEntity be, CallbackInfo ci) {
		ChestBaker.onLidTick(be);
	}

	@Override
	public boolean maxful$shouldBeOpen() {
		return ((ChestLidControllerAccessor) chestLidController).maxful$shouldBeOpen();
	}
}
