package ua.dscss2.wiremc.security.handshake.packet;

import ua.dscss2.wiremc.packet.Packet;

public record ClientHelloPacket(
        int protocolVersion,
        String nonce
) implements Packet {}