package ua.dscss2.wiremc.paper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.dscss2.wiremc.security.crypto.Ed25519;
import ua.dscss2.wiremc.security.crypto.KeyCodec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.*;

class ServerKeysTest {
    @TempDir
    Path dataFolder;

    @Test
    void generatesKeyFilesAndReusesThemOnRestart() throws Exception {
        var first = ServerKeys.loadOrCreate(dataFolder);
        Path directory = dataFolder.resolve("keys");
        Path privateFile = directory.resolve(ServerKeys.PRIVATE_FILE);
        Path publicFile = directory.resolve(ServerKeys.PUBLIC_FILE);
        String privateContents = Files.readString(privateFile);
        String publicContents = Files.readString(publicFile);
        assertEquals(KeyCodec.encode(first.getPrivate()), privateContents.trim());
        assertEquals(KeyCodec.encode(first.getPublic()), publicContents.trim());
        byte[] message = "WireMC startup test".getBytes(StandardCharsets.UTF_8);
        assertTrue(Ed25519.verify(first.getPublic(), message, Ed25519.sign(first.getPrivate(), message)));

        var second = ServerKeys.loadOrCreate(dataFolder);
        assertArrayEquals(first.getPrivate().getEncoded(), second.getPrivate().getEncoded());
        assertArrayEquals(first.getPublic().getEncoded(), second.getPublic().getEncoded());
        assertEquals(privateContents, Files.readString(privateFile));
        assertEquals(publicContents, Files.readString(publicFile));
        if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
            assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(directory));
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(privateFile));
        }
        try (var files = Files.list(dataFolder)) {
            assertEquals(1, files.count(), "Temporary key directories must be cleaned up");
        }
    }

    @Test
    void missingPublicFileDoesNotRotateExistingPrivateKey() throws Exception {
        ServerKeys.loadOrCreate(dataFolder);
        Path privateFile = dataFolder.resolve("keys").resolve(ServerKeys.PRIVATE_FILE);
        String before = Files.readString(privateFile);
        Files.delete(dataFolder.resolve("keys").resolve(ServerKeys.PUBLIC_FILE));
        assertThrows(IOException.class, () -> ServerKeys.loadOrCreate(dataFolder));
        assertEquals(before, Files.readString(privateFile));
    }
}
