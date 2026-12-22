package ua.dscss2.wiremc.security.ratelimit;

public final class TokenBucket {

    private final double capacity;
    private final double refillPerSecond;

    private double tokens;
    private long lastRefill;

    public TokenBucket(
            double capacity,
            double refillPerSecond
    ) {
        if (!Double.isFinite(capacity)
                || !Double.isFinite(refillPerSecond)
                || capacity < 1
                || refillPerSecond <= 0) {
            throw new IllegalArgumentException(
                    "Invalid rate limit"
            );
        }

        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
        this.tokens = capacity;
        this.lastRefill = System.nanoTime();
    }

    public synchronized boolean tryConsume() {
        refill();

        if (tokens < 1) {
            return false;
        }

        tokens -= 1;

        return true;
    }

    private void refill() {
        long now = System.nanoTime();

        double elapsed =
                (now - lastRefill) / 1_000_000_000.0;

        tokens = Math.min(
                capacity,
                tokens + elapsed * refillPerSecond
        );

        lastRefill = now;
    }
}
