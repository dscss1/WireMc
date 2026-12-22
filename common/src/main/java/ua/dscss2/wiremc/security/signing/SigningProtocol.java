package ua.dscss2.wiremc.security.signing;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class SigningProtocol {

    private static final byte[] DOMAIN =
            "WireMC:ServerPacket:v1"
                    .getBytes(StandardCharsets.UTF_8);

    private SigningProtocol() {}

    public static byte[] createSigningData(
            UUID sessionId,
            long sequence,
            byte[] packet
    ) {
        return ByteBuffer.allocate(
                        DOMAIN.length + 16 + 8 + 4 + packet.length
                )
                .put(DOMAIN)
                .putLong(sessionId.getMostSignificantBits())
                .putLong(sessionId.getLeastSignificantBits())
                .putLong(sequence)
                .putInt(packet.length)
                .put(packet)
                .array();
    }
}