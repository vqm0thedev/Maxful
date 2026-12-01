package dev.maxful.client.mixin.debloat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.realmsclient.client.RealmsClient;
import dev.maxful.Maxful;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

@Mixin(RealmsClient.class)
abstract class RealmsClientMixin {
	@Shadow @Final @Mutable private CompletableFuture<Set<String>> featureFlags;
	@Unique private Supplier<CompletableFuture<Set<String>>> maxful$startFeatureFlags;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<Set<String>> maxful$deferFeatureFlags(Supplier<Set<String>> fetch, Executor executor,
			Operation<CompletableFuture<Set<String>>> original) {
		if (!Maxful.config().debloat) return original.call(fetch, executor);
		maxful$startFeatureFlags = () -> CompletableFuture.supplyAsync(fetch, executor);
		return null;
	}

	@Inject(method = "getFeatureFlags", at = @At("HEAD"))
	private synchronized void maxful$startOnUse(CallbackInfoReturnable<Set<String>> cir) {
		if (maxful$startFeatureFlags != null) {
			featureFlags = maxful$startFeatureFlags.get();
			maxful$startFeatureFlags = null;
		}
	}
}
