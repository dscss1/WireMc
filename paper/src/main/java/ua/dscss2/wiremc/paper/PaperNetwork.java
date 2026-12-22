package ua.dscss2.wiremc.paper;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.plugin.Plugin;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import java.util.Collections;
import java.util.WeakHashMap;
import ua.dscss2.wiremc.NetworkOptions;
import ua.dscss2.wiremc.event.NetworkListener;
import ua.dscss2.wiremc.session.Session;
import ua.dscss2.wiremc.handler.PacketHandler;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;
import ua.dscss2.wiremc.paper.event.*;
import java.util.Objects;
import org.bukkit.plugin.messaging.Messenger;
import ua.dscss2.wiremc.NetworkSide;
import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.security.SecurityConfig;

public final class PaperNetwork implements WireMCService, AutoCloseable, Listener {

    private final Plugin plugin;
    private final WireNetwork<Player> network;
    private boolean closed;
    private final Set<UUID> readySessions = new HashSet<>();
    // Do not retain consumer class loaders after disable; Bukkit may still report enabled during this event.
    private final Set<Plugin> unloadingOwners = Collections.newSetFromMap(new WeakHashMap<>());

    public PaperNetwork(Plugin plugin) {
        this(plugin, new SecurityConfig.Disabled());
    }

    public PaperNetwork(Plugin plugin, SecurityConfig security) {
        this(plugin, security, NetworkOptions.defaults());
    }

    public PaperNetwork(Plugin plugin, SecurityConfig security, NetworkOptions options) {
        this.plugin = Objects.requireNonNull(plugin);
        this.network = new WireNetwork<>(
                NetworkSide.SERVER,
                new PaperTransport(plugin),
                security,
                options
        );
        network.addListener(new NetworkListener<>() {
            @Override public void connected(Session<Player> session) {
                plugin.getServer().getPluginManager().callEvent(new WireMCConnectedEvent(session));
            }
            @Override public void ready(Session<Player> session) {
                announceReady(session);
            }
            @Override public void disconnected(Session<Player> session) {
                readySessions.remove(session.getId());
                plugin.getServer().getPluginManager().callEvent(new WireMCDisconnectedEvent(session));
            }
        });

        Messenger messenger = plugin.getServer().getMessenger();

        messenger.registerOutgoingPluginChannel(
                plugin,
                PaperTransport.CHANNEL
        );

        messenger.registerIncomingPluginChannel(
                plugin,
                PaperTransport.CHANNEL,
                (channel, player, data) -> {
                    network.receive(player, data);
                }
        );
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            network.connect(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!closed && network.getSession(event.getPlayer()) == null) {
            network.connect(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        network.disconnect(event.getPlayer());
    }

    @EventHandler
    public void onChannelRegister(PlayerRegisterChannelEvent event) {
        if (PaperTransport.CHANNEL.equals(event.getChannel())) {
            Session<Player> session = network.getSession(event.getPlayer());
            if (session != null) announceReady(session);
        }
    }

    @EventHandler
    public void onChannelUnregister(PlayerUnregisterChannelEvent event) {
        if (PaperTransport.CHANNEL.equals(event.getChannel())) {
            Session<Player> session = network.getSession(event.getPlayer());
            if (session != null) readySessions.remove(session.getId());
        }
    }

    private void announceReady(Session<Player> session) {
        Player player = session.getConnection();
        if (!closed && network.getSession(player) == session && network.isReady(player)
                && player.getListeningPluginChannels().contains(PaperTransport.CHANNEL)
                && readySessions.add(session.getId())) {
            plugin.getServer().getPluginManager().callEvent(new WireMCReadyEvent(session));
        }
    }

    @Override
    public boolean isReady(Player player) {
        Session<Player> session = network.getSession(player);
        return !closed && session != null && network.isReady(player) && readySessions.contains(session.getId());
    }

    public int getReadySessionCount() { return readySessions.size(); }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) close();
        else {
            unloadingOwners.add(event.getPlugin());
            network.unregisterOwner(event.getPlugin());
        }
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        unloadingOwners.remove(event.getPlugin());
    }

    @Override
    public <T extends Packet> void register(Plugin owner, String id, Class<T> type, PacketDirection direction) {
        requireOwner(owner);
        network.register(owner, id, type, direction);
    }

    @Override
    public final void registerPackets(Plugin owner, Class<?>... types) {
        requireOwner(owner);
        network.registerPacketsFor(owner, types);
    }

    @Override
    public void registerHandlers(Plugin owner, Object... handlers) {
        requireOwner(owner);
        network.registerHandlersFor(owner, handlers);
    }

    @Override
    public <T extends Packet> void on(Class<T> type, PacketHandler<Player, T> handler) {
        if (!(network.getOwner(type) instanceof Plugin owner)) {
            throw new IllegalArgumentException("Register the packet with a plugin owner before setting its handler");
        }
        on(owner, type, handler);
    }

    @Override
    public <T extends Packet> void on(Plugin owner, Class<T> type, PacketHandler<Player, T> handler) {
        requireOwner(owner);
        network.on(owner, type, handler);
    }

    @Override
    public void unregister(Plugin owner) {
        network.unregisterOwner(Objects.requireNonNull(owner));
    }

    private void requireOwner(Plugin owner) {
        Objects.requireNonNull(owner);
        if (closed) throw new IllegalStateException("WireMC service is closed");
        if (!owner.isEnabled() || unloadingOwners.contains(owner)) {
            throw new IllegalArgumentException("Packet owner must be enabled and not unloading");
        }
    }

    public boolean isClosed() { return closed; }

    public WireNetwork<Player> getNetwork() {
        return network;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        HandlerList.unregisterAll(this);
        network.close();
        readySessions.clear();
        unloadingOwners.clear();
        Messenger messenger = plugin.getServer().getMessenger();

        messenger.unregisterIncomingPluginChannel(
                plugin, PaperTransport.CHANNEL
        );

        messenger.unregisterOutgoingPluginChannel(
                plugin, PaperTransport.CHANNEL
        );
    }
}
