package ua.dscss2.wiremc;

import ua.dscss2.wiremc.security.ratelimit.RateLimitConfig;
import java.time.Duration;
import java.util.Objects;

public record NetworkOptions(Duration requestTimeout, RateLimitConfig rateLimit) {
    public NetworkOptions {
        Objects.requireNonNull(requestTimeout);
        Objects.requireNonNull(rateLimit);
        if (requestTimeout.toMillis() < 1) {
            throw new IllegalArgumentException("Request timeout must be at least one millisecond");
        }
    }

    public static NetworkOptions defaults() {
        return new NetworkOptions(Duration.ofSeconds(5), RateLimitConfig.defaults());
    }
}
