package dev.maxful.client.mixin.network;

import dev.maxful.Maxful;
import dev.maxful.privacy.ServerPayloadPolicy;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientCommonPacketListenerImpl.class, priority = 1100)
abstract class ServerPayloadMixin {
	@Shadow @Final protected Connection connection;

	// Both configuration and play pass through here before dispatch to registered receivers.
	@Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V",
			at = @At("HEAD"), cancellable = true)
	private void maxful$filter(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
		if (connection.isMemoryConnection() || !Maxful.config().refuseServerCustomPackets) return;
		var id = packet.payload().type().id();
		if (ServerPayloadPolicy.refuse(id.getNamespace(), id.getPath())) ci.cancel();
	}
}
