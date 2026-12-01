package dev.maxful.client.mixin.debloat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.maxful.Maxful;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.client.telemetry.TelemetryEventSender;
import net.minecraft.client.telemetry.TelemetryLogManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** No telemetry session, no event batching thread work, no uploads. */
@Mixin(ClientTelemetryManager.class)
abstract class ClientTelemetryManagerMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/telemetry/TelemetryLogManager;open(Ljava/nio/file/Path;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<Optional<TelemetryLogManager>> maxful$skipLog(Path directory,
			Operation<CompletableFuture<Optional<TelemetryLogManager>>> original) {
		return Maxful.config().debloat ? CompletableFuture.completedFuture(Optional.empty()) : original.call(directory);
	}

	@Inject(method = "createEventSender", at = @At("HEAD"), cancellable = true)
	private void maxful$noTelemetry(CallbackInfoReturnable<TelemetryEventSender> cir) {
		if (Maxful.config().debloat) cir.setReturnValue(TelemetryEventSender.DISABLED);
	}
}
