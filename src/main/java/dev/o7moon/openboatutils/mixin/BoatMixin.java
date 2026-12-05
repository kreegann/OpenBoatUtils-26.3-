package dev.o7moon.openboatutils.mixin;

import dev.o7moon.openboatutils.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractBoat.class)
public abstract class BoatMixin implements GetStepHeight, GetNearbySetting {
    @Shadow private float landFriction;
    @Shadow private double waterLevel;
    @Shadow private float deltaRotation;
    @Shadow private boolean inputUp;
    @Shadow private boolean inputDown;
    @Shadow private AbstractBoat.Status status;

    @Unique private int openboatutils$coyoteTimer;
    @Unique private int openboatutils$remaining_jumps;
    @Unique private boolean openboatutils$debounce = false;
    @Unique private boolean openboatutils$underwaterTravelInWater;
    @Unique private boolean openboatutils$boatFlyInAir;

    @Shadow private boolean checkInWater() {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Shadow private AbstractBoat.Status getStatus() {
        throw new UnsupportedOperationException("Implemented via mixin");
    }

    @Shadow public abstract void remove(Entity.RemovalReason reason);

    @Unique private float openBoatUtils$lastScale;

    @Unique float openboatutils$stepHeight;
    @Unique public float openboatutils$getStepHeight() {
        return openboatutils$stepHeight;
    }
    @Unique public void openboatutils$setStepHeight(float f) {
        openboatutils$stepHeight = f;
    }

    @Unique public float openboatutils$getAverageNearbySetting(ISettingContext context, AbstractBoat instance, PerBlockSettingType setting) {
        AABB box = instance.getBoundingBox();
        AABB box2 = new AABB(box.minX, box.minY - 0.001, box.minZ, box.maxX, box.minY, box.maxZ);
        int i = Mth.floor(box2.minX) - 1;
        int j = Mth.ceil(box2.maxX) + 1;
        int k = Mth.floor(box2.minY) - 1;
        int l = Mth.ceil(box2.maxY) + 1;
        int m = Mth.floor(box2.minZ) - 1;
        int n = Mth.ceil(box2.maxZ) + 1;
        VoxelShape voxelShape = Shapes.create(box2);
        float f = 0.0f;
        int o = 0;
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int p = i; p < j; ++p) {
            for (int q = m; q < n; ++q) {
                int r = (p == i || p == j - 1 ? 1 : 0) + (q == m || q == n - 1 ? 1 : 0);
                if (r == 2) continue;
                for (int s = k; s < l; ++s) {
                    if (r > 0 && (s == k || s == l - 1)) continue;
                    mutable.set(p, s, q);

                    Level world = instance.level();

                    BlockState blockState = world.getBlockState(mutable);

                    if (blockState.getBlock() instanceof LilyPadBlock || !Shapes.joinIsNotEmpty(blockState.getCollisionShape(world, mutable).move(p, s, q), voxelShape, BooleanOp.AND)) continue;

                    Float value = context.getBlockSetting(BuiltInRegistries.BLOCK.getKey(blockState.getBlock()), setting);

                    if (value == null) value = setting.fromContext(context);

                    f += value;
                    ++o;
                }
            }
        }


        Float air = context.getBlockSetting(BuiltInRegistries.BLOCK.getKey(Blocks.AIR), setting);

        if (air == null) air = setting.fromContext(context);

        if (o == 0) return air;

        return f / (float) o;
    }

    @Unique public float openboatutils$getMaxNearbySetting(ISettingContext context, AbstractBoat instance, PerBlockSettingType setting) {
        AABB box = instance.getBoundingBox();
        AABB box2 = new AABB(box.minX, box.minY - 0.001, box.minZ, box.maxX, box.minY, box.maxZ);
        int i = Mth.floor(box2.minX) - 1;
        int j = Mth.ceil(box2.maxX) + 1;
        int k = Mth.floor(box2.minY) - 1;
        int l = Mth.ceil(box2.maxY) + 1;
        int m = Mth.floor(box2.minZ) - 1;
        int n = Mth.ceil(box2.maxZ) + 1;
        VoxelShape voxelShape = Shapes.create(box2);
        float f = 0.0f;
        int o = 0;
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int p = i; p < j; ++p) {
            for (int q = m; q < n; ++q) {
                int r = (p == i || p == j - 1 ? 1 : 0) + (q == m || q == n - 1 ? 1 : 0);
                if (r == 2) continue;
                for (int s = k; s < l; ++s) {
                    if (r > 0 && (s == k || s == l - 1)) continue;
                    mutable.set(p, s, q);

                    Level world = instance.level();

                    BlockState blockState = world.getBlockState(mutable);

                    if (blockState.getBlock() instanceof LilyPadBlock || !Shapes.joinIsNotEmpty(blockState.getCollisionShape(world, mutable).move(p, s, q), voxelShape, BooleanOp.AND)) continue;

                    Float value = context.getBlockSetting(BuiltInRegistries.BLOCK.getKey(blockState.getBlock()), setting);

                    if (value == null) value = setting.fromContext(context);

                    f = Math.max(f, value);
                    ++o;
                }
            }
        }

        Float air = context.getBlockSetting(BuiltInRegistries.BLOCK.getKey(Blocks.AIR), setting);

        if (air == null) air = setting.fromContext(context);

        if (o == 0) return air;

        return f;
    }

    @Unique
    void oncePerTick(AbstractBoat instance, AbstractBoat.Status loc, Minecraft minecraft) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return;

        if (!OpenBoatUtils.instance.hasUnderwaterTravel()
                && (loc == AbstractBoat.Status.UNDER_FLOWING_WATER || loc == AbstractBoat.Status.UNDER_WATER)
                && minecraft.options.keyJump.isDown() && context.getSwimForce() != 0.0f) {
            Vec3 velocity = instance.getDeltaMovement();
            instance.setDeltaMovement(velocity.x, velocity.y + context.getSwimForce(), velocity.z);
        }

        if (loc == AbstractBoat.Status.ON_LAND || (context.hasWaterJumping() && loc == AbstractBoat.Status.IN_WATER)) {
            openboatutils$coyoteTimer = context.getCoyoteTime();
            openboatutils$remaining_jumps = context.getJumps();
            openboatutils$debounce = false;

            if (context.hasAnyBlocksWithSetting(PerBlockSettingType.COYOTE_TIME)) {
                openboatutils$coyoteTimer = Math.round(openboatutils$getMaxNearbySetting(context, instance, PerBlockSettingType.COYOTE_TIME));
            }

            if (context.hasAnyBlocksWithSetting(PerBlockSettingType.JUMPS)) {
                openboatutils$remaining_jumps = Math.round(openboatutils$getMaxNearbySetting(context, instance, PerBlockSettingType.JUMPS));
            }
        } else {
            openboatutils$coyoteTimer--;

            if (openboatutils$coyoteTimer == -1) {
                openboatutils$remaining_jumps--;
            }
        }

        float jumpForce = openboatutils$getAverageNearbySetting(context, instance, PerBlockSettingType.JUMP_FORCE);

        boolean jumping = minecraft.options.keyJump.isDown();

        if (!jumping) openboatutils$debounce = false;

        if (openboatutils$remaining_jumps > 0 && jumpForce != 0f && jumping && !openboatutils$debounce) {
            Vec3 velocity = instance.getDeltaMovement();
            instance.setDeltaMovement(velocity.x, jumpForce, velocity.z);

            openboatutils$coyoteTimer = -1;
            openboatutils$remaining_jumps--;
            openboatutils$debounce = true;
        }
    }

    @Inject(method = "floatBoat", at = @At("TAIL"))
    private void openboatutils$applyUnderwaterTravelVerticalVelocity(CallbackInfo ci) {
        AbstractBoat instance = (AbstractBoat) (Object) this;
        if (openboatutils$boatFlyInAir && OpenBoatUtils.instance.hasBoatFly()) {
            if (!instance.level().isClientSide()) return;
            Vec3 velocity = instance.getDeltaMovement();
            double verticalVelocity = Minecraft.getInstance().options.keyJump.isDown() ? 0.27 : -0.10;
            instance.setDeltaMovement(velocity.x, verticalVelocity, velocity.z);
            return;
        }

        if (!openboatutils$underwaterTravelInWater || !OpenBoatUtils.instance.hasUnderwaterTravel()) return;

        Vec3 velocity = instance.getDeltaMovement();
        double verticalVelocity = Minecraft.getInstance().options.keyJump.isDown() ? 0.18 : -0.04;
        instance.setDeltaMovement(velocity.x, verticalVelocity, velocity.z);
    }

    @Redirect(method = "getPaddleSound", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;getStatus()Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat$Status;"))
    AbstractBoat.Status paddleHook(AbstractBoat instance) {
        return hookCheckLocation(instance, false);
    }

    @Redirect(method = {"tick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;getStatus()Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat$Status;"))
    AbstractBoat.Status tickHook(AbstractBoat instance) {
        return hookCheckLocation(instance, true);
    }

    @Unique
    AbstractBoat.Status hookCheckLocation(AbstractBoat instance, boolean is_tick) {
        BoatMixin mixedInstance = (BoatMixin) (Object) instance;

        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        assert mixedInstance != null;

        mixedInstance.openboatutils$setStepHeight(0f);

        AbstractBoat.Status loc = this.getStatus();
        AbstractBoat.Status original_loc = loc;

        if (is_tick) {
            openboatutils$underwaterTravelInWater = false;
            openboatutils$boatFlyInAir = false;
        }

        if (!instance.level().isClientSide()) {
            boolean boatFly = instance.getPassengers().stream()
                    .filter(ServerPlayer.class::isInstance)
                    .map(ServerPlayer.class::cast)
                    .anyMatch(player -> ServerCommands.isBoatFlyEnabled(player.getUUID()));
            if (is_tick) openboatutils$boatFlyInAir = boatFly && original_loc == AbstractBoat.Status.IN_AIR;
            if (boatFly && original_loc == AbstractBoat.Status.IN_AIR) {
                return AbstractBoat.Status.IN_WATER;
            }
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return loc;
        Player player = minecraft.player;
        if (player == null) return loc;
        Entity vehicle = player.getVehicle();
        if (!(vehicle instanceof AbstractBoat boat)) return loc;

        if (!boat.equals(instance)) return loc;
        if (OpenBoatUtils.instance.hasBoatFly() && original_loc == AbstractBoat.Status.IN_AIR) {
            if (is_tick) openboatutils$boatFlyInAir = true;
            return AbstractBoat.Status.IN_WATER;
        }
        if (is_tick) openboatutils$boatFlyInAir = false;

        boolean underwater = loc == AbstractBoat.Status.UNDER_WATER
                || loc == AbstractBoat.Status.UNDER_FLOWING_WATER;
        boolean inWater = loc == AbstractBoat.Status.IN_WATER || underwater;
        boolean underwaterTravel = OpenBoatUtils.instance.hasUnderwaterTravel();
        if (is_tick) openboatutils$underwaterTravelInWater = underwaterTravel && inWater;

        if (context == null) {
            return underwaterTravel && underwater ? AbstractBoat.Status.IN_WATER : loc;
        }

        if (is_tick) oncePerTick(instance, loc, minecraft);

        mixedInstance.openboatutils$setStepHeight(context.getStepSize());

        if (context.hasWaterElevation() && (is_tick || !context.getFixDoubleWaterElevation())
                && !(underwaterTravel && inWater)
                && this.waterLevel > instance.getY() + 0.55) {
            instance.setPos(instance.getX(), this.waterLevel += 1.0, instance.getZ());
            Vec3 velocity = instance.getDeltaMovement();
            instance.setDeltaMovement(velocity.x, 0.0, velocity.z);
            return AbstractBoat.Status.IN_WATER;
        }

        if (OpenBoatUtils.instance.hasUnderwaterTravel() && underwater) {
            return AbstractBoat.Status.IN_WATER;
        }

        if (underwater) {
            return loc;
        }

        if (this.checkInWater()) {
            loc = AbstractBoat.Status.IN_WATER;
        }

        if (original_loc == AbstractBoat.Status.IN_AIR && context.hasAirControl()) {
            Float slipperiness = context.getBlockSlipperiness(BuiltInRegistries.BLOCK.getKey(Blocks.AIR));

            if (slipperiness == null) slipperiness = context.getDefaultSlipperiness();

            this.landFriction = slipperiness;
            loc = AbstractBoat.Status.ON_LAND;
        }

        return loc;
    }

    @Redirect(method = "getGroundFriction", at = @At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;getFriction()F"))
    float getFriction(Block block) {

        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return block.getFriction();

        Float slipperiness = context.getBlockSlipperiness(BuiltInRegistries.BLOCK.getKey(block));

        if (slipperiness != null) return slipperiness;

        return context.getDefaultSlipperiness();
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    void canCollideHook(Entity other, CallbackInfoReturnable<Boolean> ci) {

        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return;

        CollisionMode mode = context.getCollisionMode();

        // TODO: investigate this logic

        if (mode == CollisionMode.VANILLA) return;

        if ((mode == CollisionMode.NO_BOATS_OR_PLAYERS || mode == CollisionMode.NO_BOATS_OR_PLAYERS_PLUS_FILTER) &&
                (other instanceof AbstractBoat || other instanceof Player)) {
            ci.setReturnValue(false);
            ci.cancel();
            return;
        }
        if (mode == CollisionMode.NO_ENTITIES) {
            ci.setReturnValue(false);
            ci.cancel();
            return;
        }
        if ((mode == CollisionMode.ENTITYTYPE_FILTER || mode == CollisionMode.NO_BOATS_OR_PLAYERS_PLUS_FILTER) &&
                (context.isEntityTypeFiltered(other.getType()))) {
            ci.setReturnValue(false);
            ci.cancel();
            return;
        }
    }

    @Inject(method = "checkFallDamage", at = @At("HEAD"), cancellable = true)
    void fallHook(double y, boolean onGround, BlockState state, BlockPos pos, CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (openboatutils$isBoatFlyEnabled(boat)) {
            openboatutils$resetFallDistance(boat);
            ci.cancel();
            return;
        }

        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return;

        if (!context.hasFallDamage()) ci.cancel();
    }


    @ModifyVariable(method = "floatBoat", at = @At("STORE"), ordinal = 0)
    private double applyConfiguredGravity(double vanillaGravity) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();
        return context != null && this.status == AbstractBoat.Status.IN_AIR
                ? context.getGravityForce()
                : vanillaGravity;
    }

    @Redirect(method = "controlBoat", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;deltaRotation:F", opcode = Opcodes.PUTFIELD))
    private void redirectYawVelocityIncrement(AbstractBoat instance, float deltaRotation) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) {
            this.deltaRotation = deltaRotation;
            return;
        }
        float original_delta = deltaRotation - this.deltaRotation;
        // sign isn't needed here because the vanilla acceleration is exactly 1,
        // but I suppose this helps if mojang ever decides to change that value for some reason

        float yaw_accel = openboatutils$getAverageNearbySetting(context, instance, PerBlockSettingType.YAW_ACCEL);

        this.deltaRotation += Mth.sign(original_delta) * yaw_accel;
    }

    // a whole lotta modifyconstants because mojang put the acceleration values in literals
    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.04f, ordinal = 0))
    private float forwardsAccel(float original) {
        ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return original;

        return openboatutils$getAverageNearbySetting(context, (AbstractBoat) (Object) this, PerBlockSettingType.FORWARDS_ACCEL);
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.005f, ordinal = 0))
    private float turnAccel(float original) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return original;

        return openboatutils$getAverageNearbySetting(context, (AbstractBoat) (Object) this, PerBlockSettingType.TURN_FORWARDS_ACCEL);
    }

    @ModifyConstant(method = "controlBoat", constant = @Constant(floatValue = 0.005f, ordinal = 1))
    private float backwardsAccel(float original) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) return original;

        return openboatutils$getAverageNearbySetting(context, (AbstractBoat) (Object) this, PerBlockSettingType.BACKWARDS_ACCEL);
    }

    @Redirect(method = "controlBoat", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;inputUp:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private boolean inputUpHook(AbstractBoat instance) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null || !context.hasAllowAccelStacking()) return this.inputUp;

        return false;
    }

    @Redirect(method = "controlBoat", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;inputDown:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private boolean inputDownHook(AbstractBoat instance) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context != null) {
            float brakeSlipperiness = openboatutils$getAverageNearbySetting(context, instance, PerBlockSettingType.BRAKE_SLIPPERINESS);
            if (brakeSlipperiness != 1f) {
                return false;
            }
        }

        if (context == null || !context.hasAllowAccelStacking()) return ((BoatAccessor) instance).getPressingBack();

        return false;
    }

    @Inject(
            method = "floatBoat",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;setDeltaMovement(DDD)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void hookSlipperiness(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();
        if (context != null) {
            float lateralSlipperiness = openboatutils$getAverageNearbySetting(context, boat, PerBlockSettingType.LATERAL_SLIPPERINESS);
            if (lateralSlipperiness != 1f) openboatutils$applyLateralSlipperiness(boat, lateralSlipperiness);

            float maxSpeed = openboatutils$getAverageNearbySetting(context, boat, PerBlockSettingType.MAX_SPEED);
            float maxSpeedResistance = openboatutils$getAverageNearbySetting(context, boat, PerBlockSettingType.MAX_SPEED_RESISTANCE);

            if (maxSpeed >= 0) openboatutils$applyMaxSpeedResistance(boat, maxSpeed, maxSpeedResistance);

            if (inputDown) {
                float brakeSlipperiness = openboatutils$getAverageNearbySetting(context, boat, PerBlockSettingType.BRAKE_SLIPPERINESS);
                if (brakeSlipperiness != 1f) openboatutils$applyBrakeSlipperiness(boat, brakeSlipperiness);
            }
        }
    }

    @Unique
    private void openboatutils$applyLateralSlipperiness(AbstractBoat boat, float slipperiness) {
        Vec3 velocity = boat.getDeltaMovement();

        float grip = 1 - slipperiness;
        double yaw = Math.toRadians(boat.getYRot());

        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 velocityXZ = new Vec3(velocity.x, 0, velocity.z);
        Vec3 alongForward = forward.scale(velocityXZ.dot(forward));
        Vec3 lateralSlip = velocityXZ.subtract(alongForward);

        Vec3 gripForce = lateralSlip.scale(grip);

        boat.setDeltaMovement(
                velocity.x - gripForce.x,
                velocity.y,
                velocity.z - gripForce.z
        );
    }

    @Unique
    private void openboatutils$applyBrakeSlipperiness(AbstractBoat boat, float slipperiness) {
        Vec3 velocity = boat.getDeltaMovement();

        boat.setDeltaMovement(
                velocity.x * slipperiness,
                velocity.y,
                velocity.z * slipperiness
        );
    }

    @Unique
    private void openboatutils$applyMaxSpeedResistance(AbstractBoat boat, float maxSpeed, float maxSpeedResistance) {
        Vec3 velocity = boat.getDeltaMovement();

        double horizonalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);

        // it's a little goofy because all per block settings are floats, but it doesn't matter
        float extraSpeed = (float) Math.max(0, horizonalSpeed - maxSpeed);

        if (extraSpeed > 0) {
            float multiplier = 1f - (extraSpeed * maxSpeedResistance);

            boat.setDeltaMovement(
                    velocity.x * multiplier,
                    velocity.y,
                    velocity.z * multiplier
            );
        }
    }

    // UNDER_FLOWING_WATER
    @ModifyConstant(method="floatBoat", constant = @Constant(floatValue = 0.9F, ordinal = 1))
    private float velocityDecayHook1(float constant) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context != null && context.hasUnderwaterControl()) {
            Float slipperiness = context.getBlockSlipperiness(BuiltInRegistries.BLOCK.getKey(Blocks.WATER));;

            if (slipperiness != null) return slipperiness;

            return context.getDefaultSlipperiness();
        }

        return constant;
    }

    // UNDER_WATER
    @ModifyConstant(method="floatBoat", constant = @Constant(floatValue = 0.45F))
    private float velocityDecayHook2(float constant) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context != null && context.hasUnderwaterControl()) {
            Float slipperiness = context.getBlockSlipperiness(BuiltInRegistries.BLOCK.getKey(Blocks.WATER));;

            if (slipperiness != null) return slipperiness;

            return context.getDefaultSlipperiness();
        }

        return constant;
    }

    // IN_WATER
    @ModifyConstant(method="floatBoat", constant = @Constant(floatValue = 0.9F, ordinal = 0))
    private float velocityDecayHook3(float constant) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context != null && context.hasSurfaceWaterControl()) {
            Float slipperiness = context.getBlockSlipperiness(BuiltInRegistries.BLOCK.getKey(Blocks.WATER));;

            if (slipperiness != null) return slipperiness;

            return context.getDefaultSlipperiness();
        }

        return constant;
    }


    // Increase resolution for wall priority by running move() multiple times in smaller increments
    @Redirect(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void moveHook(AbstractBoat instance, MoverType movementType, Vec3 vec3d) {
        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        if (context == null) {
            instance.move(movementType, vec3d);
            return;
        }

        int resolution = context.getCollisionResolution();

        if (resolution < 1 || resolution > 50) {
            instance.move(movementType, vec3d);
            return;
        }

        Vec3 subMoveVel = instance.getDeltaMovement().scale(1d / resolution);
        for(int i = 0; i < resolution; i++) {
            instance.move(movementType, subMoveVel);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTick(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (openboatutils$isBoatFlyEnabled(boat)) {
            openboatutils$resetFallDistance(boat);
        }
        if (boat.getInterpolation() instanceof LinearInterpolationHandler handler) {
            handler.setInterpolationLength(OpenBoatUtils.instance.getInterpolationCompatibility() ? 10 : 3);
        }

        @Nullable ISettingContext context = OpenBoatUtils.instance.getActiveContext();

        float currentScale = 1f;

        if (context != null) {
            currentScale = context.getScale();
        }

        if (currentScale != openBoatUtils$lastScale) {
            openBoatUtils$lastScale = currentScale;
            boat.refreshDimensions();
        }
    }

    @Unique
    private static boolean openboatutils$isBoatFlyEnabled(AbstractBoat boat) {
        if (boat.level().isClientSide()) {
            Player player = Minecraft.getInstance().player;
            return OpenBoatUtils.instance.hasBoatFly() && player != null && player.getVehicle() == boat;
        }

        return boat.getPassengers().stream()
                .filter(ServerPlayer.class::isInstance)
                .map(ServerPlayer.class::cast)
                .anyMatch(player -> ServerCommands.isBoatFlyEnabled(player.getUUID()));
    }

    @Unique
    private static void openboatutils$resetFallDistance(AbstractBoat boat) {
        boat.fallDistance = 0.0F;
        boat.getPassengers().forEach(passenger -> {
            if (passenger instanceof Player player) {
                player.fallDistance = 0.0F;
            }
        });
    }
}
