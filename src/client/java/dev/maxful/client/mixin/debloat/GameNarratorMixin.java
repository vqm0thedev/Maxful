package dev.maxful.client.mixin.debloat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.text2speech.Narrator;
import dev.maxful.Maxful;
import dev.maxful.client.DeferredNarrator;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameNarrator.class)
abstract class GameNarratorMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lcom/mojang/text2speech/Narrator;getNarrator()Lcom/mojang/text2speech/Narrator;"))
	private Narrator maxful$deferWhenOff(Operation<Narrator> original, @Local(argsOnly = true) Minecraft minecraft) {
		if (Maxful.config().debloat && minecraft.options.narrator().get() == NarratorStatus.OFF) {
			return new DeferredNarrator();
		}
		return original.call();
	}
}
