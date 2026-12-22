package ua.dscss2.wiremc.security.ratelimit;

public record RateLimitConfig(
        int capacity,
        double refillPerSecond
) {
    public RateLimitConfig {
        if (capacity < 1 || !Double.isFinite(refillPerSecond) || refillPerSecond <= 0) {
            throw new IllegalArgumentException("Rate limit capacity and refill rate must be positive and finite");
        }
    }

    public static RateLimitConfig defaults() {
        return new RateLimitConfig(40, 20);
    }
}