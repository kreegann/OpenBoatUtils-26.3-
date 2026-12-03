package dev.o7moon.openboatutils.mixin;

import dev.o7moon.openboatutils.OpenBoatUtils;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerPlayNetworkHandlerMixin {
    @Inject(method = "shouldCheckPlayerMovement", at = @At("HEAD"), cancellable = true)
    private void shouldCheckPlayerMovement(boolean moved, CallbackInfoReturnable<Boolean> cir) {
        if (OpenBoatUtils.instance.getActiveContext() != null) {
            cir.setReturnValue(false);
        }
    }

    // Force the flag that triggers moved wrongly to false


    @ModifyConstant(method = "handleMoveVehicle", constant = @Constant(doubleValue = 0.0625))
    private double preventMovedWrongly(double constant) {
        return OpenBoatUtils.instance.getActiveContext() != null ? Double.MAX_VALUE : constant;
    }
}
