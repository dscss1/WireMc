package ua.dscss2.wiremc.handler;

import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.packet.Packet;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public final class PacketDispatcher<C> {

    private final Map<Class<? extends Packet>,
            PacketHandler<C, ?>> handlers = new ConcurrentHashMap<>();

    public <T extends Packet> void register(
            Class<T> type,
            PacketHandler<C, T> handler
    ) {
        handlers.put(type, handler);
    }

    public void unregister(Class<? extends Packet> type) { handlers.remove(type); }

    public int size() { return handlers.size(); }

    public boolean hasHandler(Class<? extends Packet> type) { return handlers.containsKey(type); }

    public void dispatch(
            PacketContext<C> context,
            Packet packet
    ) {
        PacketHandler<C, ?> handler =
                handlers.get(packet.getClass());

        if (handler == null) {
            return;
        }

        invoke(handler, context, packet);
    }

    @SuppressWarnings("unchecked")
    private <T extends Packet> void invoke(
            PacketHandler<C, T> handler,
            PacketContext<C> context,
            Packet packet
    ) {
        handler.handle(context, (T) packet);
    }
}