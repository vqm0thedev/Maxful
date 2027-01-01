package dev.maxful.client.model;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.NativeImage;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import java.util.EnumSet;
import static org.junit.jupiter.api.Assertions.*;

class CubeVertexEncoderTest {
	@Test void encodedBytesMatchVanillaWithMirrorsAndNonuniformScales() {
		for (boolean atlas : new boolean[]{true, false}) for (boolean mirror : new boolean[]{true, false}) for (float scale : new float[]{1, -1, 0.125f}) {
			var cube = new ModelPart.Cube(7, 13, -2, -3, -4, 4, 6, 8, 0.2f, 0.3f, 0.4f, mirror,
					64, 64, EnumSet.allOf(Direction.class));
			var pose = new PoseStack();
			pose.translate(15.5, -12.25, 0.125);
			pose.mulPose(new Quaternionf().rotateXYZ(0.7f, -0.3f, 1.2f));
			pose.scale(scale, 0.75f, 1.25f);
			var id = Identifier.fromNamespaceAndPath("maxful", "test");
			var contents = new SpriteContents(id, new FrameSize(16, 16), new NativeImage(16, 16, false));
			try (var sprite = new TextureAtlasSprite(id, contents, 256, 256, 47, 83, 2) {};
				 var memory = new ByteBufferBuilder(4096)) {
				var builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
				cube.compile(pose.last(), atlas ? new SpriteCoordinateExpander(builder, sprite) : builder, 0x123456, 0x789abc, 0xabcdef01);
				try (var mesh = builder.buildOrThrow()) {
					var expected = mesh.vertexBuffer();
					long encoded = MemoryUtil.nmemCalloc(1, expected.remaining());
					try {
						CubeVertexEncoder.write(encoded, cube.polygons, pose.last(), 0x123456, 0x789abc, 0xabcdef01, atlas ? sprite : null);
						assertEquals(24 * 36, expected.remaining());
						for (int i = 0; i < expected.remaining(); i++) {
							if (i % 36 == 35) continue; // unspecified padding
							assertEquals(expected.get(i), MemoryUtil.memGetByte(encoded + i), "byte " + i);
						}
					} finally { MemoryUtil.nmemFree(encoded); }
				}
			}
		}
	}
}
