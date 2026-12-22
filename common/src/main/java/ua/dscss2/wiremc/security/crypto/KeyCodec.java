package ua.dscss2.wiremc.security.crypto;

import java.security.*;
import java.security.spec.*;
import java.util.Base64;

public final class KeyCodec {

    private KeyCodec() {}

    public static String encode(Key key) {
        return Base64.getEncoder()
                .encodeToString(key.getEncoded());
    }

    public static PublicKey decodePublicKey(String value) {
        try {
            byte[] bytes = Base64.getDecoder().decode(value);

            return KeyFactory.getInstance("Ed25519")
                    .generatePublic(
                            new X509EncodedKeySpec(bytes)
                    );
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException(
                    "Invalid public key", e
            );
        }
    }

    public static PrivateKey decodePrivateKey(String value) {
        try {
            byte[] bytes = Base64.getDecoder().decode(value);

            return KeyFactory.getInstance("Ed25519")
                    .generatePrivate(
                            new PKCS8EncodedKeySpec(bytes)
                    );
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException(
                    "Invalid private key", e
            );
        }
    }
}