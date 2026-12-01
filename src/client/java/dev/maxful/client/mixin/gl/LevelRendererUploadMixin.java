package dev.maxful.client.mixin.gl;

import dev.maxful.client.chunk.UploadBudget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelRenderer.class)
abstract class LevelRendererUploadMixin {
	/** Only the per-frame call; blocking full uploads elsewhere (e.g. waiting for a clear queue) stay vanilla. */
	@Redirect(method = "compileSections", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;uploadAllPendingUploads()V"))
	private void maxful$budgetedUploads(SectionRenderDispatcher dispatcher) {
		UploadBudget.run(dispatcher);
	}
}
