package ua.dscss2.wiremc.codec;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import ua.dscss2.wiremc.packet.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class PacketCodec {

    private final Gson gson;
    private final PacketRegistry registry;

    public PacketCodec(PacketRegistry registry) {
        this.registry = registry;
        this.gson = new GsonBuilder().create();
    }

    public byte[] encode(
            Packet packet,
            PacketKind kind,
            UUID requestId
    ) {
        String id = registry.getId(packet.getClass());

        if (id == null) {
            throw new IllegalArgumentException(
                    "Unregistered packet"
            );
        }

        JsonElement payload = gson.toJsonTree(packet);

        PacketEnvelope envelope = new PacketEnvelope(
                id,
                kind,
                requestId,
                payload
        );

        return gson.toJson(envelope)
                .getBytes(StandardCharsets.UTF_8);
    }

    public byte[] encode(Packet packet) {
        return encode(packet, PacketKind.EVENT, null);
    }

    public DecodedPacket decode(byte[] data) {

        if (data.length == 0 || data.length > 32767) {
            throw new IllegalArgumentException("Invalid packet size");
        }

        String json = new String(data, StandardCharsets.UTF_8);

        PacketEnvelope envelope = gson.fromJson(
                json,
                PacketEnvelope.class
        );

        if (envelope == null ||
                envelope.id() == null ||
                envelope.payload() == null ||
                envelope.payload().isJsonNull()) {
            throw new IllegalArgumentException("Invalid envelope");
        }

        if (envelope.kind() == null) {
            throw new IllegalArgumentException("Missing packet kind");
        }

        if (envelope.kind() != PacketKind.EVENT
                && envelope.requestId() == null) {
            throw new IllegalArgumentException("Missing request ID");
        }

        if (envelope.kind() == PacketKind.EVENT
                && envelope.requestId() != null) {
            throw new IllegalArgumentException("Unexpected request ID");
        }

        Class<? extends Packet> type =
                registry.getType(envelope.id());

        if (type == null) {
            throw new IllegalArgumentException(
                    "Unknown packet: " + envelope.id()
            );
        }

        Packet packet = gson.fromJson(envelope.payload(), type);

        if (packet == null) {
            throw new IllegalArgumentException("Invalid payload");
        }

        return new DecodedPacket(
                packet,
                envelope.kind(),
                envelope.requestId()
        );
    }
}