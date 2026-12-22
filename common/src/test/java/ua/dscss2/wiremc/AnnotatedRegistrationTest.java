package ua.dscss2.wiremc;

import org.junit.jupiter.api.Test;
import ua.dscss2.wiremc.annotation.WireHandler;
import ua.dscss2.wiremc.annotation.WirePacket;
import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.packet.Packet;
import ua.dscss2.wiremc.packet.PacketDirection;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AnnotatedRegistrationTest {
    @WirePacket(value = "example:query", direction = PacketDirection.SERVERBOUND)
    record Query(String text) implements Packet {}
    @WirePacket(value = "example:reply", direction = PacketDirection.CLIENTBOUND)
    record Reply(String text) implements Packet {}
    @WirePacket("example:event")
    record Notice(String text) implements Packet {}
    @WirePacket("example:query")
    record Collision(String text) implements Packet {}
    record MissingAnnotation(String text) implements Packet {}

    static class QueryHandlers {
        @WireHandler
        private void query(PacketContext<String> context, Query packet) {
            context.reply(new Reply("reply:" + packet.text()));
        }
    }

    @Test
    void discoversHandlersAndPacketMetadataAndCompletesRequests() {
        AtomicReference<WireNetwork<String>> clientRef = new AtomicReference<>();
        Object owner = new Object();
        try (WireNetwork<String> server = new WireNetwork<>(NetworkSide.SERVER,
                (connection, bytes) -> clientRef.get().receive(connection, bytes));
             WireNetwork<String> client = new WireNetwork<>(NetworkSide.CLIENT, server::receive)) {
            clientRef.set(client);
            server.registerHandlersFor(owner, new QueryHandlers());
            server.registerPacketsFor(owner, Reply.class);
            client.registerPackets(Query.class, Reply.class);
            server.connect("player");
            client.connect("player");
            assertSame(owner, server.getOwner(Query.class));
            assertEquals(new Reply("reply:hello"), client.request("player", new Query("hello"), Reply.class).join());
            assertThrows(SecurityException.class, () -> server.send("player", new Query("wrong direction")));
            server.unregisterOwner(owner);
            assertEquals(0, server.getStats().handlers());
            assertEquals(0, server.getStats().registeredPackets());
        }
    }

    @Test
    void validatesEntireBatchBeforeChangingRegistrations() {
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            assertThrows(IllegalArgumentException.class, () -> network.registerHandlers(new QueryHandlers(), new Object() {
                @WireHandler void invalid(String text) {}
            }));
            assertEquals(0, network.getStats().registeredPackets());
            assertEquals(0, network.getStats().handlers());
            assertThrows(IllegalArgumentException.class, () -> network.registerPackets(Query.class, Collision.class));
            assertEquals(0, network.getStats().registeredPackets());
            assertThrows(IllegalArgumentException.class, () -> network.registerPackets(Query.class, MissingAnnotation.class));
            assertThrows(IllegalArgumentException.class, () -> network.registerPackets(Query.class, String.class));
            assertEquals(0, network.getStats().registeredPackets());
        }
    }

    @Test
    void existingOwnerOrMetadataConflictsLeaveTheNetworkUnchanged() {
        Object owner = new Object();
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            network.registerPacketsFor(owner, Query.class);
            network.registerPacketsFor(owner, Query.class); // The same definition is idempotent.
            assertThrows(IllegalArgumentException.class,
                    () -> network.registerPacketsFor(new Object(), Reply.class, Query.class));
            assertEquals(1, network.getStats().registeredPackets());
            assertSame(owner, network.getOwner(Query.class));
            network.register(owner, "other:notice", Notice.class, PacketDirection.BIDIRECTIONAL);
            assertThrows(IllegalArgumentException.class, () -> network.registerPacketsFor(owner, Notice.class));
            assertEquals(2, network.getStats().registeredPackets());
        }
    }

    @Test
    void duplicateHandlersDoNotReplaceAnExistingHandler() {
        AtomicInteger received = new AtomicInteger();
        class Notices {
            @WireHandler void receive(Notice packet) { received.incrementAndGet(); }
        }
        try (WireNetwork<String> receiver = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {});
             WireNetwork<String> sender = new WireNetwork<>(NetworkSide.CLIENT, receiver::receive)) {
            assertThrows(IllegalArgumentException.class, () -> receiver.registerHandlers(new Notices(), new Notices()));
            assertEquals(0, receiver.getStats().registeredPackets());
            receiver.registerHandlers(new Notices());
            assertThrows(IllegalArgumentException.class, () -> receiver.registerHandlers(new Notices()));
            sender.registerPackets(Notice.class);
            receiver.connect("player");
            sender.connect("player");
            sender.send("player", new Notice("once"));
            assertEquals(1, received.get());
            assertEquals(1, receiver.getStats().handlers());
        }
    }

    static class StaticHandler {
        @WireHandler static void receive(Notice packet) {}
    }

    @Test
    void rejectsUnsupportedMethodSignaturesAndUnannotatedPacketTypes() {
        Object[] invalid = {
            new StaticHandler(),
            new Object() { @WireHandler int receive(Notice packet) { return 1; } },
            new Object() { @WireHandler void receive() {} },
            new Object() { @WireHandler void receive(String context, Notice packet) {} },
            new Object() { @WireHandler void receive(MissingAnnotation packet) {} },
            new Object()
        };
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            for (Object target : invalid) {
                assertThrows(IllegalArgumentException.class, () -> network.registerHandlers(target));
                assertEquals(0, network.getStats().registeredPackets());
            }
        }
    }

    static class BaseHandler {
        int received;
        @WireHandler protected void receive(Notice packet) { received++; }
    }
    static class InheritedHandler extends BaseHandler {}
    static class UnannotatedOverride extends BaseHandler {
        @Override protected void receive(Notice packet) {}
    }

    @Test
    void supportsInheritedMethodsAndDoesNotInheritAnOverriddenAnnotation() {
        InheritedHandler handler = new InheritedHandler();
        try (WireNetwork<String> receiver = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {});
             WireNetwork<String> sender = new WireNetwork<>(NetworkSide.CLIENT, receiver::receive)) {
            receiver.registerHandlers(handler);
            sender.registerPackets(Notice.class);
            receiver.connect("player");
            sender.connect("player");
            sender.send("player", new Notice("inherited"));
            assertEquals(1, handler.received);
        }
        try (WireNetwork<String> other = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            assertThrows(IllegalArgumentException.class, () -> other.registerHandlers(new UnannotatedOverride()));
        }
    }

    @Test
    void propagatesHandlerFailuresWithoutReflectionWrapping() {
        IllegalStateException failure = new IllegalStateException("handler failure");
        try (WireNetwork<String> receiver = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {});
             WireNetwork<String> sender = new WireNetwork<>(NetworkSide.CLIENT, receiver::receive)) {
            receiver.registerHandlers(new Object() {
                @WireHandler void receive(Notice packet) { throw failure; }
            });
            sender.registerPackets(Notice.class);
            receiver.connect("player");
            sender.connect("player");
            assertSame(failure, assertThrows(IllegalStateException.class, () -> sender.send("player", new Notice("fail"))));
        }
    }

    @Test
    void canScanTheOwnerItself() {
        QueryHandlers owner = new QueryHandlers();
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            network.registerHandlersFor(owner);
            assertSame(owner, network.getOwner(Query.class));
            assertEquals(1, network.getStats().handlers());
            network.unregisterOwner(owner);
            assertEquals(0, network.getStats().handlers());
        }
    }
}
