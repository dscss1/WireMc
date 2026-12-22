package ua.dscss2.wiremc.paper;

import org.bukkit.Server;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.Event;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.command.CommandSender;
import ua.dscss2.wiremc.paper.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.junit.jupiter.api.Test;
import ua.dscss2.wiremc.NetworkSide;
import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.annotation.WireHandler;
import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.packet.PacketDirection;
import ua.dscss2.wiremc.session.SessionState;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Tests adapter behavior against the real Bukkit interfaces without booting a server. */
class PaperNetworkTest {
    @WirePacket("message")
    record Message(String text) implements Packet {}
    @WirePacket("other")
    record OtherMessage(String text) implements Packet {}

    @Test
    @SuppressWarnings("deprecation")
    void managesPlayersRoutesPluginMessagesAndCancelsRequests() throws Exception {
        AtomicReference<WireNetwork<Player>> clientRef = new AtomicReference<>();
        Set<String> listening = new HashSet<>(Set.of(PaperTransport.CHANNEL));
        Player player = proxy(Player.class, (target, method, args) -> {
            if (method.getName().equals("getListeningPluginChannels")) return Set.copyOf(listening);
            if (method.getName().equals("sendPluginMessage")) {
                clientRef.get().receive((Player) target, (byte[]) args[2]);
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        AtomicReference<PluginMessageListener> receiver = new AtomicReference<>();
        AtomicReference<Listener> listener = new AtomicReference<>();
        AtomicInteger unregistered = new AtomicInteger();
        Messenger messenger = proxy(Messenger.class, (target, method, args) -> {
            return switch (method.getName()) {
                case "registerOutgoingPluginChannel" -> null;
                case "registerIncomingPluginChannel" -> {
                    receiver.set((PluginMessageListener) args[2]);
                    yield null;
                }
                case "unregisterIncomingPluginChannel", "unregisterOutgoingPluginChannel" -> {
                    unregistered.incrementAndGet();
                    yield null;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
        List<Event> events = new ArrayList<>();
        PluginManager plugins = proxy(PluginManager.class, (target, method, args) -> {
            if (method.getName().equals("registerEvents")) {
                listener.set((Listener) args[0]);
                return null;
            }
            if (method.getName().equals("callEvent")) {
                events.add((Event) args[0]);
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        Server server = proxy(Server.class, (target, method, args) -> switch (method.getName()) {
            case "getMessenger" -> messenger;
            case "getPluginManager" -> plugins;
            case "getOnlinePlayers" -> List.of(player);
            case "isPrimaryThread" -> true;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        Plugin plugin = proxy(Plugin.class, (target, method, args) -> {
            if (method.getName().equals("getServer")) return server;
            throw new UnsupportedOperationException(method.getName());
        });

        Plugin consumer = proxy(Plugin.class, (target, method, args) -> {
            if (method.getName().equals("isEnabled")) return true;
            throw new UnsupportedOperationException(method.getName());
        });
        Plugin otherConsumer = proxy(Plugin.class, (target, method, args) -> {
            if (method.getName().equals("isEnabled")) return true;
            throw new UnsupportedOperationException(method.getName());
        });

        // Bukkit's ServerEvent constructor consults the static server even with test interfaces.
        var serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);
        Object previousServer = serverField.get(null);
        serverField.set(null, server);
        try (PaperNetwork adapter = new PaperNetwork(plugin);
             WireNetwork<Player> client = new WireNetwork<>(NetworkSide.CLIENT,
                     (connection, bytes) -> receiver.get().onPluginMessageReceived(
                             PaperTransport.CHANNEL, connection, bytes))) {
            clientRef.set(client);
            assertSame(adapter, listener.get());
            var network = adapter.getNetwork();
            var initial = network.getSession(player);
            assertNotNull(initial, "Already online players must have a session");
            assertInstanceOf(WireMCConnectedEvent.class, events.get(0));
            assertInstanceOf(WireMCReadyEvent.class, events.get(1));
            assertSame(player, ((WireMCReadyEvent) events.get(1)).getPlayer());
            assertThrows(IllegalArgumentException.class, () ->
                    adapter.on(Message.class, (context, packet) -> {}));
            adapter.registerHandlers(consumer, new Object() {
                @WireHandler
                void message(PacketContext<Player> context, Message packet) {
                    context.reply(new Message("reply:" + packet.text()));
                }
            });
            client.registerPackets(Message.class);
            client.connect(player);
            assertEquals(new Message("reply:hello"), client.request(player, new Message("hello"), Message.class).join());

            List<String> messages = new ArrayList<>();
            AtomicBoolean allowed = new AtomicBoolean(true);
            CommandSender sender = proxy(CommandSender.class, (target, method, args) -> {
                if (method.getName().equals("hasPermission")) return allowed.get();
                if (method.getName().equals("sendMessage")) {
                    messages.add((String) args[0]);
                    return null;
                }
                throw new UnsupportedOperationException(method.getName());
            });
            WireMCCommand command = new WireMCCommand(() -> adapter);
            assertTrue(command.onCommand(sender, null, "wiremc", new String[]{"status"}));
            assertTrue(messages.contains("Sessions: 1 (ready: 1)"));
            assertTrue(messages.contains("Registered packets: 1; handlers: 1"));
            assertTrue(messages.contains("Pending requests: 0"));
            assertTrue(messages.contains("Server signing: disabled"));
            assertEquals(List.of("status"), command.onTabComplete(sender, null, "wiremc", new String[]{"st"}));
            allowed.set(false);
            messages.clear();
            command.onCommand(sender, null, "wiremc", new String[]{"status"});
            assertEquals(List.of("You do not have permission to use this command."), messages);
            assertEquals(List.of(), command.onTabComplete(sender, null, "wiremc", new String[]{""}));
            allowed.set(true);

            adapter.on(Message.class, (context, packet) -> {});
            var pending = network.request(player, new Message("pending"), Message.class);
            adapter.onQuit(new PlayerQuitEvent(player, ""));
            assertEquals(SessionState.CLOSED, initial.getState());
            assertNull(network.getSession(player));
            assertThrows(CancellationException.class, pending::join);
            assertInstanceOf(WireMCDisconnectedEvent.class, events.get(2));
            assertEquals(0, network.getStats().pendingRequests());

            listening.clear();
            adapter.onJoin(new PlayerJoinEvent(player, ""));
            var reconnected = network.getSession(player);
            assertNotNull(reconnected);
            assertNotEquals(initial.getId(), reconnected.getId());
            assertInstanceOf(WireMCConnectedEvent.class, events.get(3));
            assertEquals(4, events.size(), "READY must wait for the client channel");
            assertFalse(adapter.isReady(player));
            assertEquals(0, adapter.getReadySessionCount());
            assertThrows(IllegalStateException.class, () -> network.send(player, new Message("too early")));
            listening.add(PaperTransport.CHANNEL);
            adapter.onChannelRegister(new PlayerRegisterChannelEvent(player, PaperTransport.CHANNEL));
            adapter.onChannelRegister(new PlayerRegisterChannelEvent(player, PaperTransport.CHANNEL));
            assertEquals(5, events.size(), "Duplicate channel announcements must not duplicate READY");
            assertInstanceOf(WireMCReadyEvent.class, events.get(4));
            assertTrue(adapter.isReady(player));
            listening.clear();
            adapter.onChannelUnregister(new PlayerUnregisterChannelEvent(player, PaperTransport.CHANNEL));
            assertFalse(adapter.isReady(player));
            listening.add(PaperTransport.CHANNEL);
            adapter.onChannelRegister(new PlayerRegisterChannelEvent(player, PaperTransport.CHANNEL));
            assertInstanceOf(WireMCReadyEvent.class, events.get(5));
            adapter.registerPackets(otherConsumer, OtherMessage.class);
            adapter.on(otherConsumer, OtherMessage.class, (context, packet) -> {});
            var ownerPending = network.request(player, new Message("owner unload"), Message.class);
            adapter.onPluginDisable(new PluginDisableEvent(consumer));
            assertThrows(CancellationException.class, ownerPending::join);
            assertThrows(IllegalArgumentException.class, () ->
                    adapter.on(Message.class, (context, packet) -> {}));
            assertThrows(IllegalArgumentException.class, () ->
                    adapter.register(consumer, "message", Message.class, PacketDirection.BIDIRECTIONAL));
            assertEquals(1, network.getStats().registeredPackets());
            assertEquals(1, network.getStats().handlers());
            assertSame(reconnected, network.getSession(player));
            adapter.register(otherConsumer, "message", Message.class, PacketDirection.BIDIRECTIONAL);
            adapter.close();
            adapter.close();
            messages.clear();
            command.onCommand(sender, null, "wiremc", new String[]{"status"});
            assertEquals(List.of("WireMC service: stopped"), messages);
            assertInstanceOf(WireMCDisconnectedEvent.class, events.get(6));
            assertEquals(2, unregistered.get());
            assertEquals(SessionState.CLOSED, reconnected.getState());
            assertEquals(0, network.getSessionManager().size());
        } finally {
            serverField.set(null, previousServer);
        }
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (target, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(target);
                    case "equals" -> target == args[0];
                    case "toString" -> type.getSimpleName() + " test instance";
                    default -> throw new UnsupportedOperationException(method.getName());
                };
            }
            return handler.invoke(target, method, args);
        }));
    }
}
