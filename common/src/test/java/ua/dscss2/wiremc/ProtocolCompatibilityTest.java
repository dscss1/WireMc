package ua.dscss2.wiremc;

import org.junit.jupiter.api.Test;
import ua.dscss2.wiremc.codec.PacketCodec;
import ua.dscss2.wiremc.event.NetworkListener;
import ua.dscss2.wiremc.session.Session;
import java.util.concurrent.atomic.AtomicInteger;
import ua.dscss2.wiremc.packet.*;
import ua.dscss2.wiremc.session.SessionState;
import ua.dscss2.wiremc.security.SecurityConfig;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the common wire format and the full request/response transport path. */
class ProtocolCompatibilityTest {
    record Message(String text) implements Packet { }

    @Test
    void roundTripsJsonEnvelopeAndUtf8() {
        PacketRegistry registry = new PacketRegistry();
        registry.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
        PacketCodec codec = new PacketCodec(registry);
        byte[] expected = "{\"id\":\"message\",\"kind\":\"EVENT\",\"payload\":{\"text\":\"Привет\"}}"
                .getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(expected, codec.encode(new Message("Привет")));
        assertEquals(new DecodedPacket(new Message("Привет"), PacketKind.EVENT, null), codec.decode(expected));
    }

    @Test
    void sendsEventsAndCompletesRequestsThroughIndependentNetworks() {
        AtomicReference<WireNetwork<String>> clientRef = new AtomicReference<>();
        AtomicReference<Message> event = new AtomicReference<>();
        try (WireNetwork<String> server = new WireNetwork<>(NetworkSide.SERVER,
                (connection, bytes) -> clientRef.get().receive(connection, bytes));
             WireNetwork<String> client = new WireNetwork<>(NetworkSide.CLIENT,
                     server::receive)) {
            clientRef.set(client);
            server.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
            client.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
            server.connect("connection");
            client.connect("connection");
            server.on(Message.class, (context, message) -> {
                assertEquals("connection", context.connection());
                context.reply(new Message("reply:" + message.text()));
            });
            client.on(Message.class, (context, message) -> event.set(message));
            client.send("connection", new Message("event"));
            assertEquals(new Message("reply:event"), event.get());
            CompletableFuture<Message> response = client.request(
                    "connection", new Message("request"), Message.class);
            assertTrue(response.isDone());
            assertEquals(new Message("reply:request"), response.join());
        }
    }

    @Test
    void disconnectCancelsRequestsAndAllowsReconnect() {
        try (WireNetwork<String> client = new WireNetwork<>(NetworkSide.CLIENT, (connection, bytes) -> {})) {
            client.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
            var first = client.connect("connection");
            var pending = client.request("connection", new Message("request"), Message.class);
            assertFalse(pending.isDone());
            client.disconnect("connection");
            assertThrows(CancellationException.class, pending::join);
            assertEquals(SessionState.CLOSED, first.getState());
            assertNull(client.getSession("connection"));
            var second = client.connect("connection");
            assertNotEquals(first.getId(), second.getId());
            assertDoesNotThrow(() -> client.send("connection", new Message("reconnected")));
        }
    }

    @Test
    void closeReleasesEverySessionAndPendingRequest() {
        WireNetwork<String> client = new WireNetwork<>(NetworkSide.CLIENT, (connection, bytes) -> {});
        client.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
        var first = client.connect("first");
        var second = client.connect("second");
        var pending = client.request("first", new Message("request"), Message.class);
        client.close();
        client.close();
        assertThrows(CancellationException.class, pending::join);
        assertEquals(0, client.getSessionManager().size());
        assertEquals(SessionState.CLOSED, first.getState());
        assertEquals(SessionState.CLOSED, second.getState());
    }

    @Test
    void configuredPeersCompleteHandshakeAndExchangeApplicationPackets() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        AtomicReference<WireNetwork<String>> clientRef = new AtomicReference<>();
        try (WireNetwork<String> server = new WireNetwork<>(NetworkSide.SERVER,
                (connection, bytes) -> clientRef.get().receive(connection, bytes),
                new SecurityConfig.Server(keys.getPrivate()));
             WireNetwork<String> client = new WireNetwork<>(NetworkSide.CLIENT,
                     server::receive, new SecurityConfig.Client(keys.getPublic()))) {
            clientRef.set(client);
            AtomicInteger serverReady = new AtomicInteger();
            AtomicInteger clientReady = new AtomicInteger();
            server.addListener(new NetworkListener<>() {
                @Override public void ready(Session<String> s) { serverReady.incrementAndGet(); }
            });
            client.addListener(new NetworkListener<>() {
                @Override public void ready(Session<String> s) { clientReady.incrementAndGet(); }
            });
            server.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
            client.register("message", Message.class, PacketDirection.BIDIRECTIONAL);
            server.connect("connection");
            client.connect("connection");
            assertEquals(0, serverReady.get());
            assertEquals(0, clientReady.get());
            var ready = client.handshake("connection");
            assertTrue(ready.isDone());
            ready.join();
            assertEquals(1, serverReady.get());
            assertEquals(1, clientReady.get());
            assertEquals(SessionState.VERIFIED, client.getSession("connection").getState());
            assertEquals(SessionState.VERIFIED, server.getSession("connection").getState());
            server.on(Message.class, (context, message) -> context.reply(new Message("reply:" + message.text())));
            assertEquals(new Message("reply:Привет"),
                    client.request("connection", new Message("Привет"), Message.class).join());
        }
    }

    @Test
    void retainsReceiveSizeLimit() {
        PacketCodec codec = new PacketCodec(new PacketRegistry());
        assertThrows(IllegalArgumentException.class, () -> codec.decode(new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> codec.decode(new byte[32768]));
    }
}
