package ua.dscss2.wiremc.transport.frame;

public enum FrameType {

    PLAIN((byte) 0),
    SIGNED((byte) 1);

    private final byte id;

    FrameType(byte id) {
        this.id = id;
    }

    public byte getId() {
        return id;
    }

    public static FrameType fromId(byte id) {
        return switch (id) {
            case 0 -> PLAIN;
            case 1 -> SIGNED;
            default -> throw new IllegalArgumentException(
                    "Unknown frame type: " + id
            );
        };
    }
}