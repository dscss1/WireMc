package ua.dscss2.wiremc.rpc;

import ua.dscss2.wiremc.packet.Packet;

import java.util.concurrent.CompletableFuture;

public record PendingRequest<C, T extends Packet>(
        C connection,
        Class<? extends Packet> requestType,
        Class<T> responseType,
        CompletableFuture<T> future
) {

    public PendingRequest(C connection, Class<T> responseType, CompletableFuture<T> future) {
        this(connection, responseType, responseType, future);
    }

    public boolean complete(Packet packet) {
        return future.complete(responseType.cast(packet));
    }
}