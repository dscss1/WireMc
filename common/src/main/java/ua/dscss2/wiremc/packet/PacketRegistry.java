package ua.dscss2.wiremc.packet;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class PacketRegistry {

    private final Map<String, PacketDefinition<?>> byId =
            new HashMap<>();

    private final Map<Class<? extends Packet>, PacketDefinition<?>> byType =
            new HashMap<>();

    public synchronized <T extends Packet> void register(
            String id,
            Class<T> type,
            PacketDirection direction
    ) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(direction);

        if (byId.containsKey(id)) {
            throw new IllegalArgumentException(
                    "Duplicate packet ID: " + id
            );
        }

        if (byType.containsKey(type)) {
            throw new IllegalArgumentException(
                    "Packet already registered: " + type.getName()
            );
        }

        var definition = new PacketDefinition<>(
                id, type, direction
        );

        byId.put(id, definition);
        byType.put(type, definition);
    }

    public synchronized PacketDefinition<?> getDefinition(String id) {
        return byId.get(id);
    }

    public synchronized PacketDefinition<?> getDefinition(
            Class<? extends Packet> type
    ) {
        return byType.get(type);
    }

    public synchronized Class<? extends Packet> getType(String id) {
        var definition = byId.get(id);

        return definition == null ? null : definition.type();
    }

    public synchronized String getId(Class<? extends Packet> type) {
        var definition = byType.get(type);

        return definition == null ? null : definition.id();
    }

    public synchronized void unregister(Class<? extends Packet> type) {
        var definition = byType.remove(type);
        if (definition != null) byId.remove(definition.id());
    }

    public synchronized int size() { return byId.size(); }

    public synchronized boolean isRegistered(String id) {
        return byId.containsKey(id);
    }
}
