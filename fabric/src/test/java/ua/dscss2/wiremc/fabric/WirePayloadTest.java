package ua.dscss2.wiremc.fabric;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class WirePayloadTest {
    private RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void preservesBukkitPluginMessageBytesWithoutLengthPrefix() {
        byte[] bytes = "{\"id\":\"message\",\"payload\":{\"text\":\"Привет\"}}"
                .getBytes(StandardCharsets.UTF_8);
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            WirePayload.CODEC.encode(buffer, new WirePayload(bytes));
            assertEquals(bytes.length, buffer.readableBytes());
            byte[] written = new byte[bytes.length];
            buffer.getBytes(0, written);
            assertArrayEquals(bytes, written);
            assertArrayEquals(bytes, WirePayload.CODEC.decode(buffer).data());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void acceptsCommonMaximumSize() {
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            WirePayload.CODEC.encode(buffer, new WirePayload(new byte[32767]));
            assertEquals(32767, WirePayload.CODEC.decode(buffer).data().length);
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsEmptyAndOversizedMessages() {
        assertThrows(IllegalArgumentException.class, () -> new WirePayload(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> new WirePayload(new byte[32768]));
        RegistryFriendlyByteBuf buffer = buffer();
        try {
            assertThrows(IllegalArgumentException.class, () -> WirePayload.CODEC.decode(buffer));
            buffer.writeZero(32768);
            assertThrows(IllegalArgumentException.class, () -> WirePayload.CODEC.decode(buffer));
            assertEquals(0, buffer.readerIndex());
        } finally {
            buffer.release();
        }
    }
}
