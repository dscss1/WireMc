package ua.dscss2.wiremc.transport.frame;

public record Frame(
        FrameType type,
        byte[] payload
) {}