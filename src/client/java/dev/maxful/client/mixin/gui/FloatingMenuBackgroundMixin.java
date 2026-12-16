package dev.maxful.client.mixin.gui;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.client.gui.FloatingMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class FloatingMenuBackgroundMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void maxful$prepareTitleControls(GuiGraphics graphics, int x, int y, float delta, CallbackInfo ci) {
		Screen screen = (Screen) (Object) this;
		if (FloatingMenu.hasTitleControls(screen)) FloatingMenu.prepareTitle(screen);
	}

	@WrapWithCondition(method = "renderBackground", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V"))
	private boolean maxful$drawBrowserPanel(Screen screen, GuiGraphics graphics) {
		if (!FloatingMenu.enabled(screen)) return true;
		FloatingMenu.render(screen, graphics);
		return false;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/components/Renderable;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
	private void maxful$drawOnPanel(Renderable widget, GuiGraphics graphics, int x, int y, float delta, Operation<Void> original) {
		Screen screen = (Screen) (Object) this;
		var pointer = FloatingMenu.toLocal(screen, x, y);
		if (pointer == null) pointer = FloatingMenu.titleControlToLocal(screen, widget, x, y);
		if (pointer == null) {
			original.call(widget, graphics, x, y, delta);
			return;
		}
		var pose = graphics.pose();
		pose.pushMatrix().mul(FloatingMenu.projection());
		try {
			original.call(widget, graphics, (int) Math.floor(pointer.x), (int) Math.floor(pointer.y), delta);
		} finally {
			pose.popMatrix();
		}
	}
}
