package ua.dscss2.wiremc.security.handshake;

import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.packet.PacketDirection;
import ua.dscss2.wiremc.security.handshake.packet.ClientHelloPacket;
import ua.dscss2.wiremc.security.handshake.packet.ServerHelloPacket;

public final class HandshakePackets {

    private HandshakePackets() {}

    public static void register(WireNetwork<?> network) {
        network.register(
                "wiremc:client_hello",
                ClientHelloPacket.class,
                PacketDirection.SERVERBOUND
        );

        network.register(
                "wiremc:server_hello",
                ServerHelloPacket.class,
                PacketDirection.CLIENTBOUND
        );
    }
}