package dev.maxful.client.mixin.cull;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.Maxful;
import dev.maxful.client.cull.ParticleBatches;
import dev.maxful.client.cull.ParticleGroupRevision;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.ParticleGroupRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(QuadParticleGroup.class)
abstract class QuadParticleGroupMixin {
	@Unique private final ParticleBatches maxful$batches = new ParticleBatches();
	@Unique private int maxful$particleIndex;
	@Unique private boolean maxful$useBatches;

	@Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
	private void maxful$begin(Frustum frustum, Camera camera, float tickDelta, CallbackInfoReturnable<ParticleGroupRenderState> cir) {
		maxful$particleIndex = 0;
		maxful$useBatches = Maxful.config().particleBatchCulling;
		if (maxful$useBatches) {
			ParticleGroup<?> group = (ParticleGroup<?>) (Object) this;
			maxful$batches.prepare(group.getAll(), ((ParticleGroupRevision) this).maxful$revision(), frustum);
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/culling/Frustum;pointInFrustum(DDD)Z"), require = 0)
	private boolean maxful$testParticle(Frustum frustum, double x, double y, double z, Operation<Boolean> original) {
		if (maxful$useBatches) {
			int visibility = maxful$batches.test(maxful$particleIndex++, x, y, z);
			if (visibility != -1) return visibility == 1;
		}
		return original.call(frustum, x, y, z);
	}
}
