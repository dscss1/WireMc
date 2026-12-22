package ua.dscss2.wiremc.packet;

public record PacketDefinition<T extends Packet>(
        String id,
        Class<T> type,
        PacketDirection direction
) {}