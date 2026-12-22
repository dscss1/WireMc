package ua.dscss2.wiremc.security.handshake;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class HandshakeProtocol {

    public static final int VERSION = 1;

    private static final byte[] DOMAIN =
            "WireMC:ServerHello:v1"
                    .getBytes(StandardCharsets.UTF_8);

    private HandshakeProtocol() {}

    public static byte[] createSigningData(
            int protocolVersion,
            UUID sessionId,
            byte[] nonce
    ) {
        if (nonce.length != 32) {
            throw new IllegalArgumentException(
                    "Invalid nonce length"
            );
        }

        return ByteBuffer.allocate(
                        DOMAIN.length + 4 + 16 + 32
                )
                .put(DOMAIN)
                .putInt(protocolVersion)
                .putLong(sessionId.getMostSignificantBits())
                .putLong(sessionId.getLeastSignificantBits())
                .put(nonce)
                .array();
    }
}