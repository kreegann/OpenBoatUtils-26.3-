package dev.o7moon.openboatutils;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.o7moon.openboatutils.network.ClientboundContextPacket;
import dev.o7moon.openboatutils.network.ClientboundSettingsPacket;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class SingleplayerCommands {
    private SingleplayerCommands() {}

    public static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            registerFloat(dispatcher, "stepsize", "size", ClientboundSettingsPacket.SET_STEP_HEIGHT);
            registerBoatReset(dispatcher, "reset");
            registerBoatReset(dispatcher, "boatreset");
            dispatcher.register(ClientCommands.literal("obu")
                    .then(ClientCommands.literal("reset").executes(SingleplayerCommands::executeBoatReset)));
            dispatcher.register(ClientCommands.literal("openboatutils")
                    .then(ClientCommands.literal("reset").executes(SingleplayerCommands::executeBoatReset)));
            registerBoatFeedback(dispatcher);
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
            dispatcher.register(ClientCommands.literal("sendversionpacket").executes(context -> {
                try {
                    OpenBoatUtils.sendVersionPacket();
                    return feedback(context, "Version packet sent.");
                } catch (RuntimeException exception) {
                    OpenBoatUtils.LOG.error("Failed to send the OpenBoatUtils version packet", exception);
                    context.getSource().sendError(Component.literal("Could not send the version packet."));
                    return 0;
                }
            }));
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
        });
    }

    private static void registerBoatReset(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name
    ) {
        dispatcher.register(ClientCommands.literal(name).executes(SingleplayerCommands::executeBoatReset));
    }

    private static int executeBoatReset(CommandContext<FabricClientCommandSource> context) {
        try {
            OpenBoatUtils.instance.resetAll();
            return feedback(context, "All boat settings reset to vanilla defaults.");
        } catch (RuntimeException exception) {
            OpenBoatUtils.LOG.error("Failed to reset OpenBoatUtils settings", exception);
            context.getSource().sendError(Component.literal("Could not reset boat settings."));
            return 0;
        }
    }

    private static void registerBoatFeedback(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal("boatfeedback")
                .executes(context -> {
                    boolean enabled = !OpenBoatUtils.instance.getBoatFeedback();
                    OpenBoatUtils.instance.setBoatFeedback(enabled);
                    return reportBoatFeedback(context, enabled);
                })
                .then(ClientCommands.argument("enabled", BooleanArgument.INSTANCE.toBrigadier())
                        .executes(context -> {
                            boolean enabled = BooleanArgument.getBool(context, "enabled");
                            OpenBoatUtils.instance.setBoatFeedback(enabled);
                            return reportBoatFeedback(context, enabled);
                        })));
    }

    private static int reportBoatFeedback(CommandContext<FabricClientCommandSource> context, boolean enabled) {
        context.getSource().sendFeedback(Component.literal(
                "OpenBoatUtils: /boatfeedback command feedback is now " + (enabled ? "ON" : "OFF") + "."));
        return 1;
    }

    private static void registerNoArgument(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name).executes(context ->
                executeSettings(context, packet, unused -> {})
        ));
    }

    private static void registerFloat(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, new FloatArgument(MinMaxBounds.Bounds.any()), packet,
                (buf, value) -> buf.writeFloat(value),
                context -> FloatArgument.getFloat(context, argumentName));
    }

    private static void registerBoolean(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, BooleanArgument.INSTANCE, packet,
                (buf, value) -> buf.writeBoolean(value),
                context -> BooleanArgument.getBool(context, argumentName));
    }

    private static void registerInteger(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerInteger(dispatcher, name, argumentName,
                new IntegerArgument(MinMaxBounds.Bounds.any()), packet);
    }

    private static void registerInteger(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            SerializableArgument<Integer> argumentType,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, argumentType, packet,
                (buf, value) -> {
                    if (packet == ClientboundSettingsPacket.SET_COLLISION_MODE) {
                        buf.writeShort(value);
                    } else if (packet == ClientboundSettingsPacket.SET_COLLISION_RESOLUTION) {
                        buf.writeByte(value);
                    } else {
                        buf.writeInt(value);
                    }
                },
                context -> IntegerArgument.getInteger(context, argumentName));
    }

    private static void registerDouble(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, new DoubleArgument(MinMaxBounds.Bounds.any()), packet,
                (buf, value) -> buf.writeDouble(value),
                context -> DoubleArgument.getDouble(context, argumentName));
    }

    private static <T> void registerArgument(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            SerializableArgument<T> argumentType,
            ClientboundSettingsPacket packet,
            BiConsumer<FriendlyByteBuf, T> encoder,
            Function<CommandContext<FabricClientCommandSource>, T> getter
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument(argumentName, argumentType.toBrigadier())
                        .executes(context -> executeSettings(context, packet, buf ->
                                encoder.accept(buf, getter.apply(context))))));
    }

    private static void registerString(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String argumentName,
            ClientboundSettingsPacket packet
    ) {
        registerArgument(dispatcher, name, argumentName, StringArgument.Greedy.INSTANCE, packet,
                (buf, value) -> buf.writeUtf(value.trim()),
                context -> StringArgument.getString(context, argumentName));
    }

    private static void registerFloatAndString(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            String floatArgument,
            String stringArgument,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument(floatArgument, new FloatArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                        .then(ClientCommands.argument(stringArgument, StringArgument.Greedy.INSTANCE.toBrigadier())
                                .executes(context -> executeSettings(context, packet, buf -> {
                                    buf.writeFloat(FloatArgument.getFloat(context, floatArgument));
                                    buf.writeUtf(StringArgument.getString(context, stringArgument).trim());
                                })))));
    }

    private static void registerMode(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument("mode", StringArgument.Quoted.INSTANCE.toBrigadier())
                        .executes(context -> {
                            Modes mode = parseMode(context, StringArgument.getString(context, "mode"));
                            if (mode == null) return 0;
                            return executeSettings(context, packet, buf -> buf.writeShort(mode.ordinal()));
                        })));
    }

    private static void registerModeSeries(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument("modes", StringArgument.Greedy.INSTANCE.toBrigadier())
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

    private static Modes parseMode(CommandContext<FabricClientCommandSource> context, String name) {
        try {
            return Modes.valueOf(name);
        } catch (IllegalArgumentException exception) {
            context.getSource().sendError(Component.literal("Invalid mode. Valid modes: "
                    + String.join(", ", Arrays.stream(Modes.values()).map(Enum::name).toList())));
            return null;
        }
    }

    private static void registerBlockSetting(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal("setblocksetting")
                .then(ClientCommands.argument("setting", StringArgument.Quoted.INSTANCE.toBrigadier())
                        .then(ClientCommands.argument("value", new FloatArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                .then(ClientCommands.argument("blocks", StringArgument.Greedy.INSTANCE.toBrigadier())
                                        .executes(context -> {
                                            PerBlockSettingType setting;
                                            try {
                                                setting = PerBlockSettingType.valueOf(
                                                        StringArgument.getString(context, "setting"));
                                            } catch (IllegalArgumentException exception) {
                                                context.getSource().sendError(Component.literal(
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
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            ClientboundContextPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument("context", StringArgument.Greedy.INSTANCE.toBrigadier())
                        .executes(context -> {
                            String value = StringArgument.getString(context, "context").trim();
                            Identifier identifier;
                            try {
                                identifier = Identifier.parse(value);
                            } catch (IllegalArgumentException exception) {
                                context.getSource().sendError(Component.literal("Invalid context identifier: " + value));
                                return 0;
                            }
                            if (identifier.getNamespace().equals(OpenBoatUtils.NAMESPACE)
                                    && !identifier.equals(OpenBoatUtils.DEFAULT_CONTEXT)) {
                                context.getSource().sendError(Component.literal(
                                        "The openboatutils namespace is reserved for the default context."));
                                return 0;
                            }

                            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                            buf.writeShort(packet.ordinal());
                            buf.writeUtf(identifier.toString());
                            try {
                                ClientboundContextPacket.handleCommandPacket(buf);
                                return feedback(context, name + " applied to " + identifier + ".");
                            } catch (RuntimeException exception) {
                                OpenBoatUtils.LOG.error("Failed to execute client command /{} {}", name, value, exception);
                                context.getSource().sendError(Component.literal("Failed to " + name + ": "
                                        + exception.getMessage()));
                                return 0;
                            } finally {
                                buf.release();
                            }
                        })));
    }

    private static void registerImpulse(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            ClientboundSettingsPacket packet
    ) {
        dispatcher.register(ClientCommands.literal(name)
                .then(ClientCommands.argument("x", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                        .then(ClientCommands.argument("y", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                .then(ClientCommands.argument("z", new DoubleArgument(MinMaxBounds.Bounds.any()).toBrigadier())
                                        .executes(context -> {
                                            if (context.getSource().getPlayer() == null
                                                    || !(context.getSource().getPlayer().getVehicle() instanceof AbstractBoat)) {
                                                context.getSource().sendError(Component.literal(
                                                        "You must be riding a boat to apply an impulse."));
                                                return 0;
                                            }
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
            CommandContext<FabricClientCommandSource> context,
            ClientboundSettingsPacket packet,
            java.util.function.Consumer<FriendlyByteBuf> encoder
    ) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeShort(packet.ordinal());
        try {
            encoder.accept(buf);
            ClientboundSettingsPacket.handleCommandPacket(buf);
            return feedback(context, "/" + context.getInput().split(" ")[0] + " applied.");
        } catch (RuntimeException exception) {
            OpenBoatUtils.LOG.error("Failed to execute client command {}", context.getInput(), exception);
            context.getSource().sendError(Component.literal("Command failed: " + exception.getMessage()));
            return 0;
        } finally {
            buf.release();
        }
    }

    private static int feedback(CommandContext<FabricClientCommandSource> context, String message) {
        if (OpenBoatUtils.instance.getBoatFeedback()) {
            context.getSource().sendFeedback(Component.literal("OpenBoatUtils: " + message));
        }
        return 1;
    }
}
