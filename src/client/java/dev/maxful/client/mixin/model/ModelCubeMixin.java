package dev.maxful.client.mixin.model;

import dev.maxful.Maxful;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.maxful.client.model.ModelVertexWriter;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.Cube.class)
abstract class ModelCubeMixin {
	@Shadow @Final public ModelPart.Polygon[] polygons;
	@Unique private static final boolean MAXFUL_ENABLED = !Boolean.getBoolean("maxful.disableBulkModels");
	@Inject(method = "compile", at = @At("HEAD"), cancellable = true)
	private void maxful$bulk(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
		// Only explicitly supported vanilla consumers accept bulk writes.
		if (MAXFUL_ENABLED && Maxful.config().bulkModelVertices && consumer instanceof ModelVertexWriter writer
				&& writer.maxful$writeCube(polygons, pose, light, overlay, color, null)) ci.cancel();
	}
}
