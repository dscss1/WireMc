package ua.dscss2.wiremc.annotation;

import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDefinition;
import java.lang.reflect.Modifier;
import java.util.Objects;

public final class AnnotatedPackets {
    private AnnotatedPackets() {}

    public static <T extends Packet> PacketDefinition<T> describe(Class<T> type) {
        Objects.requireNonNull(type);
        if (!Packet.class.isAssignableFrom(type) || type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
            throw new IllegalArgumentException("Packet must be a concrete Packet type: " + type.getName());
        }
        WirePacket annotation = type.getAnnotation(WirePacket.class);
        if (annotation == null || annotation.value().isBlank()) {
            throw new IllegalArgumentException("Packet needs @WirePacket with a nonblank ID: " + type.getName());
        }
        return new PacketDefinition<>(annotation.value(), type, annotation.direction());
    }
}
