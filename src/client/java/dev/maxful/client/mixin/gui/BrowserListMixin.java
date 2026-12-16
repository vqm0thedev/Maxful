package dev.maxful.client.mixin.gui;

import dev.maxful.client.gui.FloatingMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
abstract class BrowserListMixin {
	@Inject(method = {"renderListBackground", "renderListSeparators"}, at = @At("HEAD"), cancellable = true)
	private void maxful$showPanelBehindList(GuiGraphics graphics, CallbackInfo ci) {
		Object list = this;
		if ((list instanceof ServerSelectionList || list instanceof WorldSelectionList)
				&& FloatingMenu.enabled(Minecraft.getInstance().screen)) ci.cancel();
	}
}
