package dev.maxful.client.mixin.debloat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import dev.maxful.Maxful;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Turn off the title-screen Realms overlay. Its tick() polls Realms for news, invites, trial status and
 * notifications; TitleScreen only ticks/renders/inits it when this returns true.
 */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
	@WrapOperation(method = "init", at = @At(value = "NEW", target = "com/mojang/realmsclient/gui/screens/RealmsNotificationsScreen"))
	private RealmsNotificationsScreen maxful$skipRealmsOverlay(Operation<RealmsNotificationsScreen> original) {
		return Maxful.config().debloat ? null : original.call();
	}

	@Inject(method = "realmsNotificationsEnabled", at = @At("HEAD"), cancellable = true)
	private void maxful$noRealmsPolling(CallbackInfoReturnable<Boolean> cir) {
		if (Maxful.config().debloat) cir.setReturnValue(false);
	}
}
