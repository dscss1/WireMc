package ua.dscss2.wiremc.security.signing;

import com.google.gson.Gson;
import ua.dscss2.wiremc.security.crypto.Ed25519;

import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;
import java.util.UUID;

public final class SignedPacketCodec {

    public static final int MAX_PACKET_SIZE = 32767;

    private final Gson gson = new Gson();

    public byte[] encode(
            PrivateKey privateKey,
            UUID sessionId,
            long sequence,
            byte[] packet
    ) {
        if (sequence <= 0) {
            throw new IllegalArgumentException("Invalid sequence");
        }

        if (packet.length > MAX_PACKET_SIZE) {
            throw new IllegalArgumentException("Packet too large");
        }

        byte[] data = SigningProtocol.createSigningData(
                sessionId, sequence, packet
        );

        byte[] signature = Ed25519.sign(privateKey, data);

        var envelope = new SignedPacketEnvelope(
                sessionId,
                sequence,
                Base64.getEncoder().encodeToString(packet),
                Base64.getEncoder().encodeToString(signature)
        );

        byte[] encoded = gson.toJson(envelope)
                .getBytes(StandardCharsets.UTF_8);

        if (encoded.length > MAX_PACKET_SIZE) {
            throw new IllegalArgumentException(
                    "Signed packet too large"
            );
        }

        return encoded;
    }

    public SignedPacketEnvelope decode(byte[] data) {
        if (data.length > MAX_PACKET_SIZE) {
            throw new SecurityException("Packet too large");
        }

        var envelope = gson.fromJson(
                new String(data, StandardCharsets.UTF_8),
                SignedPacketEnvelope.class
        );

        if (envelope == null
                || envelope.sessionId() == null
                || envelope.sequence() <= 0
                || envelope.packet() == null
                || envelope.signature() == null) {
            throw new SecurityException("Invalid signed packet");
        }

        return envelope;
    }

    public byte[] verify(
            PublicKey publicKey,
            UUID expectedSessionId,
            SignedPacketEnvelope envelope
    ) {
        if (!envelope.sessionId().equals(expectedSessionId)) {
            throw new SecurityException("Session ID mismatch");
        }

        byte[] packet = Base64.getDecoder()
                .decode(envelope.packet());

        byte[] signature = Base64.getDecoder()
                .decode(envelope.signature());

        if (signature.length != 64) {
            throw new SecurityException("Invalid signature size");
        }

        byte[] data = SigningProtocol.createSigningData(
                envelope.sessionId(),
                envelope.sequence(),
                packet
        );

        if (!Ed25519.verify(publicKey, data, signature)) {
            throw new SecurityException("Invalid signature");
        }

        return packet;
    }
}