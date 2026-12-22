package ua.dscss2.wiremc.security.handshake.packet;

import ua.dscss2.wiremc.packet.Packet;

import java.util.UUID;

public record ServerHelloPacket(
        int protocolVersion,
        UUID sessionId,
        String nonce,
        String signature
) implements Packet {}