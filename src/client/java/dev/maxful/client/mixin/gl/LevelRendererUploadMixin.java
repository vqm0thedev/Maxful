package dev.maxful.client.mixin.gl;

import dev.maxful.Maxful;
import dev.maxful.client.chunk.UploadBudget;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelRenderer.class)
abstract class LevelRendererUploadMixin {
	@Unique private long maxful$syncNanos;

	@Inject(method = "compileSections", at = @At("HEAD"))
	private void maxful$resetCompileBudget(CallbackInfo ci) {
		maxful$syncNanos = 0;
	}

	// Protect player edits, but send bursts of nearby scenery rebuilds to vanilla workers.
	@Redirect(method = "compileSections", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;rebuildSectionSync(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;Lnet/minecraft/client/renderer/chunk/RenderRegionCache;)V"))
	private void maxful$limitRebuilds(SectionRenderDispatcher dispatcher, SectionRenderDispatcher.RenderSection section,
									 RenderRegionCache cache) {
		long budget = Maxful.config().uploadBudgetMicros * 1000L;
		if (budget <= 0) {
			dispatcher.rebuildSectionSync(section, cache);
		} else if (maxful$syncNanos >= budget && !section.isDirtyFromPlayer()) {
			section.rebuildSectionAsync(cache);
		} else {
			long start = System.nanoTime();
			dispatcher.rebuildSectionSync(section, cache);
			maxful$syncNanos += System.nanoTime() - start;
		}
	}

	/** Only the per-frame call; blocking full uploads elsewhere (e.g. waiting for a clear queue) stay vanilla. */
	@Redirect(method = "compileSections", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;uploadAllPendingUploads()V"))
	private void maxful$budgetedUploads(SectionRenderDispatcher dispatcher) {
		UploadBudget.run(dispatcher);
	}
}
