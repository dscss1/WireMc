package ua.dscss2.wiremc.paper;

import ua.dscss2.wiremc.security.crypto.Ed25519;
import ua.dscss2.wiremc.security.crypto.KeyCodec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;

/** Persistent server identity. Existing files are never silently replaced. */
final class ServerKeys {
    static final String PRIVATE_FILE = "server-private.key";
    static final String PUBLIC_FILE = "server-public.key";

    private ServerKeys() {}

    static KeyPair loadOrCreate(Path dataFolder) throws IOException, GeneralSecurityException {
        Files.createDirectories(dataFolder);
        Path directory = dataFolder.resolve("keys");
        if (!Files.exists(directory)) {
            KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Path staging = Files.createTempDirectory(dataFolder, ".wiremc-keys-");
            try {
                restrict(staging, "rwx------");
                Path privateFile = staging.resolve(PRIVATE_FILE);
                Files.writeString(privateFile, KeyCodec.encode(pair.getPrivate()) + "\n", StandardCharsets.UTF_8);
                restrict(privateFile, "rw-------");
                Files.writeString(staging.resolve(PUBLIC_FILE), KeyCodec.encode(pair.getPublic()) + "\n", StandardCharsets.UTF_8);
                try {
                    Files.move(staging, directory, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(staging, directory);
                }
            } finally {
                Files.deleteIfExists(staging.resolve(PRIVATE_FILE));
                Files.deleteIfExists(staging.resolve(PUBLIC_FILE));
                Files.deleteIfExists(staging);
            }
        }

        restrict(directory, "rwx------");
        restrict(directory.resolve(PRIVATE_FILE), "rw-------");
        try {
            var privateKey = KeyCodec.decodePrivateKey(Files.readString(directory.resolve(PRIVATE_FILE)).trim());
            var publicKey = KeyCodec.decodePublicKey(Files.readString(directory.resolve(PUBLIC_FILE)).trim());
            byte[] check = "WireMC key file validation".getBytes(StandardCharsets.UTF_8);
            if (!Ed25519.verify(publicKey, check, Ed25519.sign(privateKey, check))) {
                throw new IOException("WireMC key files do not belong to the same key pair");
            }
            return new KeyPair(publicKey, privateKey);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid WireMC key files; restore the existing keys from backup", e);
        }
    }

    private static void restrict(Path path, String permissions) throws IOException {
        if (Files.getFileStore(path).supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
        }
    }
}
