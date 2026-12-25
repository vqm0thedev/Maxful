package dev.maxful.client.mixin.network;

import dev.maxful.Maxful;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPayloadMixin {
	/** Fabric dispatches registered receivers before vanilla reaches its unhandled play-payload fallback. */
	@Inject(method = "handleUnknownCustomPayload", at = @At("HEAD"), cancellable = true)
	private void maxful$ignoreUnhandledPayload(CustomPacketPayload payload, CallbackInfo ci) {
		ClientPacketListener listener = (ClientPacketListener) (Object) this;
		if (!listener.getConnection().isMemoryConnection() && Maxful.config().refuseServerCustomPackets) ci.cancel();
	}
}
