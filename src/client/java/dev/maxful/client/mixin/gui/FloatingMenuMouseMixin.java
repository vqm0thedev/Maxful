package dev.maxful.client.mixin.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.client.gui.FloatingMenu;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
abstract class FloatingMenuMouseMixin {
	@WrapOperation(method = "onButton", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
	private boolean maxful$clickOnPanel(Screen screen, MouseButtonEvent event, boolean doubleClick, Operation<Boolean> original) {
		return original.call(screen, FloatingMenu.toLocal(screen, event), doubleClick);
	}

	@WrapOperation(method = "onButton", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
	private boolean maxful$releaseOnPanel(Screen screen, MouseButtonEvent event, Operation<Boolean> original) {
		return original.call(screen, FloatingMenu.toLocal(screen, event));
	}

	@WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
	private boolean maxful$scrollOnPanel(Screen screen, double x, double y, double horizontal, double vertical,
			Operation<Boolean> original) {
		var point = FloatingMenu.toLocal(screen, x, y);
		return point == null ? original.call(screen, x, y, horizontal, vertical)
				: original.call(screen, (double) point.x, (double) point.y, horizontal, vertical);
	}

	@WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;mouseMoved(DD)V"))
	private void maxful$moveOnPanel(Screen screen, double x, double y, Operation<Void> original) {
		var point = FloatingMenu.toLocal(screen, x, y);
		if (point == null) original.call(screen, x, y);
		else original.call(screen, (double) point.x, (double) point.y);
	}

	@WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
	private boolean maxful$dragOnPanel(Screen screen, MouseButtonEvent event, double dx, double dy, Operation<Boolean> original) {
		MouseButtonEvent local = FloatingMenu.toLocal(screen, event);
		if (local == event) return original.call(screen, event, dx, dy);
		var previous = FloatingMenu.toLocal(screen, event.x() - dx, event.y() - dy);
		return original.call(screen, local, local.x() - previous.x, local.y() - previous.y);
	}
}
