package dev.maxful.client.mixin.gui;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.client.gui.FloatingMenu;
import dev.maxful.client.gui.SettingsWidgets;
import dev.maxful.client.gui.MenuAppearance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractWidget.class)
abstract class SettingsWidgetMixin {
	@WrapOperation(method = "isMouseOver", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/components/AbstractWidget;areCoordinatesInRectangle(DD)Z"))
	private boolean maxful$hitProjectedTitleControl(AbstractWidget widget, double x, double y, Operation<Boolean> original) {
		var point = FloatingMenu.titleControlToLocal(Minecraft.getInstance().screen, widget, x, y);
		return point == null ? original.call(widget, x, y) : original.call(widget, (double) point.x, (double) point.y);
	}

	@WrapWithCondition(method = "render", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/components/AbstractWidget;renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
	private boolean maxful$useNativeRendering(AbstractWidget widget, GuiGraphics graphics, int x, int y, float tickDelta) {
		return !SettingsWidgets.drawControl(widget, graphics) && !MenuAppearance.drawVanillaButton(widget, graphics);
	}
}
