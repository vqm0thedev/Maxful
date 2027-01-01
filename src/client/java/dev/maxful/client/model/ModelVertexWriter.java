package dev.maxful.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public interface ModelVertexWriter {
	boolean maxful$writeCube(ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color, TextureAtlasSprite sprite);
}
