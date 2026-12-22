package ua.dscss2.wiremc.packet;

import com.google.gson.JsonElement;

import java.util.UUID;

public record PacketEnvelope(
        String id,
        PacketKind kind,
        UUID requestId,
        JsonElement payload
) {}
