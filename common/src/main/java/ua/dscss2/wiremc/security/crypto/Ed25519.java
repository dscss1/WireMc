package ua.dscss2.wiremc.security.crypto;

import java.security.*;

public final class Ed25519 {

    private static final String ALGORITHM = "Ed25519";

    private Ed25519() {}

    public static KeyPair generateKeyPair() {
        try {
            return KeyPairGenerator
                    .getInstance(ALGORITHM)
                    .generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                    "Failed to generate key pair", e
            );
        }
    }

    public static byte[] sign(
            PrivateKey privateKey,
            byte[] data
    ) {
        try {
            Signature signature =
                    Signature.getInstance(ALGORITHM);

            signature.initSign(privateKey);
            signature.update(data);

            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                    "Failed to sign data", e
            );
        }
    }

    public static boolean verify(
            PublicKey publicKey,
            byte[] data,
            byte[] signedData
    ) {
        try {
            Signature signature =
                    Signature.getInstance(ALGORITHM);

            signature.initVerify(publicKey);
            signature.update(data);

            return signature.verify(signedData);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}