package dev.maxful.client.mixin.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.maxful.Maxful;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLightUpdatesMixin {
	@Unique private final LongOpenHashSet maxful$invalidated = new LongOpenHashSet();
	@Unique private boolean maxful$pollingLights;

	@WrapMethod(method = "pollLightUpdates")
	private void maxful$batchLightUpdates(Operation<Void> original) {
		if (maxful$pollingLights || !Maxful.config().batchLightInvalidations) {
			original.call();
			return;
		}
		maxful$pollingLights = true;
		try {
			original.call();
		} finally {
			maxful$pollingLights = false;
			maxful$invalidated.clear();
		}
	}

	@Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"), cancellable = true)
	private void maxful$skipRepeatedLightInvalidation(int x, int y, int z, CallbackInfo ci) {
		if (maxful$pollingLights && Minecraft.getInstance().isSameThread()
				&& !maxful$invalidated.add(SectionPos.asLong(x, y, z))) {
			ci.cancel();
		}
	}
}
