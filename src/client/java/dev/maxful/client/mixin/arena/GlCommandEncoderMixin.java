package dev.maxful.client.mixin.arena;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlRenderPass;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.maxful.client.chunk.ArenaDraw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** executeDrawMultiple always passes base vertex 0; arena draws pass their slice offset (→ glDrawElementsBaseVertex). */
@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
	@WrapOperation(method = "executeDrawMultiple", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/opengl/GlCommandEncoder;drawFromBuffers(Lcom/mojang/blaze3d/opengl/GlRenderPass;IIILcom/mojang/blaze3d/vertex/VertexFormat$IndexType;Lcom/mojang/blaze3d/opengl/GlRenderPipeline;I)V"))
	private void maxful$baseVertex(GlCommandEncoder self, GlRenderPass pass, int baseVertex, int firstIndex, int indexCount,
								   VertexFormat.IndexType indexType, GlRenderPipeline pipeline, int instances,
								   Operation<Void> original, @Local RenderPass.Draw<?> draw) {
		if (draw.uniformUploaderConsumer() instanceof ArenaDraw a) baseVertex = a.baseVertex();
		original.call(self, pass, baseVertex, firstIndex, indexCount, indexType, pipeline, instances);
	}
}
