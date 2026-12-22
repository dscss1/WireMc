package ua.dscss2.wiremc.fabric;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** WireMC lifecycle events, dispatched on the client thread. */
public final class FabricNetworkEvents {
    public static final Event<Callback> CONNECTED = event();
    public static final Event<Callback> READY = event();
    public static final Event<Callback> DISCONNECTED = event();

    private FabricNetworkEvents() {}

    @FunctionalInterface
    public interface Callback {
        void onConnection(ClientPacketListener connection, Minecraft client);
    }

    private static Event<Callback> event() {
        return EventFactory.createArrayBacked(Callback.class, callbacks -> (connection, client) -> {
            for (Callback callback : callbacks) {
                try {
                    callback.onConnection(connection, client);
                } catch (RuntimeException e) {
                    System.getLogger(FabricNetworkEvents.class.getName()).log(
                            System.Logger.Level.WARNING, "WireMC client event listener failed", e);
                }
            }
        });
    }
}
