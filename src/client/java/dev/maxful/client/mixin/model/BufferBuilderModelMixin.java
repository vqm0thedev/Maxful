package dev.maxful.client.mixin.model;

import com.mojang.blaze3d.vertex.*;
import dev.maxful.client.model.CubeVertexEncoder;
import dev.maxful.client.model.ModelVertexWriter;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.*;

@Mixin(BufferBuilder.class)
abstract class BufferBuilderModelMixin implements ModelVertexWriter {
	@Shadow @Final private ByteBufferBuilder buffer;
	@Shadow @Final private VertexFormat format;
	@Shadow @Final private VertexFormat.Mode mode;
	@Shadow private int vertices;
	@Shadow private long vertexPointer;
	@Shadow protected abstract void ensureBuilding();
	@Shadow protected abstract void endLastVertex();

	@Override public boolean maxful$writeCube(ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color, TextureAtlasSprite sprite) {
		if (((Object) this).getClass() != BufferBuilder.class || format != DefaultVertexFormat.NEW_ENTITY || mode != VertexFormat.Mode.QUADS) return false;
		int count = 0;
		for (var polygon : polygons) count += polygon.vertices().length;
		if (count == 0) return true;
		ensureBuilding();
		endLastVertex();
		if (count > 16777215 - vertices) return false;
		long start = buffer.reserve(count * 36);
		CubeVertexEncoder.write(start, polygons, pose, light, overlay, color, sprite);
		vertices += count;
		vertexPointer = start + (count - 1L) * 36;
		return true;
	}
}
