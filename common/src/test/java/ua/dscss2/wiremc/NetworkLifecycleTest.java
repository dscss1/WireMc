package ua.dscss2.wiremc;

import org.junit.jupiter.api.Test;
import ua.dscss2.wiremc.event.NetworkListener;
import ua.dscss2.wiremc.packet.*;
import ua.dscss2.wiremc.security.SecurityConfig;
import ua.dscss2.wiremc.security.ratelimit.RateLimitConfig;
import ua.dscss2.wiremc.session.Session;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class NetworkLifecycleTest {
    record First(String text) implements Packet {}
    record Second(String text) implements Packet {}

    @Test
    void unloadingOwnerRemovesOnlyItsPacketsAndAllowsRegistrationAfterReload() {
        Object firstOwner = new Object();
        Object otherOwner = new Object();
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            network.register(firstOwner, "first", First.class, PacketDirection.BIDIRECTIONAL);
            network.on(firstOwner, First.class, (c, p) -> {});
            network.register(otherOwner, "second", Second.class, PacketDirection.BIDIRECTIONAL);
            network.on(otherOwner, Second.class, (c, p) -> {});
            network.connect("player");
            // Cancel requests for either a removed request type or a removed response type.
            var first = network.request("player", new First("request"), Second.class);
            var second = network.request("player", new Second("request"), First.class);
            var unaffected = network.request("player", new Second("request"), Second.class);
            assertEquals(3, network.getStats().pendingRequests());
            network.unregisterOwner(firstOwner);
            assertThrows(CancellationException.class, first::join);
            assertThrows(CancellationException.class, second::join);
            assertFalse(unaffected.isDone());
            assertEquals(1, network.getStats().registeredPackets());
            assertEquals(1, network.getStats().handlers());
            assertEquals(1, network.getStats().pendingRequests());
            assertThrows(IllegalArgumentException.class, () -> network.send("player", new First("removed")));
            assertDoesNotThrow(() -> network.send("player", new Second("still registered")));
            network.register(new Object(), "first", First.class, PacketDirection.BIDIRECTIONAL);
            assertEquals(2, network.getStats().registeredPackets());
        }
    }

    @Test
    void anOwnerCannotReplaceAnotherOwnersHandler() {
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            Object owner = new Object();
            network.register(owner, "first", First.class, PacketDirection.BIDIRECTIONAL);
            assertThrows(IllegalArgumentException.class,
                    () -> network.on(new Object(), First.class, (c, p) -> {}));
            network.on(owner, First.class, (c, p) -> {});
        }
    }

    @Test
    void lifecycleEventsAreOrderedAndOwnerListenersAreRemoved() {
        List<String> events = new ArrayList<>();
        Object owner = new Object();
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {})) {
            network.addListener(owner, new NetworkListener<>() {
                @Override public void connected(Session<String> s) { events.add("connected:" + s.getConnection()); }
                @Override public void ready(Session<String> s) { events.add("ready:" + s.getConnection()); }
                @Override public void disconnected(Session<String> s) { events.add("disconnected:" + s.getConnection()); }
            });
            network.connect("first");
            assertEquals(1, network.getStats().readySessions());
            network.disconnect("first");
            network.disconnect("first");
            assertEquals(List.of("connected:first", "ready:first", "disconnected:first"), events);
            assertEquals(0, network.getStats().readySessions());
            network.unregisterOwner(owner);
            network.connect("second");
            assertEquals(3, events.size());
        }
    }

    @Test
    void requestUsesConfiguredTimeout() throws Exception {
        var options = new NetworkOptions(Duration.ofMillis(30), RateLimitConfig.defaults());
        try (WireNetwork<String> network = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {},
                new SecurityConfig.Disabled(), options)) {
            network.register("first", First.class, PacketDirection.BIDIRECTIONAL);
            network.connect("player");
            var future = network.request("player", new First("no response"), First.class);
            var failure = assertThrows(ExecutionException.class, () -> future.get(2, TimeUnit.SECONDS));
            assertInstanceOf(TimeoutException.class, failure.getCause());
        }
    }

    @Test
    void receiveUsesConfiguredPerSessionRateLimit() {
        var options = new NetworkOptions(Duration.ofSeconds(5), new RateLimitConfig(1, 0.000000001));
        AtomicInteger received = new AtomicInteger();
        try (WireNetwork<String> receiver = new WireNetwork<>(NetworkSide.SERVER, (c, data) -> {},
                new SecurityConfig.Disabled(), options);
             WireNetwork<String> sender = new WireNetwork<>(NetworkSide.CLIENT, receiver::receive)) {
            receiver.register("first", First.class, PacketDirection.BIDIRECTIONAL);
            sender.register("first", First.class, PacketDirection.BIDIRECTIONAL);
            receiver.on(First.class, (c, p) -> received.incrementAndGet());
            receiver.connect("first");
            receiver.connect("second");
            sender.connect("first");
            sender.connect("second");
            sender.send("first", new First("accepted"));
            sender.send("first", new First("limited"));
            sender.send("second", new First("separate bucket"));
            assertEquals(2, received.get());
        }
    }

    @Test
    void rejectsInvalidOptions() {
        assertThrows(IllegalArgumentException.class, () -> new NetworkOptions(Duration.ZERO, RateLimitConfig.defaults()));
        assertThrows(IllegalArgumentException.class, () -> new RateLimitConfig(0, 20));
        assertThrows(IllegalArgumentException.class, () -> new RateLimitConfig(40, 0));
        assertThrows(IllegalArgumentException.class, () -> new RateLimitConfig(40, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new RateLimitConfig(40, Double.POSITIVE_INFINITY));
    }
}
