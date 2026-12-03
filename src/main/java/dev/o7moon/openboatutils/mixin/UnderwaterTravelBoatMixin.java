package dev.o7moon.openboatutils.mixin;

import dev.o7moon.openboatutils.ServerCommands;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBoat.class)
public abstract class UnderwaterTravelBoatMixin {
    @Shadow private float outOfControlTicks;

    @Inject(method = "getStatus", at = @At("RETURN"), cancellable = true)
    private void openboatutils$useSurfaceWaterPhysics(CallbackInfoReturnable<AbstractBoat.Status> cir) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (boat.level().isClientSide() || !ServerCommands.isUnderwaterTravelEnabled(boat.getUUID())) return;

        AbstractBoat.Status status = cir.getReturnValue();
        if (status == AbstractBoat.Status.UNDER_WATER
                || status == AbstractBoat.Status.UNDER_FLOWING_WATER) {
            cir.setReturnValue(AbstractBoat.Status.IN_WATER);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void openboatutils$preventUnderwaterEjection(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!boat.level().isClientSide() && ServerCommands.isUnderwaterTravelEnabled(boat.getUUID())) {
            outOfControlTicks = 0.0F;
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void openboatutils$resetUnderwaterEjectionTicks(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!boat.level().isClientSide() && ServerCommands.isUnderwaterTravelEnabled(boat.getUUID())) {
            outOfControlTicks = 0.0F;
        }
    }
}
