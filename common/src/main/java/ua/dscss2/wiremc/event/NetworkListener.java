package ua.dscss2.wiremc.event;

import ua.dscss2.wiremc.session.Session;

/** Callbacks run on the thread performing the lifecycle operation. */
public interface NetworkListener<C> {
    default void connected(Session<C> session) {}
    default void ready(Session<C> session) {}
    default void disconnected(Session<C> session) {}
}
