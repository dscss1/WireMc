package ua.dscss2.wiremc.security.handshake;

import ua.dscss2.wiremc.context.PacketContext;
import ua.dscss2.wiremc.packet.PacketKind;
import ua.dscss2.wiremc.security.crypto.Ed25519;
import ua.dscss2.wiremc.security.crypto.NonceGenerator;
import ua.dscss2.wiremc.security.handshake.packet.ClientHelloPacket;
import ua.dscss2.wiremc.security.handshake.packet.ServerHelloPacket;
import ua.dscss2.wiremc.session.Session;
import ua.dscss2.wiremc.session.SessionManager;

import java.security.PrivateKey;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

public final class ServerHandshakeHandler<C> {

    private final PrivateKey privateKey;
    private final SessionManager<C> sessions;

    public ServerHandshakeHandler(
            PrivateKey privateKey,
            SessionManager<C> sessions
    ) {
        this.privateKey = Objects.requireNonNull(privateKey);
        this.sessions = Objects.requireNonNull(sessions);
    }

    public void handle(
            PacketContext<C> context,
            ClientHelloPacket packet
    ) {
        if (context.kind() != PacketKind.REQUEST) {
            return;
        }

        Session<C> session =
                sessions.get(context.connection());

        if (session == null) {
            return;
        }

        if (packet.protocolVersion() != HandshakeProtocol.VERSION) {
            return;
        }

        byte[] nonce;

        try {
            nonce = Base64.getDecoder().decode(packet.nonce());
        } catch (IllegalArgumentException | NullPointerException e) {
            return;
        }

        if (nonce.length != NonceGenerator.NONCE_SIZE) {
            return;
        }

        if (!session.beginHandshake()) {
            return;
        }

        try {
            UUID sessionId = UUID.randomUUID();

            byte[] data = HandshakeProtocol.createSigningData(
                    HandshakeProtocol.VERSION,
                    sessionId,
                    nonce
            );

            byte[] signature = Ed25519.sign(privateKey, data);

            if (!session.verify(sessionId)) {
                return;
            }

            context.reply(new ServerHelloPacket(
                    HandshakeProtocol.VERSION,
                    sessionId,
                    packet.nonce(),
                    Base64.getEncoder().encodeToString(signature)
            ));
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
    }
}