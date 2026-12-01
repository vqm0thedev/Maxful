package dev.maxful.client.mixin.gl;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.Maxful;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import org.joml.Matrix4fc;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererDrawSetupMixin {
	@Unique private static final ChunkSectionLayer[] MAXFUL_LAYERS = ChunkSectionLayer.values();

	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;values()[Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;"))
	private ChunkSectionLayer[] maxful$reuseLayerList(Operation<ChunkSectionLayer[]> original) {
		return Maxful.config().fastChunkDrawSetup ? MAXFUL_LAYERS : original.call();
	}

	@WrapOperation(method = "prepareChunkRenders", at = @At(value = "NEW", target = "(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"))
	private Matrix4f maxful$reuseModelView(Matrix4fc input, Operation<Matrix4f> original) {
		// The section records all use the same matrix and serialize it before prepareChunkRenders returns.
		if (Maxful.config().fastChunkDrawSetup && input instanceof Matrix4f matrix) return matrix;
		return original.call(input);
	}
}
