package ua.dscss2.wiremc.paper;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import ua.dscss2.wiremc.transport.Transport;

public final class PaperTransport implements Transport<Player> {

    public static final String CHANNEL = "wiremc:main";

    private final Plugin plugin;

    public PaperTransport(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void send(Player player, byte[] data) {
        if (!player.getListeningPluginChannels().contains(CHANNEL)) {
            throw new IllegalStateException("Client does not accept " + CHANNEL);
        }
        player.sendPluginMessage(plugin, CHANNEL, data);
    }
}