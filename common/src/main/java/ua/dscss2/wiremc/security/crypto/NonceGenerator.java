package ua.dscss2.wiremc.security.crypto;

import java.security.SecureRandom;

public final class NonceGenerator {

    public static final int NONCE_SIZE = 32;

    private static final SecureRandom RANDOM =
            new SecureRandom();

    private NonceGenerator() {}

    public static byte[] generate() {
        byte[] nonce = new byte[NONCE_SIZE];

        RANDOM.nextBytes(nonce);

        return nonce;
    }
}