package ua.dscss2.wiremc.security;


import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Objects;

public sealed interface SecurityConfig {

    record Disabled() implements SecurityConfig {}

    record Server(
            PrivateKey privateKey
    ) implements SecurityConfig {

        public Server {
            Objects.requireNonNull(privateKey);
        }
    }

    record Client(
            PublicKey publicKey
    ) implements SecurityConfig {

        public Client {
            Objects.requireNonNull(publicKey);
        }
    }
}