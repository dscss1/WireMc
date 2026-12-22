package ua.dscss2.wiremc.security.handshake;

import ua.dscss2.wiremc.WireNetwork;
import ua.dscss2.wiremc.security.crypto.Ed25519;
import ua.dscss2.wiremc.security.crypto.NonceGenerator;
import ua.dscss2.wiremc.security.handshake.packet.ClientHelloPacket;
import ua.dscss2.wiremc.security.handshake.packet.ServerHelloPacket;
import ua.dscss2.wiremc.session.Session;

import java.security.MessageDigest;
import java.security.PublicKey;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public final class ClientHandshakeHandler<C> {

    private final PublicKey publicKey;
    private final WireNetwork<C> network;

    public ClientHandshakeHandler(
            PublicKey publicKey,
            WireNetwork<C> network
    ) {
        this.publicKey = Objects.requireNonNull(publicKey);
        this.network = Objects.requireNonNull(network);
    }

    public CompletableFuture<Void> handshake(Session<C> session) {
        if (!session.beginHandshake()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException(
                            "Cannot start handshake"
                    )
            );
        }

        byte[] nonce = NonceGenerator.generate();

        ClientHelloPacket hello = new ClientHelloPacket(
                HandshakeProtocol.VERSION,
                Base64.getEncoder().encodeToString(nonce)
        );

        try {
            return network.request(
                    session.getConnection(),
                    hello,
                    ServerHelloPacket.class
            ).thenAccept(response -> {
                verifyResponse(session, nonce, response);
            }).whenComplete((result, error) -> {
                if (error != null) {
                    session.close();
                }
            });
        } catch (RuntimeException e) {
            session.close();
            return CompletableFuture.failedFuture(e);
        }
    }

    private void verifyResponse(
            Session<C> session,
            byte[] expectedNonce,
            ServerHelloPacket response
    ) {
        if (response.protocolVersion() != HandshakeProtocol.VERSION) {
            throw new SecurityException("Protocol version mismatch");
        }

        if (response.sessionId() == null) {
            throw new SecurityException("Missing session ID");
        }

        if (response.nonce() == null || response.signature() == null) {
            throw new SecurityException("Incomplete server hello");
        }

        byte[] receivedNonce =
                Base64.getDecoder().decode(response.nonce());

        if (!MessageDigest.isEqual(expectedNonce, receivedNonce)) {
            throw new SecurityException("Nonce mismatch");
        }

        byte[] signature =
                Base64.getDecoder().decode(response.signature());

        if (signature.length != 64) {
            throw new SecurityException("Invalid signature length");
        }

        byte[] data = HandshakeProtocol.createSigningData(
                response.protocolVersion(),
                response.sessionId(),
                receivedNonce
        );

        if (!Ed25519.verify(publicKey, data, signature)) {
            throw new SecurityException("Invalid server signature");
        }

        if (!session.verify(response.sessionId())) {
            throw new IllegalStateException("Session state changed");
        }
    }
}