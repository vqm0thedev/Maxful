package dev.maxful.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;
import java.nio.ByteOrder;

/** Writes the unchanged NEW_ENTITY layout into a single pre-reserved allocation. */
public final class CubeVertexEncoder {
	private static final boolean LITTLE = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
	private CubeVertexEncoder() {}

	public static void write(long pointer, ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color, TextureAtlasSprite sprite) {
		var scratch = new Vector3f();
		int rgba = ARGB.toABGR(color);
		if (!LITTLE) rgba = Integer.reverseBytes(rgba);
		for (var polygon : polygons) {
			pose.transformNormal(polygon.normal(), scratch);
			byte nx = normal(scratch.x), ny = normal(scratch.y), nz = normal(scratch.z);
			for (var vertex : polygon.vertices()) {
				pose.pose().transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), scratch);
				MemoryUtil.memPutFloat(pointer, scratch.x);
				MemoryUtil.memPutFloat(pointer + 4, scratch.y);
				MemoryUtil.memPutFloat(pointer + 8, scratch.z);
				MemoryUtil.memPutInt(pointer + 12, rgba);
				MemoryUtil.memPutFloat(pointer + 16, sprite == null ? vertex.u() : sprite.getU(vertex.u()));
				MemoryUtil.memPutFloat(pointer + 20, sprite == null ? vertex.v() : sprite.getV(vertex.v()));
				packed(pointer + 24, overlay);
				packed(pointer + 28, light);
				MemoryUtil.memPutByte(pointer + 32, nx);
				MemoryUtil.memPutByte(pointer + 33, ny);
				MemoryUtil.memPutByte(pointer + 34, nz);
				pointer += 36;
			}
		}
	}
	private static byte normal(float value) { return (byte) ((int) (Mth.clamp(value, -1, 1) * 127)); }
	private static void packed(long pointer, int value) {
		if (LITTLE) MemoryUtil.memPutInt(pointer, value);
		else {
			MemoryUtil.memPutShort(pointer, (short) value);
			MemoryUtil.memPutShort(pointer + 2, (short) (value >>> 16));
		}
	}
}
