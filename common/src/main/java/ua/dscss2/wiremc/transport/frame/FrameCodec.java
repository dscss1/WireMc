package ua.dscss2.wiremc.transport.frame;

import java.util.Arrays;

public final class FrameCodec {

    public static final int MAX_FRAME_SIZE = 32767;
    public static final int MAX_PAYLOAD_SIZE = MAX_FRAME_SIZE - 1;

    public byte[] encode(
            FrameType type,
            byte[] payload
    ) {
        if (payload.length == 0
                || payload.length > MAX_PAYLOAD_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid payload size"
            );
        }

        byte[] result = new byte[payload.length + 1];

        result[0] = type.getId();

        System.arraycopy(
                payload,
                0,
                result,
                1,
                payload.length
        );

        return result;
    }

    public Frame decode(byte[] data) {
        if (data.length < 2
                || data.length > MAX_FRAME_SIZE) {
            throw new IllegalArgumentException(
                    "Invalid frame size"
            );
        }

        FrameType type = FrameType.fromId(data[0]);

        byte[] payload = Arrays.copyOfRange(
                data, 1, data.length
        );

        return new Frame(type, payload);
    }
}