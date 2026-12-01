package dev.maxful.client.mixin.cull;

import dev.maxful.client.cull.ParticleGroupRevision;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleGroup.class)
abstract class ParticleGroupMixin implements ParticleGroupRevision {
	@Unique private long maxful$revision;

	@Inject(method = {"tickParticles", "add"}, at = @At("HEAD"))
	private void maxful$invalidateBounds(CallbackInfo ci) {
		maxful$revision++;
	}

	@Override
	public long maxful$revision() { return maxful$revision; }
}
