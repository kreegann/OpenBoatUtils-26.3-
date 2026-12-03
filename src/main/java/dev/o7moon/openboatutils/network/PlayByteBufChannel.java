package dev.o7moon.openboatutils.network;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;

public class PlayByteBufChannel extends ByteBufChannel<ServerPlayer, ServerPlayNetworking.PlayPayloadHandler<ByteBufChannel.BytePayload>, ClientPlayNetworking.PlayPayloadHandler<ByteBufChannel.BytePayload>, RegistryFriendlyByteBuf> {

    public PlayByteBufChannel(Identifier identifier) {
        super(identifier);
    }

    public void registerCodec() {
        PayloadTypeRegistry.clientboundPlay().register(type, codec);
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
    }

    public void registerServerHandler(ServerPlayNetworking.PlayPayloadHandler<BytePayload> handler) {
        ServerPlayNetworking.registerGlobalReceiver(type, handler);
    }

    public void registerClientHandler(ClientPlayNetworking.PlayPayloadHandler<BytePayload> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type, handler);
    }

    public void sendPacketC2S(FriendlyByteBuf byteBuf) {
        ClientPlayNetworking.send(new BytePayload() {
            @Override
            public ByteBuf getData() {
                return byteBuf;
            }

            @Override
            public Type<? extends CustomPacketPayload> type() {
                return type;
            }
        });
    }

    public void sendPacketS2C(ServerPlayer player, FriendlyByteBuf byteBuf) {
        ServerPlayNetworking.send(player, new BytePayload() {
            @Override
            public ByteBuf getData() {
                return byteBuf;
            }

            @Override
            public Type<? extends CustomPacketPayload> type() {
                return type;
            }
        });
    }

    public boolean canSend(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, type);
    }
}
