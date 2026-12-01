package dev.maxful.client.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.maxful.privacy.RemoteSignText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractSignEditScreen.class)
abstract class SignEditScreenMixin {
	@ModifyExpressionValue(method = "<init>(Lnet/minecraft/world/level/block/entity/SignBlockEntity;ZZLnet/minecraft/network/chat/Component;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/SignBlockEntity;getText(Z)Lnet/minecraft/world/level/block/entity/SignText;"))
	private SignText maxful$remotePrefill(SignText text) {
		var listener = Minecraft.getInstance().getConnection();
		return listener != null && !listener.getConnection().isMemoryConnection() ? RemoteSignText.forEditing(text) : text;
	}
}
