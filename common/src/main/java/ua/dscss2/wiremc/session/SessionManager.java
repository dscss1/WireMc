package ua.dscss2.wiremc.session;

import ua.dscss2.wiremc.security.ratelimit.RateLimitConfig;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SessionManager<C> {

    private final Map<C, Session<C>> sessions =
            new ConcurrentHashMap<>();

    private final RateLimitConfig limits;

    public SessionManager() {
        this(RateLimitConfig.defaults());
    }

    public SessionManager(RateLimitConfig limits) {
        this.limits = Objects.requireNonNull(limits);
    }

    public Session<C> create(C connection) {
        Session<C> session = new Session<>(connection, limits);

        if (sessions.putIfAbsent(connection, session) != null) {
            throw new IllegalStateException(
                    "Session already exists"
            );
        }

        return session;
    }

    public Session<C> get(C connection) {
        return sessions.get(connection);
    }

    public void remove(C connection) {
        Session<C> session = sessions.remove(connection);

        if (session != null) {
            session.close();
        }
    }

    public boolean exists(C connection) {
        return sessions.containsKey(connection);
    }

    public int size() {
        return sessions.size();
    }

    public Set<C> connections() {
        return Set.copyOf(sessions.keySet());
    }
}
