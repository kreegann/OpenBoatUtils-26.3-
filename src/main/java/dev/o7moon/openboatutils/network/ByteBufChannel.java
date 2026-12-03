package dev.o7moon.openboatutils.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public abstract class ByteBufChannel<T, S, C, B extends ByteBuf> {

    protected final CustomPacketPayload.Type<BytePayload> type;

    public final StreamCodec<B, BytePayload> codec;

    public interface BytePayload extends CustomPacketPayload {
        ByteBuf getData();
    }

    public ByteBufChannel(Identifier identifier) {
        this.type = new CustomPacketPayload.Type<>(identifier);
        this.codec = CustomPacketPayload.codec(this::encode, this::decode);
    }

    public abstract void registerCodec();

    public abstract void registerServerHandler(S handler);

    public abstract void registerClientHandler(C handler);

    public abstract void sendPacketC2S(FriendlyByteBuf byteBuf);

    public abstract void sendPacketS2C(T player, FriendlyByteBuf byteBuf);

    private void encode(BytePayload payload, B buf) {
        buf.writeBytes(payload.getData());
    }

    private BytePayload decode(B buf) {
        ByteBuf copy = buf.copy();
        buf.readerIndex(buf.writerIndex());

        return new BytePayload() {
            @Override
            public ByteBuf getData() {
                return copy;
            }

            @Override
            public Type<? extends CustomPacketPayload> type() {
                return type;
            }
        };
    }
}
