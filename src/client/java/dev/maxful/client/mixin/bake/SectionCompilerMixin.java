package dev.maxful.client.mixin.bake;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.maxful.client.bake.ChestBaker;
import dev.maxful.Maxful;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
	@Unique private static final AtomicBoolean MAXFUL_WARNED = new AtomicBoolean();
	@Shadow
	protected abstract BufferBuilder getOrBeginLayer(Map<ChunkSectionLayer, BufferBuilder> map, SectionBufferBuilderPack pack, ChunkSectionLayer layer);

	@WrapOperation(method = "compile", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionCompiler;handleBlockEntity(Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"))
	private void maxful$bakeChest(SectionCompiler self, SectionCompiler.Results results, BlockEntity be, Operation<Void> original,
								  @Local(argsOnly = true) RenderSectionRegion region, @Local(argsOnly = true) SectionBufferBuilderPack pack,
								  @Local Map<ChunkSectionLayer, BufferBuilder> layers) {
		if (ChestBaker.enabled() && ChestBaker.canBake(be)) {
			try {
				ChestBaker.bake(be, region, getOrBeginLayer(layers, pack, ChunkSectionLayer.CUTOUT));
				return; // baked: no per-frame block entity render
			} catch (RuntimeException e) {
				if (MAXFUL_WARNED.compareAndSet(false, true)) Maxful.LOG.warn("Chest baking fell back to dynamic rendering", e);
			}
		}
		original.call(self, results, be);
	}
}
