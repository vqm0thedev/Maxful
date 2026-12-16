package dev.maxful.client.mixin.gui;

import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSliderButton.class)
public interface SliderValueAccessor {
	@Accessor("value")
	double maxful$getValue();
}
