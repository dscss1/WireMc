package ua.dscss2.wiremc.security.signing;

import java.util.UUID;

public record SignedPacketEnvelope(
        UUID sessionId,
        long sequence,
        String packet,
        String signature
) {}