package dev.maxful.client.mixin.gui;

import dev.maxful.client.gui.SessionRecoveryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientHandshakePacketListenerImpl.class)
abstract class SessionRecoveryMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private Screen parent;
	@Shadow @Final private ServerData serverData;
	@Unique private volatile Component maxful$expiredReason;

	@Inject(method = "authenticateServer", at = @At("RETURN"))
	private void maxful$detectLocalFailure(String serverHash, CallbackInfoReturnable<Component> cir) {
		Component reason = cir.getReturnValue();
		if (reason != null && reason.getContents() instanceof TranslatableContents outer
				&& outer.getKey().equals("disconnect.loginFailedInfo") && outer.getArgs().length == 1
				&& outer.getArgs()[0] instanceof Component inner && inner.getContents() instanceof TranslatableContents text
				&& text.getKey().equals("disconnect.loginFailedInfo.invalidSession")) {
			maxful$expiredReason = reason;
		}
	}

	@Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
	private void maxful$openRecovery(DisconnectionDetails details, CallbackInfo ci) {
		// Only the failure produced by this client's own session-service request can open recovery.
		if (details.reason() != maxful$expiredReason || parent == null || (serverData != null && serverData.isRealm())) return;
		minecraft.execute(() -> minecraft.setScreen(new SessionRecoveryScreen(parent)));
		ci.cancel();
	}
}
