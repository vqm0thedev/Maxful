package dev.maxful.client.mixin.memory;

import dev.maxful.Maxful;
import dev.maxful.client.memory.ModelDedup;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Baked quads keep 4 corner vectors each; most are identical across models (every full-cube face shares them). */
@Mixin(BakedQuad.class)
abstract class BakedQuadMixin {
	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static Vector3fc maxful$p0(Vector3fc v) { return dedup(v); }

	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private static Vector3fc maxful$p1(Vector3fc v) { return dedup(v); }

	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	private static Vector3fc maxful$p2(Vector3fc v) { return dedup(v); }

	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 3)
	private static Vector3fc maxful$p3(Vector3fc v) { return dedup(v); }

	private static Vector3fc dedup(Vector3fc v) {
		return Maxful.config().memoryDedup ? ModelDedup.POSITIONS.intern(v) : v;
	}
}
