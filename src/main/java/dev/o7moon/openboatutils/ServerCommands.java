package dev.o7moon.openboatutils;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.o7moon.openboatutils.network.ClientboundContextPacket;
import dev.o7moon.openboatutils.network.ClientboundSettingsPacket;
import dev.o7moon.openboatutils.network.PlayByteBufChannel;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class ServerCommands {
    private record BorderConfig(BlockState borderState, BlockState targetState) {}

    private static final Map<UUID, BlockState> ACTIVE_TRACKS = new HashMap<>();
    private static final Map<UUID, BorderConfig> ACTIVE_BORDERS = new HashMap<>();
    private static final Set<UUID> UNDERWATER_TRAVEL = new HashSet<>();
    private static final Set<UUID> BOAT_FLY = new HashSet<>();
    private static final PermissionProviderCheck<CommandSourceStack> GAMEMASTER_PERMISSION =
            Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
    private static final BlockPos.MutableBlockPos BORDER_SCAN_CENTER = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos BORDER_SCAN_TARGET = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos BORDER_SCAN_NEIGHBOR = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos BORDER_SCAN_BELOW = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos BORDER_SCAN_ABOVE = new BlockPos.MutableBlockPos();
    private static int borderScanTicks;

    private ServerCommands() {}

    public static void registerCommands() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCreateTracks(server);
            if ((++borderScanTicks & 1) == 0) {
                tickCreateBorders(server);
            }
            reapplyUnderwaterTravelEffects(server);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ACTIVE_TRACKS.remove(handler.player.getUUID());
            ACTIVE_BORDERS.remove(handler.player.getUUID());
            UNDERWATER_TRAVEL.remove(handler.player.getUUID());
            BOAT_FLY.remove(handler.player.getUUID());
            handler.player.removeEffect(MobEffects.WATER_BREATHING);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            registerBoatFeedback(dispatcher);
            registerUnderwaterTravel(dispatcher);
            registerBoatFly(dispatcher);
            dispatcher.register(Commands.literal("boathelp").executes(context -> executeBoatHelp(context.getSource())));
            registerNoArgumentContext(dispatcher, "reset", ClientboundContextPacket.RESET_ALL_CONTEXTS);
            registerNoArgumentContext(dispatcher, "boatreset", ClientboundContextPacket.RESET_ALL_CONTEXTS);
            dispatcher.register(Commands.literal("obu")
                    .then(Commands.literal("reset").executes(context ->
                            executeContext(context, ClientboundContextPacket.RESET_ALL_CONTEXTS, null))));
            dispatcher.register(Commands.literal("openboatutils")
                    .then(Commands.literal("reset").executes(context ->
                            executeContext(context, ClientboundContextPacket.RESET_ALL_CONTEXTS, null))));
            registerFloat(dispatcher, "stepsize", "size", ClientboundSettingsPacket.SET_STEP_HEIGHT);
            registerFloat(dispatcher, "defaultslipperiness", "slipperiness", ClientboundSettingsPacket.SET_DEFAULT_SLIPPERINESS);
            registerFloatAndString(dispatcher, "blockslipperiness", "slipperiness", "blocks", ClientboundSettingsPacket.SET_BLOCKS_SLIPPERINESS);
            registerBoolean(dispatcher, "aircontrol", "enabled", ClientboundSettingsPacket.SET_AIR_CONTROL);
            registerBoolean(dispatcher, "waterelevation", "enabled", ClientboundSettingsPacket.SET_BOAT_WATER_ELEVATION);
            registerBoolean(dispatcher, "falldamage", "enabled", ClientboundSettingsPacket.SET_BOAT_FALL_DAMAGE);
            registerFloat(dispatcher, "jumpforce", "force", ClientboundSettingsPacket.SET_BOAT_JUMP_FORCE);
            registerMode(dispatcher, "boatmode", ClientboundSettingsPacket.SET_MODE);
            registerDouble(dispatcher, "boatgravity", "gravity", ClientboundSettingsPacket.SET_GRAVITY);
            registerFloat(dispatcher, "setyawaccel", "accel", ClientboundSettingsPacket.SET_YAW_ACCEL);
            registerFloat(dispatcher, "setforwardaccel", "accel", ClientboundSettingsPacket.SET_FORWARD_ACCEL);
            registerFloat(dispatcher, "setbackwardaccel", "accel", ClientboundSettingsPacket.SET_BACKWARD_ACCEL);
            registerFloat(dispatcher, "setturnforwardaccel", "accel", ClientboundSettingsPacket.SET_TURN_ACCEL);
            registerBoolean(dispatcher, "allowaccelstacking", "allow", ClientboundSettingsPacket.ALLOW_ACCEL_STACKING);
            registerBoolean(dispatcher, "underwatercontrol", "enabled", ClientboundSettingsPacket.SET_UNDERWATER_CONTROL);
            registerBoolean(dispatcher, "surfacewatercontrol", "enabled", ClientboundSettingsPacket.SET_SURFACE_WATER_CONTROL);
            registerMode(dispatcher, "exclusiveboatmode", ClientboundSettingsPacket.SET_EXCLUSIVE_MODE);
            registerInteger(dispatcher, "coyotetime", "ticks", ClientboundSettingsPacket.SET_COYOTE_TIME);
            registerBoolean(dispatcher, "waterjumping", "enabled", ClientboundSettingsPacket.SET_WATER_JUMPING);
            registerFloat(dispatcher, "swimforce", "force", ClientboundSettingsPacket.SET_SWIM_FORCE);
            registerString(dispatcher, "removeblockslipperiness", "blocks", ClientboundSettingsPacket.REMOVE_BLOCKS_SLIPPERINESS);
            registerNoArgument(dispatcher, "clearslipperiness", ClientboundSettingsPacket.CLEAR_SLIPPERINESS);
            registerModeSeries(dispatcher, "modeseries", ClientboundSettingsPacket.MODE_SERIES);
            registerModeSeries(dispatcher, "exclusivemodeseries", ClientboundSettingsPacket.EXCLUSIVE_MODE_SERIES);
            registerBlockSetting(dispatcher);
            registerInteger(dispatcher, "collisionmode", "ID",
                    new IntegerArgument(MinMaxBounds.Bounds.between(0, CollisionMode.values().length - 1)),
                    ClientboundSettingsPacket.SET_COLLISION_MODE);
            registerBoolean(dispatcher, "stepwhilefalling", "enabled", ClientboundSettingsPacket.SET_STEP_WHILE_FALLING);
            registerBoolean(dispatcher, "setinterpolationten", "enabled", ClientboundSettingsPacket.SET_INTERPOLATION_COMPAT);
            registerInteger(dispatcher, "setcollisionresolution", "resolution",
                    new IntegerArgument(MinMaxBounds.Bounds.between(1, 50)),
                    ClientboundSettingsPacket.SET_COLLISION_RESOLUTION);
            registerNoArgument(dispatcher, "clearcollisionfilter", ClientboundSettingsPacket.CLEAR_COLLISION_ENTITYTYPE_FILTER);
            registerString(dispatcher, "addcollisionfilter", "entitytypes", ClientboundSettingsPacket.ADD_COLLISION_ENTITYTYPE_FILTER);
            registerContextCommand(dispatcher, "switchcontext", ClientboundContextPacket.SWITCH_CONTEXT);
            registerContextCommand(dispatcher, "dropcontext", ClientboundContextPacket.DROP_CONTEXT);
            registerFloat(dispatcher, "setwalltapmultiplier", "multiplier", ClientboundSettingsPacket.SET_WALLTAP_MULTIPLIER);
            registerInteger(dispatcher, "setjumps", "jumps", ClientboundSettingsPacket.SET_JUMPS);
            registerFloat(dispatcher, "setscale", "scale", ClientboundSettingsPacket.SET_SCALE);
            registerFloat(dispatcher, "setstepupslipperiness", "slipperiness", ClientboundSettingsPacket.SET_STEP_UP_SLIPPERINESS);
            registerBoolean(dispatcher, "setresetonworldload", "enabled", ClientboundSettingsPacket.SET_RESET_ON_WORLD_LOAD);
            registerBoolean(dispatcher, "fixdoublewaterelevation", "enabled", ClientboundSettingsPacket.SET_FIX_DOUBLE_WATER_ELEVATION);
            registerFloat(dispatcher, "setlateralslipperiness", "slipperiness", ClientboundSettingsPacket.SET_LATERAL_SLIPPERINESS);
            registerFloat(dispatcher, "setbrakeslipperiness", "brakeslipperiness", ClientboundSettingsPacket.SET_BRAKE_SLIPPERINESS);
            registerImpulse(dispatcher, "applyimpulse", ClientboundSettingsPacket.APPLY_IMPULSE);
            registerImpulse(dispatcher, "applyimpulserelative", ClientboundSettingsPacket.APPLY_IMPULSE_RELATIVE);
            registerBoolean(dispatcher, "setmultistepping", "enabled", ClientboundSettingsPacket.SET_MULTI_STEPPING);
            registerFloat(dispatcher, "setmaxspeed", "maxspeed", ClientboundSettingsPacket.SET_MAX_SPEED);
            registerFloat(dispatcher, "setmaxspeedresistance", "resistance", ClientboundSettingsPacket.SET_MAX_SPEED_RESISTANCE);
            registerBoolean(dispatcher, "sethoneycompat", "enabled", ClientboundSettingsPacket.SET_HONEY_COMPATIBILITY);
            dispatcher.register(Commands.literal("createtrack")
                    .requires(GAMEMASTER_PERMISSION)
                    .then(Commands.literal("false")
                            .executes(context -> executeCreateTrack(context, null, false)))
                    .then(Commands.argument("block", BlockStateArgument.INSTANCE.toBrigadier())
                            .then(Commands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                                    .executes(context -> executeCreateTrack(
                                            context,
                                            BlockStateArgument.getBlock(context, "block").getState(),
                                            BooleanArgument.getBool(context, "enabled"))))));
            var borderEnabledArgument = Commands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                    .executes(context -> {
                        BorderConfig config = null;
                        if (BooleanArgument.getBool(context, "enabled")) {
                            config = new BorderConfig(
                                    BlockStateArgument.getBlock(context, "borderBlock").getState(),
                                    BlockStateArgument.getBlock(context, "targetBlock").getState());
                        }
                        return executeCreateBorder(context, config);
                    });
            dispatcher.register(Commands.literal("createborder")
                    .requires(GAMEMASTER_PERMISSION)
                    .then(Commands.literal("false")
                            .executes(context -> executeCreateBorder(context, null)))
                    .then(Commands.argument("borderBlock", BlockStateArgument.INSTANCE.toBrigadier())
                            .then(Commands.argument("targetBlock", BlockStateArgument.INSTANCE.toBrigadier())
                                    .then(borderEnabledArgument))));
        });
    }

    private static int executeCreateTrack(
            CommandContext<CommandSourceStack> context,
            @Nullable BlockState blockState,
            boolean enabled
    ) {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntity();
        ServerPlayer player = entity instanceof ServerPlayer serverPlayer
                ? serverPlayer
                : source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("This command can only be used by a player."));
            return 0;
        }

        if (enabled) {
            ACTIVE_TRACKS.put(player.getUUID(), blockState);
        } else {
            ACTIVE_TRACKS.remove(player.getUUID());
        }

        if (OpenBoatUtils.instance.getBoatFeedback()) {
            String message = enabled
                    ? "Track building enabled with " + blockState.getBlock() + "."
                    : "Track building disabled.";
            source.sendSuccess(() -> Component.literal("OpenBoatUtils: " + message), false);
        }
        return 1;
    }

    private static void tickCreateTracks(MinecraftServer server) {
        for (Map.Entry<UUID, BlockState> entry : ACTIVE_TRACKS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;

            BlockPos center = player.blockPosition().below();
            BlockState blockState = entry.getValue();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos position = center.offset(dx, 0, dz);
                    if (!player.level().getBlockState(position).equals(blockState)) {
                        player.level().setBlock(position, blockState, 3);
                    }
                }
            }
        }
    }

    private static int executeCreateBorder(
            CommandContext<CommandSourceStack> context,
            @Nullable BorderConfig config
    ) {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntity();
        ServerPlayer player = entity instanceof ServerPlayer serverPlayer
                ? serverPlayer
                : source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("This command can only be used as a player."));
            return 0;
        }

        if (config != null) {
            ACTIVE_BORDERS.put(player.getUUID(), config);
        } else {
            ACTIVE_BORDERS.remove(player.getUUID());
        }

        if (OpenBoatUtils.instance.getBoatFeedback()) {
            String message = config != null
                    ? "Border building enabled around " + config.targetState().getBlock()
                    + " using " + config.borderState().getBlock() + "."
                    : "Border building disabled.";
            source.sendSuccess(() -> Component.literal("OpenBoatUtils: " + message), false);
        }
        return 1;
    }

    private static void tickCreateBorders(MinecraftServer server) {
        for (Map.Entry<UUID, BorderConfig> entry : ACTIVE_BORDERS.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;

            BORDER_SCAN_CENTER.set(player.getX(), player.getY(), player.getZ());
            BorderConfig config = entry.getValue();
            Block targetBlock = config.targetState().getBlock();
            BlockState borderState = config.borderState();
            for (int dx = -15; dx <= 15; dx++) {
                for (int dy = -15; dy <= 15; dy++) {
                    for (int dz = -15; dz <= 15; dz++) {
                        BORDER_SCAN_TARGET.setWithOffset(BORDER_SCAN_CENTER, dx, dy, dz);
                        if (!player.level().getBlockState(BORDER_SCAN_TARGET).is(targetBlock)) continue;

                        placeBorderIfAir(player, BORDER_SCAN_TARGET, 1, 0, 0, borderState, targetBlock);
                        placeBorderIfAir(player, BORDER_SCAN_TARGET, -1, 0, 0, borderState, targetBlock);
                        placeBorderIfAir(player, BORDER_SCAN_TARGET, 0, 0, 1, borderState, targetBlock);
                        placeBorderIfAir(player, BORDER_SCAN_TARGET, 0, 0, -1, borderState, targetBlock);
                    }
                }
            }
        }
    }

    private static void placeBorderIfAir(
            ServerPlayer player,
            BlockPos.MutableBlockPos targetPosition,
            int dx,
            int dy,
            int dz,
            BlockState borderState,
            Block targetBlock
    ) {
        BORDER_SCAN_NEIGHBOR.setWithOffset(targetPosition, dx, dy, dz);
        var level = player.level();
        if (!level.getBlockState(BORDER_SCAN_NEIGHBOR).isAir()) return;

        BORDER_SCAN_BELOW.setWithOffset(BORDER_SCAN_NEIGHBOR, 0, -1, 0);
        if (level.getBlockState(BORDER_SCAN_BELOW).is(targetBlock)) return;

        BORDER_SCAN_ABOVE.setWithOffset(BORDER_SCAN_NEIGHBOR, 0, 1, 0);
        if (level.getBlockState(BORDER_SCAN_ABOVE).is(targetBlock)) return;

        level.setBlock(BORDER_SCAN_NEIGHBOR, borderState, 3);
    }

    private static void reapplyUnderwaterTravelEffects(MinecraftServer server) {
        for (UUID playerId : UNDERWATER_TRAVEL) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null && !player.hasEffect(MobEffects.WATER_BREATHING)) {
                player.addEffect(new MobEffectInstance(
                        MobEffects.WATER_BREATHING,
                        MobEffectInstance.INFINITE_DURATION,
                        0,
                        false,
                        false,
                        false
                ));
            }
        }
    }

    public static boolean isUnderwaterTravelEnabled(UUID playerId) {
        return UNDERWATER_TRAVEL.contains(playerId);
    }

    public static boolean isBoatFlyEnabled(UUID playerId) {
        return BOAT_FLY.contains(playerId);
    }

    private static void registerBoatFly(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("boatfly")
                .requires(GAMEMASTER_PERMISSION)
                .then(Commands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                        .executes(context -> executeBoatFly(
                                context, BooleanArgument.getBool(context, "enabled")))));
    }

    private static int executeBoatFly(CommandContext<CommandSourceStack> context, boolean enabled) {
        return sendToTargets(context, "Sky flight " + (enabled ? "enabled." : "disabled."),
                OpenBoatUtils.SETTING_CHANNEL, player -> {
                    if (enabled) BOAT_FLY.add(player.getUUID());
                    else BOAT_FLY.remove(player.getUUID());
                    sendBoatFlySetting(player, enabled);
                }, true);
    }

    private static void sendBoatFlySetting(ServerPlayer player, boolean enabled) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeShort(ClientboundSettingsPacket.SET_BOAT_FLY.ordinal());
        buf.writeBoolean(enabled);
        OpenBoatUtils.SETTING_CHANNEL.sendPacketS2C(player, buf);
    }

    private static int executeBoatHelp(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("OpenBoatUtils commands")
                .withStyle(ChatFormatting.GOLD), false);
        for (BoatHelpEntry entry : BOAT_HELP) {
            source.sendSuccess(() -> Component.literal(entry.command())
                    .withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(" - " + entry.description() + " Example: " + entry.example())
                            .withStyle(ChatFormatting.GRAY)), false);
        }
        return 1;
    }

    private record BoatHelpEntry(String command, String description, String example) {}

    private static final List<BoatHelpEntry> BOAT_HELP = List.of(
            new BoatHelpEntry("/boatfly <true|false>", "Enable mid-air boat flight.", "/boatfly true"),
            new BoatHelpEntry("/underwatertravel <true|false>", "Enable underwater boat travel.", "/underwatertravel true"),
            new BoatHelpEntry("/createtrack <block> <true|false>", "Build a track beneath you.", "/createtrack minecraft:stone true"),
            new BoatHelpEntry("/createborder <borderBlock> <targetBlock> <true|false>", "Build borders around a block type.", "/createborder minecraft:glass minecraft:stone true"),
            new BoatHelpEntry("/boatreset", "Reset all boat settings.", "/boatreset"),
            new BoatHelpEntry("/boatfeedback [true|false]", "Toggle command feedback.", "/boatfeedback false"),
            new BoatHelpEntry("/boathelp", "Show this command list.", "/boathelp"),
            new BoatHelpEntry("/reset", "Reset all boat settings.", "/reset"),
            new BoatHelpEntry("/obu reset", "Reset all boat settings.", "/obu reset"),
            new BoatHelpEntry("/openboatutils reset", "Reset all boat settings.", "/openboatutils reset"),
            new BoatHelpEntry("/stepsize <size>", "Set boat step height.", "/stepsize 1"),
            new BoatHelpEntry("/defaultslipperiness <value>", "Set default surface slipperiness.", "/defaultslipperiness 0.6"),
            new BoatHelpEntry("/blockslipperiness <value> <blocks>", "Set slipperiness for blocks.", "/blockslipperiness 0.8 minecraft:ice"),
            new BoatHelpEntry("/aircontrol <true|false>", "Toggle boat air control.", "/aircontrol true"),
            new BoatHelpEntry("/waterelevation <true|false>", "Toggle water elevation.", "/waterelevation true"),
            new BoatHelpEntry("/falldamage <true|false>", "Toggle boat fall damage.", "/falldamage false"),
            new BoatHelpEntry("/jumpforce <force>", "Set boat jump force.", "/jumpforce 0.5"),
            new BoatHelpEntry("/boatmode <mode>", "Set a boat physics mode.", "/boatmode VANILLA"),
            new BoatHelpEntry("/boatgravity <gravity>", "Set boat gravity.", "/boatgravity -0.04"),
            new BoatHelpEntry("/setyawaccel <accel>", "Set yaw acceleration.", "/setyawaccel 1"),
            new BoatHelpEntry("/setforwardaccel <accel>", "Set forward acceleration.", "/setforwardaccel 0.04"),
            new BoatHelpEntry("/setbackwardaccel <accel>", "Set backward acceleration.", "/setbackwardaccel 0.005"),
            new BoatHelpEntry("/setturnforwardaccel <accel>", "Set turning acceleration.", "/setturnforwardaccel 0.005"),
            new BoatHelpEntry("/allowaccelstacking <true|false>", "Toggle acceleration stacking.", "/allowaccelstacking true"),
            new BoatHelpEntry("/underwatercontrol <true|false>", "Toggle underwater boat control.", "/underwatercontrol true"),
            new BoatHelpEntry("/surfacewatercontrol <true|false>", "Toggle surface-water boat control.", "/surfacewatercontrol true"),
            new BoatHelpEntry("/exclusiveboatmode <mode>", "Set an exclusive physics mode.", "/exclusiveboatmode VANILLA"),
            new BoatHelpEntry("/coyotetime <ticks>", "Set coyote-time ticks.", "/coyotetime 3"),
            new BoatHelpEntry("/waterjumping <true|false>", "Toggle jumping in water.", "/waterjumping true"),
            new BoatHelpEntry("/swimforce <force>", "Set underwater swim force.", "/swimforce 0.1"),
            new BoatHelpEntry("/removeblockslipperiness <blocks>", "Remove block slipperiness overrides.", "/removeblockslipperiness minecraft:ice"),
            new BoatHelpEntry("/clearslipperiness", "Clear slipperiness overrides.", "/clearslipperiness"),
            new BoatHelpEntry("/modeseries <mode,...>", "Apply a sequence of physics modes.", "/modeseries VANILLA"),
            new BoatHelpEntry("/exclusivemodeseries <mode,...>", "Apply exclusive physics modes.", "/exclusivemodeseries VANILLA"),
            new BoatHelpEntry("/setblocksetting <setting> <value> <blocks>", "Set a per-block physics setting.", "/setblocksetting FORWARDS_ACCEL 0.04 minecraft:ice"),
            new BoatHelpEntry("/collisionmode <id>", "Set boat collision behavior.", "/collisionmode 0"),
            new BoatHelpEntry("/stepwhilefalling <true|false>", "Toggle stepping while falling.", "/stepwhilefalling true"),
            new BoatHelpEntry("/setinterpolationten <true|false>", "Toggle ten-tick interpolation.", "/setinterpolationten true"),
            new BoatHelpEntry("/setcollisionresolution <resolution>", "Set collision resolution.", "/setcollisionresolution 4"),
            new BoatHelpEntry("/clearcollisionfilter", "Clear entity collision filters.", "/clearcollisionfilter"),
            new BoatHelpEntry("/addcollisionfilter <entitytypes>", "Add entity types to the collision filter.", "/addcollisionfilter minecraft:creeper"),
            new BoatHelpEntry("/switchcontext <identifier>", "Switch the active context.", "/switchcontext example:fast"),
            new BoatHelpEntry("/dropcontext <identifier>", "Drop a stored context.", "/dropcontext example:fast"),
            new BoatHelpEntry("/setwalltapmultiplier <multiplier>", "Set wall-tap force.", "/setwalltapmultiplier 1"),
            new BoatHelpEntry("/setjumps <jumps>", "Set the number of boat jumps.", "/setjumps 2"),
            new BoatHelpEntry("/setscale <scale>", "Set boat scale.", "/setscale 1"),
            new BoatHelpEntry("/setstepupslipperiness <value>", "Set step-up slipperiness.", "/setstepupslipperiness 1"),
            new BoatHelpEntry("/setresetonworldload <true|false>", "Toggle reset on world load.", "/setresetonworldload true"),
            new BoatHelpEntry("/fixdoublewaterelevation <true|false>", "Toggle double water-elevation fix.", "/fixdoublewaterelevation true"),
            new BoatHelpEntry("/setlateralslipperiness <value>", "Set lateral slipperiness.", "/setlateralslipperiness 1"),
            new BoatHelpEntry("/setbrakeslipperiness <value>", "Set brake slipperiness.", "/setbrakeslipperiness 1"),
            new BoatHelpEntry("/applyimpulse <x> <y> <z>", "Apply a world-space impulse.", "/applyimpulse 0 1 0"),
            new BoatHelpEntry("/applyimpulserelative <x> <y> <z>", "Apply a boat-relative impulse.", "/applyimpulserelative 0 1 0"),
            new BoatHelpEntry("/setmultistepping <true|false>", "Toggle multi-step collision handling.", "/setmultistepping true"),
            new BoatHelpEntry("/setmaxspeed <speed>", "Set maximum boat speed.", "/setmaxspeed 1"),
            new BoatHelpEntry("/setmaxspeedresistance <resistance>", "Set max-speed resistance.", "/setmaxspeedresistance 0.1"),
            new BoatHelpEntry("/sethoneycompat <true|false>", "Toggle honey-block compatibility.", "/sethoneycompat true"),
            new BoatHelpEntry("/sendversionpacket", "Send the mod version packet.", "/sendversionpacket")
    );

    private static void registerBoatFeedback(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("boatfeedback")
                .executes(context -> {
                    boolean enabled = !OpenBoatUtils.instance.getBoatFeedback();
                    OpenBoatUtils.instance.setBoatFeedback(enabled);
                    return reportBoatFeedback(context, enabled);
                })
                .then(Commands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                        .executes(context -> {
                            boolean enabled = BooleanArgument.getBool(context, "enabled");
                            OpenBoatUtils.instance.setBoatFeedback(enabled);
                            return reportBoatFeedback(context, enabled);
                        })));
    }

    private static int reportBoatFeedback(CommandContext<CommandSourceStack> context, boolean enabled) {
        context.getSource().sendSuccess(() -> Component.literal(
                "OpenBoatUtils: /boatfeedback command feedback is now " + (enabled ? "ON" : "OFF") + "."), false);
        return 1;
    }

    private static void registerUnderwaterTravel(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("underwatertravel")
                .requires(GAMEMASTER_PERMISSION)
                .then(Commands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                        .executes(context -> executeUnderwaterTravel(
                                context, BooleanArgument.getBool(context, "enabled")))));
    }

    private static int executeUnderwaterTravel(
            CommandContext<CommandSourceStack> context,
            boolean enabled
    ) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Entity entity = source.getEntity();
        ServerPlayer player = entity instanceof ServerPlayer serverPlayer
                ? serverPlayer
                : source.getPlayerOrException();
        if (!OpenBoatUtils.SETTING_CHANNEL.canSend(player)) {
            source.sendFailure(Component.literal("The target player does not have OpenBoatUtils installed and connected."));
            return 0;
        }

        if (enabled) {
            UNDERWATER_TRAVEL.add(player.getUUID());
            player.addEffect(new MobEffectInstance(
                    MobEffects.WATER_BREATHING,
                    MobEffectInstance.INFINITE_DURATION,
                    0,
                    false,
                    false,
                    false
            ));
        } else {
            UNDERWATER_TRAVEL.remove(player.getUUID());
            player.removeEffect(MobEffects.WATER_BREATHING);
        }
        sendUnderwaterTravelSetting(player, enabled);

        if (OpenBoatUtils.instance.getBoatFeedback()) {
            source.sendSuccess(() -> Component.literal(
                    "OpenBoatUtils: Underwater travel " + (enabled ? "enabled." : "disabled.")), false);
        }
        return 1;
    }

    private static void sendUnderwaterTravelSetting(ServerPlayer player, boolean enabled) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeShort(ClientboundSettingsPacket.SET_UNDERWATER_TRAVEL.ordinal());
        buf.writeBoolean(enabled);
        OpenBoatUtils.SETTING_CHANNEL.sendPacketS2C(player, buf);
    }

    private static void registerNoArgument(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(Commands.literal(name).executes(context ->
                executeSettings(context, packet, unused -> {})));
    }

    private static void registerNoArgumentContext(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundContextPacket packet
    ) {
        dispatcher.register(Commands.literal(name).executes(context ->
                executeContext(context, packet, null)));
    }

    private static void registerFloat(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, new FloatArgument(MinMaxBounds.Bounds.any()), packet,
                FriendlyByteBuf::writeFloat, context -> FloatArgument.getFloat(context, argumentName));
    }

    private static void registerBoolean(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, BooleanArgument.INSTANCE, packet,
                FriendlyByteBuf::writeBoolean, context -> BooleanArgument.getBool(context, argumentName));
    }

    private static void registerInteger(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerInteger(dispatcher, name, argumentName,
                new IntegerArgument(MinMaxBounds.Bounds.any()), packet);
    }

    private static void registerInteger(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            SerializableArgument<Integer> argumentType,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, argumentType, packet, (buf, value) -> {
            if (packet == ClientboundSettingsPacket.SET_COLLISION_MODE) buf.writeShort(value);
            else if (packet == ClientboundSettingsPacket.SET_COLLISION_RESOLUTION) buf.writeByte(value);
            else buf.writeInt(value);
        }, context -> IntegerArgument.getInteger(context, argumentName));
    }

    private static void registerDouble(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, new DoubleArgument(MinMaxBounds.Bounds.any()), packet,
                FriendlyByteBuf::writeDouble, context -> DoubleArgument.getDouble(context, argumentName));
    }

    private static <T> void registerArgument(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            SerializableArgument<T> argumentType,
            ClientboundSettingsPacket packet,
            BiConsumer<FriendlyByteBuf, T> encoder,
            Function<CommandContext<CommandSourceStack>, T> getter
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument(argumentName, argumentType.toBrigadier())
                        .executes(context -> executeSettings(context, packet,
                                buf -> encoder.accept(buf, getter.apply(context))))));
    }

    private static void registerString(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, StringArgument.Greedy.INSTANCE, packet,
                (buf, value) -> buf.writeUtf(value.trim()),
                context -> StringArgument.getString(context, argumentName));
    }

    private static void registerFloatAndString(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            String floatArgument,
            String stringArgument,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument(floatArgument, new FloatArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                        .then(Commands.argument(stringArgument, StringArgument.Greedy.INSTANCE.toBrigadier())
                                .executes(context -> executeSettings(context, packet, buf -> {
                                    buf.writeFloat(FloatArgument.getFloat(context, floatArgument));
                                    buf.writeUtf(StringArgument.getString(context, stringArgument).trim());
                                })))));
    }

    private static void registerMode(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument("mode", StringArgument.Quoted.INSTANCE.toBrigadier())
                        .executes(context -> {
                            Modes mode = parseMode(context, StringArgument.getString(context, "mode"));
                            if (mode == null) return 0;
                            return executeSettings(context, packet, buf -> buf.writeShort(mode.ordinal()));
                        })));
    }

    private static void registerModeSeries(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument("modes", StringArgument.Greedy.INSTANCE.toBrigadier())
                        .executes(context -> {
                            String[] names = StringArgument.getString(context, "modes").split(",");
                            Modes[] modes = new Modes[names.length];
                            for (int i = 0; i < names.length; i++) {
                                modes[i] = parseMode(context, names[i].trim());
                                if (modes[i] == null) return 0;
                            }
                            return executeSettings(context, packet, buf -> {
                                buf.writeShort(modes.length);
                                for (Modes mode : modes) buf.writeShort(mode.ordinal());
                            });
                        })));
    }

    private static Modes parseMode(CommandContext<CommandSourceStack> context, String name) {
        try {
            return Modes.valueOf(name);
        } catch (IllegalArgumentException exception) {
            context.getSource().sendFailure(Component.literal("Invalid mode. Valid modes: "
                    + String.join(", ", Arrays.stream(Modes.values()).map(Enum::name).toList())));
            return null;
        }
    }

    private static void registerBlockSetting(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("setblocksetting")
                .then(Commands.argument("setting", StringArgument.Quoted.INSTANCE.toBrigadier())
                        .then(Commands.argument("value", new FloatArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                .then(Commands.argument("blocks", StringArgument.Greedy.INSTANCE.toBrigadier())
                                        .executes(context -> {
                                            PerBlockSettingType setting;
                                            try {
                                                setting = PerBlockSettingType.valueOf(
                                                        StringArgument.getString(context, "setting"));
                                            } catch (IllegalArgumentException exception) {
                                                context.getSource().sendFailure(Component.literal(
                                                        "Invalid setting. Valid settings: "
                                                                + String.join(", ", Arrays.stream(PerBlockSettingType.values())
                                                                .map(Enum::name).toList())));
                                                return 0;
                                            }
                                            float value = FloatArgument.getFloat(context, "value");
                                            String blocks = StringArgument.getString(context, "blocks");
                                            return executeSettings(context, ClientboundSettingsPacket.SET_PER_BLOCK, buf -> {
                                                buf.writeShort(setting.ordinal());
                                                buf.writeFloat(value);
                                                buf.writeUtf(blocks);
                                            });
                                        })))));
    }

    private static void registerContextCommand(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundContextPacket packet
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument("context", StringArgument.Greedy.INSTANCE.toBrigadier())
                        .executes(context -> {
                            String value = StringArgument.getString(context, "context").trim();
                            Identifier identifier;
                            try {
                                identifier = Identifier.parse(value);
                            } catch (IllegalArgumentException exception) {
                                context.getSource().sendFailure(Component.literal("Invalid context identifier: " + value));
                                return 0;
                            }
                            if (identifier.getNamespace().equals(OpenBoatUtils.NAMESPACE)
                                    && !identifier.equals(OpenBoatUtils.DEFAULT_CONTEXT)) {
                                context.getSource().sendFailure(Component.literal(
                                        "The openboatutils namespace is reserved for the default context."));
                                return 0;
                            }
                            return executeContext(context, packet, identifier);
                        })));
    }

    private static void registerImpulse(
            CommandDispatcher<CommandSourceStack> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(Commands.literal(name)
                .then(Commands.argument("x", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                        .then(Commands.argument("y", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                .then(Commands.argument("z", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                        .executes(context -> {
                                            double x = DoubleArgument.getDouble(context, "x");
                                            double y = DoubleArgument.getDouble(context, "y");
                                            double z = DoubleArgument.getDouble(context, "z");
                                            return executeSettings(context, packet, buf -> {
                                                buf.writeDouble(x);
                                                buf.writeDouble(y);
                                                buf.writeDouble(z);
                                            });
                                        })))));
    }

    private static int executeSettings(
            CommandContext<CommandSourceStack> context,
            ClientboundSettingsPacket packet,
            java.util.function.Consumer<FriendlyByteBuf> encoder
    ) {
        return sendToTargets(context, "Command applied.", OpenBoatUtils.SETTING_CHANNEL, player -> {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeShort(packet.ordinal());
            encoder.accept(buf);
            OpenBoatUtils.SETTING_CHANNEL.sendPacketS2C(player, buf);
        });
    }

    private static int executeContext(
            CommandContext<CommandSourceStack> context,
            ClientboundContextPacket packet,
            Identifier identifier
    ) {
        if (packet == ClientboundContextPacket.RESET_ALL_CONTEXTS) {
            resolveTargets(context.getSource()).forEach(player -> {
                ACTIVE_BORDERS.remove(player.getUUID());
                UNDERWATER_TRAVEL.remove(player.getUUID());
                BOAT_FLY.remove(player.getUUID());
                player.removeEffect(MobEffects.WATER_BREATHING);
                if (OpenBoatUtils.SETTING_CHANNEL.canSend(player)) {
                    sendUnderwaterTravelSetting(player, false);
                    sendBoatFlySetting(player, false);
                }
            });
        }
        String confirmation = identifier == null
                ? "All boat settings reset to vanilla defaults."
                : packet.name().toLowerCase() + " applied to " + identifier + ".";
        return sendToTargets(context, confirmation,
                OpenBoatUtils.CONTEXT_CHANNEL, player -> {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeShort(packet.ordinal());
            if (identifier != null) buf.writeUtf(identifier.toString());
            OpenBoatUtils.CONTEXT_CHANNEL.sendPacketS2C(player, buf);
        });
    }

    private static int sendToTargets(
            CommandContext<CommandSourceStack> context,
            String message,
            PlayByteBufChannel channel,
            java.util.function.Consumer<ServerPlayer> sender
    ) {
        return sendToTargets(context, message, channel, sender, false);
    }

    private static int sendToTargets(
            CommandContext<CommandSourceStack> context,
            String message,
            PlayByteBufChannel channel,
            java.util.function.Consumer<ServerPlayer> sender,
            boolean respectBoatFeedback
    ) {
        CommandSourceStack source = context.getSource();
        List<ServerPlayer> targets = resolveTargets(source);
        if (targets.isEmpty()) {
            source.sendFailure(Component.literal("No online players can receive OpenBoatUtils settings."));
            return 0;
        }

        int sent = 0;
        for (ServerPlayer player : targets) {
            if (!channel.canSend(player)) continue;
            sender.accept(player);
            sent++;
        }

        if (sent == 0) {
            source.sendFailure(Component.literal("No target players have OpenBoatUtils installed and connected."));
            return 0;
        }

        if (!respectBoatFeedback || OpenBoatUtils.instance.getBoatFeedback()) {
            source.sendSuccess(() -> Component.literal("OpenBoatUtils: " + message), false);
        }
        return 1;
    }

    private static List<ServerPlayer> resolveTargets(CommandSourceStack source) {
        Entity entity = source.getEntity();
        if (entity instanceof ServerPlayer player) {
            return List.of(player);
        }

        ServerPlayer player = source.getPlayer();
        if (player != null) {
            return List.of(player);
        }

        return source.getServer().getPlayerList().getPlayers();
    }
}
