package dev.maxful.client.mixin.debloat;

import dev.maxful.Maxful;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
abstract class ScreenNarrationMixin {
	@Shadow protected Minecraft minecraft;

	@Inject(method = "shouldRunNarration", at = @At("HEAD"), cancellable = true)
	private void maxful$skipWhenOff(CallbackInfoReturnable<Boolean> cir) {
		if (Maxful.config().debloat && !SharedConstants.DEBUG_UI_NARRATION && minecraft != null
				&& minecraft.options.narrator().get() == NarratorStatus.OFF) cir.setReturnValue(false);
	}
}
