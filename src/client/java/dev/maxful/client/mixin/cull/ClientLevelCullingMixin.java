package dev.maxful.client.mixin.cull;

import dev.maxful.client.chunk.GroundVisibility;
import dev.maxful.client.cull.CullingManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelCullingMixin {
	@Inject(method = "setBlocksDirty", at = @At("HEAD"))
	private void maxful$blockChanged(BlockPos pos, BlockState previous, BlockState next, CallbackInfo ci) {
		if (previous.isSolidRender() != next.isSolidRender()) {
			GroundVisibility.blockChanged(pos);
			CullingManager.get().blockChanged((ClientLevel) (Object) this, pos);
		}
	}

	@Inject(method = "onChunkLoaded", at = @At("TAIL"))
	private void maxful$chunkLoaded(ChunkPos pos, CallbackInfo ci) {
		GroundVisibility.chunkChanged(pos.getMinBlockX(), pos.getMinBlockZ());
		CullingManager.get().chunkChanged((ClientLevel) (Object) this, pos);
	}

	@Inject(method = "unload", at = @At("TAIL"))
	private void maxful$chunkUnloaded(LevelChunk chunk, CallbackInfo ci) {
		GroundVisibility.chunkChanged(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
		CullingManager.get().chunkChanged((ClientLevel) (Object) this, chunk.getPos());
	}
}
