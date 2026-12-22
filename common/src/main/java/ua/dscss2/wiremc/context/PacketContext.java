package ua.dscss2.wiremc.context;

import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketKind;

import java.util.UUID;

public record PacketContext<C>(
        C connection,
        WireNetwork<C> network,
        PacketKind kind,
        UUID requestId
) {

    public void reply(Packet packet) {
        if (kind == PacketKind.REQUEST) {
            network.respond(connection, requestId, packet);
        } else {
            network.send(connection, packet);
        }
    }
}