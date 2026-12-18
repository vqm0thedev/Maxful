package dev.maxful.client.chunk;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.maxful.client.mixin.gl.NativeImageAccessor;
import dev.maxful.client.mixin.gl.SpriteContentsAccessor;
import dev.maxful.client.mixin.gl.TextureAtlasSpriteAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;

/** Packs static sprites and their clamped border into the original atlas at each mip level. */
public final class StaticAtlasUpload {
	private record Sprite(NativeImage[] levels, int x, int y, int width, int height, int padding) {}

	private StaticAtlasUpload() {}

	public static boolean upload(GpuTexture texture, List<TextureAtlasSprite> sprites, int maxMip) {
		// Avoid a full-size native staging copy above 64 MiB. Vanilla can upload by sprite.
		if ((long) texture.getWidth(0) * texture.getHeight(0) > (16L << 20)) return false;
		var resources = Minecraft.getInstance().getResourceManager();
		for (String shader : List.of("core/animate_sprite.vsh", "core/animate_sprite_blit.fsh", "include/animation_sprite.glsl")) {
			if (resources.getResource(Identifier.withDefaultNamespace("shaders/" + shader))
					.map(resource -> !resource.sourcePackId().equals("vanilla")).orElse(true)) return false;
		}

		List<Sprite> staticSprites = new ArrayList<>();
		int alignment = (1 << maxMip) - 1;
		for (TextureAtlasSprite sprite : sprites) {
			SpriteContents contents = sprite.contents();
			SpriteContentsAccessor data = (SpriteContentsAccessor) contents;
			if (data.maxful$isAnimated()) continue;
			int padding = ((TextureAtlasSpriteAccessor) sprite).maxful$padding();
			int x = sprite.getX(), y = sprite.getY(), w = contents.width(), h = contents.height();
			if (((x | y | w | h | padding) & alignment) != 0 || x < 0 || y < 0 || w <= 0 || h <= 0
					|| x + w + 2 * padding > texture.getWidth(0) || y + h + 2 * padding > texture.getHeight(0)) return false;
			NativeImage[] levels = data.maxful$mipImages();
			if (levels.length <= maxMip) return false;
			for (int mip = 0; mip <= maxMip; mip++) {
				NativeImage level = levels[mip];
				if (level.format() != NativeImage.Format.RGBA || level.getWidth() < (w >> mip)
						|| level.getHeight() < (h >> mip)) return false;
			}
			staticSprites.add(new Sprite(levels, x, y, w, h, padding));
		}

		if (staticSprites.isEmpty()) return true;
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		for (int mip = 0; mip <= maxMip; mip++) {
			int width = texture.getWidth(mip), height = texture.getHeight(mip);
			try (NativeImage image = new NativeImage(width, height, true)) {
				long pixels = ((NativeImageAccessor) (Object) image).maxful$pixels();
				for (Sprite sprite : staticSprites) copy(sprite, mip, pixels, width);
				encoder.writeToTexture(texture, image, mip, 0, 0, 0, width, height, 0, 0);
			}
		}
		return true;
	}

	private static void copy(Sprite sprite, int mip, long dest, int stride) {
		NativeImage image = sprite.levels[mip];
		long source = ((NativeImageAccessor) (Object) image).maxful$pixels();
		int x = sprite.x >> mip, y = sprite.y >> mip;
		int w = sprite.width >> mip, h = sprite.height >> mip, padding = sprite.padding >> mip;
		int rowBytes = (w + 2 * padding) * Integer.BYTES;
		long firstRow = dest + ((long) y * stride + x) * Integer.BYTES;
		long destStride = (long) stride * Integer.BYTES;
		for (int row = 0; row < h; row++) {
			long from = source + (long) row * image.getWidth() * Integer.BYTES;
			long to = firstRow + (row + padding) * destStride;
			MemoryUtil.memCopy(from, to + padding * Integer.BYTES, w * (long) Integer.BYTES);
			if (padding == 0) continue;
			int left = MemoryUtil.memGetInt(from), right = MemoryUtil.memGetInt(from + (w - 1L) * Integer.BYTES);
			for (int i = 0; i < padding; i++) {
				MemoryUtil.memPutInt(to + i * (long) Integer.BYTES, left);
				MemoryUtil.memPutInt(to + (padding + w + i) * (long) Integer.BYTES, right);
			}
		}
		long top = firstRow + padding * destStride;
		long bottom = top + (h - 1L) * destStride;
		for (int i = 0; i < padding; i++) {
			MemoryUtil.memCopy(top, firstRow + i * destStride, rowBytes);
			MemoryUtil.memCopy(bottom, bottom + (i + 1L) * destStride, rowBytes);
		}
	}
}
