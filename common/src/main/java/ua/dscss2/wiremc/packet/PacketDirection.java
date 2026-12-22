package ua.dscss2.wiremc.packet;

import ua.dscss2.wiremc.NetworkSide;

public enum PacketDirection {
    CLIENTBOUND,
    SERVERBOUND,
    BIDIRECTIONAL;

    public boolean allows(NetworkSide sender) {
        return switch (this) {
            case CLIENTBOUND -> sender == NetworkSide.SERVER;
            case SERVERBOUND -> sender == NetworkSide.CLIENT;
            case BIDIRECTIONAL -> true;
        };
    }
}
