package ua.dscss2.wiremc.paper;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import ua.dscss2.wiremc.handler.PacketHandler;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;
import ua.dscss2.wiremc.WireNetwork;

/** Shared server network, provided by WireMC through Bukkit's ServicesManager. */
public interface WireMCService {
    WireNetwork<Player> getNetwork();
    boolean isReady(Player player);
    <T extends Packet> void register(Plugin owner, String id, Class<T> type, PacketDirection direction);
    void registerPackets(Plugin owner, Class<?>... types);
    /** Discovers @WireHandler methods and their @WirePacket types on the supplied instances. */
    void registerHandlers(Plugin owner, Object... handlers);
    /** The handler inherits the plugin owner from the packet registration. */
    <T extends Packet> void on(Class<T> type, PacketHandler<Player, T> handler);
    <T extends Packet> void on(Plugin owner, Class<T> type, PacketHandler<Player, T> handler);
    void unregister(Plugin owner);
}
