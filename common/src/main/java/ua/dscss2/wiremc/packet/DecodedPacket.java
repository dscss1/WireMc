package ua.dscss2.wiremc.packet;

import java.util.UUID;

public record DecodedPacket(
        Packet packet,
        PacketKind kind,
        UUID requestId
) {}