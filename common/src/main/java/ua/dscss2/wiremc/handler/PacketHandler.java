package ua.dscss2.wiremc.handler;

import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.packet.Packet;

@FunctionalInterface
public interface PacketHandler<C, T extends Packet> {

    void handle(PacketContext<C> context, T packet);

}