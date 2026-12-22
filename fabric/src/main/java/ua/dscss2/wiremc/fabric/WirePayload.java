package ua.dscss2.wiremc.fabric;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Raw plugin-message bytes: no extra length prefix inside the custom payload. */
record WirePayload(byte[] data) implements CustomPacketPayload {
    static final Type<WirePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("wiremc", "main"));
    static final int MAX_BYTES = 32767;
    static final StreamCodec<RegistryFriendlyByteBuf, WirePayload> CODEC = new StreamCodec<>() {
        @Override
        public WirePayload decode(RegistryFriendlyByteBuf buffer) {
            int size = buffer.readableBytes();
            checkSize(size);
            byte[] data = new byte[size];
            buffer.readBytes(data);
            return new WirePayload(data);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, WirePayload payload) {
            checkSize(payload.data.length);
            buffer.writeBytes(payload.data);
        }
    };

    WirePayload {
        checkSize(data.length);
    }

    private static void checkSize(int size) {
        if (size == 0 || size > MAX_BYTES) {
            throw new IllegalArgumentException("Invalid packet size: " + size);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
