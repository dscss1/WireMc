package ua.dscss2.wiremc.security.signing;

import ua.dscss2.wiremc.session.Session;

import java.security.PrivateKey;
import java.security.PublicKey;

public final class SignedPacketService {

    private final SignedPacketCodec codec =
            new SignedPacketCodec();

    public byte[] sign(
            Session<?> session,
            PrivateKey privateKey,
            byte[] packet
    ) {
        synchronized (session) {
            return codec.encode(
                    privateKey,
                    session.getProtocolSessionId(),
                    session.nextOutgoingSequence(),
                    packet
            );
        }
    }

    public byte[] verify(
            Session<?> session,
            PublicKey publicKey,
            byte[] data
    ) {
        synchronized (session) {
            if (!session.isVerified()) {
                throw new SecurityException("Session not verified");
            }

            var envelope = codec.decode(data);

            byte[] packet = codec.verify(
                    publicKey,
                    session.getProtocolSessionId(),
                    envelope
            );

            if (!session.acceptIncomingSequence(
                    envelope.sequence()
            )) {
                throw new SecurityException("Replay detected");
            }

            return packet;
        }
    }
}