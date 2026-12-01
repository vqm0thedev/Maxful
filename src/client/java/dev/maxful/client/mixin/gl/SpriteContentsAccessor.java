package dev.maxful.client.mixin.gl;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
	@Accessor("byMipLevel") NativeImage[] maxful$mipImages();
	@Invoker("isAnimated") boolean maxful$isAnimated();
}
