package ua.dscss2.wiremc;

import ua.dscss2.wiremc.codec.PacketCodec;
import ua.dscss2.wiremc.annotation.AnnotatedHandlers;
import ua.dscss2.wiremc.annotation.AnnotatedPackets;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import ua.dscss2.wiremc.event.NetworkListener;
import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.handler.PacketDispatcher;
import ua.dscss2.wiremc.handler.PacketHandler;
import ua.dscss2.wiremc.packet.*;
import ua.dscss2.wiremc.rpc.RequestManager;
import ua.dscss2.wiremc.security.SecurityConfig;
import ua.dscss2.wiremc.security.handshake.ClientHandshakeHandler;
import ua.dscss2.wiremc.security.handshake.HandshakePackets;
import ua.dscss2.wiremc.security.handshake.ServerHandshakeHandler;
import ua.dscss2.wiremc.security.handshake.packet.ClientHelloPacket;
import ua.dscss2.wiremc.security.handshake.packet.ServerHelloPacket;
import ua.dscss2.wiremc.security.signing.SignedPacketService;
import ua.dscss2.wiremc.session.Session;
import ua.dscss2.wiremc.session.SessionManager;
import ua.dscss2.wiremc.session.SessionState;
import ua.dscss2.wiremc.transport.Transport;
import ua.dscss2.wiremc.transport.frame.Frame;
import ua.dscss2.wiremc.transport.frame.FrameCodec;
import ua.dscss2.wiremc.transport.frame.FrameType;

import java.util.Objects;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class WireNetwork<C> implements AutoCloseable {

    private final NetworkSide side;
    private final Transport<C> transport;
    private final SecurityConfig security;
    private final NetworkOptions options;
    private final Object internalOwner = new Object();
    private final Map<Class<? extends Packet>, Object> packetOwners = new HashMap<>();
    private record ListenerRegistration<C>(Object owner, NetworkListener<C> listener) {}
    private final CopyOnWriteArrayList<ListenerRegistration<C>> listeners = new CopyOnWriteArrayList<>();
    private final Set<UUID> readySessions = ConcurrentHashMap.newKeySet();

    private final PacketRegistry registry =
            new PacketRegistry();

    private final PacketCodec codec =
            new PacketCodec(registry);

    private final PacketDispatcher<C> dispatcher =
            new PacketDispatcher<>();

    private final RequestManager<C> requestManager;

    private final SessionManager<C> sessionManager;

    private final FrameCodec frameCodec =
            new FrameCodec();

    private final SignedPacketService signing =
            new SignedPacketService();

    public WireNetwork(
            NetworkSide side,
            Transport<C> transport,
            SecurityConfig security
    ) {
        this(side, transport, security, NetworkOptions.defaults());
    }

    public WireNetwork(NetworkSide side, Transport<C> transport, SecurityConfig security, NetworkOptions options) {
        this.options = Objects.requireNonNull(options);
        this.requestManager = new RequestManager<>(options.requestTimeout());
        this.sessionManager = new SessionManager<>(options.rateLimit());
        this.side = Objects.requireNonNull(side);
        this.transport = Objects.requireNonNull(transport);
        this.security = Objects.requireNonNull(security);

        if (security instanceof SecurityConfig.Server
                && side != NetworkSide.SERVER) {
            throw new IllegalArgumentException(
                    "Server security requires server side"
            );
        }

        if (security instanceof SecurityConfig.Client
                && side != NetworkSide.CLIENT) {
            throw new IllegalArgumentException(
                    "Client security requires client side"
            );
        }

        if (!(security instanceof SecurityConfig.Disabled)) {
            HandshakePackets.register(this);
        }
        if (security instanceof SecurityConfig.Server config) {
            var handler = new ServerHandshakeHandler<C>(config.privateKey(), sessionManager);
            on(ClientHelloPacket.class, (context, packet) -> {
                handler.handle(context, packet);
                Session<C> session = sessionManager.get(context.connection());
                if (session != null && session.isVerified()) markReady(session);
            });
        }
    }

    public WireNetwork(
            NetworkSide side,
            Transport<C> transport
    ) {
        this(side, transport, new SecurityConfig.Disabled());
    }

    public <T extends Packet> void register(
            String id,
            Class<T> type,
            PacketDirection direction
    ) {
        register(internalOwner, id, type, direction);
    }

    public synchronized <T extends Packet> void register(Object owner, String id, Class<T> type, PacketDirection direction) {
        Objects.requireNonNull(owner);
        registry.register(id, type, direction);
        packetOwners.put(type, owner);
    }

    /** Register annotated packet classes on a client or an embedded/custom network. */
    public final void registerPackets(Class<?>... types) {
        registerPacketsFor(internalOwner, types);
    }

    public final synchronized void registerPacketsFor(Object owner, Class<?>... types) {
        Objects.requireNonNull(types);
        List<PacketDefinition<?>> definitions = new ArrayList<>();
        for (var type : types) {
            if (!Packet.class.isAssignableFrom(Objects.requireNonNull(type))) {
                throw new IllegalArgumentException("Annotated type must implement Packet: " + type.getName());
            }
            definitions.add(AnnotatedPackets.describe(type.asSubclass(Packet.class)));
        }
        applyAnnotated(owner, definitions, List.of());
    }

    public void registerHandlers(Object... handlers) {
        registerHandlersFor(internalOwner, handlers);
    }

    /** Scan only these instances. An omitted handler list scans the owner itself. */
    public synchronized void registerHandlersFor(Object owner, Object... handlers) {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(handlers);
        List<AnnotatedHandlers.Binding<C, ?>> bindings = AnnotatedHandlers.<C>scan(
                handlers.length == 0 ? new Object[]{owner} : handlers);
        List<PacketDefinition<?>> definitions = new ArrayList<>();
        for (var binding : bindings) definitions.add(binding.definition());
        applyAnnotated(owner, definitions, bindings);
    }

    private void applyAnnotated(Object owner, List<PacketDefinition<?>> definitions,
                                List<AnnotatedHandlers.Binding<C, ?>> bindings) {
        Objects.requireNonNull(owner);
        Map<String, PacketDefinition<?>> ids = new LinkedHashMap<>();
        Map<Class<? extends Packet>, PacketDefinition<?>> types = new LinkedHashMap<>();
        for (var definition : definitions) {
            var duplicateId = ids.putIfAbsent(definition.id(), definition);
            var duplicateType = types.putIfAbsent(definition.type(), definition);
            if ((duplicateId != null && !duplicateId.equals(definition))
                    || (duplicateType != null && !duplicateType.equals(definition))) {
                throw new IllegalArgumentException("Conflicting annotated packet registration: " + definition.id());
            }
            var existing = registry.getDefinition(definition.type());
            var existingId = registry.getDefinition(definition.id());
            if ((existing != null && (!existing.equals(definition) || packetOwners.get(definition.type()) != owner))
                    || (existingId != null && !existingId.equals(definition))) {
                throw new IllegalArgumentException("Packet is already registered with different metadata or owner: " + definition.id());
            }
        }
        for (var binding : bindings) {
            if (dispatcher.hasHandler(binding.definition().type())) {
                throw new IllegalArgumentException("Packet already has a handler: " + binding.definition().id());
            }
        }
        // Validation completes before any registry or dispatcher mutation.
        for (var definition : types.values()) {
            if (registry.getDefinition(definition.type()) == null) {
                registerDefinition(owner, definition);
            }
        }
        for (var binding : bindings) installBinding(owner, binding);
    }

    private <T extends Packet> void registerDefinition(Object owner, PacketDefinition<T> definition) {
        register(owner, definition.id(), definition.type(), definition.direction());
    }

    private <T extends Packet> void installBinding(Object owner, AnnotatedHandlers.Binding<C, T> binding) {
        on(owner, binding.definition().type(), binding.handler());
    }

    /** Returns the explicit registration owner, or null for unknown/ownerless packets. */
    public synchronized Object getOwner(Class<? extends Packet> type) {
        Object owner = packetOwners.get(Objects.requireNonNull(type));
        return owner == internalOwner ? null : owner;
    }

    public <T extends Packet> void on(
            Class<T> type,
            PacketHandler<C, T> handler
    ) {
        on(internalOwner, type, handler);
    }

    public synchronized <T extends Packet> void on(Object owner, Class<T> type, PacketHandler<C, T> handler) {
        Objects.requireNonNull(owner);
        Objects.requireNonNull(handler);
        if (packetOwners.get(type) != owner) {
            throw new IllegalArgumentException("Register the packet with this owner before setting its handler");
        }
        dispatcher.register(type, handler);
    }

    public synchronized void unregisterOwner(Object owner) {
        Objects.requireNonNull(owner);
        Set<Class<? extends Packet>> removed = new HashSet<>();
        packetOwners.forEach((type, registeredOwner) -> {
            if (registeredOwner == owner) removed.add(type);
        });
        for (var type : removed) {
            dispatcher.unregister(type);
            registry.unregister(type);
            packetOwners.remove(type);
        }
        listeners.removeIf(registration -> registration.owner() == owner);
        requestManager.cancelTypes(removed);
    }

    public AutoCloseable addListener(NetworkListener<C> listener) {
        return addListener(internalOwner, listener);
    }

    public AutoCloseable addListener(Object owner, NetworkListener<C> listener) {
        var registration = new ListenerRegistration<>(Objects.requireNonNull(owner), Objects.requireNonNull(listener));
        listeners.add(registration);
        return () -> listeners.remove(registration);
    }

    private void notifyListeners(Consumer<NetworkListener<C>> callback) {
        for (var registration : listeners) {
            try {
                callback.accept(registration.listener());
            } catch (RuntimeException e) {
                System.getLogger(WireNetwork.class.getName()).log(System.Logger.Level.WARNING,
                        "WireMC lifecycle listener failed", e);
            }
        }
    }

    private void markReady(Session<C> session) {
        if (sessionManager.get(session.getConnection()) == session
                && session.getState() != SessionState.CLOSED && readySessions.add(session.getId())) {
            notifyListeners(listener -> listener.ready(session));
        }
    }

    public boolean isReady(C connection) {
        Session<C> session = sessionManager.get(connection);
        return session != null && session.getState() != SessionState.CLOSED && readySessions.contains(session.getId());
    }

    public NetworkOptions getOptions() { return options; }

    public boolean isSigningEnabled() { return !(security instanceof SecurityConfig.Disabled); }

    public NetworkStats getStats() {
        return new NetworkStats(sessionManager.size(), readySessions.size(), registry.size(),
                dispatcher.size(), requestManager.size());
    }

    public void send(
            C connection,
            Packet packet
    ) {
        transmit(
                connection,
                packet,
                PacketKind.EVENT,
                null
        );
    }

    private boolean isHandshake(Packet packet) {
        return packet instanceof ClientHelloPacket
                || packet instanceof ServerHelloPacket;
    }

    private void transmit(
            C connection,
            Packet packet,
            PacketKind kind,
            UUID requestId
    ) {
        Session<C> session = sessionManager.get(connection);

        if (session == null) {
            throw new IllegalStateException(
                    "Session not found"
            );
        }

        synchronized (session) {
            validateDirection(packet, side);

            validateSession(connection, packet, kind);

            byte[] encoded = codec.encode(
                    packet,
                    kind,
                    requestId
            );

            FrameType frameType = FrameType.PLAIN;

            if (!isHandshake(packet)
                    && security instanceof SecurityConfig.Server config) {

                encoded = signing.sign(
                        session,
                        config.privateKey(),
                        encoded
                );

                frameType = FrameType.SIGNED;
            }

            byte[] frame = frameCodec.encode(
                    frameType,
                    encoded
            );

            transport.send(connection, frame);
        }
    }
    public <T extends Packet> CompletableFuture<T> request(
            C connection,
            Packet packet,
            Class<T> responseType
    ) {
        UUID requestId = UUID.randomUUID();

        var future = requestManager.register(
                requestId,
                connection,
                packet.getClass(),
                responseType
        );

        try {
            transmit(
                    connection,
                    packet,
                    PacketKind.REQUEST,
                    requestId
            );
        } catch (RuntimeException e) {
            future.completeExceptionally(e);
        }

        return future;
    }

    public void respond(
            C connection,
            UUID requestId,
            Packet packet
    ) {
        Objects.requireNonNull(requestId);

        transmit(
                connection,
                packet,
                PacketKind.RESPONSE,
                requestId
        );
    }

    private byte[] decodeFrame(
            Session<C> session,
            Frame frame
    ) {
        if (frame.type() == FrameType.PLAIN) {
            return frame.payload();
        }

        if (!(security instanceof SecurityConfig.Client config)) {
            throw new SecurityException(
                    "Unexpected signed frame"
            );
        }

        return signing.verify(
                session,
                config.publicKey(),
                frame.payload()
        );
    }

    public void receive(
            C connection,
            byte[] data
    ) {
        Session<C> session =
                sessionManager.get(connection);

        if (session == null) {
            return;
        }

        if (session.getState() == SessionState.CLOSED) {
            return;
        }

        if (!session.tryConsumePacket()) {
            return;
        }

        Frame frame = frameCodec.decode(data);

        byte[] payload = decodeFrame(
                session,
                frame
        );

        DecodedPacket decoded = codec.decode(payload);

        Packet packet = decoded.packet();

        validateFrameSecurity(frame, packet);

        validateDirection(packet, side.opposite());

        validateSession(
                connection,
                packet,
                decoded.kind()
        );

        if (decoded.kind() == PacketKind.RESPONSE) {
            requestManager.complete(
                    decoded.requestId(),
                    connection,
                    packet
            );

            return;
        }

        PacketContext<C> context = new PacketContext<>(
                connection,
                this,
                decoded.kind(),
                decoded.requestId()
        );

        dispatcher.dispatch(context, packet);
    }

    private void validateFrameSecurity(
            Frame frame,
            Packet packet
    ) {
        if (isHandshake(packet)) {
            if (frame.type() != FrameType.PLAIN) {
                throw new SecurityException(
                        "Invalid handshake frame"
                );
            }

            return;
        }

        if (security instanceof SecurityConfig.Client
                && frame.type() != FrameType.SIGNED) {
            throw new SecurityException(
                    "Unsigned server packet"
            );
        }
    }

    public void disconnect(C connection) {
        Session<C> session = sessionManager.get(connection);
        sessionManager.remove(connection);
        if (session != null) readySessions.remove(session.getId());
        requestManager.cancelAll(connection);
        if (session != null) notifyListeners(listener -> listener.disconnected(session));
    }

    public Session<C> connect(C connection) {
        Session<C> session = sessionManager.create(connection);
        notifyListeners(listener -> listener.connected(session));
        if (security instanceof SecurityConfig.Disabled) markReady(session);
        return session;
    }

    /** Complete this future before sending application packets in client security mode. */
    public CompletableFuture<Void> handshake(C connection) {
        if (!(security instanceof SecurityConfig.Client config)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Handshake requires client security"));
        }
        Session<C> session = sessionManager.get(connection);
        if (session == null) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Session not found"));
        }
        return new ClientHandshakeHandler<C>(config.publicKey(), this).handshake(session)
                .thenRun(() -> markReady(session));
    }

    @Override
    public void close() {
        for (C connection : sessionManager.connections()) {
            disconnect(connection);
        }
        Set<Object> owners = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        synchronized (this) { owners.addAll(packetOwners.values()); }
        for (Object owner : owners) unregisterOwner(owner);
        listeners.clear();
    }

    public Session<C> getSession(C connection) {
        return sessionManager.get(connection);
    }

    public SessionManager<C> getSessionManager() {
        return sessionManager;
    }

    private void validateDirection(
            Packet packet,
            NetworkSide sender
    ) {
        var definition = registry.getDefinition(packet.getClass());

        if (definition == null) {
            throw new IllegalArgumentException(
                    "Unregistered packet"
            );
        }

        if (!definition.direction().allows(sender)) {
            throw new SecurityException(
                    "Invalid packet direction: " + definition.id()
            );
        }
    }

    private void validateSession(
            C connection,
            Packet packet,
            PacketKind kind
    ) {
        Session<C> session =
                sessionManager.get(connection);

        if (session == null) {
            throw new SecurityException(
                    "Session not found"
            );
        }

        SessionState state = session.getState();

        if (state == SessionState.CLOSED) {
            throw new SecurityException(
                    "Session closed"
            );
        }

        if (security instanceof SecurityConfig.Disabled) {
            if (isHandshake(packet)) {
                throw new SecurityException(
                        "Handshake disabled"
                );
            }

            return;
        }

        if (packet instanceof ClientHelloPacket) {
            SessionState expected = side == NetworkSide.CLIENT
                    ? SessionState.HANDSHAKING
                    : SessionState.CONNECTED;

            if (kind != PacketKind.REQUEST
                    || state != expected) {
                throw new SecurityException(
                        "Unexpected client hello"
                );
            }

            return;
        }

        if (packet instanceof ServerHelloPacket) {
            SessionState expected = side == NetworkSide.SERVER
                    ? SessionState.VERIFIED
                    : SessionState.HANDSHAKING;

            if (kind != PacketKind.RESPONSE
                    || state != expected) {
                throw new SecurityException(
                        "Unexpected server hello"
                );
            }

            return;
        }

        if (state != SessionState.VERIFIED) {
            throw new SecurityException(
                    "Session not verified"
            );
        }
    }
}
