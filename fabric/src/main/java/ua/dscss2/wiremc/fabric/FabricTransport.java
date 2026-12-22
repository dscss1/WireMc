package ua.dscss2.wiremc.fabric;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import ua.dscss2.wiremc.transport.Transport;

/** Send on the client thread, using the current play connection. */
public final class FabricTransport implements Transport<ClientPacketListener> {
    @Override
    public void send(ClientPacketListener connection, byte[] data) {
        if (connection == null || connection != Minecraft.getInstance().getConnection()) {
            throw new IllegalStateException("The play connection is no longer active");
        }
        if (!ClientPlayNetworking.canSend(WirePayload.TYPE)) {
            throw new IllegalStateException("Server does not accept wiremc:main");
        }
        ClientPlayNetworking.send(new WirePayload(data));
    }
}
