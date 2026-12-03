package dev.o7moon.openboatutils.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.o7moon.openboatutils.ISettingContext;
import dev.o7moon.openboatutils.GetNearbySetting;
import dev.o7moon.openboatutils.GetStepHeight;
import dev.o7moon.openboatutils.OpenBoatUtils;
import dev.o7moon.openboatutils.PerBlockSettingType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Shadow
    public abstract UUID getUUID();

    @Inject(method = "maxUpStep", at = @At("HEAD"), cancellable = true)
    private void useBoatStepHeight(CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof GetStepHeight stepHeight) {
            cir.setReturnValue(stepHeight.openboatutils$getStepHeight());
        }
    }

    @Redirect(
            method = "collide",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;onGround()Z")
    )
    private boolean allowBoatSteppingWhileFalling(Entity entity) {
        ISettingContext context = OpenBoatUtils.instance.getActiveContext();
        return entity.onGround()
                || entity instanceof AbstractBoat && context != null && context.hasStepWhileFalling();
    }

    @Inject(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;collectCandidateStepUpHeights(Lnet/minecraft/world/phys/AABB;Ljava/util/List;FF)[F",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void allowMultipleBoatSteps(
            Vec3 movement,
            CallbackInfoReturnable<Vec3> cir,
            @Local(ordinal = 0) AABB originalBox,
            @Local(ordinal = 1) AABB stepBox,
            @Local(ordinal = 1) List<net.minecraft.world.phys.shapes.VoxelShape> colliders,
            @Local(ordinal = 1) Vec3 fallback
    ) {
        if (!((Object) this instanceof AbstractBoat boat)) return;

        ISettingContext context = OpenBoatUtils.instance.getActiveContext();
        if (context == null || !context.hasMultiStepping()) return;

        Vec3 result = openboatutils$attemptStep(boat, movement, stepBox, colliders, fallback, 0, 100);
        double stepOffset = originalBox.minY - stepBox.minY;
        double resultY = Math.abs(result.y - fallback.y) > 1.0E-7
                ? result.y - stepOffset
                : fallback.y;
        cir.setReturnValue(new Vec3(result.x, resultY, result.z));
    }

    @Invoker("collectCandidateStepUpHeights")
    private static float[] openboatutils$collectCandidateStepUpHeights(
            AABB box,
            List<net.minecraft.world.phys.shapes.VoxelShape> colliders,
            float maxStepHeight,
            float fallbackY
    ) {
        throw new UnsupportedOperationException();
    }

    @Invoker("collideWithShapes")
    private static Vec3 openboatutils$collideWithShapes(
            Vec3 movement,
            AABB box,
            List<net.minecraft.world.phys.shapes.VoxelShape> colliders
    ) {
        throw new UnsupportedOperationException();
    }

    @Unique
    private static Vec3 openboatutils$attemptStep(
            AbstractBoat boat,
            Vec3 movement,
            AABB box,
            List<net.minecraft.world.phys.shapes.VoxelShape> colliders,
            Vec3 fallback,
            int depth,
            int maxDepth
    ) {
        if (depth >= maxDepth) return fallback;

        float[] stepHeights = openboatutils$collectCandidateStepUpHeights(
                box, colliders, boat.maxUpStep(), (float) fallback.y);
        Vec3 best = fallback;

        for (float height : stepHeights) {
            Vec3 candidate = openboatutils$collideWithShapes(
                    new Vec3(movement.x, height, movement.z), box, colliders);
            if (candidate.horizontalDistanceSqr() > best.horizontalDistanceSqr()) {
                best = candidate;
            }
        }

        if (best == fallback) return fallback;

        Vec3 remaining = new Vec3(movement.x - best.x, movement.y, movement.z - best.z);
        if (remaining.horizontalDistanceSqr() <= 1.0E-7) return best;

        AABB movedBox = box.move(best);
        AABB stretchedBox = movedBox.expandTowards(remaining);
        List<net.minecraft.world.phys.shapes.VoxelShape> newColliders =
                Entity.collectAllColliders(boat, boat.level(), stretchedBox);
        Vec3 nextFallback = openboatutils$collideWithShapes(remaining, movedBox, newColliders);
        boolean blockedX = remaining.x != nextFallback.x;
        boolean blockedZ = remaining.z != nextFallback.z;

        if (blockedX || blockedZ) {
            return best.add(openboatutils$attemptStep(
                    boat, remaining, movedBox, newColliders, nextFallback, depth + 1, maxDepth));
        }

        return best.add(nextFallback);
    }

    @Inject(
            method = "collide",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;subtract(DDD)Lnet/minecraft/world/phys/Vec3;", shift = At.Shift.BEFORE)
    )
    private void applyStepUpSlipperiness(CallbackInfoReturnable<Vec3> cir) {
        if (!((Object) this instanceof AbstractBoat boat)) return;

        ISettingContext context = OpenBoatUtils.instance.getActiveContext();
        if (context == null) return;

        float slipperiness = ((GetNearbySetting) boat).openboatutils$getAverageNearbySetting(
                context, boat, PerBlockSettingType.STEP_UP_SLIPPERINESS);
        if (slipperiness != 1) {
            boat.setDeltaMovement(boat.getDeltaMovement().scale(slipperiness));
        }
    }

    @Redirect(
            method = "move",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void hookWalltap(Entity entity, Vec3 movement) {
        double x = movement.x;
        double y = movement.y;
        double z = movement.z;

        if ((Object) this instanceof AbstractBoat) {
            ISettingContext context = OpenBoatUtils.instance.getActiveContext();

            if (context != null && (context.getWalltapMultiplier() > 0
                    || context.hasAnyBlocksWithSetting(PerBlockSettingType.WALLTAP_MULTIPLIER))) {
                Vec3 before = entity.getDeltaMovement();
                float multiplier = context.getWalltapMultiplier();
                List<BlockPos> blockPositions = new ArrayList<>();

                if (context.hasAnyBlocksWithSetting(PerBlockSettingType.WALLTAP_MULTIPLIER)) {
                    AABB box = entity.getBoundingBox();
                    int minX = (int) Math.floor(box.minX + 1e-5);
                    int minY = (int) Math.floor(box.minY + 1e-5);
                    int minZ = (int) Math.floor(box.minZ + 1e-5);
                    int maxX = (int) Math.ceil(box.maxX - 1e-5);
                    int maxY = (int) Math.ceil(box.maxY - 1e-5);
                    int maxZ = (int) Math.ceil(box.maxZ - 1e-5);

                    if (box.maxX % 1 == 0) {
                        for (int by = minY; by <= maxY; by++) {
                            for (int bz = minZ; bz < maxZ; bz++) {
                                blockPositions.add(new BlockPos(maxX, by, bz));
                            }
                        }
                    }

                    if (box.minX % 1 == 0) {
                        for (int by = minY; by <= maxY; by++) {
                            for (int bz = minZ; bz < maxZ; bz++) {
                                blockPositions.add(new BlockPos(minX - 1, by, bz));
                            }
                        }
                    }

                    if (box.maxZ % 1 == 0) {
                        for (int by = minY; by <= maxY; by++) {
                            for (int bx = minX; bx < maxX; bx++) {
                                blockPositions.add(new BlockPos(bx, by, maxZ));
                            }
                        }
                    }

                    if (box.minZ % 1 == 0) {
                        for (int by = minY; by <= maxY; by++) {
                            for (int bx = minX; bx < maxX; bx++) {
                                blockPositions.add(new BlockPos(bx, by, minZ - 1));
                            }
                        }
                    }
                }

                if (!blockPositions.isEmpty()) {
                    Level level = entity.level();
                    int count = 0;
                    float total = 0;

                    for (BlockPos pos : blockPositions) {
                        BlockState state = level.getBlockState(pos);
                        Float value = context.getBlockSetting(
                                BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                                PerBlockSettingType.WALLTAP_MULTIPLIER
                        );

                        if (value != null) {
                            count++;
                            total += value;
                        }
                    }

                    if (count > 0) {
                        multiplier = total / count;
                    }
                }

                if (multiplier > 0) {
                    if (x == 0) x = before.x * -multiplier;
                    if (z == 0) z = before.z * -multiplier;
                }
            }
        }

        entity.setDeltaMovement(x, y, z);
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void scaleBoatDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if ((Object) this instanceof AbstractBoat) {
            @Nullable ISettingContext boatContext = OpenBoatUtils.instance.getEntityContext(getUUID());
            @Nullable ISettingContext context = boatContext != null
                    ? boatContext
                    : OpenBoatUtils.instance.getActiveContext();

            if (context != null) {
                cir.setReturnValue(cir.getReturnValue().scale(Math.abs(context.getScale())));
            }
        }
    }
}
