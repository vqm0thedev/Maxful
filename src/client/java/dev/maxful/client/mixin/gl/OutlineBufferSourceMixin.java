package dev.maxful.client.mixin.gl;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.maxful.client.OutlineBufferActivity;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OutlineBufferSource.class)
abstract class OutlineBufferSourceMixin implements OutlineBufferActivity {
	@Unique private boolean maxful$receivedOutline;

	@Inject(method = "getBuffer", at = @At("RETURN"))
	private void maxful$markOutlineActivity(RenderType type, CallbackInfoReturnable<VertexConsumer> cir) {
		maxful$receivedOutline = true;
	}

	@Override
	public void maxful$resetOutlineActivity() {
		maxful$receivedOutline = false;
	}

	@Override
	public boolean maxful$hasOutlineActivity() {
		return maxful$receivedOutline;
	}
}
