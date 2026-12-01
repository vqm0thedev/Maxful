package dev.maxful.client.mixin.cull;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticlePositionAccessor {
	@Accessor("x") double maxful$x();
	@Accessor("y") double maxful$y();
	@Accessor("z") double maxful$z();
}
