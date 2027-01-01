package dev.maxful.client.mixin.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.maxful.client.model.ModelVertexWriter;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.*;

@Mixin(SpriteCoordinateExpander.class)
abstract class SpriteCoordinateExpanderMixin implements ModelVertexWriter {
	@Shadow @Final private VertexConsumer delegate;
	@Shadow @Final private TextureAtlasSprite sprite;
	@Override public boolean maxful$writeCube(ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay,
			int color, TextureAtlasSprite outer) {
		return ((Object) this).getClass() == SpriteCoordinateExpander.class && outer == null && delegate instanceof ModelVertexWriter writer
				&& writer.maxful$writeCube(polygons, pose, light, overlay, color, sprite);
	}
}
