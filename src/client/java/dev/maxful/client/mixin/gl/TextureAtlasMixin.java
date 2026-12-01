package dev.maxful.client.mixin.gl;

import dev.maxful.Maxful;
import dev.maxful.client.chunk.StaticAtlasUpload;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@Shadow private List<TextureAtlasSprite> sprites;
	@Shadow private int maxMipLevel;
	@Shadow protected abstract void uploadAnimationFrames();

	@Inject(method = "uploadInitialContents", at = @At("HEAD"), cancellable = true)
	private void maxful$uploadStaticAtlas(CallbackInfo ci) {
		TextureAtlas atlas = (TextureAtlas) (Object) this;
		if (Maxful.config().directAtlasUpload && StaticAtlasUpload.upload(atlas.getTexture(), sprites, maxMipLevel)) {
			uploadAnimationFrames();
			ci.cancel();
		}
	}
}
