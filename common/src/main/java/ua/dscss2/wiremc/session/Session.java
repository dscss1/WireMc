package ua.dscss2.wiremc.session;

import ua.dscss2.wiremc.security.ratelimit.TokenBucket;
import ua.dscss2.wiremc.security.ratelimit.RateLimitConfig;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public final class Session<C> {

    private final UUID id;
    private final C connection;
    private final Instant createdAt;
    private UUID protocolSessionId;

    private long outgoingSequence = 0;
    private long incomingSequence = 0;

    private final TokenBucket rateLimiter;

    private final AtomicReference<SessionState> state =
            new AtomicReference<>(SessionState.CONNECTED);

    public Session(C connection) {
        this(connection, RateLimitConfig.defaults());
    }

    public Session(C connection, RateLimitConfig limits) {
        this.rateLimiter = new TokenBucket(limits.capacity(), limits.refillPerSecond());
        this.id = UUID.randomUUID();
        this.connection = connection;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public C getConnection() {
        return connection;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public SessionState getState() {
        return state.get();
    }

    public boolean beginHandshake() {
        return state.compareAndSet(
                SessionState.CONNECTED,
                SessionState.HANDSHAKING
        );
    }

    public synchronized long nextOutgoingSequence() {
        if (!isVerified()) {
            throw new IllegalStateException("Session not verified");
        }

        outgoingSequence = Math.incrementExact(outgoingSequence);

        return outgoingSequence;
    }

    public synchronized boolean acceptIncomingSequence(long sequence) {
        if (!isVerified()) {
            return false;
        }

        if (sequence <= incomingSequence) {
            return false;
        }

        incomingSequence = sequence;

        return true;
    }

    public synchronized boolean verify(UUID protocolSessionId) {
        Objects.requireNonNull(protocolSessionId);

        if (state.get() != SessionState.HANDSHAKING) {
            return false;
        }

        this.protocolSessionId = protocolSessionId;
        state.set(SessionState.VERIFIED);

        return true;
    }

    public synchronized void close() {
        state.set(SessionState.CLOSED);
        protocolSessionId = null;
    }

    public synchronized UUID getProtocolSessionId() {
        return protocolSessionId;
    }

    public boolean isVerified() {
        return state.get() == SessionState.VERIFIED;
    }

    public boolean tryConsumePacket() {
        return rateLimiter.tryConsume();
    }
}