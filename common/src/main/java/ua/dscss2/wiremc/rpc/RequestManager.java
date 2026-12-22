package ua.dscss2.wiremc.rpc;

import ua.dscss2.wiremc.packet.Packet;

import java.time.Duration;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class RequestManager<C> {

    private final Map<UUID, PendingRequest<C, ?>> pending =
            new ConcurrentHashMap<>();

    private final long timeoutMillis;

    public RequestManager() { this(Duration.ofSeconds(5)); }

    public RequestManager(Duration timeout) {
        timeoutMillis = Objects.requireNonNull(timeout).toMillis();
        if (timeoutMillis < 1) throw new IllegalArgumentException("Request timeout must be positive");
    }

    public int size() { return pending.size(); }

    public void cancelTypes(Set<Class<? extends Packet>> types) {
        pending.forEach((id, request) -> {
            if ((types.contains(request.requestType()) || types.contains(request.responseType()))
                    && pending.remove(id, request)) {
                request.future().completeExceptionally(new CancellationException("Packet owner unloaded"));
            }
        });
    }

    public <T extends Packet> CompletableFuture<T> register(
            UUID requestId, C connection, Class<T> responseType
    ) {
        return register(requestId, connection, responseType, responseType);
    }

    public <T extends Packet> CompletableFuture<T> register(
            UUID requestId,
            C connection,
            Class<? extends Packet> requestType,
            Class<T> responseType
    ) {
        Objects.requireNonNull(requestId);
        Objects.requireNonNull(connection);
        Objects.requireNonNull(requestType);
        Objects.requireNonNull(responseType);
        CompletableFuture<T> future = new CompletableFuture<>();

        PendingRequest<C, T> request =
                new PendingRequest<>(connection, requestType, responseType, future);

        if (pending.putIfAbsent(requestId, request) != null) {
            throw new IllegalStateException("Duplicate request ID");
        }

        future.orTimeout(timeoutMillis, TimeUnit.MILLISECONDS);

        future.whenComplete((result, error) -> {
            pending.remove(requestId, request);
        });

        return future;
    }

    public boolean complete(
            UUID requestId,
            C connection,
            Packet packet
    ) {
        PendingRequest<C, ?> request = pending.get(requestId);

        if (request == null) {
            return false;
        }

        if (!Objects.equals(request.connection(), connection)) {
            return false;
        }

        if (!request.responseType().isInstance(packet)) {
            return false;
        }

        if (!pending.remove(requestId, request)) {
            return false;
        }

        return request.complete(packet);
    }

    public void cancelAll(C connection) {
        pending.forEach((id, request) -> {
            if (Objects.equals(request.connection(), connection)) {
                if (pending.remove(id, request)) {
                    request.future().completeExceptionally(
                            new CancellationException(
                                    "Connection closed"
                            )
                    );
                }
            }
        });
    }
}