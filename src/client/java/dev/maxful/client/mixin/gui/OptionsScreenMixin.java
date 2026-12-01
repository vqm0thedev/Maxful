package dev.maxful.client.mixin.gui;

import dev.maxful.Maxful;
import dev.maxful.client.gui.MaxfulConfigScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Supplier;

@Mixin(OptionsScreen.class)
abstract class OptionsScreenMixin {
	@ModifyVariable(method = "openScreenButton", at = @At("HEAD"), argsOnly = true)
	private Supplier<Screen> maxful$videoSettings(Supplier<Screen> original, Component label) {
		if (!label.equals(Component.translatable("options.video"))) return original;
		OptionsScreen parent = (OptionsScreen) (Object) this;
		return () -> new MaxfulConfigScreen(parent, Maxful.isLoaded("sodium") ? original : null);
	}
}
